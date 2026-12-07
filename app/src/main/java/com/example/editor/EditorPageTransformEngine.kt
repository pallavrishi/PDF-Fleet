package com.example.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import com.example.core.SafeFileShareHelper
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.LayerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.util.Matrix
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

sealed interface PageTransformOutcome {
    data class Success(val newPageCount: Int) : PageTransformOutcome
    data class Failure(val reason: EditorFailureReason) : PageTransformOutcome
}

/**
 * Local-first structural PDF Page transformation engine for Stage 4b Page Tab.
 * Always mutates the draft's private `workingPdfFile` via atomic temp replacement;
 * the user's original PDF is NEVER modified.
 */
class EditorPageTransformEngine(private val appContext: Context) {

    companion object {
        private const val MIN_REQUIRED_FREE_BYTES = 10L * 1024L * 1024L
        private const val MAX_GALLERY_PAGE_DIM = 2000
        private const val MM_TO_PT = 72f / 25.4f
        private val pdfBoxInitialized = AtomicBoolean(false)
    }

    private val workDir: File
        get() = File(appContext.cacheDir, "editor_page_ops").apply { mkdirs() }

    private fun ensurePdfBoxInitialized() {
        if (pdfBoxInitialized.compareAndSet(false, true)) {
            PDFBoxResourceLoader.init(appContext)
        }
    }

    private fun hasEnoughStorage(estimatedBytes: Long = MIN_REQUIRED_FREE_BYTES): Boolean {
        val required = max(MIN_REQUIRED_FREE_BYTES, estimatedBytes)
        return appContext.filesDir.usableSpace >= required && appContext.cacheDir.usableSpace >= MIN_REQUIRED_FREE_BYTES
    }

    suspend fun rotatePage(
        workingFile: File,
        pageIndex: Int,
        deltaDegrees: Int,
    ): PageTransformOutcome = mutateWorkingPdf(workingFile) { sourceDoc ->
        if (pageIndex !in 0 until sourceDoc.numberOfPages) {
            return@mutateWorkingPdf null
        }
        val page = sourceDoc.getPage(pageIndex)
        val nextRot = (((page.rotation + deltaDegrees) % 360) + 360) % 360
        page.rotation = nextRot
        sourceDoc
    }

    suspend fun cropPage(
        workingFile: File,
        pageIndex: Int,
        cropRect: EditorPageCropRect,
    ): PageTransformOutcome = mutateWorkingPdf(workingFile) { sourceDoc ->
        if (pageIndex !in 0 until sourceDoc.numberOfPages) return@mutateWorkingPdf null
        val page = sourceDoc.getPage(pageIndex)
        val box = page.cropBox ?: page.mediaBox
        val rot = ((page.rotation % 360) + 360) % 360
        val visualW = if (rot == 90 || rot == 270) box.height else box.width
        val visualH = if (rot == 90 || rot == 270) box.width else box.height

        val vLeft = (cropRect.left.coerceIn(0f, 0.9f)) * visualW
        val vRight = (cropRect.right.coerceIn(cropRect.left + 0.1f, 1f)) * visualW
        val vTopFromBottom = visualH - (cropRect.top.coerceIn(0f, 0.9f)) * visualH
        val vBottomFromBottom = visualH - (cropRect.bottom.coerceIn(cropRect.top + 0.1f, 1f)) * visualH

        val corners = listOf(
            mapVisualPointToRaw(vLeft, vBottomFromBottom, box, rot),
            mapVisualPointToRaw(vRight, vBottomFromBottom, box, rot),
            mapVisualPointToRaw(vRight, vTopFromBottom, box, rot),
            mapVisualPointToRaw(vLeft, vTopFromBottom, box, rot),
        )
        val rawMinX = corners.minOf { it.first }
        val rawMaxX = corners.maxOf { it.first }
        val rawMinY = corners.minOf { it.second }
        val rawMaxY = corners.maxOf { it.second }

        val newW = (rawMaxX - rawMinX).coerceAtLeast(36f)
        val newH = (rawMaxY - rawMinY).coerceAtLeast(36f)
        page.cropBox = PDRectangle(rawMinX, rawMinY, newW, newH)
        sourceDoc
    }

    suspend fun applyResizeMarginsAndBackground(
        workingFile: File,
        targetIndices: Set<Int>,
        sizePreset: EditorPageSizePreset,
        customWidthMm: Float,
        customHeightMm: Float,
        orientation: EditorPageOrientation,
        marginPreset: EditorPageMarginPreset,
        backgroundColorArgb: Int,
        onProgress: (Int, Int) -> Unit,
    ): PageTransformOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (!workingFile.exists()) {
            return@withContext PageTransformOutcome.Failure(EditorFailureReason.READ_FAILED)
        }
        if (!hasEnoughStorage(workingFile.length() * 2L + MIN_REQUIRED_FREE_BYTES)) {
            return@withContext PageTransformOutcome.Failure(EditorFailureReason.LOW_STORAGE)
        }

        val tempOut = File(workDir, "layout_${UUID.randomUUID()}.pdf")
        try {
            var newCount = 0
            PDDocument.load(workingFile, MemoryUsageSetting.setupTempFileOnly()).use { srcDoc ->
                val total = srcDoc.numberOfPages
                if (total <= 0) {
                    return@withContext PageTransformOutcome.Failure(EditorFailureReason.CORRUPTED_FILE)
                }
                PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { dstDoc ->
                    val layerUtility = LayerUtility(dstDoc)

                    for (i in 0 until total) {
                        coroutineContext.ensureActive()
                        onProgress(i + 1, total)
                        if (i !in targetIndices) {
                            // Keep untouched page cleanly
                            val imported = dstDoc.importPage(srcDoc.getPage(i))
                            imported.rotation = srcDoc.getPage(i).rotation
                            continue
                        }

                        val srcPage = srcDoc.getPage(i)
                        val srcBox = srcPage.cropBox ?: srcPage.mediaBox
                        val srcRot = ((srcPage.rotation % 360) + 360) % 360
                        val srcVisualW = if (srcRot == 90 || srcRot == 270) srcBox.height else srcBox.width
                        val srcVisualH = if (srcRot == 90 || srcRot == 270) srcBox.width else srcBox.height

                        val (baseW, baseH) = when (sizePreset) {
                            EditorPageSizePreset.KEEP_CURRENT -> min(srcVisualW, srcVisualH) to max(srcVisualW, srcVisualH)
                            EditorPageSizePreset.A4 -> 595f to 842f
                            EditorPageSizePreset.LETTER -> 612f to 792f
                            EditorPageSizePreset.CUSTOM -> {
                                val wPt = (customWidthMm.coerceIn(50f, 600f) * MM_TO_PT)
                                val hPt = (customHeightMm.coerceIn(50f, 900f) * MM_TO_PT)
                                min(wPt, hPt) to max(wPt, hPt)
                            }
                        }

                        val (targetW, targetH) = when (orientation) {
                            EditorPageOrientation.PORTRAIT -> baseW to baseH
                            EditorPageOrientation.LANDSCAPE -> baseH to baseW
                        }

                        val marginPt = marginPreset.marginPt
                        val availW = (targetW - marginPt * 2f).coerceAtLeast(36f)
                        val availH = (targetH - marginPt * 2f).coerceAtLeast(36f)

                        val newPage = PDPage(PDRectangle(targetW, targetH))
                        dstDoc.addPage(newPage)

                        val formXObject = layerUtility.importPageAsForm(srcDoc, i)
                        val formBBox = formXObject.bBox ?: srcBox
                        val formW = if (srcRot == 90 || srcRot == 270) formBBox.height else formBBox.width
                        val formH = if (srcRot == 90 || srcRot == 270) formBBox.width else formBBox.height
                        val scale = min(availW / max(1f, formW), availH / max(1f, formH))
                        val drawW = formW * scale
                        val drawH = formH * scale
                        val offsetX = marginPt + (availW - drawW) / 2f
                        val offsetY = marginPt + (availH - drawH) / 2f

                        PDPageContentStream(dstDoc, newPage).use { cs ->
                            // 1. Fill page background colour
                            cs.setNonStrokingColor(
                                Color.red(backgroundColorArgb) / 255f,
                                Color.green(backgroundColorArgb) / 255f,
                                Color.blue(backgroundColorArgb) / 255f,
                            )
                            cs.addRect(0f, 0f, targetW, targetH)
                            cs.fill()

                            // 2. Draw existing page content scaled & centered inside margins
                            cs.saveGraphicsState()
                            cs.transform(Matrix.getTranslateInstance(offsetX, offsetY))
                            cs.transform(Matrix.getScaleInstance(scale, scale))
                            when (srcRot) {
                                90 -> {
                                    cs.transform(Matrix.getTranslateInstance(0f, formBBox.width))
                                    cs.transform(Matrix.getRotateInstance(-Math.PI / 2.0, 0f, 0f))
                                }
                                180 -> {
                                    cs.transform(Matrix.getTranslateInstance(formBBox.width, formBBox.height))
                                    cs.transform(Matrix.getRotateInstance(Math.PI, 0f, 0f))
                                }
                                270 -> {
                                    cs.transform(Matrix.getTranslateInstance(formBBox.height, 0f))
                                    cs.transform(Matrix.getRotateInstance(Math.PI / 2.0, 0f, 0f))
                                }
                            }
                            if (formBBox.lowerLeftX != 0f || formBBox.lowerLeftY != 0f) {
                                cs.transform(Matrix.getTranslateInstance(-formBBox.lowerLeftX, -formBBox.lowerLeftY))
                            }
                            cs.drawForm(formXObject)
                            cs.restoreGraphicsState()
                        }
                    }

                    newCount = dstDoc.numberOfPages
                    dstDoc.save(tempOut)
                }
            }

            if (!replaceFileAtomically(tempOut, workingFile)) {
                return@withContext PageTransformOutcome.Failure(EditorFailureReason.SAVE_FAILED)
            }
            PageTransformOutcome.Success(newCount)
        } catch (ce: CancellationException) {
            tempOut.delete()
            throw ce
        } catch (_: OutOfMemoryError) {
            tempOut.delete()
            System.gc()
            PageTransformOutcome.Failure(EditorFailureReason.OUT_OF_MEMORY)
        } catch (_: IOException) {
            tempOut.delete()
            PageTransformOutcome.Failure(
                if (!hasEnoughStorage()) EditorFailureReason.LOW_STORAGE else EditorFailureReason.SAVE_FAILED,
            )
        } catch (_: Exception) {
            tempOut.delete()
            PageTransformOutcome.Failure(EditorFailureReason.PAGE_OPERATION_FAILED)
        } finally {
            tempOut.delete()
        }
    }

    suspend fun addBlankPage(
        workingFile: File,
        insertAfterIndex: Int,
        widthPt: Float = 595f,
        heightPt: Float = 842f,
        backgroundColorArgb: Int = Color.WHITE,
    ): PageTransformOutcome = mutateWorkingPdf(workingFile) { doc ->
        val newPage = PDPage(PDRectangle(widthPt.coerceAtLeast(144f), heightPt.coerceAtLeast(144f)))
        val safeInsert = (insertAfterIndex + 1).coerceIn(0, doc.numberOfPages)
        if (safeInsert >= doc.numberOfPages) {
            doc.addPage(newPage)
        } else {
            doc.pages.insertBefore(newPage, doc.getPage(safeInsert))
        }
        PDPageContentStream(doc, newPage).use { cs ->
            cs.setNonStrokingColor(
                Color.red(backgroundColorArgb) / 255f,
                Color.green(backgroundColorArgb) / 255f,
                Color.blue(backgroundColorArgb) / 255f,
            )
            cs.addRect(0f, 0f, newPage.mediaBox.width, newPage.mediaBox.height)
            cs.fill()
        }
        doc
    }

    suspend fun addPageFromGalleryUri(
        workingFile: File,
        insertAfterIndex: Int,
        imageUri: Uri,
    ): PageTransformOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (!workingFile.exists()) {
            return@withContext PageTransformOutcome.Failure(EditorFailureReason.READ_FAILED)
        }
        if (!hasEnoughStorage(workingFile.length() * 2L + MIN_REQUIRED_FREE_BYTES)) {
            return@withContext PageTransformOutcome.Failure(EditorFailureReason.LOW_STORAGE)
        }

        val bitmap = decodeDownscaledUriBitmap(imageUri, MAX_GALLERY_PAGE_DIM)
            ?: return@withContext PageTransformOutcome.Failure(EditorFailureReason.IMAGE_READ_FAILED)

        val imgW = max(1, bitmap.width)
        val imgH = max(1, bitmap.height)
        val jpegBytes = try {
            ByteArrayOutputStream().use { baos ->
                if (bitmap.compress(Bitmap.CompressFormat.JPEG, 88, baos)) baos.toByteArray() else null
            }
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        } ?: return@withContext PageTransformOutcome.Failure(EditorFailureReason.IMAGE_READ_FAILED)

        mutateWorkingPdf(workingFile) { doc ->
            val isLandscape = imgW > imgH
            val pageW = if (isLandscape) 842f else 595f
            val pageH = if (isLandscape) 595f else 842f
            val margin = 20f
            val availW = pageW - margin * 2f
            val availH = pageH - margin * 2f
            val scale = min(availW / imgW.toFloat(), availH / imgH.toFloat())
            val drawW = imgW * scale
            val drawH = imgH * scale
            val drawX = margin + (availW - drawW) / 2f
            val drawY = margin + (availH - drawH) / 2f

            val newPage = PDPage(PDRectangle(pageW, pageH))
            val safeInsert = (insertAfterIndex + 1).coerceIn(0, doc.numberOfPages)
            if (safeInsert >= doc.numberOfPages) {
                doc.addPage(newPage)
            } else {
                doc.pages.insertBefore(newPage, doc.getPage(safeInsert))
            }

            val pdImage = PDImageXObject.createFromByteArray(doc, jpegBytes, "gallery_page.jpg")
            PDPageContentStream(doc, newPage).use { cs ->
                cs.setNonStrokingColor(1f, 1f, 1f)
                cs.addRect(0f, 0f, pageW, pageH)
                cs.fill()
                cs.drawImage(pdImage, drawX, drawY, drawW, drawH)
            }
            doc
        }
    }

    suspend fun deletePage(
        workingFile: File,
        pageIndex: Int,
    ): PageTransformOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (!workingFile.exists()) {
            return@withContext PageTransformOutcome.Failure(EditorFailureReason.READ_FAILED)
        }
        val tempOut = File(workDir, "del_${UUID.randomUUID()}.pdf")
        try {
            var newCount = 0
            PDDocument.load(workingFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                if (doc.numberOfPages <= 1) {
                    return@withContext PageTransformOutcome.Failure(EditorFailureReason.CANNOT_DELETE_LAST_PAGE)
                }
                if (pageIndex !in 0 until doc.numberOfPages) {
                    return@withContext PageTransformOutcome.Failure(EditorFailureReason.INVALID_PAGE_SELECTION)
                }
                doc.removePage(pageIndex)
                newCount = doc.numberOfPages
                doc.save(tempOut)
            }
            if (!replaceFileAtomically(tempOut, workingFile)) {
                return@withContext PageTransformOutcome.Failure(EditorFailureReason.SAVE_FAILED)
            }
            PageTransformOutcome.Success(newCount)
        } catch (ce: CancellationException) {
            tempOut.delete()
            throw ce
        } catch (_: OutOfMemoryError) {
            tempOut.delete()
            System.gc()
            PageTransformOutcome.Failure(EditorFailureReason.OUT_OF_MEMORY)
        } catch (_: Exception) {
            tempOut.delete()
            PageTransformOutcome.Failure(EditorFailureReason.PAGE_OPERATION_FAILED)
        } finally {
            tempOut.delete()
        }
    }

    suspend fun duplicatePage(
        workingFile: File,
        pageIndex: Int,
    ): PageTransformOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (!workingFile.exists()) {
            return@withContext PageTransformOutcome.Failure(EditorFailureReason.READ_FAILED)
        }
        if (!hasEnoughStorage(workingFile.length() * 2L + MIN_REQUIRED_FREE_BYTES)) {
            return@withContext PageTransformOutcome.Failure(EditorFailureReason.LOW_STORAGE)
        }
        val tempOut = File(workDir, "dup_${UUID.randomUUID()}.pdf")
        try {
            var newCount = 0
            // Load two independent donor handles so the duplicated page has an independent COS graph
            PDDocument.load(workingFile, MemoryUsageSetting.setupTempFileOnly()).use { srcA ->
                PDDocument.load(workingFile, MemoryUsageSetting.setupTempFileOnly()).use { srcB ->
                    if (pageIndex !in 0 until srcA.numberOfPages) {
                        return@withContext PageTransformOutcome.Failure(EditorFailureReason.INVALID_PAGE_SELECTION)
                    }
                    PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { dst ->
                        for (i in 0 until srcA.numberOfPages) {
                            coroutineContext.ensureActive()
                            dst.importPage(srcA.getPage(i))
                            if (i == pageIndex) {
                                dst.importPage(srcB.getPage(pageIndex))
                            }
                        }
                        newCount = dst.numberOfPages
                        dst.save(tempOut)
                    }
                }
            }
            if (!replaceFileAtomically(tempOut, workingFile)) {
                return@withContext PageTransformOutcome.Failure(EditorFailureReason.SAVE_FAILED)
            }
            PageTransformOutcome.Success(newCount)
        } catch (ce: CancellationException) {
            tempOut.delete()
            throw ce
        } catch (_: OutOfMemoryError) {
            tempOut.delete()
            System.gc()
            PageTransformOutcome.Failure(EditorFailureReason.OUT_OF_MEMORY)
        } catch (_: Exception) {
            tempOut.delete()
            PageTransformOutcome.Failure(EditorFailureReason.PAGE_OPERATION_FAILED)
        } finally {
            tempOut.delete()
        }
    }

    suspend fun reorderPages(
        workingFile: File,
        newOrderOldIndices: List<Int>,
    ): PageTransformOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (!workingFile.exists()) {
            return@withContext PageTransformOutcome.Failure(EditorFailureReason.READ_FAILED)
        }
        if (newOrderOldIndices.isEmpty()) {
            return@withContext PageTransformOutcome.Failure(EditorFailureReason.INVALID_PAGE_SELECTION)
        }
        val tempOut = File(workDir, "reorder_${UUID.randomUUID()}.pdf")
        try {
            var newCount = 0
            PDDocument.load(workingFile, MemoryUsageSetting.setupTempFileOnly()).use { src ->
                val valid = newOrderOldIndices.filter { it in 0 until src.numberOfPages }
                if (valid.isEmpty()) {
                    return@withContext PageTransformOutcome.Failure(EditorFailureReason.INVALID_PAGE_SELECTION)
                }
                PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { dst ->
                    for (oldIdx in valid) {
                        coroutineContext.ensureActive()
                        dst.importPage(src.getPage(oldIdx))
                    }
                    newCount = dst.numberOfPages
                    dst.save(tempOut)
                }
            }
            if (!replaceFileAtomically(tempOut, workingFile)) {
                return@withContext PageTransformOutcome.Failure(EditorFailureReason.SAVE_FAILED)
            }
            PageTransformOutcome.Success(newCount)
        } catch (ce: CancellationException) {
            tempOut.delete()
            throw ce
        } catch (_: OutOfMemoryError) {
            tempOut.delete()
            System.gc()
            PageTransformOutcome.Failure(EditorFailureReason.OUT_OF_MEMORY)
        } catch (_: Exception) {
            tempOut.delete()
            PageTransformOutcome.Failure(EditorFailureReason.PAGE_OPERATION_FAILED)
        } finally {
            tempOut.delete()
        }
    }

    suspend fun extractSubsetToNewPdf(
        exportedFullPdf: File,
        selectedPageIndices: List<Int>,
        outputBaseName: String,
    ): File? = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (!exportedFullPdf.exists() || selectedPageIndices.isEmpty()) return@withContext null
        val tempOut = File(workDir, "extract_${UUID.randomUUID()}.pdf")
        try {
            PDDocument.load(exportedFullPdf, MemoryUsageSetting.setupTempFileOnly()).use { src ->
                val valid = selectedPageIndices.distinct().sorted().filter { it in 0 until src.numberOfPages }
                if (valid.isEmpty()) return@withContext null
                PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { dst ->
                    for (idx in valid) {
                        coroutineContext.ensureActive()
                        dst.importPage(src.getPage(idx))
                    }
                    dst.save(tempOut)
                }
            }
            val docsDir = SafeFileShareHelper.getDocumentsDir(appContext)
            val cleanBase = outputBaseName.trim()
                .replace(Regex("\\.pdf$", RegexOption.IGNORE_CASE), "")
                .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                .trim('_', '.')
                .ifBlank { "SmartDoc_Extracted" }
            var candidate = File(docsDir, "$cleanBase.pdf")
            var counter = 1
            while (candidate.exists()) {
                candidate = File(docsDir, "${cleanBase}_$counter.pdf")
                counter++
            }
            if (replaceFileAtomically(tempOut, candidate)) candidate else null
        } catch (ce: CancellationException) {
            tempOut.delete()
            throw ce
        } catch (_: Exception) {
            tempOut.delete()
            null
        } finally {
            tempOut.delete()
        }
    }

    private suspend fun mutateWorkingPdf(
        workingFile: File,
        mutate: suspend (PDDocument) -> PDDocument?,
    ): PageTransformOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (!workingFile.exists()) {
            return@withContext PageTransformOutcome.Failure(EditorFailureReason.READ_FAILED)
        }
        if (!hasEnoughStorage(workingFile.length() * 2L + MIN_REQUIRED_FREE_BYTES)) {
            return@withContext PageTransformOutcome.Failure(EditorFailureReason.LOW_STORAGE)
        }
        val tempOut = File(workDir, "mut_${UUID.randomUUID()}.pdf")
        try {
            var newCount = 0
            PDDocument.load(workingFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                val outDoc = mutate(doc) ?: return@withContext PageTransformOutcome.Failure(
                    EditorFailureReason.INVALID_PAGE_SELECTION,
                )
                newCount = outDoc.numberOfPages
                outDoc.save(tempOut)
            }
            if (!replaceFileAtomically(tempOut, workingFile)) {
                return@withContext PageTransformOutcome.Failure(EditorFailureReason.SAVE_FAILED)
            }
            PageTransformOutcome.Success(newCount)
        } catch (ce: CancellationException) {
            tempOut.delete()
            throw ce
        } catch (_: OutOfMemoryError) {
            tempOut.delete()
            System.gc()
            PageTransformOutcome.Failure(EditorFailureReason.OUT_OF_MEMORY)
        } catch (_: IOException) {
            tempOut.delete()
            PageTransformOutcome.Failure(
                if (!hasEnoughStorage()) EditorFailureReason.LOW_STORAGE else EditorFailureReason.SAVE_FAILED,
            )
        } catch (_: Exception) {
            tempOut.delete()
            PageTransformOutcome.Failure(EditorFailureReason.PAGE_OPERATION_FAILED)
        } finally {
            tempOut.delete()
        }
    }

    private fun mapVisualPointToRaw(
        vx: Float,
        vy: Float,
        box: PDRectangle,
        rotationDeg: Int,
    ): Pair<Float, Float> {
        val llx = box.lowerLeftX
        val lly = box.lowerLeftY
        val w = box.width
        val h = box.height
        return when (rotationDeg) {
            90 -> (llx + vy) to (lly + h - vx)
            180 -> (llx + w - vx) to (lly + h - vy)
            270 -> (llx + w - vy) to (lly + vx)
            else -> (llx + vx) to (lly + vy)
        }
    }

    private fun decodeDownscaledUriBitmap(uri: Uri, maxDimPx: Int): Bitmap? {
        return com.example.core.SafeImageDecoder.decodeDownscaledUri(
            context = appContext,
            uri = uri,
            maxDimPx = maxDimPx,
        )
    }

    private fun replaceFileAtomically(temp: File, target: File): Boolean {
        if (!temp.exists() || temp.length() <= 0L) return false
        if (temp.renameTo(target)) return true
        return try {
            FileInputStream(temp).use { input ->
                FileOutputStream(target).use { output ->
                    input.copyTo(output, bufferSize = 128 * 1024)
                    output.flush()
                }
            }
            temp.delete()
            target.exists() && target.length() > 0L
        } catch (_: Exception) {
            false
        }
    }
}
