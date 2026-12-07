package com.example.tools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.example.convert.PdfImageFormat
import com.example.core.SafeFileShareHelper
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.IdentityHashMap
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Local-first PDF engine for:
 * - Extract Images: extracts embedded image XObjects from PDF pages into My Documents.
 * - Share as Long Image: stitches up to [LONG_IMAGE_MAX_PAGES] PDF pages vertically into
 *   a single OOM-safe image file saved in My Documents.
 */
class PdfExtractAndLongImageEngine(private val appContext: Context) {

    companion object {
        private const val MIN_REQUIRED_FREE_BYTES = 10L * 1024L * 1024L
        private const val MAX_DECODE_IMAGE_PIXELS = 25_000_000L
        private const val MIN_EXTRACTED_IMAGE_DIM = 20
        private const val MAX_LONG_IMAGE_TOTAL_PIXELS = 13_500_000L
        private const val MAX_LONG_IMAGE_HEIGHT_PX = 12_000
        private const val LONG_IMAGE_TARGET_WIDTH_PX = 1200
        private const val LONG_IMAGE_DIVIDER_PX = 8
        private val pdfBoxInitialized = AtomicBoolean(false)
    }

    private val workDir: File
        get() = File(appContext.cacheDir, "stage3c_extract_work").apply { mkdirs() }

    private val rendererMutex = Mutex()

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

    suspend fun extractEmbeddedImages(
        sourceFile: File,
        outputBaseName: String,
        onProgress: (Int, Int) -> Unit,
    ): ExtractImagesOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (!sourceFile.exists() || !sourceFile.isFile || sourceFile.length() <= 0L) {
            return@withContext ExtractImagesOutcome.Failure(Stage3cFailureReason.READ_FAILED)
        }
        if (!hasValidPdfHeader(sourceFile)) {
            return@withContext ExtractImagesOutcome.Failure(Stage3cFailureReason.CORRUPTED_FILE)
        }
        if (!hasEnoughStorage(MIN_REQUIRED_FREE_BYTES)) {
            return@withContext ExtractImagesOutcome.Failure(Stage3cFailureReason.LOW_STORAGE)
        }

        val savedFiles = mutableListOf<File>()
        val cleanBase = sanitizeBaseName(outputBaseName)

        try {
            PDDocument.load(sourceFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                if (doc.isEncrypted) {
                    return@withContext ExtractImagesOutcome.Failure(Stage3cFailureReason.PASSWORD_PROTECTED)
                }
                val totalPages = doc.numberOfPages
                if (totalPages <= 0) {
                    return@withContext ExtractImagesOutcome.Failure(Stage3cFailureReason.CORRUPTED_FILE)
                }

                val visitedForms = IdentityHashMap<COSBase, Boolean>()
                val visitedImages = IdentityHashMap<COSBase, Boolean>()
                var imageCounter = 0

                for (pageIndex in 0 until totalPages) {
                    coroutineContext.ensureActive()
                    onProgress(pageIndex + 1, totalPages)
                    val resources = doc.getPage(pageIndex).resources ?: continue

                    val collected = mutableListOf<PDImageXObject>()
                    collectImagesFromResources(
                        resources = resources,
                        visitedForms = visitedForms,
                        visitedImages = visitedImages,
                        out = collected,
                    )

                    for (imgObj in collected) {
                        coroutineContext.ensureActive()
                        if (!hasEnoughStorage(MIN_REQUIRED_FREE_BYTES)) {
                            savedFiles.forEach { it.delete() }
                            return@withContext ExtractImagesOutcome.Failure(Stage3cFailureReason.LOW_STORAGE)
                        }

                        val pixelCount = imgObj.width.toLong() * imgObj.height.toLong()
                        if (pixelCount > MAX_DECODE_IMAGE_PIXELS) {
                            continue
                        }

                        val bmp = try {
                            imgObj.image
                        } catch (_: OutOfMemoryError) {
                            System.gc()
                            savedFiles.forEach { it.delete() }
                            return@withContext ExtractImagesOutcome.Failure(Stage3cFailureReason.OUT_OF_MEMORY)
                        } catch (_: Exception) {
                            null
                        } ?: continue

                        try {
                            if (bmp.width < MIN_EXTRACTED_IMAGE_DIM || bmp.height < MIN_EXTRACTED_IMAGE_DIM) {
                                continue
                            }
                            imageCounter++
                            val usePng = bmp.hasAlpha()
                            val ext = if (usePng) "png" else "jpg"
                            val outFile = createUniqueOutputFile(
                                requestedBaseName = "${cleanBase}_img_$imageCounter",
                                extension = ext,
                            )
                            val tempOut = File(workDir, "ext_img_${UUID.randomUUID()}.$ext")
                            try {
                                FileOutputStream(tempOut).use { fos ->
                                    val format = if (usePng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                                    val quality = if (usePng) 100 else 92
                                    val ok = bmp.compress(format, quality, fos)
                                    fos.flush()
                                    if (!ok) throw IOException("Failed to compress extracted image")
                                }
                                if (!moveOrCopyToOutput(tempOut, outFile)) {
                                    throw IOException("Failed to save extracted image")
                                }
                                savedFiles.add(outFile)
                            } finally {
                                tempOut.delete()
                            }
                        } finally {
                            if (!bmp.isRecycled) bmp.recycle()
                        }
                    }
                }
            }

            if (savedFiles.isEmpty()) {
                ExtractImagesOutcome.NoImagesFound
            } else {
                ExtractImagesOutcome.Success(savedFiles)
            }
        } catch (ce: CancellationException) {
            savedFiles.forEach { it.delete() }
            throw ce
        } catch (_: InvalidPasswordException) {
            savedFiles.forEach { it.delete() }
            ExtractImagesOutcome.Failure(Stage3cFailureReason.PASSWORD_PROTECTED)
        } catch (_: OutOfMemoryError) {
            savedFiles.forEach { it.delete() }
            ExtractImagesOutcome.Failure(Stage3cFailureReason.OUT_OF_MEMORY)
        } catch (_: IOException) {
            savedFiles.forEach { it.delete() }
            ExtractImagesOutcome.Failure(
                if (!hasEnoughStorage()) Stage3cFailureReason.LOW_STORAGE else Stage3cFailureReason.SAVE_FAILED,
            )
        } catch (_: Exception) {
            savedFiles.forEach { it.delete() }
            ExtractImagesOutcome.Failure(Stage3cFailureReason.CORRUPTED_FILE)
        }
    }

    private suspend fun collectImagesFromResources(
        resources: PDResources,
        visitedForms: IdentityHashMap<COSBase, Boolean>,
        visitedImages: IdentityHashMap<COSBase, Boolean>,
        out: MutableList<PDImageXObject>,
    ) {
        val names = runCatching { resources.xObjectNames.toList() }.getOrDefault(emptyList())
        for (name in names) {
            coroutineContext.ensureActive()
            val xObj = runCatching { resources.getXObject(name) }.getOrNull() ?: continue
            when (xObj) {
                is PDFormXObject -> {
                    if (visitedForms.put(xObj.cosObject, true) == null) {
                        xObj.resources?.let { nested ->
                            collectImagesFromResources(nested, visitedForms, visitedImages, out)
                        }
                    }
                }
                is PDImageXObject -> {
                    if (xObj.isStencil) continue
                    if (xObj.width < MIN_EXTRACTED_IMAGE_DIM || xObj.height < MIN_EXTRACTED_IMAGE_DIM) continue
                    if (visitedImages.put(xObj.cosObject, true) == null) {
                        out.add(xObj)
                    }
                }
            }
        }
    }

    suspend fun createLongImage(
        sourceFile: File,
        startPageOneBased: Int,
        endPageOneBased: Int,
        format: PdfImageFormat,
        outputBaseName: String,
        onProgress: (Int, Int) -> Unit,
    ): LongImageOutcome = withContext(Dispatchers.IO) {
        if (!sourceFile.exists() || !sourceFile.isFile || sourceFile.length() <= 0L) {
            return@withContext LongImageOutcome.Failure(Stage3cFailureReason.READ_FAILED)
        }
        if (!hasValidPdfHeader(sourceFile)) {
            return@withContext LongImageOutcome.Failure(Stage3cFailureReason.CORRUPTED_FILE)
        }
        if (!hasEnoughStorage(MIN_REQUIRED_FREE_BYTES)) {
            return@withContext LongImageOutcome.Failure(Stage3cFailureReason.LOW_STORAGE)
        }

        val tempOut = File(workDir, "long_${UUID.randomUUID()}.${format.extension}")
        var stitchedBitmap: Bitmap? = null

        try {
            rendererMutex.withLock {
                ParcelFileDescriptor.open(sourceFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val docPages = renderer.pageCount
                        if (docPages <= 0) {
                            return@withContext LongImageOutcome.Failure(Stage3cFailureReason.CORRUPTED_FILE)
                        }
                        val safeStart = startPageOneBased.coerceIn(1, docPages)
                        val safeEnd = endPageOneBased.coerceIn(safeStart, docPages)
                        val pageIndices = ((safeStart - 1) until safeEnd).toList()

                        if (pageIndices.size > LONG_IMAGE_MAX_PAGES) {
                            return@withContext LongImageOutcome.Failure(Stage3cFailureReason.PAGE_LIMIT_EXCEEDED)
                        }

                        // Pass 1: Read aspect ratios for selected pages
                        val pageRatios = ArrayList<Pair<Int, Int>>(pageIndices.size)
                        for (idx in pageIndices) {
                            coroutineContext.ensureActive()
                            renderer.openPage(idx).use { page ->
                                pageRatios.add(max(1, page.width) to max(1, page.height))
                            }
                        }

                        // Compute safe stitched dimensions within height & pixel budgets
                        val dividerCount = (pageIndices.size - 1).coerceAtLeast(0)
                        val scaleAttempts = listOf(1.0f, 0.78f, 0.58f)
                        var created = false

                        for (attempt in scaleAttempts) {
                            coroutineContext.ensureActive()
                            var targetW = max(360, (LONG_IMAGE_TARGET_WIDTH_PX * attempt).roundToInt())
                            var pageHeights = pageRatios.map { (pw, ph) ->
                                max(1, (targetW.toFloat() * ph.toFloat() / pw.toFloat()).roundToInt())
                            }
                            var totalH = pageHeights.sum() + dividerCount * LONG_IMAGE_DIVIDER_PX

                            // Cap height
                            if (totalH > MAX_LONG_IMAGE_HEIGHT_PX) {
                                val hScale = (MAX_LONG_IMAGE_HEIGHT_PX - dividerCount * LONG_IMAGE_DIVIDER_PX)
                                    .coerceAtLeast(600).toFloat() / max(1, pageHeights.sum()).toFloat()
                                targetW = max(320, (targetW * hScale).roundToInt())
                                pageHeights = pageRatios.map { (pw, ph) ->
                                    max(1, (targetW.toFloat() * ph.toFloat() / pw.toFloat()).roundToInt())
                                }
                                totalH = pageHeights.sum() + dividerCount * LONG_IMAGE_DIVIDER_PX
                            }

                            // Cap total pixel area for OOM safety
                            val area = targetW.toLong() * totalH.toLong()
                            if (area > MAX_LONG_IMAGE_TOTAL_PIXELS) {
                                val aScale = sqrt(MAX_LONG_IMAGE_TOTAL_PIXELS.toDouble() / area.toDouble())
                                targetW = max(320, (targetW * aScale).roundToInt())
                                pageHeights = pageRatios.map { (pw, ph) ->
                                    max(1, (targetW.toFloat() * ph.toFloat() / pw.toFloat()).roundToInt())
                                }
                                totalH = pageHeights.sum() + dividerCount * LONG_IMAGE_DIVIDER_PX
                            }

                            try {
                                val combined = Bitmap.createBitmap(targetW, max(1, totalH), Bitmap.Config.RGB_565)
                                stitchedBitmap = combined
                                val canvas = Canvas(combined)
                                canvas.drawColor(Color.WHITE)
                                val dividerPaint = Paint().apply {
                                    color = Color.rgb(228, 234, 230)
                                    style = Paint.Style.FILL
                                }

                                var cursorY = 0
                                pageIndices.forEachIndexed { step, pageIdx ->
                                    coroutineContext.ensureActive()
                                    onProgress(step + 1, pageIndices.size)
                                    val ph = pageHeights[step]

                                    val pageBmp = Bitmap.createBitmap(targetW, ph, Bitmap.Config.ARGB_8888)
                                    try {
                                        Canvas(pageBmp).drawColor(Color.WHITE)
                                        renderer.openPage(pageIdx).use { page ->
                                            page.render(pageBmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                        }
                                        canvas.drawBitmap(pageBmp, 0f, cursorY.toFloat(), null)
                                    } finally {
                                        if (!pageBmp.isRecycled) pageBmp.recycle()
                                    }
                                    cursorY += ph
                                    if (step < pageIndices.lastIndex) {
                                        canvas.drawRect(
                                            0f,
                                            cursorY.toFloat(),
                                            targetW.toFloat(),
                                            (cursorY + LONG_IMAGE_DIVIDER_PX).toFloat(),
                                            dividerPaint,
                                        )
                                        cursorY += LONG_IMAGE_DIVIDER_PX
                                    }
                                }
                                created = true
                                break
                            } catch (_: OutOfMemoryError) {
                                stitchedBitmap?.recycle()
                                stitchedBitmap = null
                                System.gc()
                            }
                        }

                        if (!created || stitchedBitmap == null) {
                            return@withContext LongImageOutcome.Failure(Stage3cFailureReason.OUT_OF_MEMORY)
                        }

                        FileOutputStream(tempOut).use { fos ->
                            val compressFormat = when (format) {
                                PdfImageFormat.JPG -> Bitmap.CompressFormat.JPEG
                                PdfImageFormat.PNG -> Bitmap.CompressFormat.PNG
                            }
                            val quality = if (format == PdfImageFormat.JPG) 88 else 100
                            val ok = stitchedBitmap!!.compress(compressFormat, quality, fos)
                            fos.flush()
                            if (!ok) throw IOException("Could not encode long image")
                        }

                        val finalOut = createUniqueOutputFile(outputBaseName, format.extension)
                        if (!moveOrCopyToOutput(tempOut, finalOut)) {
                            return@withContext LongImageOutcome.Failure(Stage3cFailureReason.SAVE_FAILED)
                        }
                        LongImageOutcome.Success(savedFile = finalOut, stitchedPages = pageIndices.size)
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: SecurityException) {
            LongImageOutcome.Failure(Stage3cFailureReason.PASSWORD_PROTECTED)
        } catch (_: OutOfMemoryError) {
            LongImageOutcome.Failure(Stage3cFailureReason.OUT_OF_MEMORY)
        } catch (_: IOException) {
            LongImageOutcome.Failure(
                if (!hasEnoughStorage()) Stage3cFailureReason.LOW_STORAGE else Stage3cFailureReason.SAVE_FAILED,
            )
        } catch (_: Exception) {
            LongImageOutcome.Failure(Stage3cFailureReason.CORRUPTED_FILE)
        } finally {
            tempOut.delete()
            stitchedBitmap?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    fun createUniqueOutputFile(requestedBaseName: String, extension: String): File {
        val docsDir = SafeFileShareHelper.getDocumentsDir(appContext)
        val cleanBase = sanitizeBaseName(requestedBaseName)
        val cleanExt = extension.lowercase().trimStart('.')
        var candidate = File(docsDir, "$cleanBase.$cleanExt")
        var counter = 1
        while (candidate.exists()) {
            candidate = File(docsDir, "${cleanBase}_$counter.$cleanExt")
            counter++
        }
        return candidate
    }

    fun sanitizeBaseName(raw: String): String {
        val stripped = raw
            .trim()
            .replace(Regex("\\.(pdf|txt|jpg|jpeg|png)$", RegexOption.IGNORE_CASE), "")
        val cleaned = stripped.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim('_', '.')
        return cleaned.ifBlank { "SmartDoc_${System.currentTimeMillis()}" }
    }

    private fun hasValidPdfHeader(file: File): Boolean {
        val headerBytes = ByteArray(1024)
        val read = runCatching {
            FileInputStream(file).use { it.read(headerBytes) }
        }.getOrDefault(-1)
        if (read < 5) return false
        val header = String(headerBytes, 0, read, Charsets.ISO_8859_1)
        return header.contains("%PDF-")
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
