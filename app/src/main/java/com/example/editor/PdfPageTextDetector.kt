package com.example.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.util.Log
import com.example.viewer.PdfPageDimensions
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.File
import java.io.StringWriter
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class DetectedTextSource {
    PDF_TEXT_LAYER,
    ON_DEVICE_OCR,
}

data class DetectedPageTextLine(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val text: String,
    val fontSizePt: Float,
    val fontFamily: EditorFontFamily = EditorFontFamily.SANS,
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val source: DetectedTextSource,
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
}

data class DetectedPageTextHit(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val text: String,
    val fontSizePt: Float,
    val fontFamily: EditorFontFamily,
    val isBold: Boolean,
    val isItalic: Boolean,
    val textColorArgb: Int,
    val backgroundColorArgb: Int,
    val source: DetectedTextSource,
)

fun interface PageOcrLineRecognizer {
    suspend fun detectLines(
        bitmap: Bitmap,
        pageWidthPt: Float,
        pageHeightPt: Float,
    ): List<DetectedPageTextLine>
}

/**
 * On-device ML Kit line recognizer supporting both Devanagari (Hindi) and Latin (English)
 * for scanned PDF pages or rasterized Hindi text blocks inside PDFs.
 */
class MlKitPageOcrLineRecognizer : PageOcrLineRecognizer {

    private var devanagariClient: TextRecognizer? = null
    private var latinClient: TextRecognizer? = null

    private fun getDevanagariClient(): TextRecognizer {
        return devanagariClient ?: TextRecognition
            .getClient(DevanagariTextRecognizerOptions.Builder().build())
            .also { devanagariClient = it }
    }

    private fun getLatinClient(): TextRecognizer {
        return latinClient ?: TextRecognition
            .getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            .also { latinClient = it }
    }

    override suspend fun detectLines(
        bitmap: Bitmap,
        pageWidthPt: Float,
        pageHeightPt: Float,
    ): List<DetectedPageTextLine> {
        val safeBitmap = ensureMlKitSafeBitmap(bitmap)
        try {
            val image = InputImage.fromBitmap(safeBitmap, 0)
            val devLines = runCatching {
                val visionText = getDevanagariClient().process(image).awaitDetectorTask()
                extractLinesFromVisionText(visionText, safeBitmap.width, safeBitmap.height, pageHeightPt)
            }.getOrElse { t ->
                if (t is CancellationException) throw t
                emptyList()
            }

            val hasDevanagari = devLines.any { line ->
                line.text.any { it in '\u0900'..'\u097F' }
            }
            if (hasDevanagari) {
                return devLines
            }

            val latinLines = runCatching {
                val visionText = getLatinClient().process(image).awaitDetectorTask()
                extractLinesFromVisionText(visionText, safeBitmap.width, safeBitmap.height, pageHeightPt)
            }.getOrElse { t ->
                if (t is CancellationException) throw t
                emptyList()
            }

            val latinChars = latinLines.sumOf { line -> line.text.count { !it.isWhitespace() } }
            val devChars = devLines.sumOf { line -> line.text.count { !it.isWhitespace() } }
            return if (latinChars >= devChars) latinLines else devLines
        } finally {
            if (safeBitmap !== bitmap && !safeBitmap.isRecycled) {
                safeBitmap.recycle()
            }
        }
    }

    private fun extractLinesFromVisionText(
        visionText: Text,
        bmpW: Int,
        bmpH: Int,
        pageHeightPt: Float,
    ): List<DetectedPageTextLine> {
        if (bmpW <= 0 || bmpH <= 0) return emptyList()
        val out = mutableListOf<DetectedPageTextLine>()
        for (block in visionText.textBlocks) {
            for (line in block.lines) {
                val text = line.text.trim()
                val rect: Rect = line.boundingBox ?: continue
                if (text.isEmpty() || rect.width() <= 0 || rect.height() <= 0) continue

                val left = (rect.left.toFloat() / bmpW.toFloat()).coerceIn(0f, 1f)
                val top = (rect.top.toFloat() / bmpH.toFloat()).coerceIn(0f, 1f)
                val right = (rect.right.toFloat() / bmpW.toFloat()).coerceIn(left, 1f)
                val bottom = (rect.bottom.toFloat() / bmpH.toFloat()).coerceIn(top, 1f)
                val lineHeightPt = (bottom - top) * pageHeightPt
                val estFontPt = (lineHeightPt * 0.76f).coerceIn(8f, 48f)

                out.add(
                    DetectedPageTextLine(
                        left = left,
                        top = top,
                        right = right,
                        bottom = bottom,
                        text = text,
                        fontSizePt = estFontPt,
                        fontFamily = EditorFontFamily.SANS,
                        isBold = false,
                        isItalic = false,
                        source = DetectedTextSource.ON_DEVICE_OCR,
                    ),
                )
            }
        }
        return out
    }

    private fun ensureMlKitSafeBitmap(input: Bitmap): Bitmap {
        var working = input
        if (working.config != Bitmap.Config.ARGB_8888) {
            working = working.copy(Bitmap.Config.ARGB_8888, false) ?: run {
                val safe = Bitmap.createBitmap(max(1, working.width), max(1, working.height), Bitmap.Config.ARGB_8888)
                Canvas(safe).apply {
                    drawColor(Color.WHITE)
                    drawBitmap(working, 0f, 0f, null)
                }
                safe
            }
        }
        if (working.width < 32 || working.height < 32) {
            val padded = Bitmap.createBitmap(max(32, working.width), max(32, working.height), Bitmap.Config.ARGB_8888)
            Canvas(padded).apply {
                drawColor(Color.WHITE)
                drawBitmap(working, 0f, 0f, null)
            }
            if (working !== input && !working.isRecycled) working.recycle()
            working = padded
        }
        return working
    }

    fun close() {
        runCatching { devanagariClient?.close() }
        runCatching { latinClient?.close() }
        devanagariClient = null
        latinClient = null
    }
}

private suspend fun <T> Task<T>.awaitDetectorTask(): T = suspendCancellableCoroutine { cont ->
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
 * Detects existing text under a tap point on a PDF page for Edit Text (overlay cover) mode:
 * 1. First inspects the native PDF text layer via PDFBox (TextPosition coordinates + font metadata).
 * 2. Falls back to on-device ML Kit OCR (Hindi/Devanagari + English/Latin) for scanned pages
 *    or rasterized text blocks when no native text layer hit is found.
 * 3. Samples the surrounding page colour (cover rectangle) and foreground text ink colour
 *    directly from the rendered page bitmap.
 */
class PdfPageTextDetector(
    private val appContext: Context,
    private val ocrLineRecognizer: PageOcrLineRecognizer = MlKitPageOcrLineRecognizer(),
) {

    companion object {
        private const val TAG = "PdfPageTextDetector"
        private const val TOUCH_SLOP_X = 0.016f
        private const val TOUCH_SLOP_Y = 0.014f
        private const val SAMPLE_RENDER_WIDTH_PX = 1400
        private val pdfBoxInit = AtomicBoolean(false)
    }

    private data class PageCacheKey(
        val filePath: String,
        val lastModifiedMs: Long,
        val revision: Int,
        val pageIndex: Int,
    )

    private val cacheMutex = Mutex()
    private val pdfLayerCache = HashMap<PageCacheKey, List<DetectedPageTextLine>>()
    private val ocrLayerCache = HashMap<PageCacheKey, List<DetectedPageTextLine>>()

    private fun ensurePdfBoxInitialized() {
        if (pdfBoxInit.compareAndSet(false, true)) {
            PDFBoxResourceLoader.init(appContext)
        }
    }

    suspend fun clearCache() {
        cacheMutex.withLock {
            pdfLayerCache.clear()
            ocrLayerCache.clear()
        }
    }

    suspend fun detectTextAt(
        pdfFile: File,
        sessionRevision: Int,
        pageIndex: Int,
        pageDimensions: PdfPageDimensions?,
        normX: Float,
        normY: Float,
        renderPage: suspend (pageIndex: Int, targetWidthPx: Int) -> Bitmap?,
    ): DetectedPageTextHit? = withContext(Dispatchers.IO) {
        if (!pdfFile.exists() || pdfFile.length() <= 0L) return@withContext null

        val key = PageCacheKey(
            filePath = pdfFile.absolutePath,
            lastModifiedMs = pdfFile.lastModified(),
            revision = sessionRevision,
            pageIndex = pageIndex,
        )
        val pageW = pageDimensions?.widthPt ?: 595f
        val pageH = pageDimensions?.heightPt ?: 842f

        // 1. Try native PDF text layer first (fast, exact text + font size/family/weight).
        val pdfLines = getOrExtractPdfTextLines(key, pdfFile, pageIndex)
        var matchedLine = findHitLine(pdfLines, normX, normY)

        // Render page bitmap once for color sampling (and OCR fallback if needed).
        val renderedBitmap = runCatching { renderPage(pageIndex, SAMPLE_RENDER_WIDTH_PX) }.getOrNull()

        // 2. Fallback to on-device OCR (Devanagari + Latin) if PDF layer had no hit at tap point
        //    (covers scanned PDFs and image-rendered Hindi text).
        if (matchedLine == null && renderedBitmap != null && !renderedBitmap.isRecycled) {
            val ocrLines = getOrExtractOcrLines(key, renderedBitmap, pageW, pageH)
            matchedLine = findHitLine(ocrLines, normX, normY)
        }

        val hitLine = matchedLine ?: return@withContext null

        // 3. Sample surrounding background colour and ink colour from the rendered page.
        val (sampledBg, sampledInk) = if (renderedBitmap != null && !renderedBitmap.isRecycled) {
            sampleColorsAroundAndInside(
                bitmap = renderedBitmap,
                left = hitLine.left,
                top = hitLine.top,
                right = hitLine.right,
                bottom = hitLine.bottom,
            )
        } else {
            0xFFFFFFFF.toInt() to 0xFF111827.toInt()
        }

        DetectedPageTextHit(
            left = hitLine.left,
            top = hitLine.top,
            right = hitLine.right,
            bottom = hitLine.bottom,
            text = hitLine.text,
            fontSizePt = hitLine.fontSizePt.coerceIn(8f, 48f),
            fontFamily = hitLine.fontFamily,
            isBold = hitLine.isBold,
            isItalic = hitLine.isItalic,
            textColorArgb = sampledInk,
            backgroundColorArgb = sampledBg,
            source = hitLine.source,
        )
    }

    private suspend fun getOrExtractPdfTextLines(
        key: PageCacheKey,
        pdfFile: File,
        pageIndex: Int,
    ): List<DetectedPageTextLine> {
        cacheMutex.withLock {
            pdfLayerCache[key]?.let { return it }
        }
        val extracted = extractPdfTextLines(pdfFile, pageIndex)
        cacheMutex.withLock {
            if (pdfLayerCache.size > 24) pdfLayerCache.clear()
            pdfLayerCache[key] = extracted
        }
        return extracted
    }

    private suspend fun getOrExtractOcrLines(
        key: PageCacheKey,
        bitmap: Bitmap,
        pageWidthPt: Float,
        pageHeightPt: Float,
    ): List<DetectedPageTextLine> {
        cacheMutex.withLock {
            ocrLayerCache[key]?.let { return it }
        }
        val extracted = try {
            ocrLineRecognizer.detectLines(bitmap, pageWidthPt, pageHeightPt)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.w(TAG, "OCR fallback line detection failed", t)
            emptyList()
        }
        cacheMutex.withLock {
            if (ocrLayerCache.size > 16) ocrLayerCache.clear()
            ocrLayerCache[key] = extracted
        }
        return extracted
    }

    internal fun extractPdfTextLines(
        pdfFile: File,
        pageIndex: Int,
    ): List<DetectedPageTextLine> {
        ensurePdfBoxInitialized()
        return try {
            PDDocument.load(pdfFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                if (doc.isEncrypted || pageIndex !in 0 until doc.numberOfPages) {
                    return emptyList()
                }
                val collector = LinePositionStripper()
                collector.sortByPosition = true
                collector.startPage = pageIndex + 1
                collector.endPage = pageIndex + 1
                collector.writeText(doc, StringWriter())
                mergeRunsIntoLines(collector.collectedRuns)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "PDF text layer extraction failed on page $pageIndex", t)
            emptyList()
        }
    }

    private data class RawTextRun(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        val text: String,
        val fontSizePt: Float,
        val fontFamily: EditorFontFamily,
        val isBold: Boolean,
        val isItalic: Boolean,
        val pageWidthPt: Float,
    )

    private inner class LinePositionStripper : PDFTextStripper() {
        val collectedRuns = mutableListOf<RawTextRun>()

        override fun writeString(text: String, textPositions: MutableList<TextPosition>) {
            if (text.isBlank() || textPositions.isEmpty()) return
            // Skip unusable garbled ToUnicode mappings (majority replacement/control chars)
            val cleaned = text.replace("\u0000", "").trim()
            if (cleaned.isEmpty()) return
            val replacementCount = cleaned.count { it == '\uFFFD' }
            if (replacementCount > cleaned.length / 2) return

            val nonSpacePositions = textPositions.filter { it.unicode != null && it.unicode.isNotBlank() }
            val positions = if (nonSpacePositions.isNotEmpty()) nonSpacePositions else textPositions

            val first = positions.first()
            val pageW = first.pageWidth.takeIf { it > 1f } ?: 595f
            val pageH = first.pageHeight.takeIf { it > 1f } ?: 842f

            var minX = Float.MAX_VALUE
            var maxX = -Float.MAX_VALUE
            var minTop = Float.MAX_VALUE
            var maxBottom = -Float.MAX_VALUE
            var fontSizeSum = 0f
            var fontSizeCount = 0

            for (tp in positions) {
                val x = tp.xDirAdj
                val w = max(0.5f, tp.widthDirAdj)
                val baselineY = tp.yDirAdj
                val ptSize = resolveEffectiveFontSizePt(tp)
                val ascent = max(tp.heightDir, ptSize * 0.85f)
                val descent = max(tp.heightDir * 0.25f, ptSize * 0.28f)

                minX = min(minX, x)
                maxX = max(maxX, x + w)
                minTop = min(minTop, baselineY - ascent)
                maxBottom = max(maxBottom, baselineY + descent)
                fontSizeSum += ptSize
                fontSizeCount++
            }

            if (minX >= maxX || minTop >= maxBottom) return

            val avgFontSize = if (fontSizeCount > 0) (fontSizeSum / fontSizeCount) else 12f
            val fontName = positions.firstOrNull { it.font?.name != null }?.font?.name.orEmpty()
            val (family, bold, italic) = inferFontStyle(fontName)

            val normLeft = (minX / pageW).coerceIn(0f, 1f)
            val normRight = (maxX / pageW).coerceIn(normLeft, 1f)
            val normTop = (minTop / pageH).coerceIn(0f, 1f)
            val normBottom = (maxBottom / pageH).coerceIn(normTop, 1f)
            if (normRight - normLeft < 0.002f || normBottom - normTop < 0.002f) return

            collectedRuns.add(
                RawTextRun(
                    left = normLeft,
                    top = normTop,
                    right = normRight,
                    bottom = normBottom,
                    text = cleaned,
                    fontSizePt = avgFontSize.coerceIn(7f, 48f),
                    fontFamily = family,
                    isBold = bold,
                    isItalic = italic,
                    pageWidthPt = pageW,
                ),
            )
        }
    }

    private fun resolveEffectiveFontSizePt(tp: TextPosition): Float {
        val pt = tp.fontSizeInPt
        if (pt.isFinite() && pt in 4f..96f) return pt
        val scaleY = abs(tp.textMatrix?.scalingFactorY ?: 0f)
        if (scaleY in 4f..96f) return scaleY
        val h = tp.heightDir
        if (h.isFinite() && h in 4f..96f) return h * 1.15f
        return 12f
    }

    private fun inferFontStyle(rawFontName: String): Triple<EditorFontFamily, Boolean, Boolean> {
        val lower = rawFontName.lowercase(Locale.ROOT)
        val family = when {
            lower.contains("courier") || lower.contains("mono") || lower.contains("consola") ->
                EditorFontFamily.MONO
            lower.contains("times") || lower.contains("serif") && !lower.contains("sans") ||
                lower.contains("georgia") || lower.contains("garamond") || lower.contains("cambria") ->
                EditorFontFamily.SERIF
            else -> EditorFontFamily.SANS
        }
        val isBold = lower.contains("bold") || lower.contains("black") ||
            lower.contains("heavy") || lower.contains("semibold") || lower.contains("demi")
        val isItalic = lower.contains("italic") || lower.contains("oblique") || lower.contains("slant")
        return Triple(family, isBold, isItalic)
    }

    private fun mergeRunsIntoLines(runs: List<RawTextRun>): List<DetectedPageTextLine> {
        if (runs.isEmpty()) return emptyList()

        // Sort visually top-to-bottom, then left-to-right.
        val sorted = runs.sortedWith(
            compareBy<RawTextRun> { ((it.top + it.bottom) * 50f).roundToInt() }
                .thenBy { it.left },
        )

        val merged = mutableListOf<RawTextRun>()
        for (run in sorted) {
            val prev = merged.lastOrNull()
            if (prev != null && canMergeOnSameLine(prev, run)) {
                val gap = run.left - prev.right
                val spaceThreshold = max(0.003f, (prev.fontSizePt * 0.22f) / prev.pageWidthPt)
                val separator = if (gap > spaceThreshold && !prev.text.endsWith(" ") && !run.text.startsWith(" ")) {
                    " "
                } else {
                    ""
                }
                val combinedText = prev.text + separator + run.text
                merged[merged.lastIndex] = prev.copy(
                    left = min(prev.left, run.left),
                    top = min(prev.top, run.top),
                    right = max(prev.right, run.right),
                    bottom = max(prev.bottom, run.bottom),
                    text = combinedText,
                    fontSizePt = if (prev.text.length >= run.text.length) prev.fontSizePt else run.fontSizePt,
                )
            } else {
                merged.add(run)
            }
        }

        return merged.map { r ->
            DetectedPageTextLine(
                left = r.left,
                top = r.top,
                right = r.right,
                bottom = r.bottom,
                text = r.text.trim(),
                fontSizePt = r.fontSizePt,
                fontFamily = r.fontFamily,
                isBold = r.isBold,
                isItalic = r.isItalic,
                source = DetectedTextSource.PDF_TEXT_LAYER,
            )
        }
    }

    private fun canMergeOnSameLine(a: RawTextRun, b: RawTextRun): Boolean {
        val aMidY = (a.top + a.bottom) * 0.5f
        val bMidY = (b.top + b.bottom) * 0.5f
        val avgH = ((a.bottom - a.top) + (b.bottom - b.top)) * 0.5f
        if (abs(aMidY - bMidY) > max(avgH * 0.58f, 0.008f)) return false

        // Keep font sizes reasonably consistent on the same editable segment.
        val sizeRatio = max(a.fontSizePt, b.fontSizePt) / max(1f, min(a.fontSizePt, b.fontSizePt))
        if (sizeRatio > 1.45f) return false

        // Do not merge across wide table column gaps.
        val horizGap = b.left - a.right
        val maxWordGap = max((a.fontSizePt * 2.1f) / a.pageWidthPt, 0.042f)
        return horizGap >= -0.015f && horizGap <= maxWordGap
    }

    internal fun findHitLine(
        lines: List<DetectedPageTextLine>,
        normX: Float,
        normY: Float,
    ): DetectedPageTextLine? {
        if (lines.isEmpty()) return null

        // 1. Direct containment (prefer tightest containing box if multiple overlap).
        val directHits = lines.filter { line ->
            normX in line.left..line.right && normY in line.top..line.bottom
        }
        if (directHits.isNotEmpty()) {
            return directHits.minByOrNull { it.width * it.height }
        }

        // 2. Small forgiving tap margin around text lines for finger accuracy.
        var bestLine: DetectedPageTextLine? = null
        var bestScore = Float.MAX_VALUE
        for (line in lines) {
            if (normX in (line.left - TOUCH_SLOP_X)..(line.right + TOUCH_SLOP_X) &&
                normY in (line.top - TOUCH_SLOP_Y)..(line.bottom + TOUCH_SLOP_Y)
            ) {
                val dx = when {
                    normX < line.left -> line.left - normX
                    normX > line.right -> normX - line.right
                    else -> 0f
                }
                val dy = when {
                    normY < line.top -> line.top - normY
                    normY > line.bottom -> normY - line.bottom
                    else -> 0f
                }
                val distSq = dx * dx + dy * dy
                if (distSq < bestScore) {
                    bestScore = distSq
                    bestLine = line
                }
            }
        }
        return bestLine
    }

    /**
     * Samples the dominant page background colour in a perimeter ring around the text box,
     * and the median core ink colour of the highest-contrast text strokes inside the box.
     */
    internal fun sampleColorsAroundAndInside(
        bitmap: Bitmap,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
    ): Pair<Int, Int> {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 4 || h < 4) {
            return 0xFFFFFFFF.toInt() to 0xFF111827.toInt()
        }

        val x0 = (left * w).roundToInt().coerceIn(0, w - 1)
        val y0 = (top * h).roundToInt().coerceIn(0, h - 1)
        val x1 = (right * w).roundToInt().coerceIn(x0 + 1, w)
        val y1 = (bottom * h).roundToInt().coerceIn(y0 + 1, h)

        val bgColor = samplePerimeterBackgroundColor(bitmap, x0, y0, x1, y1)
        val inkColor = sampleForegroundInkColor(bitmap, x0, y0, x1, y1, bgColor)
        return bgColor to inkColor
    }

    private fun samplePerimeterBackgroundColor(
        bitmap: Bitmap,
        x0: Int,
        y0: Int,
        x1: Int,
        y1: Int,
    ): Int {
        val w = bitmap.width
        val h = bitmap.height
        val ringSamples = ArrayList<Int>(128)

        val outerPad = 6
        val innerPad = 2
        val rx0 = (x0 - outerPad).coerceIn(0, w - 1)
        val ry0 = (y0 - outerPad).coerceIn(0, h - 1)
        val rx1 = (x1 + outerPad).coerceIn(1, w)
        val ry1 = (y1 + outerPad).coerceIn(1, h)

        val stepX = max(1, (rx1 - rx0) / 28)
        val stepY = max(1, (ry1 - ry0) / 14)

        // Top & bottom border strips just outside the text bounding box
        val topStripY = (y0 - innerPad).coerceIn(0, h - 1)
        val topOuterY = ry0
        val botStripY = (y1 + innerPad).coerceIn(0, h - 1)
        val botOuterY = (ry1 - 1).coerceIn(0, h - 1)
        var x = rx0
        while (x < rx1) {
            ringSamples.add(bitmap.getPixel(x, topStripY))
            if (topOuterY != topStripY) ringSamples.add(bitmap.getPixel(x, topOuterY))
            ringSamples.add(bitmap.getPixel(x, botStripY))
            if (botOuterY != botStripY) ringSamples.add(bitmap.getPixel(x, botOuterY))
            x += stepX
        }

        // Left & right border strips just outside the text bounding box
        val leftStripX = (x0 - innerPad).coerceIn(0, w - 1)
        val rightStripX = (x1 + innerPad).coerceIn(0, w - 1)
        var y = ry0
        while (y < ry1) {
            ringSamples.add(bitmap.getPixel(leftStripX, y))
            ringSamples.add(bitmap.getPixel(rightStripX, y))
            y += stepY
        }

        if (ringSamples.isEmpty()) return 0xFFFFFFFF.toInt()

        // Dominant quantized color cluster (16 levels per channel) ignores stray adjacent ink lines.
        val bucketCounts = HashMap<Int, Int>()
        val bucketSumR = HashMap<Int, Long>()
        val bucketSumG = HashMap<Int, Long>()
        val bucketSumB = HashMap<Int, Long>()

        for (px in ringSamples) {
            val r = Color.red(px)
            val g = Color.green(px)
            val b = Color.blue(px)
            val key = ((r shr 4) shl 8) or ((g shr 4) shl 4) or (b shr 4)
            bucketCounts[key] = (bucketCounts[key] ?: 0) + 1
            bucketSumR[key] = (bucketSumR[key] ?: 0L) + r
            bucketSumG[key] = (bucketSumG[key] ?: 0L) + g
            bucketSumB[key] = (bucketSumB[key] ?: 0L) + b
        }

        val dominantKey = bucketCounts.maxByOrNull { it.value }?.key ?: return 0xFFFFFFFF.toInt()
        val count = max(1, bucketCounts[dominantKey] ?: 1)
        val avgR = ((bucketSumR[dominantKey] ?: 255L) / count).toInt().coerceIn(0, 255)
        val avgG = ((bucketSumG[dominantKey] ?: 255L) / count).toInt().coerceIn(0, 255)
        val avgB = ((bucketSumB[dominantKey] ?: 255L) / count).toInt().coerceIn(0, 255)
        return Color.argb(255, avgR, avgG, avgB)
    }

    private fun sampleForegroundInkColor(
        bitmap: Bitmap,
        x0: Int,
        y0: Int,
        x1: Int,
        y1: Int,
        bgColor: Int,
    ): Int {
        val bgR = Color.red(bgColor)
        val bgG = Color.green(bgColor)
        val bgB = Color.blue(bgColor)

        val boxW = max(1, x1 - x0)
        val boxH = max(1, y1 - y0)
        val stepX = max(1, boxW / 48)
        val stepY = max(1, boxH / 20)

        // Collect (contrastDistSq, argb) for pixels clearly distinct from page background
        val candidates = ArrayList<Pair<Int, Int>>(128)
        val minDistSq = 32 * 32

        var y = y0
        while (y < y1) {
            var x = x0
            while (x < x1) {
                val px = bitmap.getPixel(x, y)
                val dr = Color.red(px) - bgR
                val dg = Color.green(px) - bgG
                val db = Color.blue(px) - bgB
                val distSq = dr * dr + dg * dg + db * db
                if (distSq >= minDistSq) {
                    candidates.add(distSq to px)
                }
                x += stepX
            }
            y += stepY
        }

        if (candidates.size < 3) {
            val bgLuma = (bgR * 30 + bgG * 59 + bgB * 11) / 100
            return if (bgLuma < 90) 0xFFFFFFFF.toInt() else 0xFF111827.toInt()
        }

        // Keep top 40% highest-contrast core stroke pixels to avoid anti-aliased edge blending.
        candidates.sortByDescending { it.first }
        val coreCount = max(3, (candidates.size * 0.40f).roundToInt()).coerceAtMost(candidates.size)
        val rs = IntArray(coreCount)
        val gs = IntArray(coreCount)
        val bs = IntArray(coreCount)
        for (i in 0 until coreCount) {
            val px = candidates[i].second
            rs[i] = Color.red(px)
            gs[i] = Color.green(px)
            bs[i] = Color.blue(px)
        }
        rs.sort()
        gs.sort()
        bs.sort()
        val mid = coreCount / 2
        return Color.argb(255, rs[mid], gs[mid], bs[mid])
    }

    fun close() {
        if (ocrLineRecognizer is MlKitPageOcrLineRecognizer) {
            ocrLineRecognizer.close()
        }
    }
}
