package com.example.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.convert.PdfConvertEngine
import com.example.core.SafeFileShareHelper
import com.example.tools.PdfStampEngine
import com.example.tools.WatermarkType
import com.example.viewer.PdfPageDimensions
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColor
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText
import com.tom_roush.pdfbox.util.Matrix
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface EditorOpenOutcome {
    data class Success(val session: EditorDocumentSession) : EditorOpenOutcome
    data class Failure(val reason: EditorFailureReason) : EditorOpenOutcome
}

sealed interface EditorExportOutcome {
    data class Success(
        val savedFile: File,
        val editedPagesCount: Int,
        val totalObjectsCount: Int,
    ) : EditorExportOutcome

    data class Failure(val reason: EditorFailureReason) : EditorExportOutcome
}

/**
 * Local-first rendering & PDF export engine for Stage 4a PDF Editor.
 * - Renders PDF pages via native PdfRenderer with bounded LRU cache.
 * - Exports edits onto a brand-new PDF using PDFBox-Android (never overwrites original).
 * - Latin text -> selectable PDF vector text; Devanagari/Hindi text -> 3x HarfBuzz-shaped transparent
 *   overlay for accurate matras; Shapes/Highlights/Drawings -> PDF vector graphics; Images -> Image XObjects;
 *   Comments -> standard PDF sticky-note annotations (PDAnnotationText) + visual pin badge.
 */
class PdfEditorExportEngine(
    private val appContext: Context,
    private val draftStore: PdfEditorDraftStore,
) {

    companion object {
        private const val MIN_REQUIRED_FREE_BYTES = 10L * 1024L * 1024L
        private const val MAX_FILE_SIZE_BYTES = 180L * 1024L * 1024L
        private const val PAGE_CACHE_MAX_BYTES = 20 * 1024 * 1024
        private const val IMAGE_CACHE_MAX_BYTES = 10 * 1024 * 1024
        private const val MAX_RENDER_WIDTH_PX = 2048
        private const val MIN_RENDER_WIDTH_PX = 360
        private const val CIRCLE_KAPPA = 0.5522848f
        private val pdfBoxInitialized = AtomicBoolean(false)
    }

    private val renderMutex = Mutex()
    private val pdfStampEngine = PdfStampEngine(appContext)
    private val pdfConvertEngine = PdfConvertEngine(appContext)
    private var parcelFileDescriptor: ParcelFileDescriptor? = null
    private var pdfRenderer: PdfRenderer? = null
    private var activeSessionFile: File? = null
    private var renderRevision: Int = 0

    private val pageBitmapCache = object : LruCache<String, Bitmap>(PAGE_CACHE_MAX_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    private val objectImageCache = object : LruCache<String, Bitmap>(IMAGE_CACHE_MAX_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    private fun ensurePdfBoxInitialized() {
        if (pdfBoxInitialized.compareAndSet(false, true)) {
            PDFBoxResourceLoader.init(appContext)
        }
    }

    fun hasEnoughStorage(estimatedBytes: Long = MIN_REQUIRED_FREE_BYTES): Boolean {
        val required = max(MIN_REQUIRED_FREE_BYTES, estimatedBytes)
        val docsSpace = SafeFileShareHelper.getDocumentsDir(appContext).usableSpace
        val cacheSpace = appContext.cacheDir.usableSpace
        return docsSpace >= required && cacheSpace >= MIN_REQUIRED_FREE_BYTES
    }

    suspend fun openFromLocalFile(
        sourceFile: File,
        displayNameOverride: String? = null,
        existingDraftId: String? = null,
    ): EditorOpenOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (!sourceFile.exists() || !sourceFile.isFile || sourceFile.length() <= 0L) {
            return@withContext EditorOpenOutcome.Failure(EditorFailureReason.READ_FAILED)
        }
        if (sourceFile.length() > MAX_FILE_SIZE_BYTES) {
            return@withContext EditorOpenOutcome.Failure(EditorFailureReason.OUT_OF_MEMORY)
        }
        if (!hasValidPdfHeader(sourceFile)) {
            return@withContext EditorOpenOutcome.Failure(EditorFailureReason.CORRUPTED_FILE)
        }
        if (!hasEnoughStorage(sourceFile.length() + MIN_REQUIRED_FREE_BYTES)) {
            return@withContext EditorOpenOutcome.Failure(EditorFailureReason.LOW_STORAGE)
        }

        val draftId = existingDraftId ?: UUID.randomUUID().toString()
        val workingFile = draftStore.getDraftSourcePdfFile(draftId)
        val copied = try {
            if (sourceFile.canonicalPath != workingFile.canonicalPath) {
                FileInputStream(sourceFile).use { input ->
                    FileOutputStream(workingFile).use { output ->
                        input.copyTo(output, bufferSize = 128 * 1024)
                        output.flush()
                    }
                }
            }
            workingFile.exists() && workingFile.length() > 0L
        } catch (_: OutOfMemoryError) {
            return@withContext EditorOpenOutcome.Failure(EditorFailureReason.OUT_OF_MEMORY)
        } catch (_: IOException) {
            return@withContext EditorOpenOutcome.Failure(
                if (!hasEnoughStorage()) EditorFailureReason.LOW_STORAGE else EditorFailureReason.READ_FAILED,
            )
        }

        if (!copied) {
            return@withContext EditorOpenOutcome.Failure(EditorFailureReason.READ_FAILED)
        }

        val displayName = displayNameOverride?.takeIf { it.isNotBlank() } ?: sourceFile.name
        val sourceKey = "file:${sourceFile.name}:${sourceFile.length()}"
        openWorkingFile(
            draftId = draftId,
            sourceKey = sourceKey,
            displayName = displayName,
            workingFile = workingFile,
        )
    }

    suspend fun openFromUri(uri: Uri): EditorOpenOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        val (displayName, reportedSize) = resolveUriMetadata(uri)
        if (reportedSize > MAX_FILE_SIZE_BYTES) {
            return@withContext EditorOpenOutcome.Failure(EditorFailureReason.OUT_OF_MEMORY)
        }
        if (!hasEnoughStorage(max(0L, reportedSize) + MIN_REQUIRED_FREE_BYTES)) {
            return@withContext EditorOpenOutcome.Failure(EditorFailureReason.LOW_STORAGE)
        }

        val draftId = UUID.randomUUID().toString()
        val workingFile = draftStore.getDraftSourcePdfFile(draftId)
        val copiedSize = try {
            var total = 0L
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(workingFile).use { output ->
                    val buffer = ByteArray(128 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        total += read
                        if (total > MAX_FILE_SIZE_BYTES) {
                            throw IllegalStateException("File too large")
                        }
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            } ?: return@withContext EditorOpenOutcome.Failure(EditorFailureReason.READ_FAILED)
            total
        } catch (_: OutOfMemoryError) {
            workingFile.delete()
            return@withContext EditorOpenOutcome.Failure(EditorFailureReason.OUT_OF_MEMORY)
        } catch (_: IllegalStateException) {
            workingFile.delete()
            return@withContext EditorOpenOutcome.Failure(EditorFailureReason.OUT_OF_MEMORY)
        } catch (_: IOException) {
            workingFile.delete()
            return@withContext EditorOpenOutcome.Failure(
                if (!hasEnoughStorage()) EditorFailureReason.LOW_STORAGE else EditorFailureReason.READ_FAILED,
            )
        } catch (_: SecurityException) {
            workingFile.delete()
            return@withContext EditorOpenOutcome.Failure(EditorFailureReason.READ_FAILED)
        }

        if (copiedSize <= 0L || !hasValidPdfHeader(workingFile)) {
            workingFile.delete()
            return@withContext EditorOpenOutcome.Failure(EditorFailureReason.CORRUPTED_FILE)
        }

        val sourceKey = "uri:$displayName:$copiedSize"
        openWorkingFile(
            draftId = draftId,
            sourceKey = sourceKey,
            displayName = displayName,
            workingFile = workingFile,
        )
    }

    suspend fun openExistingDraft(draft: LoadedEditorDraft): EditorOpenOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (!draft.workingPdfFile.exists() || !hasValidPdfHeader(draft.workingPdfFile)) {
            return@withContext EditorOpenOutcome.Failure(EditorFailureReason.CORRUPTED_FILE)
        }
        openWorkingFile(
            draftId = draft.draftId,
            sourceKey = draft.sourceKey,
            displayName = draft.displayName,
            workingFile = draft.workingPdfFile,
        )
    }

    /**
     * Reopens PdfRenderer and refreshes page dimensions after Page Tab mutations on `workingPdfFile`.
     */
    suspend fun reloadWorkingFile(session: EditorDocumentSession): EditorOpenOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        renderRevision++
        openWorkingFile(
            draftId = session.draftId,
            sourceKey = session.sourceKey,
            displayName = session.sourceDisplayName,
            workingFile = session.workingPdfFile,
        )
    }

    private suspend fun openWorkingFile(
        draftId: String,
        sourceKey: String,
        displayName: String,
        workingFile: File,
    ): EditorOpenOutcome {
        closeSessionInternal()

        val pageDimensions: List<PdfPageDimensions>
        val pageCount: Int
        try {
            PDDocument.load(workingFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                if (doc.isEncrypted) {
                    return EditorOpenOutcome.Failure(EditorFailureReason.PASSWORD_PROTECTED)
                }
                pageCount = doc.numberOfPages
                if (pageCount <= 0) {
                    return EditorOpenOutcome.Failure(EditorFailureReason.CORRUPTED_FILE)
                }
                pageDimensions = buildList(pageCount) {
                    for (i in 0 until pageCount) {
                        val page = doc.getPage(i)
                        val box = page.cropBox ?: page.mediaBox
                        val rot = ((page.rotation % 360) + 360) % 360
                        val rawW = box?.width ?: 595f
                        val rawH = box?.height ?: 842f
                        if (rot == 90 || rot == 270) {
                            add(PdfPageDimensions(widthPt = rawH, heightPt = rawW))
                        } else {
                            add(PdfPageDimensions(widthPt = rawW, heightPt = rawH))
                        }
                    }
                }
            }
        } catch (_: InvalidPasswordException) {
            return EditorOpenOutcome.Failure(EditorFailureReason.PASSWORD_PROTECTED)
        } catch (_: OutOfMemoryError) {
            return EditorOpenOutcome.Failure(EditorFailureReason.OUT_OF_MEMORY)
        } catch (_: Exception) {
            return EditorOpenOutcome.Failure(EditorFailureReason.CORRUPTED_FILE)
        }

        return try {
            val pfd = ParcelFileDescriptor.open(workingFile, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(pfd)
            if (renderer.pageCount <= 0) {
                renderer.close()
                pfd.close()
                return EditorOpenOutcome.Failure(EditorFailureReason.CORRUPTED_FILE)
            }
            renderMutex.withLock {
                parcelFileDescriptor = pfd
                pdfRenderer = renderer
                activeSessionFile = workingFile
            }
            EditorOpenOutcome.Success(
                EditorDocumentSession(
                    draftId = draftId,
                    sourceKey = sourceKey,
                    sourceDisplayName = displayName,
                    workingPdfFile = workingFile,
                    fileSizeBytes = workingFile.length(),
                    pageCount = renderer.pageCount,
                    pageDimensions = if (pageDimensions.size == renderer.pageCount) {
                        pageDimensions
                    } else {
                        List(renderer.pageCount) { PdfPageDimensions(595f, 842f) }
                    },
                ),
            )
        } catch (_: SecurityException) {
            EditorOpenOutcome.Failure(EditorFailureReason.PASSWORD_PROTECTED)
        } catch (_: OutOfMemoryError) {
            EditorOpenOutcome.Failure(EditorFailureReason.OUT_OF_MEMORY)
        } catch (_: Exception) {
            EditorOpenOutcome.Failure(EditorFailureReason.CORRUPTED_FILE)
        }
    }

    suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): Bitmap? = withContext(Dispatchers.IO) {
        val clampedW = targetWidthPx.coerceIn(MIN_RENDER_WIDTH_PX, MAX_RENDER_WIDTH_PX)
        val bucketW = ((clampedW + 127) / 128) * 128
        val cacheKey = "${activeSessionFile?.absolutePath}_r${renderRevision}_${pageIndex}_$bucketW"
        pageBitmapCache.get(cacheKey)?.let { cached ->
            if (!cached.isRecycled) return@withContext cached
        }

        renderMutex.withLock {
            coroutineContext.ensureActive()
            pageBitmapCache.get(cacheKey)?.let { cached ->
                if (!cached.isRecycled) return@withLock cached
            }
            val renderer = pdfRenderer ?: return@withLock null
            if (pageIndex !in 0 until renderer.pageCount) return@withLock null
            try {
                renderer.openPage(pageIndex).use { page ->
                    val pageW = max(1, page.width)
                    val pageH = max(1, page.height)
                    val aspect = pageH.toFloat() / pageW.toFloat()
                    val bmpH = max(1, (bucketW * aspect).roundToInt()).coerceAtMost(3600)
                    val bmp = Bitmap.createBitmap(bucketW, bmpH, Bitmap.Config.ARGB_8888)
                    Canvas(bmp).drawColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    pageBitmapCache.put(cacheKey, bmp)
                    bmp
                }
            } catch (_: OutOfMemoryError) {
                pageBitmapCache.evictAll()
                null
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun loadObjectImageBitmap(draftId: String, imageFileName: String): Bitmap? = withContext(Dispatchers.IO) {
        val key = "$draftId/$imageFileName"
        objectImageCache.get(key)?.let { cached ->
            if (!cached.isRecycled) return@withContext cached
        }
        val file = draftStore.resolveImageFile(draftId, imageFileName)
        if (!file.exists()) return@withContext null
        try {
            val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
            val bmp = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return@withContext null
            objectImageCache.put(key, bmp)
            bmp
        } catch (_: OutOfMemoryError) {
            objectImageCache.evictAll()
            null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun exportEditedPdf(
        session: EditorDocumentSession,
        objects: List<PdfEditorObject>,
        outputBaseName: String,
        watermark: EditorWatermarkState = EditorWatermarkState(),
        pageNumbers: EditorPageNumbersState = EditorPageNumbersState(),
        headerFooter: EditorHeaderFooterState = EditorHeaderFooterState(),
        pageWord: String = "Page",
        ofWord: String = "of",
        exportOptions: EditorExportOptions = EditorExportOptions(),
        saveToDocuments: Boolean = true,
        onProgress: (Int, Int) -> Unit,
    ): EditorExportOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        val sourceFile = session.workingPdfFile
        if (!sourceFile.exists() || !hasValidPdfHeader(sourceFile)) {
            return@withContext EditorExportOutcome.Failure(EditorFailureReason.CORRUPTED_FILE)
        }
        if (exportOptions.passwordProtectEnabled && exportOptions.password.isBlank()) {
            return@withContext EditorExportOutcome.Failure(EditorFailureReason.EMPTY_PASSWORD)
        }
        if (!hasEnoughStorage(sourceFile.length() * 3L + MIN_REQUIRED_FREE_BYTES)) {
            return@withContext EditorExportOutcome.Failure(EditorFailureReason.LOW_STORAGE)
        }

        val tempDir = File(appContext.cacheDir, "editor_export_work").apply { mkdirs() }
        val tempOut = File(tempDir, "edit_${UUID.randomUUID()}.pdf")
        val compressedTemp = File(tempDir, "edit_cmp_${UUID.randomUUID()}.pdf")
        val protectedTemp = File(tempDir, "edit_enc_${UUID.randomUUID()}.pdf")
        val objectsByPage = objects.groupBy { it.pageIndex }
        var watermarkBitmap: Bitmap? = null

        try {
            if (watermark.enabled && watermark.type == WatermarkType.IMAGE && !watermark.imageFileName.isNullOrBlank()) {
                val wmFile = draftStore.resolveImageFile(session.draftId, watermark.imageFileName)
                if (wmFile.exists()) {
                    watermarkBitmap = decodeBoundedBitmap(wmFile, maxDimPx = 1280)
                }
            }

            var editedPagesCount = 0
            PDDocument.load(sourceFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                if (doc.isEncrypted) {
                    return@withContext EditorExportOutcome.Failure(EditorFailureReason.PASSWORD_PROTECTED)
                }
                val totalPages = doc.numberOfPages
                if (totalPages <= 0) {
                    return@withContext EditorExportOutcome.Failure(EditorFailureReason.CORRUPTED_FILE)
                }

                for (pageIndex in 0 until totalPages) {
                    coroutineContext.ensureActive()
                    onProgress(pageIndex + 1, totalPages)

                    val pageObjects = objectsByPage[pageIndex].orEmpty()
                    val page = doc.getPage(pageIndex)

                    if (pageObjects.isNotEmpty()) {
                        editedPagesCount++
                        val box = page.cropBox ?: page.mediaBox
                        val rotation = ((page.rotation % 360) + 360) % 360
                        val visualW = if (rotation == 90 || rotation == 270) box.height else box.width
                        val visualH = if (rotation == 90 || rotation == 270) box.width else box.height

                        PDPageContentStream(
                            doc,
                            page,
                            PDPageContentStream.AppendMode.APPEND,
                            true,
                            true,
                        ).use { cs ->
                            cs.saveGraphicsState()
                            applyVisualRotationTransform(
                                cs = cs,
                                llx = box.lowerLeftX,
                                lly = box.lowerLeftY,
                                boxW = box.width,
                                boxH = box.height,
                                rotationDeg = rotation,
                            )

                            for (obj in pageObjects) {
                                coroutineContext.ensureActive()
                                when (obj) {
                                    is MarkupObject -> drawMarkup(cs, obj, visualW, visualH)
                                    is ShapeObject -> drawShape(cs, obj, visualW, visualH)
                                    is FreehandStrokeObject -> drawFreehandStroke(cs, obj, visualW, visualH)
                                    is ImageObject -> drawImageObject(doc, cs, session.draftId, obj, visualW, visualH)
                                    is StampObject -> drawStampObject(doc, cs, obj, visualW, visualH)
                                    is TextBoxObject -> drawTextBox(doc, cs, obj, visualW, visualH)
                                    is CommentNoteObject -> drawCommentPinVisual(cs, obj, visualW, visualH)
                                }
                            }

                            cs.restoreGraphicsState()
                        }

                        if (!exportOptions.flattenAnnotations) {
                            val comments = pageObjects.filterIsInstance<CommentNoteObject>()
                            for (comment in comments) {
                                addPdfTextAnnotation(
                                    page = page,
                                    comment = comment,
                                    box = box,
                                    rotationDeg = rotation,
                                    visualW = visualW,
                                    visualH = visualH,
                                )
                            }
                        }
                    }

                    // Flatten existing interactive annotations when Flatten Annotations is enabled
                    if (exportOptions.flattenAnnotations) {
                        runCatching {
                            if (page.annotations.isNotEmpty()) {
                                page.annotations.clear()
                            }
                        }
                    }
                }

                if (exportOptions.flattenAnnotations) {
                    runCatching {
                        doc.documentCatalog?.acroForm?.flatten()
                    }
                }

                // Reuse existing PdfStampEngine watermark logic when Watermark is active
                if (watermark.enabled) {
                    val wmConfig = watermark.toWatermarkConfig(totalPages)
                    val canApply = (wmConfig.type == WatermarkType.TEXT && wmConfig.text.isNotBlank()) ||
                        (wmConfig.type == WatermarkType.IMAGE && watermarkBitmap != null)
                    if (canApply) {
                        val affected = pdfStampEngine.applyWatermarkToDocument(
                            doc = doc,
                            config = wmConfig,
                            watermarkBitmap = watermarkBitmap,
                            onProgress = onProgress,
                        )
                        if (editedPagesCount == 0 && affected > 0) {
                            editedPagesCount = affected
                        }
                    }
                }

                // Reuse existing PdfStampEngine Page Numbers logic when active
                if (pageNumbers.enabled) {
                    val affected = pdfStampEngine.applyPageNumbersToDocument(
                        doc = doc,
                        config = pageNumbers.config,
                        pageWord = pageWord,
                        ofWord = ofWord,
                        onProgress = onProgress,
                    )
                    if (editedPagesCount == 0 && affected > 0) {
                        editedPagesCount = affected
                    }
                }

                // Reuse existing PdfStampEngine Header & Footer logic when active
                if (headerFooter.hasActiveContent) {
                    val affected = pdfStampEngine.applyHeaderFooterToDocument(
                        doc = doc,
                        config = headerFooter.config,
                        onProgress = onProgress,
                    )
                    if (editedPagesCount == 0 && affected > 0) {
                        editedPagesCount = affected
                    }
                }

                doc.save(tempOut)
            }

            var currentBest = tempOut

            // Optional Compression (reusing Stage 3b PdfConvertEngine)
            if (exportOptions.compressEnabled) {
                val compressedOk = pdfConvertEngine.compressToTempFile(
                    sourceFile = currentBest,
                    destFile = compressedTemp,
                    level = exportOptions.compressionLevel,
                    onProgress = onProgress,
                )
                if (compressedOk && compressedTemp.exists() && compressedTemp.length() > 0L) {
                    currentBest = compressedTemp
                }
            }

            // Optional Password Protection (128-bit StandardProtectionPolicy)
            if (exportOptions.passwordProtectEnabled && exportOptions.password.isNotBlank()) {
                PDDocument.load(currentBest, MemoryUsageSetting.setupTempFileOnly()).use { encDoc ->
                    val ap = AccessPermission()
                    val policy = StandardProtectionPolicy(
                        exportOptions.password,
                        exportOptions.password,
                        ap,
                    ).apply {
                        encryptionKeyLength = 128
                    }
                    encDoc.protect(policy)
                    encDoc.save(protectedTemp)
                }
                if (protectedTemp.exists() && protectedTemp.length() > 0L) {
                    currentBest = protectedTemp
                } else {
                    return@withContext EditorExportOutcome.Failure(EditorFailureReason.SAVE_FAILED)
                }
            }

            val finalOut = if (saveToDocuments) {
                createUniqueOutputFile(outputBaseName)
            } else {
                val shareDir = File(appContext.cacheDir, "shared_exports").apply { mkdirs() }
                val cleanName = outputBaseName.trim()
                    .replace(Regex("\\.pdf$", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                    .trim('_', '.')
                    .ifBlank { "SmartDoc_Export" }
                File(shareDir, "$cleanName.pdf")
            }

            if (!moveOrCopyToOutput(currentBest, finalOut)) {
                return@withContext EditorExportOutcome.Failure(EditorFailureReason.SAVE_FAILED)
            }

            EditorExportOutcome.Success(
                savedFile = finalOut,
                editedPagesCount = max(1, editedPagesCount),
                totalObjectsCount = objects.size +
                    (if (watermark.enabled) 1 else 0) +
                    (if (pageNumbers.enabled) 1 else 0) +
                    (if (headerFooter.hasActiveContent) 1 else 0),
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: InvalidPasswordException) {
            EditorExportOutcome.Failure(EditorFailureReason.PASSWORD_PROTECTED)
        } catch (_: OutOfMemoryError) {
            pageBitmapCache.evictAll()
            objectImageCache.evictAll()
            System.gc()
            EditorExportOutcome.Failure(EditorFailureReason.OUT_OF_MEMORY)
        } catch (_: IOException) {
            EditorExportOutcome.Failure(
                if (!hasEnoughStorage()) EditorFailureReason.LOW_STORAGE else EditorFailureReason.SAVE_FAILED,
            )
        } catch (_: Exception) {
            EditorExportOutcome.Failure(EditorFailureReason.CORRUPTED_FILE)
        } finally {
            watermarkBitmap?.let { if (!it.isRecycled) it.recycle() }
            tempOut.delete()
            compressedTemp.delete()
            protectedTemp.delete()
        }
    }

    private fun drawStampObject(
        doc: PDDocument,
        cs: PDPageContentStream,
        obj: StampObject,
        visualW: Float,
        visualH: Float,
    ) {
        val w = max(36f, obj.width * visualW)
        val h = max(18f, obj.height * visualH)
        val cx = (obj.x + obj.width / 2f) * visualW
        val cy = visualH - (obj.y + obj.height / 2f) * visualH
        val r = Color.red(obj.colorArgb) / 255f
        val g = Color.green(obj.colorArgb) / 255f
        val b = Color.blue(obj.colorArgb) / 255f

        cs.saveGraphicsState()
        cs.transform(Matrix.getTranslateInstance(cx, cy))
        if (obj.rotationDeg != 0f) {
            cs.transform(Matrix.getRotateInstance(-Math.toRadians(obj.rotationDeg.toDouble()), 0f, 0f))
        }

        if (obj.showBorder) {
            // Subtle tinted rubber-stamp fill + crisp double outline
            cs.setGraphicsStateParameters(
                PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = 0.08f },
            )
            cs.setNonStrokingColor(r, g, b)
            cs.addRect(-w / 2f, -h / 2f, w, h)
            cs.fill()

            cs.setGraphicsStateParameters(
                PDExtendedGraphicsState().apply {
                    nonStrokingAlphaConstant = 0.92f
                    strokingAlphaConstant = 0.92f
                },
            )
            cs.setStrokingColor(r, g, b)
            cs.setLineWidth(2.2f)
            cs.addRect(-w / 2f, -h / 2f, w, h)
            cs.stroke()

            val inset = 3.2f
            if (w > inset * 4f && h > inset * 4f) {
                cs.setLineWidth(0.9f)
                cs.addRect(-w / 2f + inset, -h / 2f + inset, w - inset * 2f, h - inset * 2f)
                cs.stroke()
            }
        }

        val label = obj.text.trim()
        if (label.isNotEmpty()) {
            val hasComplexScript = label.any { it.code > 0x00FF }
            if (hasComplexScript) {
                val targetFontPt = (h * 0.44f).coerceIn(10f, 30f)
                val bmp = renderShapedMultilineTextBitmap(
                    text = label,
                    boxWidthPt = max(24f, w - 12f),
                    boxHeightPt = max(14f, h - 8f),
                    fontFamily = EditorFontFamily.SANS,
                    fontSizePt = targetFontPt,
                    textColorArgb = obj.colorArgb,
                    isBold = true,
                    isItalic = false,
                    alignment = EditorTextAlign.CENTER,
                )
                try {
                    val pdImg = LosslessFactory.createFromImage(doc, bmp)
                    cs.drawImage(pdImg, -w / 2f + 6f, -h / 2f + 4f, max(12f, w - 12f), max(10f, h - 8f))
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
            } else {
                val font = PDType1Font.HELVETICA_BOLD
                val clean = label.filter { !Character.isISOControl(it) }
                val basePt = (h * 0.46f).coerceIn(9f, 28f)
                val rawW = runCatching { font.getStringWidth(clean) / 1000f * basePt }
                    .getOrDefault(clean.length * basePt * 0.58f)
                val maxTextW = (w - 14f).coerceAtLeast(16f)
                val finalPt = if (rawW > maxTextW && rawW > 0f) {
                    (basePt * (maxTextW / rawW)).coerceAtLeast(7f)
                } else {
                    basePt
                }
                val finalW = runCatching { font.getStringWidth(clean) / 1000f * finalPt }
                    .getOrDefault(clean.length * finalPt * 0.58f)
                cs.setNonStrokingColor(r, g, b)
                cs.beginText()
                cs.setFont(font, finalPt)
                cs.newLineAtOffset(-finalW / 2f, -finalPt * 0.34f)
                runCatching { cs.showText(clean) }
                cs.endText()
            }
        }
        cs.restoreGraphicsState()
    }

    private fun drawMarkup(
        cs: PDPageContentStream,
        obj: MarkupObject,
        visualW: Float,
        visualH: Float,
    ) {
        val left = obj.x * visualW
        val w = obj.width * visualW
        val h = obj.height * visualH
        val bottom = visualH - (obj.y + obj.height) * visualH

        cs.saveGraphicsState()
        val r = Color.red(obj.colorArgb) / 255f
        val g = Color.green(obj.colorArgb) / 255f
        val b = Color.blue(obj.colorArgb) / 255f

        when (obj.markupType) {
            EditorMarkupType.HIGHLIGHT -> {
                val alphaState = PDExtendedGraphicsState().apply {
                    nonStrokingAlphaConstant = 0.36f
                }
                cs.setGraphicsStateParameters(alphaState)
                cs.setNonStrokingColor(r, g, b)
                cs.addRect(left, bottom, w, h)
                cs.fill()
            }

            EditorMarkupType.UNDERLINE -> {
                val strokeW = max(1.6f, min(4f, h * 0.14f))
                cs.setStrokingColor(r, g, b)
                cs.setLineWidth(strokeW)
                cs.setLineCapStyle(1)
                val lineY = bottom + strokeW * 0.6f
                cs.moveTo(left, lineY)
                cs.lineTo(left + w, lineY)
                cs.stroke()
            }

            EditorMarkupType.STRIKETHROUGH -> {
                val strokeW = max(1.6f, min(4f, h * 0.14f))
                cs.setStrokingColor(r, g, b)
                cs.setLineWidth(strokeW)
                cs.setLineCapStyle(1)
                val lineY = bottom + h * 0.5f
                cs.moveTo(left, lineY)
                cs.lineTo(left + w, lineY)
                cs.stroke()
            }
        }
        cs.restoreGraphicsState()
    }

    private fun drawShape(
        cs: PDPageContentStream,
        obj: ShapeObject,
        visualW: Float,
        visualH: Float,
    ) {
        val x1 = obj.startX * visualW
        val y1 = visualH - obj.startY * visualH
        val x2 = obj.endX * visualW
        val y2 = visualH - obj.endY * visualH

        val r = Color.red(obj.colorArgb) / 255f
        val g = Color.green(obj.colorArgb) / 255f
        val b = Color.blue(obj.colorArgb) / 255f

        cs.saveGraphicsState()
        cs.setStrokingColor(r, g, b)
        cs.setNonStrokingColor(r, g, b)
        cs.setLineWidth(obj.strokeWidthPt.coerceIn(1f, 16f))
        cs.setLineCapStyle(1)
        cs.setLineJoinStyle(1)

        when (obj.shapeType) {
            EditorShapeType.RECTANGLE -> {
                val left = min(x1, x2)
                val bottom = min(y1, y2)
                val w = max(2f, kotlin.math.abs(x2 - x1))
                val h = max(2f, kotlin.math.abs(y2 - y1))
                cs.addRect(left, bottom, w, h)
                cs.stroke()
            }

            EditorShapeType.CIRCLE -> {
                val cx = (x1 + x2) / 2f
                val cy = (y1 + y2) / 2f
                val rx = max(1f, kotlin.math.abs(x2 - x1) / 2f)
                val ry = max(1f, kotlin.math.abs(y2 - y1) / 2f)
                val ox = rx * CIRCLE_KAPPA
                val oy = ry * CIRCLE_KAPPA
                cs.moveTo(cx + rx, cy)
                cs.curveTo(cx + rx, cy + oy, cx + ox, cy + ry, cx, cy + ry)
                cs.curveTo(cx - ox, cy + ry, cx - rx, cy + oy, cx - rx, cy)
                cs.curveTo(cx - rx, cy - oy, cx - ox, cy - ry, cx, cy - ry)
                cs.curveTo(cx + ox, cy - ry, cx + rx, cy - oy, cx + rx, cy)
                cs.closePath()
                cs.stroke()
            }

            EditorShapeType.LINE -> {
                cs.moveTo(x1, y1)
                cs.lineTo(x2, y2)
                cs.stroke()
            }

            EditorShapeType.ARROW -> {
                cs.moveTo(x1, y1)
                cs.lineTo(x2, y2)
                cs.stroke()

                val angle = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
                val headLen = max(10f, obj.strokeWidthPt * 4.2f)
                val spread = PI / 6.5
                val hx1 = x2 - (headLen * cos(angle - spread)).toFloat()
                val hy1 = y2 - (headLen * sin(angle - spread)).toFloat()
                val hx2 = x2 - (headLen * cos(angle + spread)).toFloat()
                val hy2 = y2 - (headLen * sin(angle + spread)).toFloat()

                cs.moveTo(x2, y2)
                cs.lineTo(hx1, hy1)
                cs.moveTo(x2, y2)
                cs.lineTo(hx2, hy2)
                cs.stroke()
            }
        }
        cs.restoreGraphicsState()
    }

    private fun drawFreehandStroke(
        cs: PDPageContentStream,
        obj: FreehandStrokeObject,
        visualW: Float,
        visualH: Float,
    ) {
        if (obj.points.size < 2) return
        val r = Color.red(obj.colorArgb) / 255f
        val g = Color.green(obj.colorArgb) / 255f
        val b = Color.blue(obj.colorArgb) / 255f

        cs.saveGraphicsState()
        cs.setStrokingColor(r, g, b)
        cs.setLineWidth(obj.strokeWidthPt.coerceIn(1f, 18f))
        cs.setLineCapStyle(1)
        cs.setLineJoinStyle(1)

        val first = obj.points.first()
        cs.moveTo(first.x * visualW, visualH - first.y * visualH)
        for (i in 1 until obj.points.size) {
            val pt = obj.points[i]
            cs.lineTo(pt.x * visualW, visualH - pt.y * visualH)
        }
        cs.stroke()
        cs.restoreGraphicsState()
    }

    private fun drawImageObject(
        doc: PDDocument,
        cs: PDPageContentStream,
        draftId: String,
        obj: ImageObject,
        visualW: Float,
        visualH: Float,
    ) {
        val file = draftStore.resolveImageFile(draftId, obj.imageFileName)
        if (!file.exists()) return
        val bmp = decodeBoundedBitmap(file, maxDimPx = 1600) ?: return
        try {
            val pdImage = LosslessFactory.createFromImage(doc, bmp)
            val w = max(4f, obj.width * visualW)
            val h = max(4f, obj.height * visualH)
            val cx = (obj.x + obj.width / 2f) * visualW
            val cy = visualH - (obj.y + obj.height / 2f) * visualH

            cs.saveGraphicsState()
            cs.transform(Matrix.getTranslateInstance(cx, cy))
            if (obj.rotationDeg != 0f) {
                val rad = -Math.toRadians(obj.rotationDeg.toDouble())
                cs.transform(Matrix.getRotateInstance(rad, 0f, 0f))
            }
            cs.drawImage(pdImage, -w / 2f, -h / 2f, w, h)
            cs.restoreGraphicsState()
        } finally {
            if (!bmp.isRecycled) bmp.recycle()
        }
    }

    private fun decodeBoundedBitmap(file: File, maxDimPx: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val rawW = bounds.outWidth
            val rawH = bounds.outHeight
            if (rawW <= 0 || rawH <= 0) return null
            var sample = 1
            while ((rawW / sample) > maxDimPx || (rawH / sample) > maxDimPx) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            try {
                BitmapFactory.decodeFile(file.absolutePath, opts)
            } catch (_: OutOfMemoryError) {
                val fallbackOpts = BitmapFactory.Options().apply {
                    inSampleSize = sample * 2
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                BitmapFactory.decodeFile(file.absolutePath, fallbackOpts)
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun drawTextBox(
        doc: PDDocument,
        cs: PDPageContentStream,
        obj: TextBoxObject,
        visualW: Float,
        visualH: Float,
    ) {
        val left = obj.x * visualW
        val w = max(24f, obj.width * visualW)
        val h = max(14f, obj.height * visualH)
        val bottom = visualH - (obj.y + obj.height) * visualH

        cs.saveGraphicsState()

        // 1. Background / Cover fill (for Edit Text Overlay or highlighted text background)
        val bgAlpha = Color.alpha(obj.backgroundColorArgb)
        if (bgAlpha > 0) {
            val alphaFloat = bgAlpha / 255f
            if (alphaFloat < 0.99f) {
                cs.setGraphicsStateParameters(
                    PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = alphaFloat },
                )
            }
            cs.setNonStrokingColor(
                Color.red(obj.backgroundColorArgb) / 255f,
                Color.green(obj.backgroundColorArgb) / 255f,
                Color.blue(obj.backgroundColorArgb) / 255f,
            )
            cs.addRect(left, bottom, w, h)
            cs.fill()
            if (alphaFloat < 0.99f) {
                cs.setGraphicsStateParameters(
                    PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = 1f },
                )
            }
        }

        val textContent = obj.text
        if (textContent.isNotBlank()) {
            val hasComplexScript = textContent.any { it.code > 0x00FF }
            if (hasComplexScript) {
                // Render with Android HarfBuzz StaticLayout + bundled Devanagari font at 3x resolution
                val bmp = renderShapedMultilineTextBitmap(
                    text = textContent,
                    boxWidthPt = w,
                    boxHeightPt = h,
                    fontFamily = obj.fontFamily,
                    fontSizePt = obj.fontSizePt,
                    textColorArgb = obj.textColorArgb,
                    isBold = obj.isBold,
                    isItalic = obj.isItalic,
                    alignment = obj.alignment,
                )
                try {
                    val pdImg = LosslessFactory.createFromImage(doc, bmp)
                    cs.drawImage(pdImg, left, bottom, w, h)
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
            } else {
                // Pure Latin text -> real selectable PDF vector text
                drawVectorLatinTextBox(
                    cs = cs,
                    text = textContent,
                    left = left,
                    bottom = bottom,
                    boxW = w,
                    boxH = h,
                    font = resolveStandardLatinFont(obj.fontFamily, obj.isBold, obj.isItalic),
                    fontSizePt = obj.fontSizePt,
                    textColorArgb = obj.textColorArgb,
                    alignment = obj.alignment,
                )
            }
        }

        cs.restoreGraphicsState()
    }

    private fun drawVectorLatinTextBox(
        cs: PDPageContentStream,
        text: String,
        left: Float,
        bottom: Float,
        boxW: Float,
        boxH: Float,
        font: PDFont,
        fontSizePt: Float,
        textColorArgb: Int,
        alignment: EditorTextAlign,
    ) {
        val pad = 4f
        val availW = max(12f, boxW - pad * 2f)
        val safeSize = fontSizePt.coerceIn(7f, 64f)
        val lineHeight = safeSize * 1.24f

        val lines = wrapLatinText(text, font, safeSize, availW)
        if (lines.isEmpty()) return

        cs.saveGraphicsState()
        cs.addRect(left, bottom, boxW, boxH)
        cs.clip()

        cs.setNonStrokingColor(
            Color.red(textColorArgb) / 255f,
            Color.green(textColorArgb) / 255f,
            Color.blue(textColorArgb) / 255f,
        )

        val topY = bottom + boxH - pad
        var baselineY = topY - safeSize * 0.88f

        for (line in lines) {
            if (baselineY < bottom - safeSize) break
            val cleanLine = line.filter { !Character.isISOControl(it) }
            val lineW = runCatching { font.getStringWidth(cleanLine) / 1000f * safeSize }
                .getOrDefault(cleanLine.length * safeSize * 0.52f)
            val startX = when (alignment) {
                EditorTextAlign.LEFT -> left + pad
                EditorTextAlign.CENTER -> left + (boxW - lineW) / 2f
                EditorTextAlign.RIGHT -> left + boxW - pad - lineW
            }
            cs.beginText()
            cs.setFont(font, safeSize)
            cs.newLineAtOffset(startX, baselineY)
            runCatching { cs.showText(cleanLine) }
            cs.endText()
            baselineY -= lineHeight
        }

        cs.restoreGraphicsState()
    }

    private fun wrapLatinText(
        raw: String,
        font: PDFont,
        fontSizePt: Float,
        maxWidthPt: Float,
    ): List<String> {
        val out = mutableListOf<String>()
        val paragraphs = raw.replace("\r\n", "\n").replace("\r", "\n").split("\n")
        for (para in paragraphs) {
            if (para.isEmpty()) {
                out.add("")
                continue
            }
            val words = para.split(" ")
            var current = StringBuilder()
            for (word in words) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                val width = runCatching { font.getStringWidth(candidate) / 1000f * fontSizePt }
                    .getOrDefault(candidate.length * fontSizePt * 0.55f)
                if (width <= maxWidthPt || current.isEmpty()) {
                    current = StringBuilder(candidate)
                } else {
                    out.add(current.toString())
                    current = StringBuilder(word)
                }
            }
            if (current.isNotEmpty()) {
                out.add(current.toString())
            }
        }
        return out
    }

    private fun renderShapedMultilineTextBitmap(
        text: String,
        boxWidthPt: Float,
        boxHeightPt: Float,
        fontFamily: EditorFontFamily,
        fontSizePt: Float,
        textColorArgb: Int,
        isBold: Boolean,
        isItalic: Boolean,
        alignment: EditorTextAlign,
    ): Bitmap {
        val scale = 3f
        val bmpW = (boxWidthPt * scale).roundToInt().coerceIn(48, 2200)
        val bmpH = (boxHeightPt * scale).roundToInt().coerceIn(32, 2200)
        val padX = (3f * scale).roundToInt()
        val padY = if (boxHeightPt <= fontSizePt * 1.65f) (1.5f * scale).roundToInt() else (3f * scale).roundToInt()

        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = textColorArgb
            textSize = fontSizePt * scale
            typeface = buildEditorTypeface(fontFamily, isBold, isItalic)
            isFakeBoldText = isBold
            if (isItalic) {
                textSkewX = -0.22f
            }
        }

        val layoutAlign = when (alignment) {
            EditorTextAlign.LEFT -> Layout.Alignment.ALIGN_NORMAL
            EditorTextAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
            EditorTextAlign.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
        }

        val innerW = max(16, bmpW - padX * 2)
        val staticLayout = StaticLayout.Builder
            .obtain(text, 0, text.length, paint, innerW)
            .setAlignment(layoutAlign)
            .setIncludePad(true)
            .setLineSpacing(0f, 1.12f)
            .build()

        val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.TRANSPARENT)
        canvas.save()
        canvas.translate(padX.toFloat(), padY.toFloat())
        staticLayout.draw(canvas)
        canvas.restore()
        return bitmap
    }

    private fun buildEditorTypeface(
        family: EditorFontFamily,
        bold: Boolean,
        italic: Boolean,
    ): Typeface {
        val style = when {
            bold && italic -> Typeface.BOLD_ITALIC
            bold -> Typeface.BOLD
            italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val devFont = Font.Builder(appContext.resources, R.font.noto_sans_devanagari).build()
                val devFamily = FontFamily.Builder(devFont).build()
                val latinFont = Font.Builder(appContext.resources, R.font.noto_sans).build()
                val latinFamily = FontFamily.Builder(latinFont).build()
                val builder = Typeface.CustomFallbackBuilder(latinFamily)
                    .addCustomFallback(devFamily)
                val fallbackName = when (family) {
                    EditorFontFamily.SANS -> "sans-serif"
                    EditorFontFamily.SERIF -> "serif"
                    EditorFontFamily.MONO -> "monospace"
                }
                builder.setSystemFallback(fallbackName)
                return Typeface.create(builder.build(), style)
            }
        }
        val base = when (family) {
            EditorFontFamily.SANS -> runCatching {
                ResourcesCompat.getFont(appContext, R.font.noto_sans_devanagari)
            }.getOrNull() ?: Typeface.SANS_SERIF
            EditorFontFamily.SERIF -> Typeface.SERIF
            EditorFontFamily.MONO -> Typeface.MONOSPACE
        }
        return Typeface.create(base, style)
    }

    private fun resolveStandardLatinFont(
        family: EditorFontFamily,
        bold: Boolean,
        italic: Boolean,
    ): PDFont = when (family) {
        EditorFontFamily.SANS -> when {
            bold && italic -> PDType1Font.HELVETICA_BOLD_OBLIQUE
            bold -> PDType1Font.HELVETICA_BOLD
            italic -> PDType1Font.HELVETICA_OBLIQUE
            else -> PDType1Font.HELVETICA
        }

        EditorFontFamily.SERIF -> when {
            bold && italic -> PDType1Font.TIMES_BOLD_ITALIC
            bold -> PDType1Font.TIMES_BOLD
            italic -> PDType1Font.TIMES_ITALIC
            else -> PDType1Font.TIMES_ROMAN
        }

        EditorFontFamily.MONO -> when {
            bold && italic -> PDType1Font.COURIER_BOLD_OBLIQUE
            bold -> PDType1Font.COURIER_BOLD
            italic -> PDType1Font.COURIER_OBLIQUE
            else -> PDType1Font.COURIER
        }
    }

    private fun drawCommentPinVisual(
        cs: PDPageContentStream,
        comment: CommentNoteObject,
        visualW: Float,
        visualH: Float,
    ) {
        val cx = comment.x * visualW
        val cy = visualH - comment.y * visualH
        val radius = 9f
        val r = Color.red(comment.colorArgb) / 255f
        val g = Color.green(comment.colorArgb) / 255f
        val b = Color.blue(comment.colorArgb) / 255f

        cs.saveGraphicsState()
        // Filled circular sticky-note pin
        cs.setNonStrokingColor(r, g, b)
        val o = radius * CIRCLE_KAPPA
        cs.moveTo(cx + radius, cy)
        cs.curveTo(cx + radius, cy + o, cx + o, cy + radius, cx, cy + radius)
        cs.curveTo(cx - o, cy + radius, cx - radius, cy + o, cx - radius, cy)
        cs.curveTo(cx - radius, cy - o, cx - o, cy - radius, cx, cy - radius)
        cs.curveTo(cx + o, cy - radius, cx + radius, cy - o, cx + radius, cy)
        cs.closePath()
        cs.fill()

        // White border + mini note lines inside pin
        cs.setStrokingColor(1f, 1f, 1f)
        cs.setLineWidth(1.4f)
        cs.moveTo(cx - 4f, cy + 2f)
        cs.lineTo(cx + 4f, cy + 2f)
        cs.moveTo(cx - 4f, cy - 1.5f)
        cs.lineTo(cx + 2.5f, cy - 1.5f)
        cs.stroke()
        cs.restoreGraphicsState()
    }

    private fun addPdfTextAnnotation(
        page: com.tom_roush.pdfbox.pdmodel.PDPage,
        comment: CommentNoteObject,
        box: PDRectangle,
        rotationDeg: Int,
        visualW: Float,
        visualH: Float,
    ) {
        val vx = comment.x * visualW
        val vy = visualH - comment.y * visualH
        val (rawX, rawY) = mapVisualPointToRawPage(
            vx = vx,
            vy = vy,
            llx = box.lowerLeftX,
            lly = box.lowerLeftY,
            boxW = box.width,
            boxH = box.height,
            rotationDeg = rotationDeg,
        )
        val half = 11f
        val annot = PDAnnotationText().apply {
            contents = comment.text
            titlePopup = "PDF Fleet"
            name = PDAnnotationText.NAME_COMMENT
            rectangle = PDRectangle(rawX - half, rawY - half, half * 2f, half * 2f)
            color = PDColor(
                floatArrayOf(
                    Color.red(comment.colorArgb) / 255f,
                    Color.green(comment.colorArgb) / 255f,
                    Color.blue(comment.colorArgb) / 255f,
                ),
                PDDeviceRGB.INSTANCE,
            )
            setOpen(false)
        }
        runCatching {
            page.annotations.add(annot)
        }
    }

    private fun mapVisualPointToRawPage(
        vx: Float,
        vy: Float,
        llx: Float,
        lly: Float,
        boxW: Float,
        boxH: Float,
        rotationDeg: Int,
    ): Pair<Float, Float> = when (rotationDeg) {
        90 -> (llx + vy) to (lly + boxH - vx)
        180 -> (llx + boxW - vx) to (lly + boxH - vy)
        270 -> (llx + boxW - vy) to (lly + vx)
        else -> (llx + vx) to (lly + vy)
    }

    private fun applyVisualRotationTransform(
        cs: PDPageContentStream,
        llx: Float,
        lly: Float,
        boxW: Float,
        boxH: Float,
        rotationDeg: Int,
    ) {
        when (rotationDeg) {
            90 -> {
                cs.transform(Matrix.getTranslateInstance(llx, lly + boxH))
                cs.transform(Matrix.getRotateInstance(-PI / 2.0, 0f, 0f))
            }

            180 -> {
                cs.transform(Matrix.getTranslateInstance(llx + boxW, lly + boxH))
                cs.transform(Matrix.getRotateInstance(PI, 0f, 0f))
            }

            270 -> {
                cs.transform(Matrix.getTranslateInstance(llx + boxW, lly))
                cs.transform(Matrix.getRotateInstance(PI / 2.0, 0f, 0f))
            }

            else -> {
                if (llx != 0f || lly != 0f) {
                    cs.transform(Matrix.getTranslateInstance(llx, lly))
                }
            }
        }
    }

    suspend fun closeSession() = withContext(Dispatchers.IO) {
        closeSessionInternal()
    }

    fun closeBlocking() {
        runCatching { pdfRenderer?.close() }
        pdfRenderer = null
        runCatching { parcelFileDescriptor?.close() }
        parcelFileDescriptor = null
        activeSessionFile = null
        pageBitmapCache.evictAll()
        objectImageCache.evictAll()
    }

    private suspend fun closeSessionInternal() {
        renderMutex.withLock {
            runCatching { pdfRenderer?.close() }
            pdfRenderer = null
            runCatching { parcelFileDescriptor?.close() }
            parcelFileDescriptor = null
            activeSessionFile = null
            pageBitmapCache.evictAll()
            objectImageCache.evictAll()
        }
    }

    private fun resolveUriMetadata(uri: Uri): Pair<String, Long> {
        var name = "document.pdf"
        var size = -1L
        runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        val queried = cursor.getString(nameIdx)
                        if (!queried.isNullOrBlank()) name = queried
                    }
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx)
                    }
                }
            }
        }
        return name to size
    }

    private fun hasValidPdfHeader(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() < 5L) return false
        val buf = ByteArray(1024)
        val read = runCatching { FileInputStream(file).use { it.read(buf) } }.getOrDefault(-1)
        return read >= 5 && String(buf, 0, read, Charsets.ISO_8859_1).contains("%PDF-")
    }

    private fun createUniqueOutputFile(requestedBaseName: String): File {
        val docsDir = SafeFileShareHelper.getDocumentsDir(appContext)
        val stripped = requestedBaseName.trim()
            .replace(Regex("\\.pdf$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .trim('_', '.')
            .ifBlank { "SmartDoc_Edited_${System.currentTimeMillis()}" }
        var candidate = File(docsDir, "$stripped.pdf")
        var counter = 1
        while (candidate.exists()) {
            candidate = File(docsDir, "${stripped}_$counter.pdf")
            counter++
        }
        return candidate
    }

    private fun moveOrCopyToOutput(temp: File, dest: File): Boolean {
        if (!temp.exists() || temp.length() <= 0L) return false
        if (temp.renameTo(dest)) return true
        return try {
            FileInputStream(temp).use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output, bufferSize = 128 * 1024)
                    output.flush()
                }
            }
            temp.delete()
            dest.exists() && dest.length() > 0L
        } catch (_: Exception) {
            dest.delete()
            false
        }
    }
}
