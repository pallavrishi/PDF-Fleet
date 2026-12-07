package com.example.gallery

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.StatFs
import android.provider.OpenableColumns
import android.util.LruCache
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class GalleryFailureReason {
    LOW_STORAGE,
    UNREADABLE_ALL,
    BUILD_FAILED,
    SAVE_FAILED,
}

sealed interface GalleryImportResult {
    data class Success(
        val items: List<GalleryImageItem>,
        val skippedCount: Int,
    ) : GalleryImportResult

    data class Failure(val reason: GalleryFailureReason) : GalleryImportResult
}

sealed interface GalleryBuildResult {
    data class Success(val artifact: GeneratedPdfArtifact) : GalleryBuildResult
    data class Failure(val reason: GalleryFailureReason) : GalleryBuildResult
}

/**
 * Thread-safe, OOM-safe Stage 2a Gallery-to-PDF engine.
 * - Imports photos from Photo Picker URIs into app-private session cache
 * - Respects EXIF rotation/flip, user rotation, and normalized crop rectangles
 * - Generates compressed PDFs with PDFBox on Dispatchers.IO with progress & cancellation
 * - Renders preview pages lazily with PdfRenderer + bounded LruCache
 */
class GalleryPdfEngine(private val appContext: Context) {

    companion object {
        private const val MIN_REQUIRED_FREE_BYTES = 12L * 1024L * 1024L // 12 MB safety threshold
        private const val MAX_DECODE_DIMENSION_PX = 2800
        private const val PREVIEW_CACHE_BYTES = 16 * 1024 * 1024
        private val pdfBoxInitialized = AtomicBoolean(false)
    }

    private val previewMutex = Mutex()
    private var previewPfd: ParcelFileDescriptor? = null
    private var previewRenderer: PdfRenderer? = null

    private val previewBitmapCache = object : LruCache<Int, Bitmap>(PREVIEW_CACHE_BYTES) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.allocationByteCount
    }

    private fun ensurePdfBoxInitialized() {
        if (pdfBoxInitialized.compareAndSet(false, true)) {
            PDFBoxResourceLoader.init(appContext)
        }
    }

    private fun hasSufficientStorage(targetDir: File, minBytes: Long = MIN_REQUIRED_FREE_BYTES): Boolean {
        return runCatching {
            targetDir.mkdirs()
            val stat = StatFs(targetDir.absolutePath)
            stat.availableBytes >= minBytes
        }.getOrDefault(true)
    }

    suspend fun importPhotos(
        uris: List<Uri>,
        startingNumber: Int,
    ): GalleryImportResult = withContext(Dispatchers.IO) {
        val sessionDir = File(appContext.cacheDir, "gallery_session").apply { mkdirs() }
        if (!hasSufficientStorage(sessionDir)) {
            return@withContext GalleryImportResult.Failure(GalleryFailureReason.LOW_STORAGE)
        }

        val imported = mutableListOf<GalleryImageItem>()
        var skipped = 0

        uris.forEachIndexed { idx, uri ->
            coroutineContext.ensureActive()
            if (!hasSufficientStorage(sessionDir, 4L * 1024L * 1024L)) {
                if (imported.isEmpty()) {
                    return@withContext GalleryImportResult.Failure(GalleryFailureReason.LOW_STORAGE)
                } else {
                    skipped += (uris.size - idx)
                    return@withContext GalleryImportResult.Success(imported, skipped)
                }
            }

            val targetFile = File(sessionDir, "photo_${UUID.randomUUID()}.img")
            val copied = try {
                copyUriToFile(uri, targetFile)
            } catch (e: IOException) {
                targetFile.delete()
                if (e.message?.contains("ENOSPC", ignoreCase = true) == true) {
                    return@withContext GalleryImportResult.Failure(GalleryFailureReason.LOW_STORAGE)
                }
                false
            } catch (_: Exception) {
                targetFile.delete()
                false
            }

            if (!copied || targetFile.length() <= 0L) {
                targetFile.delete()
                skipped++
                return@forEachIndexed
            }

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(targetFile.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                targetFile.delete()
                skipped++
                return@forEachIndexed
            }

            val (exifDegrees, flipH) = readExifTransform(targetFile)
            val displayName = resolveDisplayName(uri) ?: "Photo_${startingNumber + imported.size + 1}"

            imported.add(
                GalleryImageItem(
                    id = UUID.randomUUID().toString(),
                    localFile = targetFile,
                    displayName = displayName,
                    rawWidth = bounds.outWidth,
                    rawHeight = bounds.outHeight,
                    exifRotationDegrees = exifDegrees,
                    exifFlipHorizontal = flipH,
                ),
            )
        }

        if (imported.isEmpty() && skipped > 0) {
            GalleryImportResult.Failure(GalleryFailureReason.UNREADABLE_ALL)
        } else {
            GalleryImportResult.Success(items = imported, skippedCount = skipped)
        }
    }

    suspend fun renderItemBitmap(
        item: GalleryImageItem,
        maxDimensionPx: Int,
    ): Bitmap? = withContext(Dispatchers.IO) {
        decodeAndTransformBitmap(item = item, maxDimensionPx = maxDimensionPx)
    }

    suspend fun buildPdf(
        items: List<GalleryImageItem>,
        settings: GalleryPdfSettings,
        signature: String,
        onProgress: (processed: Int, total: Int) -> Unit,
    ): GalleryBuildResult = withContext(Dispatchers.IO) {
        if (items.isEmpty()) {
            return@withContext GalleryBuildResult.Failure(GalleryFailureReason.BUILD_FAILED)
        }

        ensurePdfBoxInitialized()
        closePreviewSessionInternal()

        val previewDir = File(appContext.cacheDir, "gallery_preview").apply { mkdirs() }
        if (!hasSufficientStorage(previewDir)) {
            return@withContext GalleryBuildResult.Failure(GalleryFailureReason.LOW_STORAGE)
        }

        val tempFile = File(previewDir, "building_preview.pdf.tmp")
        val finalFile = File(previewDir, "gallery_preview.pdf")
        tempFile.delete()

        val document = try {
            PDDocument(MemoryUsageSetting.setupTempFileOnly())
        } catch (_: OutOfMemoryError) {
            return@withContext GalleryBuildResult.Failure(GalleryFailureReason.BUILD_FAILED)
        } catch (_: Exception) {
            return@withContext GalleryBuildResult.Failure(GalleryFailureReason.BUILD_FAILED)
        }

        try {
            var writtenPages = 0
            items.forEachIndexed { index, item ->
                coroutineContext.ensureActive()
                onProgress(index + 1, items.size)

                val transformed = decodeAndTransformBitmap(
                    item = item,
                    maxDimensionPx = settings.quality.maxDimensionPx,
                ) ?: return@forEachIndexed

                val imgW = max(1, transformed.width)
                val imgH = max(1, transformed.height)

                val jpegBytes = try {
                    ByteArrayOutputStream().use { baos ->
                        val ok = transformed.compress(
                            Bitmap.CompressFormat.JPEG,
                            settings.quality.jpegQuality,
                            baos,
                        )
                        if (!ok) null else baos.toByteArray()
                    }
                } finally {
                    transformed.recycle()
                } ?: return@forEachIndexed

                val (pageW, pageH) = computePageDimensionsPt(
                    imageWidthPx = imgW,
                    imageHeightPx = imgH,
                    settings = settings,
                )
                val maxSafeMargin = min(pageW, pageH) * 0.22f
                val marginPt = settings.margin.points.coerceAtMost(maxSafeMargin)
                val availW = max(10f, pageW - marginPt * 2f)
                val availH = max(10f, pageH - marginPt * 2f)

                val scale = min(availW / imgW.toFloat(), availH / imgH.toFloat())
                val drawW = imgW * scale
                val drawH = imgH * scale
                val drawX = marginPt + (availW - drawW) / 2f
                val drawY = marginPt + (availH - drawH) / 2f

                val page = PDPage(PDRectangle(pageW, pageH))
                document.addPage(page)

                val pdImage = PDImageXObject.createFromByteArray(
                    document,
                    jpegBytes,
                    "img_${index + 1}.jpg",
                )

                PDPageContentStream(document, page).use { content ->
                    content.drawImage(pdImage, drawX, drawY, drawW, drawH)
                }
                writtenPages++
            }

            if (writtenPages == 0) {
                return@withContext GalleryBuildResult.Failure(GalleryFailureReason.UNREADABLE_ALL)
            }

            coroutineContext.ensureActive()
            document.save(tempFile)

            if (!tempFile.exists() || tempFile.length() <= 0L) {
                return@withContext GalleryBuildResult.Failure(GalleryFailureReason.BUILD_FAILED)
            }

            finalFile.delete()
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }

            openPreviewSessionInternal(finalFile)

            GalleryBuildResult.Success(
                GeneratedPdfArtifact(
                    file = finalFile,
                    pageCount = writtenPages,
                    fileSizeBytes = finalFile.length(),
                    signature = signature,
                ),
            )
        } catch (e: CancellationException) {
            tempFile.delete()
            throw e
        } catch (_: OutOfMemoryError) {
            tempFile.delete()
            GalleryBuildResult.Failure(GalleryFailureReason.BUILD_FAILED)
        } catch (e: IOException) {
            tempFile.delete()
            if (e.message?.contains("ENOSPC", ignoreCase = true) == true ||
                !hasSufficientStorage(previewDir, 2L * 1024L * 1024L)
            ) {
                GalleryBuildResult.Failure(GalleryFailureReason.LOW_STORAGE)
            } else {
                GalleryBuildResult.Failure(GalleryFailureReason.BUILD_FAILED)
            }
        } catch (_: Exception) {
            tempFile.delete()
            GalleryBuildResult.Failure(GalleryFailureReason.BUILD_FAILED)
        } finally {
            runCatching { document.close() }
        }
    }

    suspend fun renderPreviewPage(pageIndex: Int, targetWidthPx: Int): Bitmap? = withContext(Dispatchers.IO) {
        previewBitmapCache.get(pageIndex)?.let { cached ->
            if (!cached.isRecycled) return@withContext cached
        }

        previewMutex.withLock {
            coroutineContext.ensureActive()
            previewBitmapCache.get(pageIndex)?.let { cached ->
                if (!cached.isRecycled) return@withLock cached
            }
            val renderer = previewRenderer ?: return@withLock null
            if (pageIndex !in 0 until renderer.pageCount) return@withLock null

            try {
                renderer.openPage(pageIndex).use { page ->
                    val pageW = max(1, page.width)
                    val pageH = max(1, page.height)
                    val aspect = pageH.toFloat() / pageW.toFloat()
                    val bmpW = targetWidthPx.coerceIn(320, 1400)
                    val bmpH = max(1, (bmpW * aspect).roundToInt()).coerceAtMost(2400)
                    val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                    Canvas(bitmap).drawColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    previewBitmapCache.put(pageIndex, bitmap)
                    bitmap
                }
            } catch (_: OutOfMemoryError) {
                previewBitmapCache.evictAll()
                null
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun saveArtifactToUri(artifact: GeneratedPdfArtifact, destinationUri: Uri): Boolean =
        withContext(Dispatchers.IO) {
            if (!artifact.file.exists()) return@withContext false
            try {
                appContext.contentResolver.openOutputStream(destinationUri)?.use { output ->
                    FileInputStream(artifact.file).use { input ->
                        val buffer = ByteArray(128 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                        }
                        output.flush()
                    }
                } ?: return@withContext false
                true
            } catch (_: Exception) {
                false
            }
        }

    suspend fun saveArtifactToMyDocuments(
        artifact: GeneratedPdfArtifact,
        requestedName: String,
    ): File? = withContext(Dispatchers.IO) {
        if (!artifact.file.exists()) return@withContext null
        val docsDir = File(appContext.filesDir, "documents").apply { mkdirs() }
        if (!hasSufficientStorage(docsDir, artifact.fileSizeBytes + 2L * 1024L * 1024L)) {
            return@withContext null
        }

        val targetFile = resolveUniquePdfFile(docsDir, requestedName)
        return@withContext try {
            artifact.file.copyTo(targetFile, overwrite = false)
            targetFile
        } catch (_: Exception) {
            targetFile.delete()
            null
        }
    }

    suspend fun prepareShareableFile(
        artifact: GeneratedPdfArtifact,
        requestedName: String,
    ): File? = withContext(Dispatchers.IO) {
        if (!artifact.file.exists()) return@withContext null
        val shareDir = File(appContext.cacheDir, "shared_exports").apply { mkdirs() }
        val sanitized = sanitizePdfName(requestedName)
        val shareFile = File(shareDir, sanitized)
        return@withContext try {
            artifact.file.copyTo(shareFile, overwrite = true)
            shareFile
        } catch (_: Exception) {
            null
        }
    }

    fun deleteSessionFiles(items: List<GalleryImageItem>) {
        items.forEach { runCatching { it.localFile.delete() } }
    }

    fun clearAllSessionFilesBlocking() {
        runCatching { File(appContext.cacheDir, "gallery_session").deleteRecursively() }
        runCatching { File(appContext.cacheDir, "gallery_preview").deleteRecursively() }
        runCatching { previewRenderer?.close() }
        previewRenderer = null
        runCatching { previewPfd?.close() }
        previewPfd = null
        previewBitmapCache.evictAll()
    }

    private suspend fun openPreviewSessionInternal(pdfFile: File) {
        previewMutex.withLock {
            runCatching { previewRenderer?.close() }
            previewRenderer = null
            runCatching { previewPfd?.close() }
            previewPfd = null
            previewBitmapCache.evictAll()

            runCatching {
                val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                previewPfd = pfd
                previewRenderer = renderer
            }
        }
    }

    private suspend fun closePreviewSessionInternal() {
        previewMutex.withLock {
            runCatching { previewRenderer?.close() }
            previewRenderer = null
            runCatching { previewPfd?.close() }
            previewPfd = null
            previewBitmapCache.evictAll()
        }
    }

    private fun computePageDimensionsPt(
        imageWidthPx: Int,
        imageHeightPx: Int,
        settings: GalleryPdfSettings,
    ): Pair<Float, Float> {
        return when (settings.pageSize) {
            PdfPageSizeOption.A4 -> {
                if (settings.orientation == PdfOrientationOption.PORTRAIT) {
                    595f to 842f
                } else {
                    842f to 595f
                }
            }

            PdfPageSizeOption.LETTER -> {
                if (settings.orientation == PdfOrientationOption.PORTRAIT) {
                    612f to 792f
                } else {
                    792f to 612f
                }
            }

            PdfPageSizeOption.ORIGINAL -> {
                val w = max(1, imageWidthPx).toFloat()
                val h = max(1, imageHeightPx).toFloat()
                val longEdgeTarget = 842f
                val ratio = longEdgeTarget / max(w, h)
                val outW = (w * ratio).coerceIn(200f, 1400f)
                val outH = (h * ratio).coerceIn(200f, 1400f)
                outW to outH
            }
        }
    }

    private fun decodeAndTransformBitmap(
        item: GalleryImageItem,
        maxDimensionPx: Int,
    ): Bitmap? {
        if (!item.localFile.exists()) return null
        val targetMax = maxDimensionPx.coerceIn(180, MAX_DECODE_DIMENSION_PX)

        // If the user cropped into a small area, decode at a slightly higher cap before cropping
        val cropFactor = min(item.cropRect.widthFraction, item.cropRect.heightFraction).coerceIn(0.25f, 1f)
        val decodeCap = (targetMax / cropFactor).roundToInt().coerceAtMost(MAX_DECODE_DIMENSION_PX)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(item.localFile.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var inSampleSize = 1
        while ((bounds.outWidth / inSampleSize) > decodeCap ||
            (bounds.outHeight / inSampleSize) > decodeCap
        ) {
            inSampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        var working = try {
            BitmapFactory.decodeFile(item.localFile.absolutePath, decodeOpts)
        } catch (_: OutOfMemoryError) {
            val fallbackOpts = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize * 2
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            runCatching { BitmapFactory.decodeFile(item.localFile.absolutePath, fallbackOpts) }.getOrNull()
        } ?: return null

        // Step 1: Apply EXIF flip + total rotation
        val totalRot = item.totalRotationDegrees
        if (totalRot != 0 || item.exifFlipHorizontal) {
            val matrix = Matrix().apply {
                if (item.exifFlipHorizontal) {
                    postScale(-1f, 1f)
                }
                if (totalRot != 0) {
                    postRotate(totalRot.toFloat())
                }
            }
            val rotated = try {
                Bitmap.createBitmap(working, 0, 0, working.width, working.height, matrix, true)
            } catch (_: OutOfMemoryError) {
                working
            }
            if (rotated !== working) {
                working.recycle()
                working = rotated
            }
        }

        // Step 2: Apply normalized crop rectangle
        if (!item.cropRect.isDefault) {
            val leftPx = (item.cropRect.left * working.width).roundToInt().coerceIn(0, working.width - 1)
            val topPx = (item.cropRect.top * working.height).roundToInt().coerceIn(0, working.height - 1)
            val rightPx = (item.cropRect.right * working.width).roundToInt().coerceIn(leftPx + 1, working.width)
            val bottomPx = (item.cropRect.bottom * working.height).roundToInt().coerceIn(topPx + 1, working.height)
            val cropW = max(1, rightPx - leftPx)
            val cropH = max(1, bottomPx - topPx)
            if (cropW < working.width || cropH < working.height) {
                val cropped = try {
                    Bitmap.createBitmap(working, leftPx, topPx, cropW, cropH)
                } catch (_: OutOfMemoryError) {
                    working
                }
                if (cropped !== working) {
                    working.recycle()
                    working = cropped
                }
            }
        }

        // Step 3: Downscale to exact quality target dimension if larger
        val maxSide = max(working.width, working.height)
        if (maxSide > targetMax) {
            val scale = targetMax.toFloat() / maxSide.toFloat()
            val outW = max(1, (working.width * scale).roundToInt())
            val outH = max(1, (working.height * scale).roundToInt())
            val scaled = try {
                Bitmap.createScaledBitmap(working, outW, outH, true)
            } catch (_: OutOfMemoryError) {
                working
            }
            if (scaled !== working) {
                working.recycle()
                working = scaled
            }
        }

        return working
    }

    private fun readExifTransform(file: File): Pair<Int, Boolean> {
        return runCatching {
            val exif = ExifInterface(file.absolutePath)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90 to false
                ExifInterface.ORIENTATION_ROTATE_180 -> 180 to false
                ExifInterface.ORIENTATION_ROTATE_270 -> 270 to false
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> 0 to true
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> 180 to true
                ExifInterface.ORIENTATION_TRANSPOSE -> 90 to true
                ExifInterface.ORIENTATION_TRANSVERSE -> 270 to true
                else -> 0 to false
            }
        }.getOrDefault(0 to false)
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && !cursor.isNull(idx)) {
                        cursor.getString(idx)?.takeIf { it.isNotBlank() }
                    } else null
                } else null
            }
        }.getOrNull()
    }

    private fun copyUriToFile(uri: Uri, target: File): Boolean {
        appContext.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(target).use { output ->
                val buffer = ByteArray(128 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    output.write(buffer, 0, read)
                }
                output.flush()
            }
            return true
        }
        return false
    }

    fun sanitizePdfName(rawName: String): String {
        val base = rawName.trim()
            .removeSuffix(".pdf")
            .removeSuffix(".PDF")
            .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
            .trim()
            .ifBlank { "SmartDoc_Gallery" }
        return "$base.pdf"
    }

    private fun resolveUniquePdfFile(dir: File, rawName: String): File {
        val sanitized = sanitizePdfName(rawName)
        val stem = sanitized.removeSuffix(".pdf")
        var candidate = File(dir, sanitized)
        var suffix = 1
        while (candidate.exists()) {
            candidate = File(dir, "$stem ($suffix).pdf")
            suffix++
        }
        return candidate
    }
}
