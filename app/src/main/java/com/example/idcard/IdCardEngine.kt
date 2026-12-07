package com.example.idcard

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.StatFs
import com.example.core.SafeFileShareHelper
import com.example.scanner.ScanFilter
import com.example.scanner.ScanPrepareResult
import com.example.scanner.ScanProcessingEngine
import com.example.scanner.ScanQuad
import com.example.scanner.ScannedPageItem
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.coroutineContext
import kotlin.math.min
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

sealed interface IdCardPdfOutcome {
    data class Success(val savedFile: File) : IdCardPdfOutcome
    data class Failure(val reason: IdCardFailureReason) : IdCardPdfOutcome
}

/**
 * Local-first ID Card processing & A4 single-page PDF export engine.
 * Reuses ScanProcessingEngine for EXIF orientation, 4-corner perspective warp, and
 * Colour / Grayscale / Adaptive B&W filters. Places both Front and Back onto one A4 page.
 */
class IdCardEngine(private val appContext: Context) {

    companion object {
        private const val A4_WIDTH_PT = 595f
        private const val A4_HEIGHT_PT = 842f
        private const val MIN_REQUIRED_FREE_BYTES = 10L * 1024L * 1024L
        private const val EXPORT_CARD_MAX_DIM = 1600
        private const val PREVIEW_A4_WIDTH_PX = 840
        private const val PREVIEW_A4_HEIGHT_PX = 1188
        private val pdfBoxInitialized = AtomicBoolean(false)
    }

    private val scanEngine = ScanProcessingEngine(appContext)

    private val workDir: File
        get() = File(appContext.cacheDir, "id_card_work").apply { mkdirs() }

    private fun ensurePdfBoxInitialized() {
        if (pdfBoxInitialized.compareAndSet(false, true)) {
            PDFBoxResourceLoader.init(appContext)
        }
    }

    fun hasEnoughStorage(minBytes: Long = MIN_REQUIRED_FREE_BYTES): Boolean {
        val docsDir = SafeFileShareHelper.getDocumentsDir(appContext)
        return runCatching {
            StatFs(docsDir.absolutePath).availableBytes >= minBytes &&
                StatFs(workDir.absolutePath).availableBytes >= 4L * 1024L * 1024L
        }.getOrDefault(true)
    }

    fun createCaptureTempFile(side: IdCardSide): File {
        return File(workDir, "idcard_${side.name.lowercase()}_${UUID.randomUUID()}.jpg")
    }

    suspend fun prepareCapturedFile(
        file: File,
        side: IdCardSide,
    ): ScannedPageItem? {
        val res = scanEngine.prepareCapturedFile(
            file = file,
            pageNumber = if (side == IdCardSide.FRONT) 1 else 2,
            runAutoEdgeDetection = true,
            defaultFilter = ScanFilter.COLOUR,
        )
        return (res as? ScanPrepareResult.Success)?.item
    }

    suspend fun importFromGalleryUri(
        uri: Uri,
        side: IdCardSide,
    ): ScannedPageItem? = withContext(Dispatchers.IO) {
        if (!hasEnoughStorage(4L * 1024L * 1024L)) return@withContext null
        val dest = createCaptureTempFile(side)
        val copied = try {
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                    output.flush()
                }
            } ?: return@withContext null
            dest.exists() && dest.length() > 0L
        } catch (_: Exception) {
            dest.delete()
            false
        }
        if (!copied) {
            dest.delete()
            return@withContext null
        }
        val item = prepareCapturedFile(dest, side)
        if (item == null) dest.delete()
        item
    }

    suspend fun renderUncroppedBitmap(item: ScannedPageItem, maxDimPx: Int = 1200): Bitmap? {
        return scanEngine.renderOrientedUncroppedBitmap(item, maxDimPx)
    }

    suspend fun renderProcessedSide(item: ScannedPageItem, maxDimPx: Int = 900): Bitmap? {
        return scanEngine.renderProcessedBitmap(item, maxDimPx)
    }

    suspend fun detectSuggestedQuad(item: ScannedPageItem): ScanQuad? {
        return scanEngine.detectSuggestedQuad(item)
    }

    /**
     * Renders a combined A4 preview bitmap showing Front on the upper half and Back on the lower half.
     */
    suspend fun renderCombinedA4Preview(
        frontItem: ScannedPageItem?,
        backItem: ScannedPageItem?,
    ): Bitmap? = withContext(Dispatchers.Default) {
        if (frontItem == null && backItem == null) return@withContext null
        val frontBmp = frontItem?.let { scanEngine.renderProcessedBitmap(it, 760) }
        val backBmp = backItem?.let { scanEngine.renderProcessedBitmap(it, 760) }

        val out = try {
            Bitmap.createBitmap(PREVIEW_A4_WIDTH_PX, PREVIEW_A4_HEIGHT_PX, Bitmap.Config.ARGB_8888)
        } catch (_: OutOfMemoryError) {
            frontBmp?.recycle()
            backBmp?.recycle()
            System.gc()
            return@withContext null
        }

        try {
            val canvas = Canvas(out)
            canvas.drawColor(Color.WHITE)

            val padX = PREVIEW_A4_WIDTH_PX * 0.12f
            val padY = PREVIEW_A4_HEIGHT_PX * 0.085f
            val gap = PREVIEW_A4_HEIGHT_PX * 0.055f
            val slotW = PREVIEW_A4_WIDTH_PX - padX * 2f
            val slotH = (PREVIEW_A4_HEIGHT_PX - padY * 2f - gap) / 2f

            val topSlot = RectF(padX, padY, padX + slotW, padY + slotH)
            val bottomSlot = RectF(padX, padY + slotH + gap, padX + slotW, padY + slotH * 2f + gap)

            val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f
                color = Color.argb(90, 148, 163, 184)
            }
            val placeholderBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.rgb(248, 250, 252)
            }

            fun drawCardInSlot(bmp: Bitmap?, slot: RectF) {
                if (bmp == null) {
                    canvas.drawRoundRect(slot, 12f, 12f, placeholderBg)
                    canvas.drawRoundRect(slot, 12f, 12f, borderPaint)
                    return
                }
                val scale = min(slot.width() / bmp.width.toFloat(), slot.height() / bmp.height.toFloat())
                val drawW = bmp.width * scale
                val drawH = bmp.height * scale
                val left = slot.centerX() - drawW / 2f
                val top = slot.centerY() - drawH / 2f
                val dst = RectF(left, top, left + drawW, top + drawH)
                canvas.drawBitmap(bmp, null, dst, bmpPaint)
                canvas.drawRect(dst, borderPaint)
            }

            drawCardInSlot(frontBmp, topSlot)
            drawCardInSlot(backBmp, bottomSlot)
            out
        } finally {
            frontBmp?.recycle()
            backBmp?.recycle()
        }
    }

    /**
     * Exports Front and Back ID card scans onto one clean A4 portrait PDF page in My Documents.
     * Never overwrites an existing file.
     */
    suspend fun exportIdCardA4Pdf(
        frontItem: ScannedPageItem,
        backItem: ScannedPageItem,
        outputBaseName: String,
    ): IdCardPdfOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (!hasEnoughStorage()) {
            return@withContext IdCardPdfOutcome.Failure(IdCardFailureReason.LOW_STORAGE)
        }

        val tempOut = File(workDir, "idcard_out_${UUID.randomUUID()}.pdf")
        var frontBmp: Bitmap? = null
        var backBmp: Bitmap? = null

        try {
            coroutineContext.ensureActive()
            frontBmp = scanEngine.renderProcessedBitmap(frontItem, EXPORT_CARD_MAX_DIM)
                ?: return@withContext IdCardPdfOutcome.Failure(IdCardFailureReason.IMAGE_READ_FAILED)

            coroutineContext.ensureActive()
            backBmp = scanEngine.renderProcessedBitmap(backItem, EXPORT_CARD_MAX_DIM)
                ?: return@withContext IdCardPdfOutcome.Failure(IdCardFailureReason.IMAGE_READ_FAILED)

            val frontBytes = compressBitmapToJpeg(frontBmp)
                ?: return@withContext IdCardPdfOutcome.Failure(IdCardFailureReason.SAVE_FAILED)
            val frontW = frontBmp.width.toFloat()
            val frontH = frontBmp.height.toFloat()
            frontBmp.recycle()
            frontBmp = null

            val backBytes = compressBitmapToJpeg(backBmp)
                ?: return@withContext IdCardPdfOutcome.Failure(IdCardFailureReason.SAVE_FAILED)
            val backW = backBmp.width.toFloat()
            val backH = backBmp.height.toFloat()
            backBmp.recycle()
            backBmp = null

            coroutineContext.ensureActive()

            PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                val page = PDPage(PDRectangle(A4_WIDTH_PT, A4_HEIGHT_PT))
                doc.addPage(page)

                val pdFront = PDImageXObject.createFromByteArray(doc, frontBytes, "id_front.jpg")
                val pdBack = PDImageXObject.createFromByteArray(doc, backBytes, "id_back.jpg")

                // Clean symmetric A4 layout: Front centered in top slot, Back centered in bottom slot
                val marginX = 72f
                val marginY = 76f
                val centerGap = 48f
                val slotW = A4_WIDTH_PT - marginX * 2f
                val slotH = (A4_HEIGHT_PT - marginY * 2f - centerGap) / 2f

                val topSlotBottomY = marginY + slotH + centerGap
                val bottomSlotBottomY = marginY

                PDPageContentStream(doc, page).use { cs ->
                    // Solid white A4 page background
                    cs.setNonStrokingColor(1f, 1f, 1f)
                    cs.addRect(0f, 0f, A4_WIDTH_PT, A4_HEIGHT_PT)
                    cs.fill()

                    fun drawFitted(img: PDImageXObject, imgW: Float, imgH: Float, slotBottomY: Float) {
                        val scale = min(slotW / imgW, slotH / imgH)
                        val drawW = imgW * scale
                        val drawH = imgH * scale
                        val drawX = marginX + (slotW - drawW) / 2f
                        val drawY = slotBottomY + (slotH - drawH) / 2f
                        cs.drawImage(img, drawX, drawY, drawW, drawH)

                        // Subtle light border around each ID card
                        cs.setStrokingColor(0.82f, 0.85f, 0.88f)
                        cs.setLineWidth(0.75f)
                        cs.addRect(drawX, drawY, drawW, drawH)
                        cs.stroke()
                    }

                    drawFitted(pdFront, frontW, frontH, topSlotBottomY)
                    drawFitted(pdBack, backW, backH, bottomSlotBottomY)
                }

                doc.save(tempOut)
            }

            val finalFile = createUniqueOutputFile(outputBaseName)
            if (!tempOut.exists() || tempOut.length() <= 0L) {
                return@withContext IdCardPdfOutcome.Failure(IdCardFailureReason.SAVE_FAILED)
            }
            if (!tempOut.renameTo(finalFile)) {
                tempOut.copyTo(finalFile, overwrite = false)
                tempOut.delete()
            }
            if (!finalFile.exists() || finalFile.length() <= 0L) {
                finalFile.delete()
                return@withContext IdCardPdfOutcome.Failure(IdCardFailureReason.SAVE_FAILED)
            }

            IdCardPdfOutcome.Success(finalFile)
        } catch (ce: CancellationException) {
            tempOut.delete()
            throw ce
        } catch (_: OutOfMemoryError) {
            tempOut.delete()
            System.gc()
            IdCardPdfOutcome.Failure(IdCardFailureReason.OUT_OF_MEMORY)
        } catch (_: IOException) {
            tempOut.delete()
            IdCardPdfOutcome.Failure(
                if (!hasEnoughStorage()) IdCardFailureReason.LOW_STORAGE else IdCardFailureReason.SAVE_FAILED,
            )
        } catch (_: Exception) {
            tempOut.delete()
            IdCardPdfOutcome.Failure(IdCardFailureReason.SAVE_FAILED)
        } finally {
            frontBmp?.let { if (!it.isRecycled) it.recycle() }
            backBmp?.let { if (!it.isRecycled) it.recycle() }
            tempOut.delete()
        }
    }

    fun clearSessionWorkBlocking() {
        runCatching { workDir.deleteRecursively() }
    }

    private fun compressBitmapToJpeg(bmp: Bitmap): ByteArray? {
        return ByteArrayOutputStream().use { baos ->
            val ok = bmp.compress(Bitmap.CompressFormat.JPEG, 90, baos)
            if (ok) baos.toByteArray() else null
        }
    }

    private fun createUniqueOutputFile(requestedBaseName: String): File {
        val docsDir = SafeFileShareHelper.getDocumentsDir(appContext)
        val clean = requestedBaseName.trim()
            .replace(Regex("\\.pdf$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .trim('_', '.')
            .ifBlank { "ID_Card" }
        var candidate = File(docsDir, "$clean.pdf")
        var counter = 1
        while (candidate.exists()) {
            candidate = File(docsDir, "${clean}_$counter.pdf")
            counter++
        }
        return candidate
    }
}
