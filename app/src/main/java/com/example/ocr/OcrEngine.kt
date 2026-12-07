package com.example.ocr

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Log
import com.example.scanner.ScanProcessingEngine
import com.example.scanner.ScannedPageItem
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

class OcrModelUnavailableException(cause: Throwable? = null) : Exception("On-device OCR model unavailable", cause)

fun interface PageTextRecognizer {
    suspend fun recognizeText(bitmap: Bitmap, language: OcrLanguage): String
}

sealed interface OcrBatchOutcome {
    data class Success(val pages: List<OcrPageResult>) : OcrBatchOutcome
    data class Failure(
        val reason: OcrFailureReason,
        val partialPages: List<OcrPageResult> = emptyList(),
    ) : OcrBatchOutcome
}

sealed interface OcrStageResult {
    data class Success(
        val stagedFiles: List<File>,
        val skippedCount: Int = 0,
    ) : OcrStageResult

    data class Failure(val reason: OcrFailureReason) : OcrStageResult
}

data class BlurAnalysis(
    val sharpnessVariance: Double,
    val isBlurry: Boolean,
)

private sealed interface BitmapDecodeResult {
    data class Success(val bitmap: Bitmap) : BitmapDecodeResult
    data class Failure(val reason: OcrFailureReason) : BitmapDecodeResult
}

private sealed interface SingleUriStageResult {
    data class Success(val file: File) : SingleUriStageResult
    data class Failure(val reason: OcrFailureReason) : SingleUriStageResult
}

/**
 * On-device ML Kit Text Recognition wrapper supporting bundled English (Latin)
 * and Hindi (Devanagari) models with zero cloud upload.
 */
class MlKitPageTextRecognizer : PageTextRecognizer {

    private var latinClient: TextRecognizer? = null
    private var devanagariClient: TextRecognizer? = null

    private fun getLatinClient(): TextRecognizer {
        return latinClient ?: try {
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).also {
                latinClient = it
            }
        } catch (t: Throwable) {
            throw OcrModelUnavailableException(t)
        }
    }

    private fun getDevanagariClient(): TextRecognizer {
        return devanagariClient ?: try {
            TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build()).also {
                devanagariClient = it
            }
        } catch (t: Throwable) {
            throw OcrModelUnavailableException(t)
        }
    }

    override suspend fun recognizeText(bitmap: Bitmap, language: OcrLanguage): String {
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        return when (language) {
            OcrLanguage.ENGLISH -> processWithClient(getLatinClient(), inputImage)
            OcrLanguage.HINDI -> processWithClient(getDevanagariClient(), inputImage)
            OcrLanguage.AUTO_BOTH -> recognizeAutoBoth(inputImage)
        }
    }

    private suspend fun recognizeAutoBoth(inputImage: InputImage): String {
        var devText: String? = null
        var devFailure: Throwable? = null
        try {
            devText = processWithClient(getDevanagariClient(), inputImage)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            devFailure = t
        }

        val devTrimmed = devText?.trim().orEmpty()
        val hasDevanagariChars = devTrimmed.any { it in '\u0900'..'\u097F' }
        if (hasDevanagariChars) {
            // ML Kit's Devanagari recognizer already reads mixed Hindi + Latin/English cleanly.
            return devTrimmed
        }

        // Pure English or empty under Devanagari model — also run Latin model for best accuracy.
        val latinText = try {
            processWithClient(getLatinClient(), inputImage).trim()
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            if (devFailure != null) {
                throw OcrModelUnavailableException(t)
            }
            return devTrimmed
        }

        val latinNonWs = latinText.count { !it.isWhitespace() }
        val devNonWs = devTrimmed.count { !it.isWhitespace() }
        return if (latinNonWs >= devNonWs) latinText else devTrimmed
    }

    private suspend fun processWithClient(
        client: TextRecognizer,
        image: InputImage,
    ): String {
        return try {
            val visionText = client.process(image).awaitCancellable()
            visionText.text.trim()
        } catch (e: CancellationException) {
            throw e
        } catch (e: MlKitException) {
            throw OcrModelUnavailableException(e)
        } catch (e: UnsatisfiedLinkError) {
            throw OcrModelUnavailableException(e)
        } catch (e: NoClassDefFoundError) {
            throw OcrModelUnavailableException(e)
        } catch (e: IllegalStateException) {
            throw OcrModelUnavailableException(e)
        }
    }

    fun close() {
        runCatching { latinClient?.close() }
        runCatching { devanagariClient?.close() }
        latinClient = null
        devanagariClient = null
    }
}

private suspend fun <T> Task<T>.awaitCancellable(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { result ->
        if (cont.isActive) cont.resume(result)
    }
    addOnFailureListener { exception ->
        if (cont.isActive) cont.resumeWithException(exception)
    }
    addOnCanceledListener {
        if (cont.isActive) cont.cancel()
    }
}

/**
 * On-device multi-page OCR engine for Stage 2c.
 * Handles scanned pages, gallery photos, saved images, and image-only PDFs via PdfRenderer
 * with single-pass URI staging, ImageDecoder + BitmapFactory fallback, ARGB_8888 normalization,
 * OOM-safe downscaling, Laplacian blur warnings, and cooperative cancellation.
 */
class OcrEngine(
    private val appContext: Context,
    private val recognizer: PageTextRecognizer = MlKitPageTextRecognizer(),
) {

    companion object {
        private const val TAG = "OcrEngine"
        private const val OCR_MAX_DIMENSION_PX = 1600
        private const val MLKIT_MIN_DIMENSION_PX = 32
        private const val MAX_IMAGE_FILE_BYTES = 50L * 1024L * 1024L // 50 MB
        private const val MAX_RAW_PIXELS = 250_000_000L // 250 MP guard
        private const val BLUR_ANALYSIS_MAX_PX = 220
        private const val BLUR_VARIANCE_THRESHOLD = 55.0
        private const val MIN_LUMA_STDDEV_FOR_BLUR = 8.0
        private const val STAGING_ROOT_DIR = "ocr_staging"
    }

    /**
     * Copies picked gallery URIs ONCE into app-private cache files so that:
     * 1. Non-seekable Photo Picker / cloud provider streams are never reopened multiple times.
     * 2. Temporary picker URI read grants are never lost on language switch or retry.
     * 3. Specific failure causes (permission lost, oversized file, unsupported format, missing file)
     *    are diagnosed accurately before decoding.
     */
    suspend fun stageGalleryUris(uris: List<Uri>): OcrStageResult = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) {
            return@withContext OcrStageResult.Failure(OcrFailureReason.FILE_NOT_FOUND)
        }
        val batchDir = File(File(appContext.cacheDir, STAGING_ROOT_DIR), "batch_${UUID.randomUUID()}")
        if (!batchDir.exists() && !batchDir.mkdirs()) {
            return@withContext OcrStageResult.Failure(OcrFailureReason.UNREADABLE_INPUT)
        }

        val staged = mutableListOf<File>()
        var firstFailure: OcrFailureReason? = null
        var skipped = 0

        try {
            uris.forEachIndexed { idx, uri ->
                coroutineContext.ensureActive()
                val targetFile = File(batchDir, "img_${idx}_${UUID.randomUUID()}.bin")
                when (val single = copyUriOnceToFile(uri, targetFile)) {
                    is SingleUriStageResult.Success -> staged.add(single.file)
                    is SingleUriStageResult.Failure -> {
                        targetFile.delete()
                        skipped++
                        if (firstFailure == null) {
                            firstFailure = single.reason
                        }
                    }
                }
            }

            if (staged.isEmpty()) {
                batchDir.deleteRecursively()
                OcrStageResult.Failure(firstFailure ?: OcrFailureReason.UNREADABLE_INPUT)
            } else {
                OcrStageResult.Success(stagedFiles = staged, skippedCount = skipped)
            }
        } catch (e: CancellationException) {
            batchDir.deleteRecursively()
            throw e
        } catch (e: SecurityException) {
            Log.w(TAG, "Permission lost while staging gallery URIs", e)
            batchDir.deleteRecursively()
            OcrStageResult.Failure(OcrFailureReason.PERMISSION_LOST)
        } catch (e: OutOfMemoryError) {
            Log.w(TAG, "OOM while staging gallery URIs", e)
            batchDir.deleteRecursively()
            OcrStageResult.Failure(OcrFailureReason.LOW_MEMORY)
        } catch (e: Exception) {
            Log.w(TAG, "Unexpected error while staging gallery URIs", e)
            batchDir.deleteRecursively()
            OcrStageResult.Failure(OcrFailureReason.UNREADABLE_INPUT)
        }
    }

    fun cleanupStagedFiles(files: List<File>) {
        if (files.isEmpty()) return
        val parentDirs = files.mapNotNull { it.parentFile }.distinct()
        files.forEach { file ->
            runCatching { file.delete() }
        }
        val stagingRoot = File(appContext.cacheDir, STAGING_ROOT_DIR)
        parentDirs.forEach { dir ->
            runCatching {
                if (dir.parentFile?.canonicalPath == stagingRoot.canonicalPath && dir.listFiles().isNullOrEmpty()) {
                    dir.delete()
                }
            }
        }
    }

    suspend fun runOcrOnScannedPages(
        pages: List<ScannedPageItem>,
        scanEngine: ScanProcessingEngine,
        language: OcrLanguage,
        onProgress: (current: Int, total: Int) -> Unit,
    ): OcrBatchOutcome = withContext(Dispatchers.IO) {
        if (pages.isEmpty()) {
            return@withContext OcrBatchOutcome.Failure(OcrFailureReason.FILE_NOT_FOUND)
        }
        val results = mutableListOf<OcrPageResult>()
        var readableCount = 0
        var firstDecodeFailure: OcrFailureReason? = null
        try {
            pages.forEachIndexed { idx, item ->
                coroutineContext.ensureActive()
                onProgress(idx + 1, pages.size)

                val sourceFile = item.rawFile
                if (!sourceFile.exists() || sourceFile.length() <= 0L) {
                    if (firstDecodeFailure == null) firstDecodeFailure = OcrFailureReason.FILE_NOT_FOUND
                    results.add(OcrPageResult(pageNumber = idx + 1, text = "", hasError = true))
                    return@forEachIndexed
                }

                val rawBitmap = scanEngine.renderProcessedBitmap(item, OCR_MAX_DIMENSION_PX)
                if (rawBitmap == null) {
                    if (firstDecodeFailure == null) {
                        firstDecodeFailure = classifyUndecodableImageFile(sourceFile)
                    }
                    results.add(
                        OcrPageResult(
                            pageNumber = idx + 1,
                            text = "",
                            hasError = true,
                        ),
                    )
                    return@forEachIndexed
                }

                readableCount++
                val normalized = normalizeBitmapForMlKit(rawBitmap)
                val pageRes = try {
                    processSingleBitmap(normalized, idx + 1, language)
                } finally {
                    if (normalized !== rawBitmap) {
                        normalized.recycle()
                    }
                    rawBitmap.recycle()
                }
                results.add(pageRes)
            }
            if (readableCount == 0) {
                OcrBatchOutcome.Failure(firstDecodeFailure ?: OcrFailureReason.CORRUPTED_FILE)
            } else {
                finalizeBatchOutcome(results)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: OcrModelUnavailableException) {
            OcrBatchOutcome.Failure(OcrFailureReason.MODEL_UNAVAILABLE, partialPages = results)
        } catch (_: OutOfMemoryError) {
            OcrBatchOutcome.Failure(OcrFailureReason.LOW_MEMORY, partialPages = results)
        } catch (e: SecurityException) {
            Log.w(TAG, "Permission lost on scanned pages", e)
            OcrBatchOutcome.Failure(OcrFailureReason.PERMISSION_LOST, partialPages = results)
        } catch (e: Exception) {
            Log.w(TAG, "Scanned page OCR failed", e)
            OcrBatchOutcome.Failure(OcrFailureReason.UNREADABLE_INPUT, partialPages = results)
        }
    }

    suspend fun runOcrOnGalleryUris(
        uris: List<Uri>,
        language: OcrLanguage,
        onProgress: (current: Int, total: Int) -> Unit,
    ): OcrBatchOutcome = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) {
            return@withContext OcrBatchOutcome.Failure(OcrFailureReason.FILE_NOT_FOUND)
        }
        when (val staged = stageGalleryUris(uris)) {
            is OcrStageResult.Failure -> OcrBatchOutcome.Failure(staged.reason)
            is OcrStageResult.Success -> {
                try {
                    runOcrOnImageFiles(
                        files = staged.stagedFiles,
                        language = language,
                        onProgress = onProgress,
                    )
                } finally {
                    cleanupStagedFiles(staged.stagedFiles)
                }
            }
        }
    }

    suspend fun runOcrOnImageFiles(
        files: List<File>,
        language: OcrLanguage,
        onProgress: (current: Int, total: Int) -> Unit,
    ): OcrBatchOutcome = withContext(Dispatchers.IO) {
        if (files.isEmpty()) {
            return@withContext OcrBatchOutcome.Failure(OcrFailureReason.FILE_NOT_FOUND)
        }
        val results = mutableListOf<OcrPageResult>()
        var readableCount = 0
        var firstDecodeFailure: OcrFailureReason? = null
        try {
            files.forEachIndexed { idx, file ->
                coroutineContext.ensureActive()
                onProgress(idx + 1, files.size)

                when (val decoded = decodeImageFileForOcr(file, OCR_MAX_DIMENSION_PX)) {
                    is BitmapDecodeResult.Failure -> {
                        if (firstDecodeFailure == null) {
                            firstDecodeFailure = decoded.reason
                        }
                        results.add(OcrPageResult(pageNumber = idx + 1, text = "", hasError = true))
                    }
                    is BitmapDecodeResult.Success -> {
                        readableCount++
                        val pageRes = try {
                            processSingleBitmap(decoded.bitmap, idx + 1, language)
                        } finally {
                            decoded.bitmap.recycle()
                        }
                        results.add(pageRes)
                    }
                }
            }
            if (readableCount == 0) {
                OcrBatchOutcome.Failure(firstDecodeFailure ?: OcrFailureReason.UNREADABLE_INPUT)
            } else {
                finalizeBatchOutcome(results)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: OcrModelUnavailableException) {
            OcrBatchOutcome.Failure(OcrFailureReason.MODEL_UNAVAILABLE, partialPages = results)
        } catch (_: OutOfMemoryError) {
            OcrBatchOutcome.Failure(OcrFailureReason.LOW_MEMORY, partialPages = results)
        } catch (e: SecurityException) {
            Log.w(TAG, "Permission lost while reading staged images", e)
            OcrBatchOutcome.Failure(OcrFailureReason.PERMISSION_LOST, partialPages = results)
        } catch (e: Exception) {
            Log.w(TAG, "Image batch OCR failed", e)
            OcrBatchOutcome.Failure(OcrFailureReason.UNREADABLE_INPUT, partialPages = results)
        }
    }

    suspend fun runOcrOnImageFile(
        imageFile: File,
        language: OcrLanguage,
        onProgress: (current: Int, total: Int) -> Unit,
    ): OcrBatchOutcome = runOcrOnImageFiles(
        files = listOf(imageFile),
        language = language,
        onProgress = onProgress,
    )

    suspend fun runOcrOnPdfFile(
        pdfFile: File,
        language: OcrLanguage,
        onProgress: (current: Int, total: Int) -> Unit,
    ): OcrBatchOutcome = withContext(Dispatchers.IO) {
        if (!pdfFile.exists() || pdfFile.length() <= 0L) {
            return@withContext OcrBatchOutcome.Failure(OcrFailureReason.FILE_NOT_FOUND)
        }
        if (!hasPdfHeader(pdfFile)) {
            return@withContext OcrBatchOutcome.Failure(OcrFailureReason.UNSUPPORTED_FORMAT)
        }
        val results = mutableListOf<OcrPageResult>()
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        try {
            pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
            renderer = PdfRenderer(pfd)
            val totalPages = renderer.pageCount
            if (totalPages <= 0) {
                return@withContext OcrBatchOutcome.Failure(OcrFailureReason.CORRUPTED_FILE)
            }

            for (pageIdx in 0 until totalPages) {
                coroutineContext.ensureActive()
                onProgress(pageIdx + 1, totalPages)

                val bitmap = renderer.openPage(pageIdx).use { page ->
                    val pageW = max(1, page.width)
                    val pageH = max(1, page.height)
                    val maxPageSide = max(pageW, pageH)
                    val targetScale = (OCR_MAX_DIMENSION_PX.toFloat() / maxPageSide.toFloat())
                        .coerceIn(1f, 2.5f)
                    val outW = max(MLKIT_MIN_DIMENSION_PX, (pageW * targetScale).roundToInt())
                        .coerceAtMost(OCR_MAX_DIMENSION_PX)
                    val outH = max(MLKIT_MIN_DIMENSION_PX, (pageH * targetScale).roundToInt())
                        .coerceAtMost(OCR_MAX_DIMENSION_PX)
                    val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                    Canvas(bmp).drawColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                    bmp
                }

                val pageRes = try {
                    processSingleBitmap(bitmap, pageIdx + 1, language)
                } finally {
                    bitmap.recycle()
                }
                results.add(pageRes)
            }
            finalizeBatchOutcome(results)
        } catch (e: CancellationException) {
            throw e
        } catch (_: OcrModelUnavailableException) {
            OcrBatchOutcome.Failure(OcrFailureReason.MODEL_UNAVAILABLE, partialPages = results)
        } catch (_: OutOfMemoryError) {
            OcrBatchOutcome.Failure(OcrFailureReason.LOW_MEMORY, partialPages = results)
        } catch (e: SecurityException) {
            // PdfRenderer throws SecurityException for password-protected PDFs.
            Log.w(TAG, "PDF is password-protected or inaccessible", e)
            val reason = if (pfd != null && renderer == null) {
                OcrFailureReason.PDF_PASSWORD_PROTECTED
            } else {
                OcrFailureReason.PERMISSION_LOST
            }
            OcrBatchOutcome.Failure(reason, partialPages = results)
        } catch (e: FileNotFoundException) {
            Log.w(TAG, "PDF file not found", e)
            OcrBatchOutcome.Failure(OcrFailureReason.FILE_NOT_FOUND, partialPages = results)
        } catch (e: IOException) {
            Log.w(TAG, "PDF file could not be rendered", e)
            OcrBatchOutcome.Failure(OcrFailureReason.CORRUPTED_FILE, partialPages = results)
        } catch (e: Exception) {
            Log.w(TAG, "PDF OCR failed", e)
            OcrBatchOutcome.Failure(OcrFailureReason.CORRUPTED_FILE, partialPages = results)
        } finally {
            runCatching { renderer?.close() }
            runCatching { pfd?.close() }
        }
    }

    private suspend fun processSingleBitmap(
        bitmap: Bitmap,
        pageNumber: Int,
        language: OcrLanguage,
    ): OcrPageResult {
        coroutineContext.ensureActive()
        val blur = analyzeSharpness(bitmap)
        val extracted = recognizer.recognizeText(bitmap, language)
        return OcrPageResult(
            pageNumber = pageNumber,
            text = extracted.trim(),
            isBlurryWarning = blur.isBlurry,
            blurScore = blur.sharpnessVariance,
            hasError = false,
        )
    }

    private fun finalizeBatchOutcome(results: List<OcrPageResult>): OcrBatchOutcome {
        val anyText = results.any { it.text.isNotBlank() }
        if (!anyText) {
            val anyBlurry = results.any { it.isBlurryWarning }
            val reason = if (anyBlurry) {
                OcrFailureReason.BLURRY_NO_TEXT
            } else {
                OcrFailureReason.NO_TEXT_FOUND
            }
            return OcrBatchOutcome.Failure(reason, partialPages = results)
        }
        return OcrBatchOutcome.Success(results)
    }

    internal fun analyzeSharpness(bitmap: Bitmap): BlurAnalysis {
        if (bitmap.isRecycled || bitmap.width < 24 || bitmap.height < 24) {
            return BlurAnalysis(sharpnessVariance = 100.0, isBlurry = false)
        }
        val maxSide = max(bitmap.width, bitmap.height)
        val scale = if (maxSide > BLUR_ANALYSIS_MAX_PX) {
            BLUR_ANALYSIS_MAX_PX.toFloat() / maxSide.toFloat()
        } else {
            1f
        }
        val w = max(24, (bitmap.width * scale).roundToInt())
        val h = max(24, (bitmap.height * scale).roundToInt())
        val scaled = if (w != bitmap.width || h != bitmap.height) {
            Bitmap.createScaledBitmap(bitmap, w, h, true)
        } else {
            bitmap
        }

        return try {
            val pixels = IntArray(w * h)
            scaled.getPixels(pixels, 0, w, 0, 0, w, h)
            val gray = IntArray(w * h)
            var sumLuma = 0.0
            var sumSqLuma = 0.0
            for (i in pixels.indices) {
                val p = pixels[i]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val y = (r * 30 + g * 59 + b * 11) / 100
                gray[i] = y
                sumLuma += y
                sumSqLuma += y * y
            }
            val nAll = pixels.size.toDouble()
            val meanLuma = sumLuma / nAll
            val lumaStdDev = sqrt(max(0.0, (sumSqLuma / nAll) - meanLuma * meanLuma))

            var sumLap = 0.0
            var sumSqLap = 0.0
            var count = 0
            for (y in 1 until h - 1) {
                val row = y * w
                for (x in 1 until w - 1) {
                    val lap = gray[row - w + x] +
                        gray[row + w + x] +
                        gray[row + x - 1] +
                        gray[row + x + 1] -
                        4 * gray[row + x]
                    sumLap += lap
                    sumSqLap += lap.toDouble() * lap.toDouble()
                    count++
                }
            }
            if (count <= 0) return BlurAnalysis(100.0, false)
            val meanLap = sumLap / count
            val variance = max(0.0, (sumSqLap / count) - meanLap * meanLap)
            val isBlurry = lumaStdDev >= MIN_LUMA_STDDEV_FOR_BLUR && variance < BLUR_VARIANCE_THRESHOLD
            BlurAnalysis(sharpnessVariance = variance, isBlurry = isBlurry)
        } finally {
            if (scaled !== bitmap) {
                scaled.recycle()
            }
        }
    }

    private fun copyUriOnceToFile(uri: Uri, targetFile: File): SingleUriStageResult {
        val resolver = appContext.contentResolver

        // Check declared MIME type if present — reject obvious non-image picks early (e.g. video/svg/pdf).
        val mimeType = try {
            resolver.getType(uri)?.lowercase(Locale.ROOT)
        } catch (e: SecurityException) {
            Log.w(TAG, "SecurityException querying MIME for $uri", e)
            return SingleUriStageResult.Failure(OcrFailureReason.PERMISSION_LOST)
        } catch (_: Exception) {
            null
        }
        if (mimeType != null && isUnsupportedImageMime(mimeType)) {
            return SingleUriStageResult.Failure(OcrFailureReason.UNSUPPORTED_FORMAT)
        }

        // Check reported file size if available.
        val declaredSize = queryUriSizeBytes(resolver, uri)
        if (declaredSize != null && declaredSize > MAX_IMAGE_FILE_BYTES) {
            return SingleUriStageResult.Failure(OcrFailureReason.IMAGE_TOO_LARGE)
        }

        // Open a single stream (with fallbacks for file://, AssetFileDescriptor, and ParcelFileDescriptor).
        val inputStream: InputStream = try {
            openUriStream(resolver, uri)
                ?: return SingleUriStageResult.Failure(OcrFailureReason.FILE_NOT_FOUND)
        } catch (e: SecurityException) {
            Log.w(TAG, "Permission lost opening URI $uri", e)
            return SingleUriStageResult.Failure(OcrFailureReason.PERMISSION_LOST)
        } catch (e: FileNotFoundException) {
            Log.w(TAG, "URI file not found: $uri", e)
            return SingleUriStageResult.Failure(OcrFailureReason.FILE_NOT_FOUND)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to open URI stream: $uri", e)
            return SingleUriStageResult.Failure(OcrFailureReason.UNREADABLE_INPUT)
        }

        var totalBytes = 0L
        try {
            inputStream.use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        totalBytes += read
                        if (totalBytes > MAX_IMAGE_FILE_BYTES) {
                            return SingleUriStageResult.Failure(OcrFailureReason.IMAGE_TOO_LARGE)
                        }
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Permission lost while reading URI $uri", e)
            return SingleUriStageResult.Failure(OcrFailureReason.PERMISSION_LOST)
        } catch (e: FileNotFoundException) {
            Log.w(TAG, "File disappeared while reading URI $uri", e)
            return SingleUriStageResult.Failure(OcrFailureReason.FILE_NOT_FOUND)
        } catch (e: IOException) {
            Log.w(TAG, "IO error copying URI $uri", e)
            return SingleUriStageResult.Failure(OcrFailureReason.UNREADABLE_INPUT)
        }

        if (totalBytes <= 0L || !targetFile.exists() || targetFile.length() <= 0L) {
            return SingleUriStageResult.Failure(OcrFailureReason.FILE_NOT_FOUND)
        }

        return SingleUriStageResult.Success(targetFile)
    }

    private fun openUriStream(resolver: ContentResolver, uri: Uri): InputStream? {
        if (ContentResolver.SCHEME_FILE.equals(uri.scheme, ignoreCase = true)) {
            val path = uri.path ?: return null
            val file = File(path)
            if (!file.exists()) throw FileNotFoundException("File does not exist: $path")
            return FileInputStream(file)
        }

        try {
            val stream = resolver.openInputStream(uri)
            if (stream != null) return stream
        } catch (e: SecurityException) {
            throw e
        } catch (e: FileNotFoundException) {
            throw e
        } catch (_: Exception) {
            // Fall through to descriptor fallbacks.
        }

        try {
            val afd = resolver.openAssetFileDescriptor(uri, "r")
            if (afd != null) {
                return afd.createInputStream()
            }
        } catch (e: SecurityException) {
            throw e
        } catch (e: FileNotFoundException) {
            throw e
        } catch (_: Exception) {
            // Fall through to ParcelFileDescriptor fallback.
        }

        val pfd = resolver.openFileDescriptor(uri, "r") ?: return null
        return ParcelFileDescriptor.AutoCloseInputStream(pfd)
    }

    private fun queryUriSizeBytes(resolver: ContentResolver, uri: Uri): Long? {
        if (ContentResolver.SCHEME_FILE.equals(uri.scheme, ignoreCase = true)) {
            val path = uri.path ?: return null
            val f = File(path)
            return if (f.exists()) f.length() else null
        }
        return runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0 && cursor.moveToFirst() && !cursor.isNull(idx)) {
                    cursor.getLong(idx)
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    private fun isUnsupportedImageMime(mime: String): Boolean {
        if (mime == "application/octet-stream" || mime == "*/*") return false
        if (!mime.startsWith("image/")) return true
        // Vector/icon formats not supported by BitmapFactory / ImageDecoder
        return mime == "image/svg+xml" || mime == "image/tiff"
    }

    private fun decodeImageFileForOcr(file: File, maxDimPx: Int): BitmapDecodeResult {
        if (!file.exists() || file.length() <= 0L) {
            return BitmapDecodeResult.Failure(OcrFailureReason.FILE_NOT_FOUND)
        }
        if (file.length() > MAX_IMAGE_FILE_BYTES) {
            return BitmapDecodeResult.Failure(OcrFailureReason.IMAGE_TOO_LARGE)
        }
        if (hasPdfHeader(file) || isClearlyNonImageHeader(file)) {
            return BitmapDecodeResult.Failure(OcrFailureReason.UNSUPPORTED_FORMAT)
        }

        // Primary path: BitmapFactory on the local seekable file (fast, reliable in JVM & Android).
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { BitmapFactory.decodeFile(file.absolutePath, bounds) }

        if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            val totalPixels = bounds.outWidth.toLong() * bounds.outHeight.toLong()
            if (totalPixels > MAX_RAW_PIXELS) {
                return BitmapDecodeResult.Failure(OcrFailureReason.IMAGE_TOO_LARGE)
            }

            var inSampleSize = 1
            while ((bounds.outWidth / inSampleSize) > maxDimPx ||
                (bounds.outHeight / inSampleSize) > maxDimPx
            ) {
                inSampleSize *= 2
            }

            var decodedBitmap: Bitmap? = null
            var attemptSample = inSampleSize
            var oomHit = false
            for (attempt in 0 until 2) {
                val decodeOpts = BitmapFactory.Options().apply {
                    this.inSampleSize = attemptSample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
                    }
                }
                try {
                    decodedBitmap = BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
                    oomHit = false
                    break
                } catch (_: OutOfMemoryError) {
                    oomHit = true
                    attemptSample *= 2
                } catch (_: Exception) {
                    decodedBitmap = null
                    oomHit = false
                    break
                }
            }
            if (oomHit && decodedBitmap == null) {
                return BitmapDecodeResult.Failure(OcrFailureReason.IMAGE_TOO_LARGE)
            }

            if (decodedBitmap != null) {
                val oriented = applyExifAndCap(
                    input = decodedBitmap,
                    exifOrientation = readExifOrientationFromFile(file),
                    maxDimPx = maxDimPx,
                )
                val normalized = normalizeBitmapForMlKit(oriented)
                if (normalized !== oriented) {
                    oriented.recycle()
                }
                return BitmapDecodeResult.Success(normalized)
            }
        }

        // Fallback path (API 28+): ImageDecoder handles HEIC/HEIF, AVIF, HDR/10-bit, animated WebP.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            when (val fallback = decodeWithImageDecoder(file, maxDimPx)) {
                is BitmapDecodeResult.Success -> return fallback
                is BitmapDecodeResult.Failure -> {
                    if (fallback.reason == OcrFailureReason.IMAGE_TOO_LARGE ||
                        fallback.reason == OcrFailureReason.LOW_MEMORY
                    ) {
                        return fallback
                    }
                }
            }
        }

        return BitmapDecodeResult.Failure(classifyUndecodableImageFile(file))
    }

    private fun decodeWithImageDecoder(file: File, maxDimPx: Int): BitmapDecodeResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return BitmapDecodeResult.Failure(OcrFailureReason.UNSUPPORTED_FORMAT)
        }
        return try {
            val source = ImageDecoder.createSource(file)
            val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = false
                decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
                val rawW = info.size.width
                val rawH = info.size.height
                val maxSide = max(rawW, rawH)
                if (maxSide > maxDimPx && maxSide > 0) {
                    val scale = maxDimPx.toFloat() / maxSide.toFloat()
                    decoder.setTargetSize(
                        max(1, (rawW * scale).roundToInt()),
                        max(1, (rawH * scale).roundToInt()),
                    )
                }
            }
            // ImageDecoder already applies EXIF orientation automatically — do not rotate again.
            val normalized = normalizeBitmapForMlKit(decoded)
            if (normalized !== decoded) {
                decoded.recycle()
            }
            BitmapDecodeResult.Success(normalized)
        } catch (_: OutOfMemoryError) {
            BitmapDecodeResult.Failure(OcrFailureReason.IMAGE_TOO_LARGE)
        } catch (e: ImageDecoder.DecodeException) {
            Log.w(TAG, "ImageDecoder failed for ${file.name}", e)
            BitmapDecodeResult.Failure(classifyUndecodableImageFile(file))
        } catch (e: IOException) {
            Log.w(TAG, "ImageDecoder IO failed for ${file.name}", e)
            BitmapDecodeResult.Failure(classifyUndecodableImageFile(file))
        } catch (e: Exception) {
            Log.w(TAG, "ImageDecoder unexpected failure for ${file.name}", e)
            BitmapDecodeResult.Failure(classifyUndecodableImageFile(file))
        }
    }

    private fun normalizeBitmapForMlKit(input: Bitmap): Bitmap {
        var working = input
        val needsSoftwareArgb = working.config != Bitmap.Config.ARGB_8888
        if (needsSoftwareArgb) {
            val converted = working.copy(Bitmap.Config.ARGB_8888, false)
            if (converted != null) {
                working = converted
            } else {
                val safe = Bitmap.createBitmap(
                    max(1, working.width),
                    max(1, working.height),
                    Bitmap.Config.ARGB_8888,
                )
                Canvas(safe).apply {
                    drawColor(Color.WHITE)
                    drawBitmap(working, 0f, 0f, null)
                }
                working = safe
            }
        }

        // ML Kit Vision requires bitmaps to be at least 32x32 pixels.
        if (working.width < MLKIT_MIN_DIMENSION_PX || working.height < MLKIT_MIN_DIMENSION_PX) {
            val padW = max(working.width, MLKIT_MIN_DIMENSION_PX)
            val padH = max(working.height, MLKIT_MIN_DIMENSION_PX)
            val padded = Bitmap.createBitmap(padW, padH, Bitmap.Config.ARGB_8888)
            Canvas(padded).apply {
                drawColor(Color.WHITE)
                drawBitmap(working, 0f, 0f, null)
            }
            if (working !== input) {
                working.recycle()
            }
            working = padded
        }

        return working
    }

    private fun applyExifAndCap(input: Bitmap, exifOrientation: Int, maxDimPx: Int): Bitmap {
        var working = input
        val matrix = exifOrientationToMatrix(exifOrientation)
        if (!matrix.isIdentity) {
            val transformed = Bitmap.createBitmap(working, 0, 0, working.width, working.height, matrix, true)
            if (transformed !== working) {
                working.recycle()
                working = transformed
            }
        }
        val maxSide = max(working.width, working.height)
        if (maxSide > maxDimPx) {
            val scale = maxDimPx.toFloat() / maxSide.toFloat()
            val outW = max(1, (working.width * scale).roundToInt())
            val outH = max(1, (working.height * scale).roundToInt())
            val scaled = Bitmap.createScaledBitmap(working, outW, outH, true)
            if (scaled !== working) {
                working.recycle()
                working = scaled
            }
        }
        return working
    }

    private fun readExifOrientationFromFile(file: File): Int {
        return runCatching {
            val exif = ExifInterface(file.absolutePath)
            exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    }

    private fun exifOrientationToMatrix(orientation: Int): Matrix {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                matrix.setRotate(180f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(270f)
        }
        return matrix
    }

    private fun classifyUndecodableImageFile(file: File): OcrFailureReason {
        if (!file.exists() || file.length() <= 0L) return OcrFailureReason.FILE_NOT_FOUND
        val header = readHeaderBytes(file, 16)
        if (header.size < 4) return OcrFailureReason.CORRUPTED_FILE
        return if (hasKnownImageHeader(header)) {
            OcrFailureReason.CORRUPTED_FILE
        } else {
            OcrFailureReason.UNSUPPORTED_FORMAT
        }
    }

    private fun hasPdfHeader(file: File): Boolean {
        val header = readHeaderBytes(file, 16)
        if (header.size < 5) return false
        val ascii = String(header, Charsets.US_ASCII)
        return ascii.contains("%PDF-")
    }

    private fun isClearlyNonImageHeader(file: File): Boolean {
        val header = readHeaderBytes(file, 32)
        if (header.isEmpty()) return false
        if (hasKnownImageHeader(header)) return false

        // ZIP / DOCX / XLSX / PPTX / JAR
        if (header.size >= 4 &&
            header[0] == 0x50.toByte() &&
            header[1] == 0x4B.toByte() &&
            (header[2] == 0x03.toByte() || header[2] == 0x05.toByte())
        ) {
            return true
        }
        // MP4 / MOV / 3GP video ftyp box (non-HEIC/AVIF)
        if (header.size >= 12 &&
            header[4] == 'f'.code.toByte() &&
            header[5] == 't'.code.toByte() &&
            header[6] == 'y'.code.toByte() &&
            header[7] == 'p'.code.toByte()
        ) {
            return true
        }
        // Plain text / SVG / HTML / XML / JSON (all printable ASCII/whitespace)
        val isAllPrintableAscii = header.all { b ->
            val u = b.toInt() and 0xFF
            u == 9 || u == 10 || u == 13 || u in 32..126
        }
        if (isAllPrintableAscii && header.size >= 4) {
            return true
        }
        return false
    }

    private fun hasKnownImageHeader(header: ByteArray): Boolean {
        if (header.size >= 3 &&
            header[0] == 0xFF.toByte() &&
            header[1] == 0xD8.toByte() &&
            header[2] == 0xFF.toByte()
        ) {
            return true // JPEG
        }
        if (header.size >= 8 &&
            header[0] == 0x89.toByte() &&
            header[1] == 0x50.toByte() &&
            header[2] == 0x4E.toByte() &&
            header[3] == 0x47.toByte()
        ) {
            return true // PNG
        }
        if (header.size >= 12 &&
            header[0] == 'R'.code.toByte() &&
            header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() &&
            header[3] == 'F'.code.toByte() &&
            header[8] == 'W'.code.toByte() &&
            header[9] == 'E'.code.toByte() &&
            header[10] == 'B'.code.toByte() &&
            header[11] == 'P'.code.toByte()
        ) {
            return true // WebP
        }
        if (header.size >= 6) {
            val head6 = String(header.copyOfRange(0, 6), Charsets.US_ASCII)
            if (head6 == "GIF87a" || head6 == "GIF89a") return true // GIF
        }
        if (header.size >= 2 &&
            header[0] == 'B'.code.toByte() &&
            header[1] == 'M'.code.toByte()
        ) {
            return true // BMP
        }
        if (header.size >= 12 &&
            header[4] == 'f'.code.toByte() &&
            header[5] == 't'.code.toByte() &&
            header[6] == 'y'.code.toByte() &&
            header[7] == 'p'.code.toByte()
        ) {
            val brand = String(header.copyOfRange(8, 12), Charsets.US_ASCII).lowercase(Locale.ROOT)
            if (brand in setOf("heic", "heix", "hevc", "hevx", "mif1", "msf1", "avif", "avis")) {
                return true // HEIC / HEIF / AVIF
            }
        }
        return false
    }

    private fun readHeaderBytes(file: File, maxBytes: Int): ByteArray {
        return runCatching {
            FileInputStream(file).use { input ->
                val buf = ByteArray(maxBytes)
                val read = input.read(buf)
                if (read <= 0) ByteArray(0) else buf.copyOf(read)
            }
        }.getOrDefault(ByteArray(0))
    }

    fun close() {
        if (recognizer is MlKitPageTextRecognizer) {
            recognizer.close()
        }
    }
}
