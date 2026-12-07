package com.example.stage5a

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.core.SafeFileShareHelper
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Local-first Basic Text Comparison Engine for Compare PDF.
 *
 * Honestly compares extracted text only (line-by-line per page) — not visual layout or images.
 * Detects scanned/image-only PDFs so the UI can offer Smart Doc's built-in OCR first.
 * Can also export a readable comparison summary report as a brand-new PDF in My Documents.
 */
class PdfCompareEngine(private val appContext: Context) {

    companion object {
        private const val MIN_REQUIRED_FREE_BYTES = 8L * 1024L * 1024L
        private const val MAX_LCS_LINES = 220
        private val pdfBoxInitialized = AtomicBoolean(false)
    }

    private fun ensurePdfBoxInitialized() {
        if (pdfBoxInitialized.compareAndSet(false, true)) {
            PDFBoxResourceLoader.init(appContext)
        }
    }

    fun hasEnoughStorage(estimatedBytes: Long = MIN_REQUIRED_FREE_BYTES): Boolean {
        val required = max(MIN_REQUIRED_FREE_BYTES, estimatedBytes)
        return SafeFileShareHelper.getDocumentsDir(appContext).usableSpace >= required
    }

    suspend fun comparePdfs(
        firstFile: File,
        firstName: String,
        secondFile: File,
        secondName: String,
        onProgress: (Int, Int) -> Unit,
    ): ComparePdfOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (!firstFile.exists() || !secondFile.exists()) {
            return@withContext ComparePdfOutcome.Failure(Stage5aFailureReason.READ_FAILED)
        }

        try {
            val firstTexts = extractPageTexts(firstFile) { cur, tot ->
                onProgress(cur, max(1, tot * 2))
            }
            val secondTexts = extractPageTexts(secondFile) { cur, tot ->
                onProgress(firstTexts.size + cur, max(1, firstTexts.size + tot))
            }

            val firstNonWs = firstTexts.sumOf { t -> t.count { !it.isWhitespace() } }
            val secondNonWs = secondTexts.sumOf { t -> t.count { !it.isWhitespace() } }
            val firstLikelyScanned = firstTexts.isNotEmpty() &&
                (firstNonWs < 20 || firstNonWs.toFloat() / firstTexts.size < 12f)
            val secondLikelyScanned = secondTexts.isNotEmpty() &&
                (secondNonWs < 20 || secondNonWs.toFloat() / secondTexts.size < 12f)

            val maxPages = max(firstTexts.size, secondTexts.size)
            val pageResults = mutableListOf<PageCompareResult>()
            var totalAdded = 0
            var totalRemoved = 0
            var changedPages = 0

            for (i in 0 until maxPages) {
                coroutineContext.ensureActive()
                val existsA = i < firstTexts.size
                val existsB = i < secondTexts.size
                val textA = firstTexts.getOrNull(i).orEmpty()
                val textB = secondTexts.getOrNull(i).orEmpty()
                val linesA = splitMeaningfulLines(textA)
                val linesB = splitMeaningfulLines(textB)

                val diff = computeLineDiff(linesA, linesB)
                val added = diff.count { it.type == DiffLineType.ADDED }
                val removed = diff.count { it.type == DiffLineType.REMOVED }
                totalAdded += added
                totalRemoved += removed

                val pageRes = PageCompareResult(
                    pageNumber = i + 1,
                    existsInFirst = existsA,
                    existsInSecond = existsB,
                    firstCharCount = textA.count { !it.isWhitespace() },
                    secondCharCount = textB.count { !it.isWhitespace() },
                    lines = diff,
                    addedCount = added,
                    removedCount = removed,
                )
                if (pageRes.hasDifferences) changedPages++
                pageResults.add(pageRes)
            }

            ComparePdfOutcome.Success(
                PdfCompareSummary(
                    firstName = firstName,
                    secondName = secondName,
                    firstPageCount = firstTexts.size,
                    secondPageCount = secondTexts.size,
                    firstLikelyScanned = firstLikelyScanned,
                    secondLikelyScanned = secondLikelyScanned,
                    pages = pageResults,
                    totalAddedLines = totalAdded,
                    totalRemovedLines = totalRemoved,
                    changedPageCount = changedPages,
                ),
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: InvalidPasswordException) {
            ComparePdfOutcome.Failure(Stage5aFailureReason.PASSWORD_PROTECTED)
        } catch (_: EncryptedPdfException) {
            ComparePdfOutcome.Failure(Stage5aFailureReason.PASSWORD_PROTECTED)
        } catch (_: OutOfMemoryError) {
            ComparePdfOutcome.Failure(Stage5aFailureReason.OUT_OF_MEMORY)
        } catch (_: IOException) {
            ComparePdfOutcome.Failure(Stage5aFailureReason.CORRUPTED_FILE)
        } catch (_: Exception) {
            ComparePdfOutcome.Failure(Stage5aFailureReason.CORRUPTED_FILE)
        }
    }

    /**
     * Saves the text comparison result as a clean, multi-page report PDF in My Documents.
     * Uses Android's PdfDocument + StaticLayout so both English and Hindi Devanagari text render crisply.
     */
    suspend fun exportComparisonReportPdf(
        summary: PdfCompareSummary,
        outputBaseName: String,
        labels: CompareReportLabels,
        onProgress: (Int, Int) -> Unit,
    ): CompareReportSaveOutcome = withContext(Dispatchers.IO) {
        if (!hasEnoughStorage()) {
            return@withContext CompareReportSaveOutcome.Failure(Stage5aFailureReason.LOW_STORAGE)
        }

        val pageWidth = 595 // A4 points
        val pageHeight = 842
        val marginX = 40f
        val contentWidth = (pageWidth - marginX * 2).toInt()
        val topMargin = 44f
        val bottomLimit = pageHeight - 44f

        val pdfDoc = PdfDocument()
        val finalOut = createUniqueOutputFile(outputBaseName)

        try {
            var currentPageNum = 1
            var currentPage = pdfDoc.startPage(
                PdfDocument.PageInfo.Builder(pageWidth, pageHeight, currentPageNum).create(),
            )
            var canvas = currentPage.canvas
            var cursorY = topMargin

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(0, 143, 74)
                textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(75, 85, 99)
                textSize = 10f
            }
            val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(17, 24, 39)
                textSize = 12.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(31, 41, 55)
                textSize = 10f
            }
            val addedPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(6, 95, 70)
                textSize = 10f
            }
            val removedPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(153, 27, 27)
                textSize = 10f
            }
            val addedBgPaint = Paint().apply { color = Color.rgb(227, 249, 237) }
            val removedBgPaint = Paint().apply { color = Color.rgb(254, 226, 226) }
            val dividerPaint = Paint().apply {
                color = Color.rgb(220, 226, 222)
                strokeWidth = 1f
            }

            fun startNextPage() {
                pdfDoc.finishPage(currentPage)
                currentPageNum++
                currentPage = pdfDoc.startPage(
                    PdfDocument.PageInfo.Builder(pageWidth, pageHeight, currentPageNum).create(),
                )
                canvas = currentPage.canvas
                cursorY = topMargin
            }

            fun drawWrappedLine(text: String, paint: TextPaint, bgPaint: Paint? = null, extraSpacing: Float = 4f) {
                val safeText = text.ifEmpty { " " }
                val layout = StaticLayout.Builder
                    .obtain(safeText, 0, safeText.length, paint, contentWidth - 12)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(2f, 1f)
                    .setIncludePad(false)
                    .build()
                val neededHeight = layout.height + extraSpacing + 4f
                if (cursorY + neededHeight > bottomLimit) {
                    startNextPage()
                }
                if (bgPaint != null) {
                    canvas.drawRect(
                        marginX,
                        cursorY - 2f,
                        pageWidth - marginX,
                        cursorY + layout.height + 3f,
                        bgPaint,
                    )
                }
                canvas.save()
                canvas.translate(marginX + 6f, cursorY)
                layout.draw(canvas)
                canvas.restore()
                cursorY += neededHeight
            }

            // Report header
            drawWrappedLine(labels.reportTitle, titlePaint, extraSpacing = 6f)
            drawWrappedLine(labels.disclaimer, subPaint, extraSpacing = 8f)
            drawWrappedLine("${labels.docALabel}: ${summary.firstName}", bodyPaint, extraSpacing = 3f)
            drawWrappedLine("${labels.docBLabel}: ${summary.secondName}", bodyPaint, extraSpacing = 3f)
            drawWrappedLine(
                String.format(labels.summaryPagesFormat, summary.firstPageCount, summary.secondPageCount),
                bodyPaint,
                extraSpacing = 3f,
            )
            drawWrappedLine(
                String.format(labels.summaryChangesFormat, summary.changedPageCount, summary.totalAddedLines, summary.totalRemovedLines),
                headerPaint,
                extraSpacing = 10f,
            )
            canvas.drawLine(marginX, cursorY, pageWidth - marginX, cursorY, dividerPaint)
            cursorY += 12f

            val totalPages = max(1, summary.pages.size)
            summary.pages.forEachIndexed { idx, pageRes ->
                coroutineContext.ensureActive()
                onProgress(idx + 1, totalPages)

                drawWrappedLine(
                    String.format(labels.pageHeaderFormat, pageRes.pageNumber, pageRes.addedCount, pageRes.removedCount),
                    headerPaint,
                    extraSpacing = 6f,
                )

                when {
                    !pageRes.existsInFirst -> drawWrappedLine(labels.missingInALabel, addedPaint, addedBgPaint)
                    !pageRes.existsInSecond -> drawWrappedLine(labels.missingInBLabel, removedPaint, removedBgPaint)
                    !pageRes.hasDifferences -> drawWrappedLine(labels.identicalLabel, subPaint, extraSpacing = 6f)
                    else -> {
                        pageRes.lines.forEach { line ->
                            when (line.type) {
                                DiffLineType.ADDED -> drawWrappedLine("+ ${line.text}", addedPaint, addedBgPaint, 3f)
                                DiffLineType.REMOVED -> drawWrappedLine("- ${line.text}", removedPaint, removedBgPaint, 3f)
                                DiffLineType.UNCHANGED -> drawWrappedLine("  ${line.text}", subPaint, null, 2f)
                            }
                        }
                    }
                }
                cursorY += 8f
            }

            pdfDoc.finishPage(currentPage)

            FileOutputStream(finalOut).use { fos ->
                pdfDoc.writeTo(fos)
                fos.flush()
            }

            if (!finalOut.exists() || finalOut.length() <= 0L) {
                finalOut.delete()
                return@withContext CompareReportSaveOutcome.Failure(Stage5aFailureReason.SAVE_FAILED)
            }

            CompareReportSaveOutcome.Success(finalOut)
        } catch (ce: CancellationException) {
            finalOut.delete()
            throw ce
        } catch (_: OutOfMemoryError) {
            finalOut.delete()
            CompareReportSaveOutcome.Failure(Stage5aFailureReason.OUT_OF_MEMORY)
        } catch (_: IOException) {
            finalOut.delete()
            CompareReportSaveOutcome.Failure(
                if (!hasEnoughStorage()) Stage5aFailureReason.LOW_STORAGE else Stage5aFailureReason.SAVE_FAILED,
            )
        } catch (_: Exception) {
            finalOut.delete()
            CompareReportSaveOutcome.Failure(Stage5aFailureReason.SAVE_FAILED)
        } finally {
            runCatching { pdfDoc.close() }
        }
    }

    private suspend fun extractPageTexts(
        file: File,
        onPageProgress: (Int, Int) -> Unit,
    ): List<String> {
        val results = mutableListOf<String>()
        PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
            if (doc.isEncrypted) {
                throw EncryptedPdfException()
            }
            val total = doc.numberOfPages
            val stripper = PDFTextStripper().apply {
                sortByPosition = true
            }
            for (pageOneBased in 1..total) {
                coroutineContext.ensureActive()
                onPageProgress(pageOneBased, total)
                stripper.startPage = pageOneBased
                stripper.endPage = pageOneBased
                val text = runCatching { stripper.getText(doc) }.getOrDefault("")
                results.add(text)
            }
        }
        return results
    }

    private fun splitMeaningfulLines(raw: String): List<String> {
        return raw
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .split('\n')
            .map { it.trim().replace(Regex("\\s+"), " ") }
            .filter { it.isNotEmpty() }
    }

    /**
     * Computes a clean line-level diff using Longest Common Subsequence for typical PDF pages,
     * with a bounded fallback for very large pages to stay fast and memory-safe on mobile.
     */
    private fun computeLineDiff(linesA: List<String>, linesB: List<String>): List<DiffLine> {
        if (linesA.isEmpty() && linesB.isEmpty()) return emptyList()
        if (linesA.isEmpty()) return linesB.map { DiffLine(DiffLineType.ADDED, it) }
        if (linesB.isEmpty()) return linesA.map { DiffLine(DiffLineType.REMOVED, it) }

        if (linesA.size <= MAX_LCS_LINES && linesB.size <= MAX_LCS_LINES) {
            return lcsDiff(linesA, linesB)
        }

        // Fast bounded fallback for extremely dense pages (>220 lines per single page)
        val setB = linesB.groupingBy { it }.eachCount().toMutableMap()
        val setA = linesA.groupingBy { it }.eachCount().toMutableMap()
        val output = mutableListOf<DiffLine>()
        linesA.forEach { line ->
            val rem = setB[line] ?: 0
            if (rem > 0) {
                setB[line] = rem - 1
                output.add(DiffLine(DiffLineType.UNCHANGED, line))
            } else {
                output.add(DiffLine(DiffLineType.REMOVED, line))
            }
        }
        linesB.forEach { line ->
            val rem = setA[line] ?: 0
            if (rem > 0) {
                setA[line] = rem - 1
            } else {
                output.add(DiffLine(DiffLineType.ADDED, line))
            }
        }
        return output
    }

    private fun lcsDiff(a: List<String>, b: List<String>): List<DiffLine> {
        val m = a.size
        val n = b.size
        val dp = Array(m + 1) { IntArray(n + 1) }

        for (i in m - 1 downTo 0) {
            val row = dp[i]
            val nextRow = dp[i + 1]
            val lineA = a[i]
            for (j in n - 1 downTo 0) {
                row[j] = if (lineA == b[j]) {
                    nextRow[j + 1] + 1
                } else {
                    max(nextRow[j], row[j + 1])
                }
            }
        }

        val result = ArrayList<DiffLine>(m + n)
        var i = 0
        var j = 0
        while (i < m && j < n) {
            if (a[i] == b[j]) {
                result.add(DiffLine(DiffLineType.UNCHANGED, a[i]))
                i++
                j++
            } else if (dp[i + 1][j] >= dp[i][j + 1]) {
                result.add(DiffLine(DiffLineType.REMOVED, a[i]))
                i++
            } else {
                result.add(DiffLine(DiffLineType.ADDED, b[j]))
                j++
            }
        }
        while (i < m) {
            result.add(DiffLine(DiffLineType.REMOVED, a[i]))
            i++
        }
        while (j < n) {
            result.add(DiffLine(DiffLineType.ADDED, b[j]))
            j++
        }
        return result
    }

    private fun createUniqueOutputFile(requestedBaseName: String): File {
        val docsDir = SafeFileShareHelper.getDocumentsDir(appContext)
        val stripped = requestedBaseName.trim().removeSuffix(".pdf").removeSuffix(".PDF")
        val cleanBase = stripped.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim('_', '.')
            .ifBlank { "SmartDoc_Compare_${System.currentTimeMillis()}" }
        var candidate = File(docsDir, "$cleanBase.pdf")
        var counter = 1
        while (candidate.exists()) {
            candidate = File(docsDir, "${cleanBase}_$counter.pdf")
            counter++
        }
        return candidate
    }

    private class EncryptedPdfException : Exception()
}
