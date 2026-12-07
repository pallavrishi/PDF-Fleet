package com.example.scanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.StatFs
import android.util.LruCache
import com.example.core.SafeFileShareHelper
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
import kotlin.coroutines.coroutineContext
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface ScanPrepareResult {
    data class Success(val item: ScannedPageItem) : ScanPrepareResult
    data class Failure(val reason: ScanFailureReason) : ScanPrepareResult
}

sealed interface ScanBuildPdfResult {
    data class Success(val artifact: GeneratedScanPdfArtifact) : ScanBuildPdfResult
    data class Failure(val reason: ScanFailureReason) : ScanBuildPdfResult
}

sealed interface ScanExportJpegResult {
    data class Success(
        val savedFiles: List<File>,
        val totalSizeBytes: Long,
    ) : ScanExportJpegResult

    data class Failure(val reason: ScanFailureReason) : ScanExportJpegResult
}

/**
 * Thread-safe, OOM-safe Stage 2b scan image processing & export engine.
 * - Handles EXIF + user rotation
 * - Applies true 4-corner perspective warp via Matrix.setPolyToPoly
 * - Applies Colour / Grayscale / Adaptive Black & White document filters
 * - Exports multi-page PDF (PDFBox) or JPEG files to My Documents / SAF / FileProvider
 */
class ScanProcessingEngine(private val appContext: Context) {

    companion object {
        private const val MIN_REQUIRED_FREE_BYTES = 12L * 1024L * 1024L
        private const val MAX_DECODE_DIMENSION_PX = 2400
        private const val EXPORT_MAX_DIMENSION_PX = 2000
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

    fun getScanSessionDir(): File {
        return File(appContext.cacheDir, "scans").apply { mkdirs() }
    }

    fun hasSufficientStorage(minBytes: Long = MIN_REQUIRED_FREE_BYTES): Boolean {
        val dir = getScanSessionDir()
        return hasSufficientStorage(dir, minBytes)
    }

    private fun hasSufficientStorage(targetDir: File, minBytes: Long): Boolean {
        return runCatching {
            targetDir.mkdirs()
            StatFs(targetDir.absolutePath).availableBytes >= minBytes
        }.getOrDefault(true)
    }

    fun createCaptureTempFile(): File {
        return File(getScanSessionDir(), "scan_${UUID.randomUUID()}.jpg")
    }

    suspend fun prepareCapturedFile(
        file: File,
        pageNumber: Int,
        runAutoEdgeDetection: Boolean,
        defaultFilter: ScanFilter,
        fallbackLiveQuad: ScanQuad? = null,
    ): ScanPrepareResult = withContext(Dispatchers.IO) {
        if (!hasSufficientStorage(4L * 1024L * 1024L)) {
            return@withContext ScanPrepareResult.Failure(ScanFailureReason.LOW_STORAGE)
        }
        if (!file.exists() || file.length() <= 0L) {
            return@withContext ScanPrepareResult.Failure(ScanFailureReason.CAPTURE_FAILED)
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return@withContext ScanPrepareResult.Failure(ScanFailureReason.CAPTURE_FAILED)
        }

        val (exifRot, flipH) = readExifTransform(file)
        val baseItem = ScannedPageItem(
            id = UUID.randomUUID().toString(),
            rawFile = file,
            displayName = "Scan_Page_$pageNumber",
            rawWidth = bounds.outWidth,
            rawHeight = bounds.outHeight,
            exifRotationDegrees = exifRot,
            exifFlipHorizontal = flipH,
            filter = defaultFilter,
        )

        if (!runAutoEdgeDetection) {
            return@withContext ScanPrepareResult.Success(baseItem)
        }

        val orientedLowRes = decodeOrientedBitmap(baseItem, maxDimensionPx = 600)
        val detected = try {
            orientedLowRes?.let { DocumentEdgeDetector.detectDocumentQuadFromBitmap(it) }
        } finally {
            orientedLowRes?.recycle()
        }

        val chosenQuad = when {
            detected != null -> detected.quad
            fallbackLiveQuad != null && DocumentEdgeDetector.isValidDocumentQuad(fallbackLiveQuad) -> fallbackLiveQuad
            else -> null
        }

        val finalItem = if (chosenQuad != null) {
            baseItem.copy(
                cropQuad = chosenQuad,
                autoDetected = true,
            )
        } else {
            baseItem
        }
        ScanPrepareResult.Success(finalItem)
    }

    suspend fun detectSuggestedQuad(item: ScannedPageItem): ScanQuad? = withContext(Dispatchers.Default) {
        val oriented = decodeOrientedBitmap(item, maxDimensionPx = 600) ?: return@withContext null
        try {
            DocumentEdgeDetector.detectDocumentQuadFromBitmap(oriented)?.quad
        } finally {
            oriented.recycle()
        }
    }

    suspend fun renderOrientedUncroppedBitmap(
        item: ScannedPageItem,
        maxDimensionPx: Int,
    ): Bitmap? = withContext(Dispatchers.IO) {
        decodeOrientedBitmap(item, maxDimensionPx)
    }

    suspend fun renderProcessedBitmap(
        item: ScannedPageItem,
        maxDimensionPx: Int,
    ): Bitmap? = withContext(Dispatchers.Default) {
        val oriented = withContext(Dispatchers.IO) {
            decodeOrientedBitmap(item, maxDimensionPx = (maxDimensionPx * 1.3f).roundToInt())
        } ?: return@withContext null

        val warped = try {
            applyPerspectiveWarp(oriented, item.cropQuad, maxDimensionPx)
        } finally {
            oriented.recycle()
        } ?: return@withContext null

        return@withContext try {
            applyDocumentFilter(warped, item.filter)
        } finally {
            if (item.filter != ScanFilter.COLOUR) {
                warped.recycle()
            }
        }
    }

    suspend fun buildPdf(
        pages: List<ScannedPageItem>,
        signature: String,
        onProgress: (processed: Int, total: Int) -> Unit,
    ): ScanBuildPdfResult = withContext(Dispatchers.IO) {
        if (pages.isEmpty()) {
            return@withContext ScanBuildPdfResult.Failure(ScanFailureReason.PROCESS_FAILED)
        }

        ensurePdfBoxInitialized()
        closePreviewSessionInternal()

        val previewDir = File(appContext.cacheDir, "scan_preview").apply { mkdirs() }
        if (!hasSufficientStorage(previewDir, MIN_REQUIRED_FREE_BYTES)) {
            return@withContext ScanBuildPdfResult.Failure(ScanFailureReason.LOW_STORAGE)
        }

        val tempFile = File(previewDir, "scan_preview.pdf.tmp")
        val finalFile = File(previewDir, "scan_preview.pdf")
        tempFile.delete()

        val document = try {
            PDDocument(MemoryUsageSetting.setupTempFileOnly())
        } catch (_: OutOfMemoryError) {
            return@withContext ScanBuildPdfResult.Failure(ScanFailureReason.PROCESS_FAILED)
        } catch (_: Exception) {
            return@withContext ScanBuildPdfResult.Failure(ScanFailureReason.PROCESS_FAILED)
        }

        try {
            var written = 0
            pages.forEachIndexed { index, item ->
                coroutineContext.ensureActive()
                onProgress(index + 1, pages.size)

                val processed = renderProcessedBitmap(
                    item = item,
                    maxDimensionPx = EXPORT_MAX_DIMENSION_PX,
                ) ?: return@forEachIndexed

                val imgW = max(1, processed.width)
                val imgH = max(1, processed.height)

                val jpegBytes = try {
                    ByteArrayOutputStream().use { baos ->
                        val ok = processed.compress(Bitmap.CompressFormat.JPEG, 86, baos)
                        if (ok) baos.toByteArray() else null
                    }
                } finally {
                    processed.recycle()
                } ?: return@forEachIndexed

                // A4 matching document orientation
                val isLandscape = imgW > imgH
                val pageW = if (isLandscape) 842f else 595f
                val pageH = if (isLandscape) 595f else 842f
                val margin = 16f
                val availW = pageW - margin * 2f
                val availH = pageH - margin * 2f
                val scale = min(availW / imgW.toFloat(), availH / imgH.toFloat())
                val drawW = imgW * scale
                val drawH = imgH * scale
                val drawX = margin + (availW - drawW) / 2f
                val drawY = margin + (availH - drawH) / 2f

                val page = PDPage(PDRectangle(pageW, pageH))
                document.addPage(page)

                val pdImage = PDImageXObject.createFromByteArray(
                    document,
                    jpegBytes,
                    "scan_${index + 1}.jpg",
                )
                PDPageContentStream(document, page).use { cs ->
                    cs.drawImage(pdImage, drawX, drawY, drawW, drawH)
                }
                written++
            }

            if (written == 0) {
                return@withContext ScanBuildPdfResult.Failure(ScanFailureReason.PROCESS_FAILED)
            }

            coroutineContext.ensureActive()
            document.save(tempFile)
            if (!tempFile.exists() || tempFile.length() <= 0L) {
                return@withContext ScanBuildPdfResult.Failure(ScanFailureReason.PROCESS_FAILED)
            }

            finalFile.delete()
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }

            openPreviewSessionInternal(finalFile)

            ScanBuildPdfResult.Success(
                GeneratedScanPdfArtifact(
                    file = finalFile,
                    pageCount = written,
                    fileSizeBytes = finalFile.length(),
                    signature = signature,
                ),
            )
        } catch (e: CancellationException) {
            tempFile.delete()
            throw e
        } catch (_: OutOfMemoryError) {
            tempFile.delete()
            ScanBuildPdfResult.Failure(ScanFailureReason.PROCESS_FAILED)
        } catch (e: IOException) {
            tempFile.delete()
            if (e.message?.contains("ENOSPC", ignoreCase = true) == true ||
                !hasSufficientStorage(previewDir, 2L * 1024L * 1024L)
            ) {
                ScanBuildPdfResult.Failure(ScanFailureReason.LOW_STORAGE)
            } else {
                ScanBuildPdfResult.Failure(ScanFailureReason.PROCESS_FAILED)
            }
        } catch (_: Exception) {
            tempFile.delete()
            ScanBuildPdfResult.Failure(ScanFailureReason.PROCESS_FAILED)
        } finally {
            runCatching { document.close() }
        }
    }

    suspend fun exportJpegsToMyDocuments(
        pages: List<ScannedPageItem>,
        requestedBaseName: String,
        onProgress: (processed: Int, total: Int) -> Unit,
    ): ScanExportJpegResult = withContext(Dispatchers.IO) {
        if (pages.isEmpty()) {
            return@withContext ScanExportJpegResult.Failure(ScanFailureReason.SAVE_FAILED)
        }

        val docsDir = SafeFileShareHelper.getDocumentsDir(appContext)
        if (!hasSufficientStorage(docsDir, MIN_REQUIRED_FREE_BYTES)) {
            return@withContext ScanExportJpegResult.Failure(ScanFailureReason.LOW_STORAGE)
        }

        val stem = sanitizeBaseName(requestedBaseName)
        val savedFiles = mutableListOf<File>()
        var totalBytes = 0L

        try {
            pages.forEachIndexed { idx, item ->
                coroutineContext.ensureActive()
                onProgress(idx + 1, pages.size)

                val bmp = renderProcessedBitmap(item, EXPORT_MAX_DIMENSION_PX)
                    ?: return@forEachIndexed

                val rawTitle = if (pages.size == 1) stem else "${stem}_p${idx + 1}"
                val targetFile = resolveUniqueFile(docsDir, rawTitle, "jpg")

                val writtenOk = try {
                    FileOutputStream(targetFile).use { fos ->
                        val ok = bmp.compress(Bitmap.CompressFormat.JPEG, 90, fos)
                        fos.flush()
                        ok
                    }
                } finally {
                    bmp.recycle()
                }

                if (writtenOk && targetFile.exists() && targetFile.length() > 0L) {
                    savedFiles.add(targetFile)
                    totalBytes += targetFile.length()
                } else {
                    targetFile.delete()
                }
            }

            if (savedFiles.isEmpty()) {
                ScanExportJpegResult.Failure(ScanFailureReason.SAVE_FAILED)
            } else {
                ScanExportJpegResult.Success(savedFiles, totalBytes)
            }
        } catch (e: CancellationException) {
            savedFiles.forEach { it.delete() }
            throw e
        } catch (e: IOException) {
            savedFiles.forEach { it.delete() }
            if (e.message?.contains("ENOSPC", ignoreCase = true) == true) {
                ScanExportJpegResult.Failure(ScanFailureReason.LOW_STORAGE)
            } else {
                ScanExportJpegResult.Failure(ScanFailureReason.SAVE_FAILED)
            }
        } catch (_: Exception) {
            savedFiles.forEach { it.delete() }
            ScanExportJpegResult.Failure(ScanFailureReason.SAVE_FAILED)
        }
    }

    suspend fun exportJpegsForShare(
        pages: List<ScannedPageItem>,
        requestedBaseName: String,
        onProgress: (processed: Int, total: Int) -> Unit,
    ): ScanExportJpegResult = withContext(Dispatchers.IO) {
        if (pages.isEmpty()) {
            return@withContext ScanExportJpegResult.Failure(ScanFailureReason.SAVE_FAILED)
        }
        val shareDir = File(appContext.cacheDir, "shared_exports").apply { mkdirs() }
        if (!hasSufficientStorage(shareDir, 4L * 1024L * 1024L)) {
            return@withContext ScanExportJpegResult.Failure(ScanFailureReason.LOW_STORAGE)
        }

        val stem = sanitizeBaseName(requestedBaseName)
        val files = mutableListOf<File>()
        var totalBytes = 0L

        try {
            pages.forEachIndexed { idx, item ->
                coroutineContext.ensureActive()
                onProgress(idx + 1, pages.size)
                val bmp = renderProcessedBitmap(item, EXPORT_MAX_DIMENSION_PX) ?: return@forEachIndexed
                val name = if (pages.size == 1) "$stem.jpg" else "${stem}_p${idx + 1}.jpg"
                val out = File(shareDir, name)
                val ok = try {
                    FileOutputStream(out).use { fos ->
                        val compressed = bmp.compress(Bitmap.CompressFormat.JPEG, 90, fos)
                        fos.flush()
                        compressed
                    }
                } finally {
                    bmp.recycle()
                }
                if (ok && out.exists() && out.length() > 0L) {
                    files.add(out)
                    totalBytes += out.length()
                }
            }
            if (files.isEmpty()) {
                ScanExportJpegResult.Failure(ScanFailureReason.SAVE_FAILED)
            } else {
                ScanExportJpegResult.Success(files, totalBytes)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            ScanExportJpegResult.Failure(ScanFailureReason.SAVE_FAILED)
        }
    }

    suspend fun exportSingleJpegToUri(
        page: ScannedPageItem,
        destinationUri: Uri,
    ): Boolean = withContext(Dispatchers.IO) {
        val bmp = renderProcessedBitmap(page, EXPORT_MAX_DIMENSION_PX) ?: return@withContext false
        try {
            appContext.contentResolver.openOutputStream(destinationUri)?.use { os ->
                val ok = bmp.compress(Bitmap.CompressFormat.JPEG, 90, os)
                os.flush()
                ok
            } ?: false
        } catch (_: Exception) {
            false
        } finally {
            bmp.recycle()
        }
    }

    suspend fun savePdfToMyDocuments(
        artifact: GeneratedScanPdfArtifact,
        requestedName: String,
    ): File? = withContext(Dispatchers.IO) {
        if (!artifact.file.exists()) return@withContext null
        val docsDir = SafeFileShareHelper.getDocumentsDir(appContext)
        if (!hasSufficientStorage(docsDir, artifact.fileSizeBytes + 2L * 1024L * 1024L)) {
            return@withContext null
        }
        val target = resolveUniqueFile(docsDir, sanitizeBaseName(requestedName), "pdf")
        return@withContext try {
            artifact.file.copyTo(target, overwrite = false)
            target
        } catch (_: Exception) {
            target.delete()
            null
        }
    }

    suspend fun savePdfToSafUri(artifact: GeneratedScanPdfArtifact, destinationUri: Uri): Boolean =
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

    suspend fun prepareShareablePdf(
        artifact: GeneratedScanPdfArtifact,
        requestedName: String,
    ): File? = withContext(Dispatchers.IO) {
        if (!artifact.file.exists()) return@withContext null
        val shareDir = File(appContext.cacheDir, "shared_exports").apply { mkdirs() }
        val shareFile = File(shareDir, "${sanitizeBaseName(requestedName)}.pdf")
        return@withContext try {
            artifact.file.copyTo(shareFile, overwrite = true)
            shareFile
        } catch (_: Exception) {
            null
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

    fun deleteFileQuietly(file: File?) {
        if (file != null) {
            runCatching { file.delete() }
        }
    }

    fun clearAllSessionFilesBlocking() {
        runCatching { File(appContext.cacheDir, "scans").deleteRecursively() }
        runCatching { File(appContext.cacheDir, "scan_preview").deleteRecursively() }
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

    private fun decodeOrientedBitmap(
        item: ScannedPageItem,
        maxDimensionPx: Int,
    ): Bitmap? {
        if (!item.rawFile.exists()) return null
        val decodeCap = maxDimensionPx.coerceIn(180, MAX_DECODE_DIMENSION_PX)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(item.rawFile.absolutePath, bounds)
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
            BitmapFactory.decodeFile(item.rawFile.absolutePath, decodeOpts)
        } catch (_: OutOfMemoryError) {
            val fallback = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize * 2
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            runCatching { BitmapFactory.decodeFile(item.rawFile.absolutePath, fallback) }.getOrNull()
        } ?: return null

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

        val maxSide = max(working.width, working.height)
        if (maxSide > decodeCap) {
            val ratio = decodeCap.toFloat() / maxSide.toFloat()
            val outW = max(1, (working.width * ratio).roundToInt())
            val outH = max(1, (working.height * ratio).roundToInt())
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

    internal fun applyPerspectiveWarp(
        source: Bitmap,
        quad: ScanQuad,
        maxDimensionPx: Int,
    ): Bitmap? {
        val w = max(1, source.width).toFloat()
        val h = max(1, source.height).toFloat()

        if (quad.isDefaultFull) {
            val maxSide = max(source.width, source.height)
            if (maxSide <= maxDimensionPx) {
                return source.copy(Bitmap.Config.ARGB_8888, false)
            }
            val scale = maxDimensionPx.toFloat() / maxSide.toFloat()
            return Bitmap.createScaledBitmap(
                source,
                max(1, (source.width * scale).roundToInt()),
                max(1, (source.height * scale).roundToInt()),
                true,
            )
        }

        val tlX = quad.topLeft.x * w
        val tlY = quad.topLeft.y * h
        val trX = quad.topRight.x * w
        val trY = quad.topRight.y * h
        val brX = quad.bottomRight.x * w
        val brY = quad.bottomRight.y * h
        val blX = quad.bottomLeft.x * w
        val blY = quad.bottomLeft.y * h

        val topW = hypot(trX - tlX, trY - tlY)
        val botW = hypot(brX - blX, brY - blY)
        val leftH = hypot(blX - tlX, blY - tlY)
        val rightH = hypot(brX - trX, brY - trY)

        val rawOutW = max(16f, max(topW, botW))
        val rawOutH = max(16f, max(leftH, rightH))
        val scale = if (max(rawOutW, rawOutH) > maxDimensionPx) {
            maxDimensionPx.toFloat() / max(rawOutW, rawOutH)
        } else {
            1f
        }
        val outW = max(32, (rawOutW * scale).roundToInt())
        val outH = max(32, (rawOutH * scale).roundToInt())

        val srcPoly = floatArrayOf(tlX, tlY, trX, trY, brX, brY, blX, blY)
        val dstPoly = floatArrayOf(0f, 0f, outW.toFloat(), 0f, outW.toFloat(), outH.toFloat(), 0f, outH.toFloat())

        val matrix = Matrix()
        val mapped = matrix.setPolyToPoly(srcPoly, 0, dstPoly, 0, 4)

        val outBitmap = try {
            Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        } catch (_: OutOfMemoryError) {
            return null
        }

        val canvas = Canvas(outBitmap)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (mapped) {
            canvas.drawBitmap(source, matrix, paint)
        } else {
            canvas.drawBitmap(source, null, android.graphics.Rect(0, 0, outW, outH), paint)
        }
        return outBitmap
    }

    internal fun applyDocumentFilter(
        input: Bitmap,
        filter: ScanFilter,
    ): Bitmap {
        return when (filter) {
            ScanFilter.COLOUR -> input
            ScanFilter.GRAYSCALE -> applyGrayscaleFilter(input)
            ScanFilter.BLACK_WHITE -> applyAdaptiveBlackAndWhiteFilter(input)
        }
    }

    private fun applyGrayscaleFilter(input: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(input.width, input.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val saturationMatrix = ColorMatrix().apply { setSaturation(0f) }
        val contrast = 1.24f
        val translate = (-0.5f * contrast + 0.5f) * 255f + 10f
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        saturationMatrix.postConcat(contrastMatrix)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(saturationMatrix)
        }
        canvas.drawBitmap(input, 0f, 0f, paint)
        return out
    }

    /**
     * Fast integral-image adaptive thresholding for crisp Black & White scans
     * even under uneven shadow/lighting.
     */
    private fun applyAdaptiveBlackAndWhiteFilter(input: Bitmap): Bitmap {
        val w = input.width
        val h = input.height
        val pixels = IntArray(w * h)
        input.getPixels(pixels, 0, w, 0, 0, w, h)

        val luma = IntArray(w * h)
        val integral = LongArray((w + 1) * (h + 1))

        for (y in 0 until h) {
            var rowSum = 0L
            val rowOffset = y * w
            val intRow = (y + 1) * (w + 1)
            val prevIntRow = y * (w + 1)
            for (x in 0 until w) {
                val p = pixels[rowOffset + x]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val yVal = (r * 30 + g * 59 + b * 11) / 100
                luma[rowOffset + x] = yVal
                rowSum += yVal
                integral[intRow + x + 1] = integral[prevIntRow + x + 1] + rowSum
            }
        }

        val radius = max(12, min(w, h) / 28)
        val intStride = w + 1
        for (y in 0 until h) {
            val y0 = max(0, y - radius)
            val y1 = min(h - 1, y + radius)
            val rowOffset = y * w
            for (x in 0 until w) {
                val x0 = max(0, x - radius)
                val x1 = min(w - 1, x + radius)
                val count = (x1 - x0 + 1) * (y1 - y0 + 1)
                val sum =
                    integral[(y1 + 1) * intStride + (x1 + 1)] -
                        integral[y0 * intStride + (x1 + 1)] -
                        integral[(y1 + 1) * intStride + x0] +
                        integral[y0 * intStride + x0]
                val localMean = sum.toFloat() / count.toFloat()
                val pixel = luma[rowOffset + x]
                // Pixel is ink (black) if noticeably darker than local paper background
                pixels[rowOffset + x] = if (pixel < localMean * 0.87f && pixel < 210) {
                    Color.BLACK
                } else {
                    Color.WHITE
                }
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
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

    fun sanitizeBaseName(rawName: String): String {
        return rawName.trim()
            .removeSuffix(".pdf")
            .removeSuffix(".PDF")
            .removeSuffix(".jpg")
            .removeSuffix(".JPG")
            .removeSuffix(".jpeg")
            .removeSuffix(".JPEG")
            .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
            .trim()
            .ifBlank { "SmartDoc_Scan" }
    }

    private fun resolveUniqueFile(dir: File, stem: String, ext: String): File {
        var candidate = File(dir, "$stem.$ext")
        var suffix = 1
        while (candidate.exists()) {
            candidate = File(dir, "$stem ($suffix).$ext")
            suffix++
        }
        return candidate
    }
}
