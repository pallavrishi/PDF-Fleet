package com.example.tools

import android.content.Context
import com.example.convert.PdfConvertEngine
import com.example.core.SafeFileShareHelper
import com.example.ocr.OcrBatchOutcome
import com.example.ocr.OcrEngine
import com.example.ocr.OcrFailureReason
import com.example.ocr.OcrLanguage
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Local-first, text-based basic Office conversion engine for Stage 3c:
 * - PDF to Word (.docx): paragraphs per page
 * - PDF to Excel (.xlsx): column-gap & delimiter row/column detection
 * - PDF to PowerPoint (.pptx): one slide per PDF page
 *
 * Uses the PDF's text layer first; when a scanned/image-only PDF has no text layer and
 * [useOcrIfScanned] is enabled, falls back to the existing on-device Hindi/English [OcrEngine].
 */
class PdfToOfficeEngine(private val appContext: Context) {

    companion object {
        private const val MIN_REQUIRED_FREE_BYTES = 8L * 1024L * 1024L
        private val pdfBoxInitialized = AtomicBoolean(false)
        private val MULTI_SPACE_REGEX = Regex("\\s{2,}")
    }

    private val workDir: File
        get() = File(appContext.cacheDir, "stage3c_office_work").apply { mkdirs() }

    private val ocrEngine by lazy { OcrEngine(appContext) }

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

    suspend fun convertPdfToOffice(
        sourceFile: File,
        target: OfficeConversionTarget,
        useOcrIfScanned: Boolean,
        ocrLanguage: OcrLanguage,
        pageLabelPrefix: String,
        outputBaseName: String,
        onProgress: (current: Int, total: Int, isOcrPhase: Boolean) -> Unit,
    ): OfficeConvertOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (!sourceFile.exists() || !sourceFile.isFile || sourceFile.length() <= 0L) {
            return@withContext OfficeConvertOutcome.Failure(Stage3cFailureReason.READ_FAILED)
        }
        if (!hasValidPdfHeader(sourceFile)) {
            return@withContext OfficeConvertOutcome.Failure(Stage3cFailureReason.CORRUPTED_FILE)
        }
        if (!hasEnoughStorage(MIN_REQUIRED_FREE_BYTES)) {
            return@withContext OfficeConvertOutcome.Failure(Stage3cFailureReason.LOW_STORAGE)
        }

        val tempOut = File(workDir, "office_${UUID.randomUUID()}.${target.extension}")
        try {
            var totalPages = 0
            val pageTexts = mutableListOf<String>()
            var meaningfulChars = 0

            // Step 1: Extract text layer via PDFBox
            PDDocument.load(sourceFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                if (doc.isEncrypted) {
                    return@withContext OfficeConvertOutcome.Failure(Stage3cFailureReason.PASSWORD_PROTECTED)
                }
                totalPages = doc.numberOfPages
                if (totalPages <= 0) {
                    return@withContext OfficeConvertOutcome.Failure(Stage3cFailureReason.CORRUPTED_FILE)
                }

                val stripper: PDFTextStripper = if (target == OfficeConversionTarget.EXCEL_XLSX) {
                    ColumnAwarePdfTextStripper()
                } else {
                    PDFTextStripper().apply { sortByPosition = true }
                }

                for (pageNum in 1..totalPages) {
                    coroutineContext.ensureActive()
                    onProgress(pageNum, totalPages, false)
                    stripper.startPage = pageNum
                    stripper.endPage = pageNum
                    val text = runCatching { stripper.getText(doc) }.getOrDefault("")
                        .replace("\r\n", "\n")
                        .replace("\r", "\n")
                        .trim()
                    meaningfulChars += PdfConvertEngine.countMeaningfulCharacters(text)
                    pageTexts.add(text)
                }
            }

            // Step 2: Optional on-device Hindi/English OCR fallback for scanned PDFs
            var usedOcr = false
            val finalPageTexts: List<String> = if (meaningfulChars < 5) {
                if (!useOcrIfScanned) {
                    return@withContext OfficeConvertOutcome.Failure(Stage3cFailureReason.NO_TEXT_FOUND)
                }
                usedOcr = true
                when (
                    val ocrOutcome = ocrEngine.runOcrOnPdfFile(
                        pdfFile = sourceFile,
                        language = ocrLanguage,
                        onProgress = { cur, tot -> onProgress(cur, tot, true) },
                    )
                ) {
                    is OcrBatchOutcome.Success -> ocrOutcome.pages.map { it.text }
                    is OcrBatchOutcome.Failure -> {
                        val reason = when (ocrOutcome.reason) {
                            OcrFailureReason.LOW_MEMORY -> Stage3cFailureReason.OUT_OF_MEMORY
                            OcrFailureReason.NO_TEXT_FOUND,
                            OcrFailureReason.BLURRY_NO_TEXT,
                            -> Stage3cFailureReason.NO_TEXT_FOUND
                            else -> Stage3cFailureReason.READ_FAILED
                        }
                        return@withContext OfficeConvertOutcome.Failure(reason)
                    }
                }
            } else {
                pageTexts
            }

            val totalMeaningfulAfter = finalPageTexts.sumOf {
                PdfConvertEngine.countMeaningfulCharacters(it)
            }
            if (totalMeaningfulAfter == 0) {
                return@withContext OfficeConvertOutcome.Failure(Stage3cFailureReason.NO_TEXT_FOUND)
            }

            // Step 3: Write basic OOXML output
            coroutineContext.ensureActive()
            when (target) {
                OfficeConversionTarget.WORD_DOCX -> {
                    OfficeDocumentWriter.writeDocx(
                        pageTexts = finalPageTexts,
                        outputFile = tempOut,
                    )
                }
                OfficeConversionTarget.EXCEL_XLSX -> {
                    val rowsByPage = finalPageTexts.map { parsePageTextToRows(it) }
                    OfficeDocumentWriter.writeXlsx(
                        pageRows = rowsByPage,
                        pageHeaderPrefix = pageLabelPrefix,
                        outputFile = tempOut,
                    )
                }
                OfficeConversionTarget.PPT_PPTX -> {
                    OfficeDocumentWriter.writePptx(
                        pageTexts = finalPageTexts,
                        slideTitlePrefix = pageLabelPrefix,
                        outputFile = tempOut,
                    )
                }
            }

            if (!tempOut.exists() || tempOut.length() <= 0L) {
                return@withContext OfficeConvertOutcome.Failure(Stage3cFailureReason.SAVE_FAILED)
            }

            val finalOut = createUniqueOutputFile(outputBaseName, target.extension)
            if (!moveOrCopyToOutput(tempOut, finalOut)) {
                return@withContext OfficeConvertOutcome.Failure(Stage3cFailureReason.SAVE_FAILED)
            }

            OfficeConvertOutcome.Success(
                savedFile = finalOut,
                pageCount = totalPages.coerceAtLeast(finalPageTexts.size),
                usedOcr = usedOcr,
                ocrLanguage = if (usedOcr) ocrLanguage else null,
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: InvalidPasswordException) {
            OfficeConvertOutcome.Failure(Stage3cFailureReason.PASSWORD_PROTECTED)
        } catch (_: OutOfMemoryError) {
            OfficeConvertOutcome.Failure(Stage3cFailureReason.OUT_OF_MEMORY)
        } catch (_: IOException) {
            OfficeConvertOutcome.Failure(
                if (!hasEnoughStorage()) Stage3cFailureReason.LOW_STORAGE else Stage3cFailureReason.SAVE_FAILED,
            )
        } catch (_: Exception) {
            OfficeConvertOutcome.Failure(Stage3cFailureReason.CORRUPTED_FILE)
        } finally {
            tempOut.delete()
        }
    }

    internal fun parsePageTextToRows(pageText: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        for (rawLine in pageText.split('\n')) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val cols = when {
                line.contains('\t') -> line.split('\t').map { it.trim() }
                line.contains('|') -> line.split('|').map { it.trim() }.filter { it.isNotEmpty() }
                MULTI_SPACE_REGEX.containsMatchIn(line) -> line.split(MULTI_SPACE_REGEX).map { it.trim() }
                else -> listOf(line)
            }
            val cleaned = cols.dropLastWhile { it.isEmpty() }
            if (cleaned.isNotEmpty()) {
                rows.add(cleaned)
            }
        }
        return rows
    }

    fun close() {
        runCatching { ocrEngine.close() }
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
            .replace(Regex("\\.(pdf|docx|xlsx|pptx|txt)$", RegexOption.IGNORE_CASE), "")
        val cleaned = stripped.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim('_', '.')
        return cleaned.ifBlank { "SmartDoc_${System.currentTimeMillis()}" }
    }

    private fun hasValidPdfHeader(file: File): Boolean {
        val headerBytes = ByteArray(1024)
        val read = runCatching {
            FileInputStream(file).use { it.read(headerBytes) }
        }.getOrDefault(-1)
        if (read < 5) return false
        return String(headerBytes, 0, read, Charsets.ISO_8859_1).contains("%PDF-")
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

    /**
     * Lightweight [PDFTextStripper] subclass that inserts a tab character (`\t`) when a notable
     * horizontal gap separates two runs on the same visual line, enabling basic column separation
     * in Excel (.xlsx) exports.
     */
    private class ColumnAwarePdfTextStripper : PDFTextStripper() {
        init {
            sortByPosition = true
        }

        override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
            if (text.isNullOrEmpty() || textPositions.isNullOrEmpty()) {
                super.writeString(text, textPositions)
                return
            }
            val sb = StringBuilder(text.length + 8)
            var prevEndX = -1f
            for (pos in textPositions) {
                val x = pos.xDirAdj
                val width = pos.widthDirAdj
                val spaceW = pos.widthOfSpace.takeIf { it > 0.5f } ?: (pos.fontSizeInPt * 0.35f)
                if (prevEndX >= 0f) {
                    val gap = x - prevEndX
                    if (gap > spaceW * 2.1f) {
                        sb.append('\t')
                    }
                }
                sb.append(pos.unicode)
                prevEndX = max(prevEndX, x + width)
            }
            output.write(sb.toString())
        }
    }
}
