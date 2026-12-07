package com.example.convert

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.example.core.SafeFileShareHelper
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.text.PDFTextStripper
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
 * Local-first, background-safe PDF conversion and compression engine for Stage 3b:
 * - Compress PDF (High / Balanced / Low with honest size comparison)
 * - PDF to Image (JPG / PNG, all or selected pages, OOM-safe downscaling)
 * - PDF to TXT (direct text-layer extraction + scanned-PDF detection)
 * - Text to PDF (delegated to TextToPdfRenderer with Devanagari/Hindi shaping)
 */
class PdfConvertEngine(private val appContext: Context) {

    companion object {
        private const val MIN_REQUIRED_FREE_BYTES = 8L * 1024L * 1024L
        private const val MAX_TXT_IMPORT_BYTES = 4L * 1024L * 1024L
        private const val MAX_RENDER_PIXEL_AREA = 4_200_000L
        private const val MAX_DECODE_IMAGE_PIXELS = 25_000_000L
        private const val RASTER_FALLBACK_MIN_ORIGINAL_BYTES = 60L * 1024L
        private val pdfBoxInitialized = AtomicBoolean(false)

        fun computeCompressionStats(
            originalBytes: Long,
            compressedBytes: Long,
            imagesOptimizedCount: Int = 0,
        ): CompressionStats {
            val safeOrig = max(1L, originalBytes)
            val safeComp = max(0L, compressedBytes)
            val savedBytes = (safeOrig - safeComp).coerceAtLeast(0L)
            val wasReduced = safeComp > 0L && safeComp < safeOrig
            val savedPercent = if (wasReduced) {
                ((savedBytes.toDouble() * 100.0) / safeOrig.toDouble())
                    .roundToInt()
                    .coerceIn(1, 99)
            } else {
                0
            }
            return CompressionStats(
                originalBytes = safeOrig,
                compressedBytes = safeComp,
                savedBytes = savedBytes,
                savedPercent = savedPercent,
                wasReduced = wasReduced,
                imagesOptimizedCount = imagesOptimizedCount,
            )
        }

        fun countMeaningfulCharacters(text: String): Int {
            var count = 0
            for (ch in text) {
                if (Character.isLetterOrDigit(ch)) {
                    count++
                }
            }
            return count
        }
    }

    private val workDir: File
        get() = File(appContext.cacheDir, "convert_work").apply { mkdirs() }

    private val rendererMutex = Mutex()
    private val textToPdfRenderer = TextToPdfRenderer(appContext)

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

    suspend fun compressPdf(
        sourceFile: File,
        level: CompressionLevel,
        outputBaseName: String,
        onProgress: (Int, Int) -> Unit,
    ): CompressOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (!sourceFile.exists() || !sourceFile.isFile || sourceFile.length() <= 0L) {
            return@withContext CompressOutcome.Failure(ConvertFailureReason.READ_FAILED)
        }
        if (!hasValidPdfHeader(sourceFile)) {
            return@withContext CompressOutcome.Failure(ConvertFailureReason.CORRUPTED_FILE)
        }
        val originalSize = sourceFile.length()
        if (!hasEnoughStorage(originalSize * 2L + MIN_REQUIRED_FREE_BYTES)) {
            return@withContext CompressOutcome.Failure(ConvertFailureReason.LOW_STORAGE)
        }

        val passATemp = File(workDir, "compress_a_${UUID.randomUUID()}.pdf")
        val passBTemp = File(workDir, "compress_b_${UUID.randomUUID()}.pdf")

        try {
            var totalPages: Int
            var imagesOptimized = 0

            // Pass 1: Vector & text-layer preserving XObject image re-compression + metadata trim
            PDDocument.load(sourceFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                if (doc.isEncrypted) {
                    return@withContext CompressOutcome.Failure(ConvertFailureReason.PASSWORD_PROTECTED)
                }
                totalPages = doc.numberOfPages
                if (totalPages <= 0) {
                    return@withContext CompressOutcome.Failure(ConvertFailureReason.CORRUPTED_FILE)
                }
                val visitedForms = IdentityHashMap<COSBase, Boolean>()
                val optimizedStreams = IdentityHashMap<COSBase, PDImageXObject>()

                for (pageIndex in 0 until totalPages) {
                    coroutineContext.ensureActive()
                    onProgress(pageIndex + 1, totalPages)
                    val page = doc.getPage(pageIndex)
                    // Strip embedded page thumbnail if present
                    page.cosObject.removeItem(COSName.THUMB)
                    val resources = page.resources
                    if (resources != null) {
                        imagesOptimized += optimizeResourcesImages(
                            doc = doc,
                            resources = resources,
                            level = level,
                            visitedForms = visitedForms,
                            optimizedStreams = optimizedStreams,
                        )
                    }
                }
                // Strip heavy XMP metadata stream if present
                doc.documentCatalog?.metadata = null
                doc.save(passATemp)
            }

            var bestTemp = passATemp
            var bestSize = if (passATemp.exists()) passATemp.length() else Long.MAX_VALUE

            // Pass 2: For High/Balanced on larger PDFs where Pass 1 achieved < 5% reduction,
            // try safe downscaled JPEG page rasterization and pick whichever candidate is smaller.
            val pass1SavedRatio = if (bestSize < originalSize) {
                (originalSize - bestSize).toDouble() / originalSize.toDouble()
            } else {
                0.0
            }
            if (
                level != CompressionLevel.LOW &&
                originalSize >= RASTER_FALLBACK_MIN_ORIGINAL_BYTES &&
                pass1SavedRatio < 0.05
            ) {
                val rasterOk = tryRasterCompressPass(
                    sourceFile = sourceFile,
                    targetTemp = passBTemp,
                    level = level,
                    onProgress = onProgress,
                )
                if (rasterOk && passBTemp.exists() && passBTemp.length() in 1L until bestSize) {
                    bestTemp = passBTemp
                    bestSize = passBTemp.length()
                }
            }

            if (!bestTemp.exists() || bestSize <= 0L) {
                return@withContext CompressOutcome.Failure(ConvertFailureReason.SAVE_FAILED)
            }

            val stats = computeCompressionStats(
                originalBytes = originalSize,
                compressedBytes = bestSize,
                imagesOptimizedCount = imagesOptimized,
            )

            if (!stats.wasReduced) {
                return@withContext CompressOutcome.NotReducible(stats = stats)
            }

            val finalOut = createUniqueOutputFile(outputBaseName, "pdf")
            if (!moveOrCopyToOutput(bestTemp, finalOut)) {
                return@withContext CompressOutcome.Failure(ConvertFailureReason.SAVE_FAILED)
            }
            CompressOutcome.Reduced(
                savedFile = finalOut,
                stats = computeCompressionStats(
                    originalBytes = originalSize,
                    compressedBytes = finalOut.length(),
                    imagesOptimizedCount = imagesOptimized,
                ),
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: InvalidPasswordException) {
            CompressOutcome.Failure(ConvertFailureReason.PASSWORD_PROTECTED)
        } catch (_: OutOfMemoryError) {
            CompressOutcome.Failure(ConvertFailureReason.OUT_OF_MEMORY)
        } catch (_: IOException) {
            CompressOutcome.Failure(
                if (!hasEnoughStorage()) ConvertFailureReason.LOW_STORAGE else ConvertFailureReason.SAVE_FAILED,
            )
        } catch (_: Exception) {
            CompressOutcome.Failure(ConvertFailureReason.CORRUPTED_FILE)
        } finally {
            passATemp.delete()
            passBTemp.delete()
        }
    }

    /**
     * Reusable compression helper for PDF Editor Export tab.
     * Runs the exact same Pass 1 (image XObject optimization) + Pass 2 (safe raster fallback)
     * and writes the smaller result into [destFile]. Returns true if [destFile] was written and reduced.
     */
    suspend fun compressToTempFile(
        sourceFile: File,
        destFile: File,
        level: CompressionLevel,
        onProgress: (Int, Int) -> Unit,
    ): Boolean = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (!sourceFile.exists() || !hasValidPdfHeader(sourceFile)) return@withContext false
        val originalSize = sourceFile.length()
        if (!hasEnoughStorage(originalSize * 2L + MIN_REQUIRED_FREE_BYTES)) return@withContext false

        val passATemp = File(workDir, "ed_cmp_a_${UUID.randomUUID()}.pdf")
        val passBTemp = File(workDir, "ed_cmp_b_${UUID.randomUUID()}.pdf")
        try {
            PDDocument.load(sourceFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                if (doc.isEncrypted || doc.numberOfPages <= 0) return@withContext false
                val totalPages = doc.numberOfPages
                val visitedForms = IdentityHashMap<COSBase, Boolean>()
                val optimizedStreams = IdentityHashMap<COSBase, PDImageXObject>()
                for (pageIndex in 0 until totalPages) {
                    coroutineContext.ensureActive()
                    onProgress(pageIndex + 1, totalPages)
                    val page = doc.getPage(pageIndex)
                    page.cosObject.removeItem(COSName.THUMB)
                    val resources = page.resources
                    if (resources != null) {
                        optimizeResourcesImages(
                            doc = doc,
                            resources = resources,
                            level = level,
                            visitedForms = visitedForms,
                            optimizedStreams = optimizedStreams,
                        )
                    }
                }
                doc.documentCatalog?.metadata = null
                doc.save(passATemp)
            }

            var bestTemp = passATemp
            var bestSize = if (passATemp.exists()) passATemp.length() else Long.MAX_VALUE
            val pass1SavedRatio = if (bestSize < originalSize) {
                (originalSize - bestSize).toDouble() / originalSize.toDouble()
            } else {
                0.0
            }
            if (
                level != CompressionLevel.LOW &&
                originalSize >= RASTER_FALLBACK_MIN_ORIGINAL_BYTES &&
                pass1SavedRatio < 0.05
            ) {
                val rasterOk = tryRasterCompressPass(
                    sourceFile = sourceFile,
                    targetTemp = passBTemp,
                    level = level,
                    onProgress = onProgress,
                )
                if (rasterOk && passBTemp.exists() && passBTemp.length() in 1L until bestSize) {
                    bestTemp = passBTemp
                    bestSize = passBTemp.length()
                }
            }

            if (bestTemp.exists() && bestSize in 1L until originalSize) {
                destFile.delete()
                moveOrCopyToOutput(bestTemp, destFile)
            } else {
                false
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: OutOfMemoryError) {
            System.gc()
            false
        } catch (_: Exception) {
            false
        } finally {
            passATemp.delete()
            passBTemp.delete()
        }
    }

    suspend fun saveUnreducedCopy(
        sourceFile: File,
        outputBaseName: String,
    ): File? = withContext(Dispatchers.IO) {
        if (!sourceFile.exists() || !hasEnoughStorage(sourceFile.length() + MIN_REQUIRED_FREE_BYTES)) {
            return@withContext null
        }
        val dest = createUniqueOutputFile(outputBaseName, "pdf")
        val ok = runCatching {
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output, bufferSize = 128 * 1024)
                    output.flush()
                }
            }
            dest.exists() && dest.length() > 0L
        }.getOrDefault(false)
        if (ok) dest else {
            dest.delete()
            null
        }
    }

    private suspend fun optimizeResourcesImages(
        doc: PDDocument,
        resources: PDResources,
        level: CompressionLevel,
        visitedForms: IdentityHashMap<COSBase, Boolean>,
        optimizedStreams: IdentityHashMap<COSBase, PDImageXObject>,
    ): Int {
        var replacedCount = 0
        val names = runCatching { resources.xObjectNames.toList() }.getOrDefault(emptyList())
        for (name in names) {
            coroutineContext.ensureActive()
            val xObject = runCatching { resources.getXObject(name) }.getOrNull() ?: continue
            when (xObject) {
                is PDFormXObject -> {
                    val key = xObject.cosObject
                    if (visitedForms.put(key, true) == null) {
                        val formResources = xObject.resources
                        if (formResources != null) {
                            replacedCount += optimizeResourcesImages(
                                doc = doc,
                                resources = formResources,
                                level = level,
                                visitedForms = visitedForms,
                                optimizedStreams = optimizedStreams,
                            )
                        }
                    }
                }
                is PDImageXObject -> {
                    // Skip image masks / stencil images to avoid visual artifacts
                    if (xObject.isStencil) continue
                    val streamKey = xObject.cosObject
                    val cached = optimizedStreams[streamKey]
                    if (cached != null) {
                        resources.put(name, cached)
                        continue
                    }
                    val oldLength = xObject.cosObject.length
                    val pixelCount = xObject.width.toLong() * xObject.height.toLong()
                    if (xObject.width <= 32 || xObject.height <= 32 || pixelCount > MAX_DECODE_IMAGE_PIXELS) {
                        continue
                    }
                    val replacement = recompressImageXObject(doc, xObject, level, oldLength)
                    if (replacement != null) {
                        resources.put(name, replacement)
                        optimizedStreams[streamKey] = replacement
                        replacedCount++
                    }
                }
            }
        }
        return replacedCount
    }

    private fun recompressImageXObject(
        doc: PDDocument,
        source: PDImageXObject,
        level: CompressionLevel,
        oldStreamLength: Long,
    ): PDImageXObject? {
        var rawBitmap: Bitmap? = null
        var preparedBitmap: Bitmap? = null
        return try {
            rawBitmap = source.image ?: return null
            val srcW = rawBitmap.width
            val srcH = rawBitmap.height
            if (srcW <= 0 || srcH <= 0) return null

            val maxSide = max(srcW, srcH)
            val targetScale = if (maxSide > level.maxImageDimPx) {
                level.maxImageDimPx.toFloat() / maxSide.toFloat()
            } else {
                1f
            }
            val dstW = max(1, (srcW * targetScale).roundToInt())
            val dstH = max(1, (srcH * targetScale).roundToInt())

            preparedBitmap = if (targetScale < 1f || rawBitmap.hasAlpha()) {
                val out = Bitmap.createBitmap(dstW, dstH, Bitmap.Config.RGB_565)
                val canvas = Canvas(out)
                canvas.drawColor(Color.WHITE)
                val scaled = if (targetScale < 1f) {
                    Bitmap.createScaledBitmap(rawBitmap, dstW, dstH, true)
                } else {
                    rawBitmap
                }
                canvas.drawBitmap(scaled, 0f, 0f, null)
                if (scaled !== rawBitmap) scaled.recycle()
                out
            } else {
                rawBitmap
            }

            val candidate = JPEGFactory.createFromImage(doc, preparedBitmap, level.jpegQuality)
            if (oldStreamLength <= 0L || candidate.cosObject.length < oldStreamLength) {
                candidate
            } else {
                null
            }
        } catch (_: OutOfMemoryError) {
            System.gc()
            null
        } catch (_: Exception) {
            null
        } finally {
            if (preparedBitmap != null && preparedBitmap !== rawBitmap && !preparedBitmap.isRecycled) {
                preparedBitmap.recycle()
            }
            if (rawBitmap != null && !rawBitmap.isRecycled) {
                rawBitmap.recycle()
            }
        }
    }

    private suspend fun tryRasterCompressPass(
        sourceFile: File,
        targetTemp: File,
        level: CompressionLevel,
        onProgress: (Int, Int) -> Unit,
    ): Boolean {
        return try {
            rendererMutex.withLock {
                ParcelFileDescriptor.open(sourceFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val pageCount = renderer.pageCount
                        if (pageCount <= 0) return false
                        PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { destDoc ->
                            for (index in 0 until pageCount) {
                                coroutineContext.ensureActive()
                                onProgress(index + 1, pageCount)
                                val (pageW, pageH, bitmap) = renderPageWithOomFallback(
                                    renderer = renderer,
                                    pageIndex = index,
                                    maxDimPx = level.rasterMaxDimPx,
                                ) ?: return false
                                try {
                                    val pdPage = PDPage(PDRectangle(pageW.toFloat(), pageH.toFloat()))
                                    destDoc.addPage(pdPage)
                                    val pdImg = JPEGFactory.createFromImage(
                                        destDoc,
                                        bitmap,
                                        level.rasterJpegQuality,
                                    )
                                    PDPageContentStream(destDoc, pdPage).use { cs ->
                                        cs.drawImage(pdImg, 0f, 0f, pageW.toFloat(), pageH.toFloat())
                                    }
                                } finally {
                                    if (!bitmap.isRecycled) bitmap.recycle()
                                }
                            }
                            destDoc.save(targetTemp)
                        }
                    }
                }
            }
            targetTemp.exists() && targetTemp.length() > 0L
        } catch (ce: CancellationException) {
            targetTemp.delete()
            throw ce
        } catch (_: Throwable) {
            targetTemp.delete()
            false
        }
    }

    suspend fun exportPdfPagesToImages(
        sourceFile: File,
        pageIndices: List<Int>,
        format: PdfImageFormat,
        quality: PdfImageQuality,
        outputBaseName: String,
        onProgress: (Int, Int) -> Unit,
    ): PdfToImagesOutcome = withContext(Dispatchers.IO) {
        if (!sourceFile.exists() || !sourceFile.isFile || sourceFile.length() <= 0L) {
            return@withContext PdfToImagesOutcome.Failure(ConvertFailureReason.READ_FAILED)
        }
        if (pageIndices.isEmpty()) {
            return@withContext PdfToImagesOutcome.Failure(ConvertFailureReason.EMPTY_INPUT)
        }
        if (!hasValidPdfHeader(sourceFile)) {
            return@withContext PdfToImagesOutcome.Failure(ConvertFailureReason.CORRUPTED_FILE)
        }
        if (!hasEnoughStorage(MIN_REQUIRED_FREE_BYTES + pageIndices.size * 512L * 1024L)) {
            return@withContext PdfToImagesOutcome.Failure(ConvertFailureReason.LOW_STORAGE)
        }

        val createdFiles = mutableListOf<File>()
        val cleanBase = sanitizeBaseName(outputBaseName)

        try {
            rendererMutex.withLock {
                ParcelFileDescriptor.open(sourceFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val totalDocPages = renderer.pageCount
                        if (totalDocPages <= 0) {
                            return@withContext PdfToImagesOutcome.Failure(ConvertFailureReason.CORRUPTED_FILE)
                        }
                        val validIndices = pageIndices.filter { it in 0 until totalDocPages }.distinct()
                        if (validIndices.isEmpty()) {
                            return@withContext PdfToImagesOutcome.Failure(ConvertFailureReason.EMPTY_INPUT)
                        }

                        validIndices.forEachIndexed { stepIdx, pageIdx ->
                            coroutineContext.ensureActive()
                            onProgress(stepIdx + 1, validIndices.size)

                            val rendered = renderPageWithOomFallback(
                                renderer = renderer,
                                pageIndex = pageIdx,
                                maxDimPx = quality.maxDimensionPx,
                            ) ?: return@withContext PdfToImagesOutcome.Failure(ConvertFailureReason.OUT_OF_MEMORY)

                            val bitmap = rendered.third
                            val outFile = createUniqueOutputFile(
                                requestedBaseName = "${cleanBase}_page_${pageIdx + 1}",
                                extension = format.extension,
                            )
                            val tempOut = File(workDir, "img_tmp_${UUID.randomUUID()}.${format.extension}")
                            try {
                                val compressFormat = when (format) {
                                    PdfImageFormat.JPG -> Bitmap.CompressFormat.JPEG
                                    PdfImageFormat.PNG -> Bitmap.CompressFormat.PNG
                                }
                                val compressQuality = when (format) {
                                    PdfImageFormat.JPG -> quality.jpegQualityPercent
                                    PdfImageFormat.PNG -> 100
                                }
                                FileOutputStream(tempOut).use { fos ->
                                    val compressed = bitmap.compress(compressFormat, compressQuality, fos)
                                    fos.flush()
                                    if (!compressed) throw IOException("Bitmap compress failed")
                                }
                                if (!moveOrCopyToOutput(tempOut, outFile)) {
                                    throw IOException("Could not save output image")
                                }
                                createdFiles.add(outFile)
                            } finally {
                                tempOut.delete()
                                if (!bitmap.isRecycled) bitmap.recycle()
                            }
                        }
                    }
                }
            }
            if (createdFiles.isEmpty()) {
                PdfToImagesOutcome.Failure(ConvertFailureReason.SAVE_FAILED)
            } else {
                PdfToImagesOutcome.Success(createdFiles)
            }
        } catch (ce: CancellationException) {
            createdFiles.forEach { it.delete() }
            throw ce
        } catch (_: SecurityException) {
            createdFiles.forEach { it.delete() }
            PdfToImagesOutcome.Failure(ConvertFailureReason.PASSWORD_PROTECTED)
        } catch (_: OutOfMemoryError) {
            createdFiles.forEach { it.delete() }
            PdfToImagesOutcome.Failure(ConvertFailureReason.OUT_OF_MEMORY)
        } catch (_: IOException) {
            createdFiles.forEach { it.delete() }
            PdfToImagesOutcome.Failure(
                if (!hasEnoughStorage()) ConvertFailureReason.LOW_STORAGE else ConvertFailureReason.SAVE_FAILED,
            )
        } catch (_: Exception) {
            createdFiles.forEach { it.delete() }
            PdfToImagesOutcome.Failure(ConvertFailureReason.CORRUPTED_FILE)
        }
    }

    private fun renderPageWithOomFallback(
        renderer: PdfRenderer,
        pageIndex: Int,
        maxDimPx: Int,
    ): Triple<Int, Int, Bitmap>? {
        return renderer.openPage(pageIndex).use { page ->
            val pageW = max(1, page.width)
            val pageH = max(1, page.height)
            val scaleAttempts = listOf(1.0f, 0.7f, 0.45f)

            for (attemptFactor in scaleAttempts) {
                var bmp: Bitmap? = null
                try {
                    val requestedMax = max(320, (maxDimPx * attemptFactor).roundToInt())
                    val largestSide = max(pageW, pageH).toFloat()
                    var scale = requestedMax.toFloat() / largestSide
                    var outW = max(1, (pageW * scale).roundToInt())
                    var outH = max(1, (pageH * scale).roundToInt())

                    // Enforce pixel area budget to prevent OOM on ultra-tall/wide pages
                    val area = outW.toLong() * outH.toLong()
                    if (area > MAX_RENDER_PIXEL_AREA) {
                        val areaScale = sqrt(MAX_RENDER_PIXEL_AREA.toDouble() / area.toDouble())
                        outW = max(1, (outW * areaScale).roundToInt())
                        outH = max(1, (outH * areaScale).roundToInt())
                    }

                    bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bmp)
                    canvas.drawColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    return@use Triple(pageW, pageH, bmp)
                } catch (_: OutOfMemoryError) {
                    bmp?.recycle()
                    System.gc()
                }
            }
            null
        }
    }

    suspend fun extractTextFromPdf(
        sourceFile: File,
        pageHeaderPrefix: String,
        onProgress: (Int, Int) -> Unit,
    ): PdfToTxtOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (!sourceFile.exists() || !sourceFile.isFile || sourceFile.length() <= 0L) {
            return@withContext PdfToTxtOutcome.Failure(ConvertFailureReason.READ_FAILED)
        }
        if (!hasValidPdfHeader(sourceFile)) {
            return@withContext PdfToTxtOutcome.Failure(ConvertFailureReason.CORRUPTED_FILE)
        }

        try {
            PDDocument.load(sourceFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                if (doc.isEncrypted) {
                    return@withContext PdfToTxtOutcome.Failure(ConvertFailureReason.PASSWORD_PROTECTED)
                }
                val totalPages = doc.numberOfPages
                if (totalPages <= 0) {
                    return@withContext PdfToTxtOutcome.Failure(ConvertFailureReason.CORRUPTED_FILE)
                }

                val stripper = PDFTextStripper().apply {
                    sortByPosition = true
                }
                val pageTexts = ArrayList<String>(totalPages)
                var meaningfulTotal = 0
                var blankPages = 0

                for (pageNum in 1..totalPages) {
                    coroutineContext.ensureActive()
                    onProgress(pageNum, totalPages)
                    stripper.startPage = pageNum
                    stripper.endPage = pageNum
                    val pageRaw = runCatching { stripper.getText(doc) }.getOrDefault("")
                    val cleaned = pageRaw.replace("\r\n", "\n").replace("\r", "\n").trim()
                    val meaningful = countMeaningfulCharacters(cleaned)
                    meaningfulTotal += meaningful
                    if (meaningful < 3) blankPages++
                    pageTexts.add(cleaned)
                }

                if (meaningfulTotal < 5) {
                    return@withContext PdfToTxtOutcome.ScannedNoTextLayer(totalPages = totalPages)
                }

                val combined = buildString {
                    pageTexts.forEachIndexed { index, text ->
                        if (text.isNotBlank()) {
                            if (isNotEmpty()) append("\n\n")
                            if (totalPages > 1) {
                                append("--- $pageHeaderPrefix ${index + 1} ---\n")
                            }
                            append(text)
                        }
                    }
                }.trim()

                PdfToTxtOutcome.Success(
                    pageTexts = pageTexts,
                    combinedText = combined,
                    blankPageCount = blankPages,
                    totalPages = totalPages,
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: InvalidPasswordException) {
            PdfToTxtOutcome.Failure(ConvertFailureReason.PASSWORD_PROTECTED)
        } catch (_: OutOfMemoryError) {
            PdfToTxtOutcome.Failure(ConvertFailureReason.OUT_OF_MEMORY)
        } catch (_: IOException) {
            PdfToTxtOutcome.Failure(ConvertFailureReason.READ_FAILED)
        } catch (_: Exception) {
            PdfToTxtOutcome.Failure(ConvertFailureReason.CORRUPTED_FILE)
        }
    }

    suspend fun saveTxtToMyDocuments(
        text: String,
        outputBaseName: String,
    ): File? = withContext(Dispatchers.IO) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        if (!hasEnoughStorage(bytes.size.toLong() + MIN_REQUIRED_FREE_BYTES)) {
            return@withContext null
        }
        val dest = createUniqueOutputFile(outputBaseName, "txt")
        val ok = runCatching {
            FileOutputStream(dest).use { fos ->
                fos.write(bytes)
                fos.flush()
            }
            dest.exists() && dest.length() > 0L
        }.getOrDefault(false)
        if (ok) dest else {
            dest.delete()
            null
        }
    }

    suspend fun readTxtFromUri(uri: Uri): Pair<String, String>? = withContext(Dispatchers.IO) {
        try {
            var displayName = "notes.txt"
            var reportedSize = -1L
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
                            cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                        }
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            reportedSize = cursor.getLong(sizeIdx)
                        }
                    }
                }
            }
            if (reportedSize > MAX_TXT_IMPORT_BYTES) return@withContext null

            val rawBytes = appContext.contentResolver.openInputStream(uri)?.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(32 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    total += read
                    if (total > MAX_TXT_IMPORT_BYTES) return@withContext null
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            } ?: return@withContext null

            val decoded = decodeUtf8Text(rawBytes)
            displayName to decoded
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun readTxtFromFile(file: File): String? = withContext(Dispatchers.IO) {
        if (!file.exists() || !file.isFile || file.length() > MAX_TXT_IMPORT_BYTES) {
            return@withContext null
        }
        runCatching { decodeUtf8Text(file.readBytes()) }.getOrNull()
    }

    suspend fun createPdfFromText(
        rawText: String,
        fontSize: TextPdfFontSize,
        pageSize: TextPdfPageSize,
        outputBaseName: String,
        onProgress: (Int, Int) -> Unit,
    ): TextToPdfOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        val normalized = rawText.replace("\r\n", "\n").replace("\r", "\n")
        if (normalized.isBlank()) {
            return@withContext TextToPdfOutcome.Failure(ConvertFailureReason.EMPTY_INPUT)
        }
        if (!hasEnoughStorage(MIN_REQUIRED_FREE_BYTES)) {
            return@withContext TextToPdfOutcome.Failure(ConvertFailureReason.LOW_STORAGE)
        }

        val tempOut = File(workDir, "txt2pdf_${UUID.randomUUID()}.pdf")
        val finalOut = createUniqueOutputFile(outputBaseName, "pdf")
        try {
            val pageCount = textToPdfRenderer.renderTextToPdfFile(
                text = normalized,
                fontSize = fontSize,
                pageSize = pageSize,
                targetFile = tempOut,
                onProgress = onProgress,
            )
            if (pageCount <= 0 || !tempOut.exists() || tempOut.length() <= 0L) {
                return@withContext TextToPdfOutcome.Failure(ConvertFailureReason.SAVE_FAILED)
            }
            if (!moveOrCopyToOutput(tempOut, finalOut)) {
                return@withContext TextToPdfOutcome.Failure(ConvertFailureReason.SAVE_FAILED)
            }
            TextToPdfOutcome.Success(savedFile = finalOut, pageCount = pageCount)
        } catch (ce: CancellationException) {
            finalOut.delete()
            throw ce
        } catch (_: OutOfMemoryError) {
            finalOut.delete()
            TextToPdfOutcome.Failure(ConvertFailureReason.OUT_OF_MEMORY)
        } catch (_: IOException) {
            finalOut.delete()
            TextToPdfOutcome.Failure(
                if (!hasEnoughStorage()) ConvertFailureReason.LOW_STORAGE else ConvertFailureReason.SAVE_FAILED,
            )
        } catch (_: Exception) {
            finalOut.delete()
            TextToPdfOutcome.Failure(ConvertFailureReason.SAVE_FAILED)
        } finally {
            tempOut.delete()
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

    private fun decodeUtf8Text(bytes: ByteArray): String {
        val hasUtf8Bom = bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        return if (hasUtf8Bom) {
            String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        } else {
            String(bytes, Charsets.UTF_8)
        }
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

    private fun hasValidPdfHeader(file: File): Boolean {
        val headerBytes = ByteArray(1024)
        val read = runCatching {
            FileInputStream(file).use { it.read(headerBytes) }
        }.getOrDefault(-1)
        if (read < 5) return false
        val header = String(headerBytes, 0, read, Charsets.ISO_8859_1)
        return header.contains("%PDF-")
    }
}
