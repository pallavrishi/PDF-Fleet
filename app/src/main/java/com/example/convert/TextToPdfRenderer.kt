package com.example.convert

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.MetricAffectingSpan
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Renders plain text (English + Hindi / Devanagari) into crisp multi-page PDF documents.
 *
 * Uses Android's native [PdfDocument] + [StaticLayout] (backed by HarfBuzz/Minikin) with
 * bundled Noto Sans + Noto Sans Devanagari fonts so Hindi conjuncts (संयुक्ताक्षर),
 * matras (ि, ी, ु, ू, े, ै, ो, ौ), and mixed Latin+Devanagari text render accurately.
 */
internal class TextToPdfRenderer(private val appContext: Context) {

    companion object {
        private const val MARGIN_HORIZONTAL_PT = 48f
        private const val MARGIN_VERTICAL_PT = 54f
        private const val LINE_SPACING_MULTIPLIER = 1.38f
    }

    suspend fun renderTextToPdfFile(
        text: String,
        fontSize: TextPdfFontSize,
        pageSize: TextPdfPageSize,
        targetFile: File,
        onProgress: (Int, Int) -> Unit,
    ): Int {
        val pageCount = renderWithAndroidPdfDocument(
            text = text,
            fontSize = fontSize,
            pageSize = pageSize,
            targetFile = targetFile,
            onProgress = onProgress,
        )
        if (pageCount > 0 && hasValidPdfHeader(targetFile)) {
            return pageCount
        }
        // Fallback only if running inside a JVM test double where ShadowPdfDocument emits no PDF header
        return renderWithPdfBoxFallback(
            text = text,
            fontSize = fontSize,
            pageSize = pageSize,
            targetFile = targetFile,
            onProgress = onProgress,
        )
    }

    private suspend fun renderWithAndroidPdfDocument(
        text: String,
        fontSize: TextPdfFontSize,
        pageSize: TextPdfPageSize,
        targetFile: File,
        onProgress: (Int, Int) -> Unit,
    ): Int {
        val contentWidth = (pageSize.widthPt - (MARGIN_HORIZONTAL_PT * 2f)).toInt().coerceAtLeast(100)
        val contentHeight = (pageSize.heightPt - (MARGIN_VERTICAL_PT * 2f)).toInt().coerceAtLeast(100)

        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = Color.rgb(24, 28, 32)
            textSize = fontSize.sizePt
            typeface = buildBilingualTypeface()
        }

        val styledText: CharSequence = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            applyDevanagariSpans(text)
        } else {
            text
        }

        val layout = StaticLayout.Builder
            .obtain(styledText, 0, styledText.length, paint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, LINE_SPACING_MULTIPLIER)
            .setIncludePad(true)
            .build()

        val totalLines = layout.lineCount
        if (totalLines <= 0) return 0

        // Pre-compute clean page line slices so lines are never cut in half across pages
        val pageSlices = mutableListOf<IntRange>()
        var startLine = 0
        while (startLine < totalLines) {
            val pageTopY = layout.getLineTop(startLine)
            var endLine = startLine
            while (endLine + 1 < totalLines) {
                val nextBottom = layout.getLineBottom(endLine + 1)
                if (nextBottom - pageTopY <= contentHeight) {
                    endLine++
                } else {
                    break
                }
            }
            pageSlices.add(startLine..endLine)
            startLine = endLine + 1
        }

        val pdfDocument = PdfDocument()
        try {
            val totalPages = pageSlices.size
            pageSlices.forEachIndexed { pageIdx, lineRange ->
                coroutineContext.ensureActive()
                onProgress(pageIdx + 1, totalPages)

                val pageInfo = PdfDocument.PageInfo.Builder(
                    pageSize.widthPt,
                    pageSize.heightPt,
                    pageIdx + 1,
                ).create()
                val page = pdfDocument.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                val sliceTop = layout.getLineTop(lineRange.first)
                val sliceBottom = layout.getLineBottom(lineRange.last)
                val sliceHeight = (sliceBottom - sliceTop).coerceAtLeast(1)

                canvas.save()
                canvas.clipRect(
                    MARGIN_HORIZONTAL_PT,
                    MARGIN_VERTICAL_PT,
                    pageSize.widthPt - MARGIN_HORIZONTAL_PT,
                    (MARGIN_VERTICAL_PT + sliceHeight).coerceAtMost(pageSize.heightPt - MARGIN_VERTICAL_PT),
                )
                canvas.translate(MARGIN_HORIZONTAL_PT, MARGIN_VERTICAL_PT - sliceTop)
                layout.draw(canvas)
                canvas.restore()

                pdfDocument.finishPage(page)
            }

            FileOutputStream(targetFile).use { fos ->
                pdfDocument.writeTo(fos)
                fos.flush()
            }
            return pageSlices.size
        } finally {
            pdfDocument.close()
        }
    }

    private fun buildBilingualTypeface(): Typeface {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val latinFont = Font.Builder(appContext.resources, R.font.noto_sans).build()
                val latinFamily = FontFamily.Builder(latinFont).build()
                val devanagariFont = Font.Builder(appContext.resources, R.font.noto_sans_devanagari).build()
                val devanagariFamily = FontFamily.Builder(devanagariFont).build()
                return Typeface.CustomFallbackBuilder(latinFamily)
                    .addCustomFallback(devanagariFamily)
                    .build()
            }
        }
        return runCatching {
            ResourcesCompat.getFont(appContext, R.font.noto_sans)
        }.getOrNull() ?: Typeface.SANS_SERIF
    }

    private fun applyDevanagariSpans(text: String): CharSequence {
        val devanagariTypeface = runCatching {
            ResourcesCompat.getFont(appContext, R.font.noto_sans_devanagari)
        }.getOrNull() ?: return text

        val spannable = SpannableString(text)
        var i = 0
        while (i < text.length) {
            if (isDevanagariChar(text[i])) {
                val start = i
                while (i < text.length && (isDevanagariChar(text[i]) || text[i] == '\u200C' || text[i] == '\u200D')) {
                    i++
                }
                spannable.setSpan(
                    CustomTypefaceSpan(devanagariTypeface),
                    start,
                    i,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                )
            } else {
                i++
            }
        }
        return spannable
    }

    private fun isDevanagariChar(ch: Char): Boolean {
        val code = ch.code
        return code in 0x0900..0x097F || code in 0xA8E0..0xA8FF || code in 0x1CD0..0x1CFF
    }

    private class CustomTypefaceSpan(private val customTypeface: Typeface) : MetricAffectingSpan() {
        override fun updateDrawState(tp: TextPaint) {
            tp.typeface = customTypeface
        }

        override fun updateMeasureState(tp: TextPaint) {
            tp.typeface = customTypeface
        }
    }

    private suspend fun renderWithPdfBoxFallback(
        text: String,
        fontSize: TextPdfFontSize,
        pageSize: TextPdfPageSize,
        targetFile: File,
        onProgress: (Int, Int) -> Unit,
    ): Int {
        val hasDevanagari = text.any { isDevanagariChar(it) }
        val fontResId = if (hasDevanagari) R.font.noto_sans_devanagari else R.font.noto_sans
        val contentWidth = pageSize.widthPt - MARGIN_HORIZONTAL_PT * 2f
        val leading = fontSize.sizePt * LINE_SPACING_MULTIPLIER
        val maxLinesPerPage = ((pageSize.heightPt - MARGIN_VERTICAL_PT * 2f) / leading)
            .toInt()
            .coerceAtLeast(1)

        PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { doc ->
            val font = appContext.resources.openRawResource(fontResId).use { stream ->
                PDType0Font.load(doc, stream)
            }

            val wrappedLines = mutableListOf<String>()
            for (paragraph in text.split('\n')) {
                if (paragraph.isEmpty()) {
                    wrappedLines.add("")
                    continue
                }
                val words = paragraph.split(' ')
                val lineBuilder = StringBuilder()
                for (word in words) {
                    val candidate = if (lineBuilder.isEmpty()) word else "$lineBuilder $word"
                    val width = runCatching {
                        font.getStringWidth(candidate) / 1000f * fontSize.sizePt
                    }.getOrDefault(candidate.length * fontSize.sizePt * 0.55f)
                    if (width <= contentWidth || lineBuilder.isEmpty()) {
                        lineBuilder.clear()
                        lineBuilder.append(candidate)
                    } else {
                        wrappedLines.add(lineBuilder.toString())
                        lineBuilder.clear()
                        lineBuilder.append(word)
                    }
                }
                if (lineBuilder.isNotEmpty()) {
                    wrappedLines.add(lineBuilder.toString())
                }
            }

            val chunks = wrappedLines.chunked(maxLinesPerPage).ifEmpty { listOf(listOf("")) }
            chunks.forEachIndexed { pageIndex, lines ->
                coroutineContext.ensureActive()
                onProgress(pageIndex + 1, chunks.size)
                val page = PDPage(PDRectangle(pageSize.widthPt.toFloat(), pageSize.heightPt.toFloat()))
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(font, fontSize.sizePt)
                    cs.setLeading(leading)
                    cs.newLineAtOffset(
                        MARGIN_HORIZONTAL_PT,
                        pageSize.heightPt - MARGIN_VERTICAL_PT - fontSize.sizePt,
                    )
                    for (line in lines) {
                        val safeLine = line.filter { ch ->
                            ch != '\t' && !Character.isISOControl(ch)
                        }
                        runCatching { cs.showText(safeLine) }
                        cs.newLine()
                    }
                    cs.endText()
                }
            }
            doc.save(targetFile)
            return chunks.size
        }
    }

    private fun hasValidPdfHeader(file: File): Boolean {
        if (!file.exists() || file.length() < 5L) return false
        val header = ByteArray(16)
        val read = runCatching {
            FileInputStream(file).use { it.read(header) }
        }.getOrDefault(-1)
        return read >= 5 && String(header, 0, read, Charsets.ISO_8859_1).contains("%PDF-")
    }
}
