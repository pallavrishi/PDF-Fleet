package com.example.tools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.net.Uri
import android.os.Build
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.core.SafeFileShareHelper
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.util.Matrix
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Local-first PDF stamping engine for Stage 3c:
 * - Watermark (Text & Image, with opacity, color, size, position, all or selected pages)
 * - Page Numbers (6 positions, start number, 5 formats)
 * - Header & Footer (custom text & alignment on all pages)
 *
 * Supports both Latin (crisp PDF vector text) and Devanagari/Hindi (HarfBuzz-shaped transparent
 * bitmap overlay) so Hindi matras and conjuncts render cleanly.
 * Never overwrites the original file.
 */
class PdfStampEngine(private val appContext: Context) {

    companion object {
        private const val MIN_REQUIRED_FREE_BYTES = 8L * 1024L * 1024L
        private const val MAX_WATERMARK_IMG_DIM = 900
        private const val EDGE_MARGIN_PT = 26f
        private val pdfBoxInitialized = AtomicBoolean(false)
    }

    private val workDir: File
        get() = File(appContext.cacheDir, "stage3c_work").apply { mkdirs() }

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

    suspend fun applyWatermark(
        sourceFile: File,
        config: WatermarkConfig,
        outputBaseName: String,
        onProgress: (Int, Int) -> Unit,
    ): PdfStampOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (!isReadablePdf(sourceFile)) {
            return@withContext PdfStampOutcome.Failure(
                if (!sourceFile.exists()) Stage3cFailureReason.READ_FAILED else Stage3cFailureReason.CORRUPTED_FILE,
            )
        }
        if (config.type == WatermarkType.TEXT && config.text.isBlank()) {
            return@withContext PdfStampOutcome.Failure(Stage3cFailureReason.EMPTY_INPUT)
        }
        if (config.type == WatermarkType.IMAGE && config.imageUri == null) {
            return@withContext PdfStampOutcome.Failure(Stage3cFailureReason.EMPTY_INPUT)
        }
        if (!hasEnoughStorage(sourceFile.length() * 2L + MIN_REQUIRED_FREE_BYTES)) {
            return@withContext PdfStampOutcome.Failure(Stage3cFailureReason.LOW_STORAGE)
        }

        val tempOut = File(workDir, "wm_${UUID.randomUUID()}.pdf")
        var decodedWatermarkBitmap: Bitmap? = null

        try {
            if (config.type == WatermarkType.IMAGE) {
                decodedWatermarkBitmap = decodeDownscaledUriBitmap(config.imageUri!!, MAX_WATERMARK_IMG_DIM)
                    ?: return@withContext PdfStampOutcome.Failure(Stage3cFailureReason.READ_FAILED)
            }

            var affectedCount = 0
            PDDocument.load(sourceFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                if (doc.isEncrypted) {
                    return@withContext PdfStampOutcome.Failure(Stage3cFailureReason.PASSWORD_PROTECTED)
                }
                val totalPages = doc.numberOfPages
                if (totalPages <= 0) {
                    return@withContext PdfStampOutcome.Failure(Stage3cFailureReason.CORRUPTED_FILE)
                }

                val targetIndices = if (config.applyToAllPages) {
                    (0 until totalPages).toSet()
                } else {
                    config.selectedPageIndices.filter { it in 0 until totalPages }.toSet()
                }
                if (targetIndices.isEmpty()) {
                    return@withContext PdfStampOutcome.Failure(Stage3cFailureReason.INVALID_PAGE_SELECTION)
                }

                affectedCount = applyWatermarkToDocument(
                    doc = doc,
                    config = config,
                    watermarkBitmap = decodedWatermarkBitmap,
                    onProgress = onProgress,
                )

                doc.save(tempOut)
            }

            val finalOut = createUniqueOutputFile(outputBaseName, "pdf")
            if (!moveOrCopyToOutput(tempOut, finalOut)) {
                return@withContext PdfStampOutcome.Failure(Stage3cFailureReason.SAVE_FAILED)
            }
            PdfStampOutcome.Success(savedFile = finalOut, affectedPages = affectedCount)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: InvalidPasswordException) {
            PdfStampOutcome.Failure(Stage3cFailureReason.PASSWORD_PROTECTED)
        } catch (_: OutOfMemoryError) {
            PdfStampOutcome.Failure(Stage3cFailureReason.OUT_OF_MEMORY)
        } catch (_: IOException) {
            PdfStampOutcome.Failure(
                if (!hasEnoughStorage()) Stage3cFailureReason.LOW_STORAGE else Stage3cFailureReason.SAVE_FAILED,
            )
        } catch (_: Exception) {
            PdfStampOutcome.Failure(Stage3cFailureReason.CORRUPTED_FILE)
        } finally {
            tempOut.delete()
            if (decodedWatermarkBitmap != null && !decodedWatermarkBitmap.isRecycled) {
                decodedWatermarkBitmap.recycle()
            }
        }
    }

    /**
     * Reusable watermark renderer shared between the standalone Watermark tool and the PDF Editor Sign tab.
     */
    suspend fun applyWatermarkToDocument(
        doc: PDDocument,
        config: WatermarkConfig,
        watermarkBitmap: Bitmap?,
        onProgress: (Int, Int) -> Unit,
    ): Int {
        ensurePdfBoxInitialized()
        val totalPages = doc.numberOfPages
        if (totalPages <= 0) return 0

        val targetIndices = if (config.applyToAllPages) {
            (0 until totalPages).toSet()
        } else {
            config.selectedPageIndices.filter { it in 0 until totalPages }.toSet()
        }
        if (targetIndices.isEmpty()) return 0

        val alphaState = PDExtendedGraphicsState().apply {
            nonStrokingAlphaConstant = config.opacity.coerceIn(0.08f, 1.0f)
            strokingAlphaConstant = config.opacity.coerceIn(0.08f, 1.0f)
        }

        val isComplexScript = config.type == WatermarkType.TEXT && needsShapedTextOverlay(config.text)
        val vectorFont: PDFont? = if (config.type == WatermarkType.TEXT && !isComplexScript) {
            loadLatinFont(doc)
        } else {
            null
        }

        var shapedTextImage: PDImageXObject? = null
        var shapedTextWidthPt = 0f
        var shapedTextHeightPt = 0f
        if (config.type == WatermarkType.TEXT && isComplexScript && config.text.isNotBlank()) {
            val bmp = renderShapedTextBitmap(
                text = config.text.trim(),
                fontSizePt = config.fontSizePt,
                argbColor = config.colorPreset.argb,
                bold = true,
            )
            try {
                shapedTextImage = LosslessFactory.createFromImage(doc, bmp)
                shapedTextWidthPt = bmp.width / 3f
                shapedTextHeightPt = bmp.height / 3f
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
        }

        val pdWatermarkImg: PDImageXObject? = watermarkBitmap?.let {
            LosslessFactory.createFromImage(doc, it)
        }

        var affectedCount = 0
        for (pageIndex in 0 until totalPages) {
            coroutineContext.ensureActive()
            onProgress(pageIndex + 1, totalPages)
            if (!targetIndices.contains(pageIndex)) continue

            val page = doc.getPage(pageIndex)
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
                applyVisualRotationTransform(cs, box.lowerLeftX, box.lowerLeftY, box.width, box.height, rotation)
                cs.setGraphicsStateParameters(alphaState)

                when {
                    config.type == WatermarkType.IMAGE && pdWatermarkImg != null -> {
                        drawImageWatermarkOnVisualPage(
                            cs = cs,
                            image = pdWatermarkImg,
                            visualW = visualW,
                            visualH = visualH,
                            scaleFraction = config.imageScale.pageWidthFraction,
                            position = config.position,
                        )
                    }
                    shapedTextImage != null -> {
                        drawShapedImageWatermarkOnVisualPage(
                            cs = cs,
                            image = shapedTextImage,
                            drawW = shapedTextWidthPt,
                            drawH = shapedTextHeightPt,
                            visualW = visualW,
                            visualH = visualH,
                            position = config.position,
                        )
                    }
                    vectorFont != null && config.text.isNotBlank() -> {
                        drawVectorTextWatermarkOnVisualPage(
                            cs = cs,
                            font = vectorFont,
                            text = sanitizePdfText(config.text.trim()),
                            fontSizePt = config.fontSizePt,
                            argbColor = config.colorPreset.argb,
                            visualW = visualW,
                            visualH = visualH,
                            position = config.position,
                        )
                    }
                }

                cs.restoreGraphicsState()
            }
            affectedCount++
        }
        return affectedCount
    }

    suspend fun applyPageNumbers(
        sourceFile: File,
        config: PageNumberConfig,
        pageWord: String,
        ofWord: String,
        outputBaseName: String,
        onProgress: (Int, Int) -> Unit,
    ): PdfStampOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (!isReadablePdf(sourceFile)) {
            return@withContext PdfStampOutcome.Failure(
                if (!sourceFile.exists()) Stage3cFailureReason.READ_FAILED else Stage3cFailureReason.CORRUPTED_FILE,
            )
        }
        if (!hasEnoughStorage(sourceFile.length() * 2L + MIN_REQUIRED_FREE_BYTES)) {
            return@withContext PdfStampOutcome.Failure(Stage3cFailureReason.LOW_STORAGE)
        }

        val tempOut = File(workDir, "pnum_${UUID.randomUUID()}.pdf")
        try {
            var totalPages = 0
            PDDocument.load(sourceFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                if (doc.isEncrypted) {
                    return@withContext PdfStampOutcome.Failure(Stage3cFailureReason.PASSWORD_PROTECTED)
                }
                if (doc.numberOfPages <= 0) {
                    return@withContext PdfStampOutcome.Failure(Stage3cFailureReason.CORRUPTED_FILE)
                }
                totalPages = applyPageNumbersToDocument(
                    doc = doc,
                    config = config,
                    pageWord = pageWord,
                    ofWord = ofWord,
                    onProgress = onProgress,
                )
                doc.save(tempOut)
            }

            val finalOut = createUniqueOutputFile(outputBaseName, "pdf")
            if (!moveOrCopyToOutput(tempOut, finalOut)) {
                return@withContext PdfStampOutcome.Failure(Stage3cFailureReason.SAVE_FAILED)
            }
            PdfStampOutcome.Success(savedFile = finalOut, affectedPages = totalPages)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: InvalidPasswordException) {
            PdfStampOutcome.Failure(Stage3cFailureReason.PASSWORD_PROTECTED)
        } catch (_: OutOfMemoryError) {
            PdfStampOutcome.Failure(Stage3cFailureReason.OUT_OF_MEMORY)
        } catch (_: IOException) {
            PdfStampOutcome.Failure(
                if (!hasEnoughStorage()) Stage3cFailureReason.LOW_STORAGE else Stage3cFailureReason.SAVE_FAILED,
            )
        } catch (_: Exception) {
            PdfStampOutcome.Failure(Stage3cFailureReason.CORRUPTED_FILE)
        } finally {
            tempOut.delete()
        }
    }

    /**
     * Reusable in-memory Page Numbers applicator for an already-loaded PDDocument
     * (shared by standalone Page Numbers, Batch Process, and PDF Editor Page tab).
     */
    suspend fun applyPageNumbersToDocument(
        doc: PDDocument,
        config: PageNumberConfig,
        pageWord: String,
        ofWord: String,
        onProgress: (Int, Int) -> Unit,
    ): Int {
        ensurePdfBoxInitialized()
        val totalPages = doc.numberOfPages
        if (totalPages <= 0) return 0

        val safeStart = config.startNumber.coerceAtLeast(1)
        val endNumber = safeStart + totalPages - 1
        val usesComplexScript = needsShapedTextOverlay(pageWord) || needsShapedTextOverlay(ofWord)
        val vectorFont = if (!usesComplexScript) loadLatinFont(doc) else null

        for (pageIndex in 0 until totalPages) {
            coroutineContext.ensureActive()
            onProgress(pageIndex + 1, totalPages)

            val pageNum = safeStart + pageIndex
            val label = formatPageNumber(
                format = config.format,
                currentNumber = pageNum,
                totalDisplayNumber = endNumber,
                pageWord = pageWord,
                ofWord = ofWord,
            )

            val page = doc.getPage(pageIndex)
            val box = page.cropBox ?: page.mediaBox
            val rotation = ((page.rotation % 360) + 360) % 360
            val visualW = if (rotation == 90 || rotation == 270) box.height else box.width
            val visualH = if (rotation == 90 || rotation == 270) box.width else box.height

            val isTop = config.position == PageNumberPosition.TOP_LEFT ||
                config.position == PageNumberPosition.TOP_CENTER ||
                config.position == PageNumberPosition.TOP_RIGHT
            val align = when (config.position) {
                PageNumberPosition.TOP_LEFT, PageNumberPosition.BOTTOM_LEFT -> HorizontalAlignmentOption.LEFT
                PageNumberPosition.TOP_CENTER, PageNumberPosition.BOTTOM_CENTER -> HorizontalAlignmentOption.CENTER
                PageNumberPosition.TOP_RIGHT, PageNumberPosition.BOTTOM_RIGHT -> HorizontalAlignmentOption.RIGHT
            }

            PDPageContentStream(
                doc,
                page,
                PDPageContentStream.AppendMode.APPEND,
                true,
                true,
            ).use { cs ->
                cs.saveGraphicsState()
                applyVisualRotationTransform(cs, box.lowerLeftX, box.lowerLeftY, box.width, box.height, rotation)
                drawMarginTextLine(
                    doc = doc,
                    cs = cs,
                    vectorFont = vectorFont,
                    text = label,
                    fontSizePt = config.fontSize.sizePt,
                    argbColor = 0xFF1F2937.toInt(),
                    visualW = visualW,
                    visualH = visualH,
                    isTop = isTop,
                    alignment = align,
                )
                cs.restoreGraphicsState()
            }
        }
        return totalPages
    }

    suspend fun applyHeaderFooter(
        sourceFile: File,
        config: HeaderFooterConfig,
        outputBaseName: String,
        onProgress: (Int, Int) -> Unit,
    ): PdfStampOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (!isReadablePdf(sourceFile)) {
            return@withContext PdfStampOutcome.Failure(
                if (!sourceFile.exists()) Stage3cFailureReason.READ_FAILED else Stage3cFailureReason.CORRUPTED_FILE,
            )
        }
        val header = config.headerText.trim()
        val footer = config.footerText.trim()
        if (header.isEmpty() && footer.isEmpty()) {
            return@withContext PdfStampOutcome.Failure(Stage3cFailureReason.EMPTY_INPUT)
        }
        if (!hasEnoughStorage(sourceFile.length() * 2L + MIN_REQUIRED_FREE_BYTES)) {
            return@withContext PdfStampOutcome.Failure(Stage3cFailureReason.LOW_STORAGE)
        }

        val tempOut = File(workDir, "hf_${UUID.randomUUID()}.pdf")
        try {
            var totalPages = 0
            PDDocument.load(sourceFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                if (doc.isEncrypted) {
                    return@withContext PdfStampOutcome.Failure(Stage3cFailureReason.PASSWORD_PROTECTED)
                }
                if (doc.numberOfPages <= 0) {
                    return@withContext PdfStampOutcome.Failure(Stage3cFailureReason.CORRUPTED_FILE)
                }
                totalPages = applyHeaderFooterToDocument(
                    doc = doc,
                    config = config,
                    onProgress = onProgress,
                )
                doc.save(tempOut)
            }

            val finalOut = createUniqueOutputFile(outputBaseName, "pdf")
            if (!moveOrCopyToOutput(tempOut, finalOut)) {
                return@withContext PdfStampOutcome.Failure(Stage3cFailureReason.SAVE_FAILED)
            }
            PdfStampOutcome.Success(savedFile = finalOut, affectedPages = totalPages)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: InvalidPasswordException) {
            PdfStampOutcome.Failure(Stage3cFailureReason.PASSWORD_PROTECTED)
        } catch (_: OutOfMemoryError) {
            PdfStampOutcome.Failure(Stage3cFailureReason.OUT_OF_MEMORY)
        } catch (_: IOException) {
            PdfStampOutcome.Failure(
                if (!hasEnoughStorage()) Stage3cFailureReason.LOW_STORAGE else Stage3cFailureReason.SAVE_FAILED,
            )
        } catch (_: Exception) {
            PdfStampOutcome.Failure(Stage3cFailureReason.CORRUPTED_FILE)
        } finally {
            tempOut.delete()
        }
    }

    /**
     * Reusable in-memory Header & Footer applicator for an already-loaded PDDocument
     * (shared by standalone Header & Footer and PDF Editor Page tab).
     */
    suspend fun applyHeaderFooterToDocument(
        doc: PDDocument,
        config: HeaderFooterConfig,
        onProgress: (Int, Int) -> Unit,
    ): Int {
        ensurePdfBoxInitialized()
        val header = config.headerText.trim()
        val footer = config.footerText.trim()
        if (header.isEmpty() && footer.isEmpty()) return 0

        val totalPages = doc.numberOfPages
        if (totalPages <= 0) return 0

        val headerComplex = header.isNotEmpty() && needsShapedTextOverlay(header)
        val footerComplex = footer.isNotEmpty() && needsShapedTextOverlay(footer)
        val vectorFont = if (!headerComplex || !footerComplex) loadLatinFont(doc) else null

        val headerImg: Triple<PDImageXObject, Float, Float>? = if (headerComplex) {
            val bmp = renderShapedTextBitmap(header, config.fontSize.sizePt, config.colorPreset.argb, bold = false)
            try {
                Triple(LosslessFactory.createFromImage(doc, bmp), bmp.width / 3f, bmp.height / 3f)
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
        } else null

        val footerImg: Triple<PDImageXObject, Float, Float>? = if (footerComplex) {
            val bmp = renderShapedTextBitmap(footer, config.fontSize.sizePt, config.colorPreset.argb, bold = false)
            try {
                Triple(LosslessFactory.createFromImage(doc, bmp), bmp.width / 3f, bmp.height / 3f)
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
        } else null

        for (pageIndex in 0 until totalPages) {
            coroutineContext.ensureActive()
            onProgress(pageIndex + 1, totalPages)

            val page = doc.getPage(pageIndex)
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
                applyVisualRotationTransform(cs, box.lowerLeftX, box.lowerLeftY, box.width, box.height, rotation)

                if (header.isNotEmpty()) {
                    if (headerImg != null) {
                        drawPreRenderedMarginImage(
                            cs = cs,
                            image = headerImg.first,
                            rawW = headerImg.second,
                            rawH = headerImg.third,
                            visualW = visualW,
                            visualH = visualH,
                            isTop = true,
                            alignment = config.headerAlignment,
                        )
                    } else if (vectorFont != null) {
                        drawMarginTextLine(
                            doc = doc,
                            cs = cs,
                            vectorFont = vectorFont,
                            text = header,
                            fontSizePt = config.fontSize.sizePt,
                            argbColor = config.colorPreset.argb,
                            visualW = visualW,
                            visualH = visualH,
                            isTop = true,
                            alignment = config.headerAlignment,
                        )
                    }
                }

                if (footer.isNotEmpty()) {
                    if (footerImg != null) {
                        drawPreRenderedMarginImage(
                            cs = cs,
                            image = footerImg.first,
                            rawW = footerImg.second,
                            rawH = footerImg.third,
                            visualW = visualW,
                            visualH = visualH,
                            isTop = false,
                            alignment = config.footerAlignment,
                        )
                    } else if (vectorFont != null) {
                        drawMarginTextLine(
                            doc = doc,
                            cs = cs,
                            vectorFont = vectorFont,
                            text = footer,
                            fontSizePt = config.fontSize.sizePt,
                            argbColor = config.colorPreset.argb,
                            visualW = visualW,
                            visualH = visualH,
                            isTop = false,
                            alignment = config.footerAlignment,
                        )
                    }
                }

                cs.restoreGraphicsState()
            }
        }
        return totalPages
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

    private fun drawVectorTextWatermarkOnVisualPage(
        cs: PDPageContentStream,
        font: PDFont,
        text: String,
        fontSizePt: Float,
        argbColor: Int,
        visualW: Float,
        visualH: Float,
        position: WatermarkPosition,
    ) {
        val safeText = text.ifBlank { return }
        val r = Color.red(argbColor) / 255f
        val g = Color.green(argbColor) / 255f
        val b = Color.blue(argbColor) / 255f
        cs.setNonStrokingColor(r, g, b)

        val rawW = runCatching { font.getStringWidth(safeText) / 1000f * fontSizePt }
            .getOrDefault(safeText.length * fontSizePt * 0.55f)
        val maxSpan = if (position == WatermarkPosition.CENTER_DIAGONAL) {
            min(visualW, visualH) * 0.95f
        } else {
            visualW - EDGE_MARGIN_PT * 2f
        }
        val effectiveSize = if (rawW > maxSpan && rawW > 0f) {
            (fontSizePt * (maxSpan / rawW)).coerceAtLeast(10f)
        } else {
            fontSizePt
        }
        val textW = runCatching { font.getStringWidth(safeText) / 1000f * effectiveSize }
            .getOrDefault(safeText.length * effectiveSize * 0.55f)
        val textH = effectiveSize * 0.72f

        fun drawAt(cx: Float, cy: Float, angleRad: Double) {
            cs.beginText()
            cs.setFont(font, effectiveSize)
            val cosA = cos(angleRad).toFloat()
            val sinA = sin(angleRad).toFloat()
            val dx = -textW / 2f
            val dy = -textH / 2f
            val tx = cx + dx * cosA - dy * sinA
            val ty = cy + dx * sinA + dy * cosA
            cs.setTextMatrix(Matrix(cosA, sinA, -sinA, cosA, tx, ty))
            runCatching { cs.showText(safeText) }
            cs.endText()
        }

        when (position) {
            WatermarkPosition.CENTER_DIAGONAL -> drawAt(visualW / 2f, visualH / 2f, PI / 4.0)
            WatermarkPosition.CENTER_HORIZONTAL -> drawAt(visualW / 2f, visualH / 2f, 0.0)
            WatermarkPosition.TOP_LEFT -> drawAt(EDGE_MARGIN_PT + textW / 2f, visualH - EDGE_MARGIN_PT - textH / 2f, 0.0)
            WatermarkPosition.TOP_RIGHT -> drawAt(visualW - EDGE_MARGIN_PT - textW / 2f, visualH - EDGE_MARGIN_PT - textH / 2f, 0.0)
            WatermarkPosition.BOTTOM_LEFT -> drawAt(EDGE_MARGIN_PT + textW / 2f, EDGE_MARGIN_PT + textH / 2f, 0.0)
            WatermarkPosition.BOTTOM_RIGHT -> drawAt(visualW - EDGE_MARGIN_PT - textW / 2f, EDGE_MARGIN_PT + textH / 2f, 0.0)
            WatermarkPosition.TILE -> {
                val stepX = max(textW + 64f, visualW / 3f)
                val stepY = max(effectiveSize * 3.2f, visualH / 4f)
                var y = stepY * 0.5f
                while (y < visualH) {
                    var x = stepX * 0.5f
                    while (x < visualW) {
                        drawAt(x, y, PI / 6.0)
                        x += stepX
                    }
                    y += stepY
                }
            }
        }
    }

    private fun drawShapedImageWatermarkOnVisualPage(
        cs: PDPageContentStream,
        image: PDImageXObject,
        drawW: Float,
        drawH: Float,
        visualW: Float,
        visualH: Float,
        position: WatermarkPosition,
    ) {
        val maxAllowedW = (visualW - EDGE_MARGIN_PT * 2f).coerceAtLeast(60f)
        val scale = if (drawW > maxAllowedW) maxAllowedW / drawW else 1f
        val w = drawW * scale
        val h = drawH * scale

        fun drawRotatedAt(cx: Float, cy: Float, angleRad: Double) {
            cs.saveGraphicsState()
            cs.transform(Matrix.getTranslateInstance(cx, cy))
            if (angleRad != 0.0) {
                cs.transform(Matrix.getRotateInstance(angleRad, 0f, 0f))
            }
            cs.drawImage(image, -w / 2f, -h / 2f, w, h)
            cs.restoreGraphicsState()
        }

        when (position) {
            WatermarkPosition.CENTER_DIAGONAL -> drawRotatedAt(visualW / 2f, visualH / 2f, PI / 4.0)
            WatermarkPosition.CENTER_HORIZONTAL -> drawRotatedAt(visualW / 2f, visualH / 2f, 0.0)
            WatermarkPosition.TOP_LEFT -> drawRotatedAt(EDGE_MARGIN_PT + w / 2f, visualH - EDGE_MARGIN_PT - h / 2f, 0.0)
            WatermarkPosition.TOP_RIGHT -> drawRotatedAt(visualW - EDGE_MARGIN_PT - w / 2f, visualH - EDGE_MARGIN_PT - h / 2f, 0.0)
            WatermarkPosition.BOTTOM_LEFT -> drawRotatedAt(EDGE_MARGIN_PT + w / 2f, EDGE_MARGIN_PT + h / 2f, 0.0)
            WatermarkPosition.BOTTOM_RIGHT -> drawRotatedAt(visualW - EDGE_MARGIN_PT - w / 2f, EDGE_MARGIN_PT + h / 2f, 0.0)
            WatermarkPosition.TILE -> {
                val stepX = max(w + 56f, visualW / 3f)
                val stepY = max(h + 72f, visualH / 4f)
                var y = stepY * 0.5f
                while (y < visualH) {
                    var x = stepX * 0.5f
                    while (x < visualW) {
                        drawRotatedAt(x, y, PI / 6.0)
                        x += stepX
                    }
                    y += stepY
                }
            }
        }
    }

    private fun drawImageWatermarkOnVisualPage(
        cs: PDPageContentStream,
        image: PDImageXObject,
        visualW: Float,
        visualH: Float,
        scaleFraction: Float,
        position: WatermarkPosition,
    ) {
        val aspect = if (image.height > 0) image.width.toFloat() / image.height.toFloat() else 1f
        var w = visualW * scaleFraction
        var h = w / aspect
        val maxH = visualH * 0.6f
        if (h > maxH) {
            h = maxH
            w = h * aspect
        }
        drawShapedImageWatermarkOnVisualPage(
            cs = cs,
            image = image,
            drawW = w,
            drawH = h,
            visualW = visualW,
            visualH = visualH,
            position = position,
        )
    }

    private fun drawMarginTextLine(
        doc: PDDocument,
        cs: PDPageContentStream,
        vectorFont: PDFont?,
        text: String,
        fontSizePt: Float,
        argbColor: Int,
        visualW: Float,
        visualH: Float,
        isTop: Boolean,
        alignment: HorizontalAlignmentOption,
    ) {
        if (needsShapedTextOverlay(text) || vectorFont == null) {
            val bmp = renderShapedTextBitmap(text, fontSizePt, argbColor, bold = false)
            try {
                val img = LosslessFactory.createFromImage(doc, bmp)
                drawPreRenderedMarginImage(
                    cs = cs,
                    image = img,
                    rawW = bmp.width / 3f,
                    rawH = bmp.height / 3f,
                    visualW = visualW,
                    visualH = visualH,
                    isTop = isTop,
                    alignment = alignment,
                )
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
            return
        }

        val safeText = sanitizePdfText(text)
        val r = Color.red(argbColor) / 255f
        val g = Color.green(argbColor) / 255f
        val b = Color.blue(argbColor) / 255f
        cs.setNonStrokingColor(r, g, b)

        val maxW = (visualW - EDGE_MARGIN_PT * 2f).coerceAtLeast(40f)
        val rawW = runCatching { vectorFont.getStringWidth(safeText) / 1000f * fontSizePt }
            .getOrDefault(safeText.length * fontSizePt * 0.55f)
        val effectiveSize = if (rawW > maxW && rawW > 0f) {
            (fontSizePt * (maxW / rawW)).coerceAtLeast(7f)
        } else {
            fontSizePt
        }
        val textW = runCatching { vectorFont.getStringWidth(safeText) / 1000f * effectiveSize }
            .getOrDefault(safeText.length * effectiveSize * 0.55f)

        val x = when (alignment) {
            HorizontalAlignmentOption.LEFT -> EDGE_MARGIN_PT
            HorizontalAlignmentOption.CENTER -> (visualW - textW) / 2f
            HorizontalAlignmentOption.RIGHT -> (visualW - EDGE_MARGIN_PT - textW).coerceAtLeast(EDGE_MARGIN_PT)
        }
        val y = if (isTop) {
            (visualH - EDGE_MARGIN_PT - effectiveSize * 0.25f).coerceAtLeast(12f)
        } else {
            EDGE_MARGIN_PT - effectiveSize * 0.25f
        }

        cs.beginText()
        cs.setFont(vectorFont, effectiveSize)
        cs.newLineAtOffset(x, y)
        runCatching { cs.showText(safeText) }
        cs.endText()
    }

    private fun drawPreRenderedMarginImage(
        cs: PDPageContentStream,
        image: PDImageXObject,
        rawW: Float,
        rawH: Float,
        visualW: Float,
        visualH: Float,
        isTop: Boolean,
        alignment: HorizontalAlignmentOption,
    ) {
        val maxW = (visualW - EDGE_MARGIN_PT * 2f).coerceAtLeast(40f)
        val scale = if (rawW > maxW) maxW / rawW else 1f
        val w = rawW * scale
        val h = rawH * scale
        val x = when (alignment) {
            HorizontalAlignmentOption.LEFT -> EDGE_MARGIN_PT
            HorizontalAlignmentOption.CENTER -> (visualW - w) / 2f
            HorizontalAlignmentOption.RIGHT -> (visualW - EDGE_MARGIN_PT - w).coerceAtLeast(EDGE_MARGIN_PT)
        }
        val y = if (isTop) {
            (visualH - EDGE_MARGIN_PT - h * 0.7f).coerceAtLeast(8f)
        } else {
            (EDGE_MARGIN_PT - h * 0.35f).coerceAtLeast(8f)
        }
        cs.drawImage(image, x, y, w, h)
    }

    private fun renderShapedTextBitmap(
        text: String,
        fontSizePt: Float,
        argbColor: Int,
        bold: Boolean,
    ): Bitmap {
        val densityScale = 3f
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = argbColor
            textSize = fontSizePt * densityScale
            typeface = buildBilingualTypeface(bold)
            isFakeBoldText = bold
        }
        val fm = paint.fontMetrics
        val pad = (8 * densityScale).roundToInt()
        val textWidth = paint.measureText(text).coerceAtLeast(16f)
        val textHeight = (fm.descent - fm.ascent).coerceAtLeast(16f)
        val bmpW = (textWidth + pad * 2).roundToInt().coerceIn(32, 2400)
        val bmpH = (textHeight + pad * 2).roundToInt().coerceIn(32, 800)

        val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.TRANSPARENT)
        val baseline = pad - fm.ascent
        canvas.drawText(text, pad.toFloat(), baseline, paint)
        return bitmap
    }

    private fun buildBilingualTypeface(bold: Boolean): Typeface {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val latinFont = Font.Builder(appContext.resources, R.font.noto_sans).build()
                val latinFamily = FontFamily.Builder(latinFont).build()
                val devFont = Font.Builder(appContext.resources, R.font.noto_sans_devanagari).build()
                val devFamily = FontFamily.Builder(devFont).build()
                return Typeface.CustomFallbackBuilder(latinFamily)
                    .addCustomFallback(devFamily)
                    .build()
            }
        }
        val base = runCatching {
            ResourcesCompat.getFont(appContext, R.font.noto_sans_devanagari)
        }.getOrNull() ?: Typeface.SANS_SERIF
        return if (bold) Typeface.create(base, Typeface.BOLD) else base
    }

    private fun loadLatinFont(doc: PDDocument): PDFont {
        return runCatching {
            appContext.resources.openRawResource(R.font.noto_sans).use { stream ->
                PDType0Font.load(doc, stream)
            }
        }.getOrElse { PDType1Font.HELVETICA_BOLD }
    }

    private fun needsShapedTextOverlay(text: String): Boolean {
        return text.any { ch ->
            ch.code > 0x00FF
        }
    }

    private fun sanitizePdfText(text: String): String {
        return text.replace("\n", " ").replace("\r", " ").filter { !Character.isISOControl(it) }
    }

    private fun formatPageNumber(
        format: PageNumberFormat,
        currentNumber: Int,
        totalDisplayNumber: Int,
        pageWord: String,
        ofWord: String,
    ): String = when (format) {
        PageNumberFormat.NUMBER_ONLY -> "$currentNumber"
        PageNumberFormat.PAGE_N -> "$pageWord $currentNumber"
        PageNumberFormat.N_SLASH_TOTAL -> "$currentNumber / $totalDisplayNumber"
        PageNumberFormat.PAGE_N_OF_TOTAL -> "$pageWord $currentNumber $ofWord $totalDisplayNumber"
        PageNumberFormat.DASH_N_DASH -> "- $currentNumber -"
    }

    private fun decodeDownscaledUriBitmap(uri: Uri, maxDimPx: Int): Bitmap? {
        return com.example.core.SafeImageDecoder.decodeDownscaledUri(
            context = appContext,
            uri = uri,
            maxDimPx = maxDimPx,
        )
    }

    private fun isReadablePdf(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() < 5L) return false
        val buf = ByteArray(1024)
        val read = runCatching { FileInputStream(file).use { it.read(buf) } }.getOrDefault(-1)
        return read >= 5 && String(buf, 0, read, Charsets.ISO_8859_1).contains("%PDF-")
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
            .replace(Regex("\\.(pdf|txt|jpg|jpeg|png|docx|xlsx|pptx)$", RegexOption.IGNORE_CASE), "")
        val cleaned = stripped.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim('_', '.')
        return cleaned.ifBlank { "SmartDoc_${System.currentTimeMillis()}" }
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
