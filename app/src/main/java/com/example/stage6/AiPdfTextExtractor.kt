package com.example.stage6

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.ocr.OcrBatchOutcome
import com.example.ocr.OcrDocumentStore
import com.example.ocr.OcrEngine
import com.example.ocr.OcrFailureReason
import com.example.ocr.OcrLanguage
import com.example.ocr.OcrPageResult
import com.example.ocr.SavedOcrRecord
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

sealed interface AiDocumentLoadOutcome {
    data class Ready(val document: AiDocumentContext) : AiDocumentLoadOutcome
    data class Failure(val reason: AiErrorReason) : AiDocumentLoadOutcome
}

data class PreparedChatContext(
    val documentText: String,
    val notice: AiInclusionNotice,
)

data class PreparedSummaryChunks(
    val chunks: List<String>,
    val notice: AiInclusionNotice,
)

/**
 * Extracts text 100% locally from PDFs (PDFBox text layer -> existing saved OCR -> optional on-device ML Kit OCR)
 * and prepares safe size-bounded text slices/chunks for large documents.
 */
class AiPdfTextExtractor(private val appContext: Context) {

    companion object {
        const val MAX_CHAT_CONTEXT_CHARS = 45_000
        const val SUMMARY_DIRECT_MAX_CHARS = 45_000
        const val SUMMARY_CHUNK_CHARS = 35_000
        const val SUMMARY_MAX_CHUNKS = 3
        const val MAX_SUMMARY_PAGES = 120
        const val MAX_OCR_PAGES = 40
        private const val MIN_MEANINGFUL_CHARS = 20
        private val pdfBoxInitialized = AtomicBoolean(false)
    }

    private val workDir: File
        get() = File(appContext.cacheDir, "stage6_ai_work").apply { mkdirs() }

    private val ocrStore = OcrDocumentStore(appContext)
    private val ocrEngine = OcrEngine(appContext)

    private fun ensurePdfBoxInitialized() {
        if (pdfBoxInitialized.compareAndSet(false, true)) {
            PDFBoxResourceLoader.init(appContext)
        }
    }

    suspend fun loadFromLocalFile(
        file: File,
        displayNameOverride: String? = null,
    ): AiDocumentLoadOutcome = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() <= 0L) {
            return@withContext AiDocumentLoadOutcome.Failure(AiErrorReason.CORRUPTED_FILE)
        }
        val name = displayNameOverride?.takeIf { it.isNotBlank() } ?: file.name
        val docKey = "local:${file.name}:${file.length()}"
        extractFromFileInternal(
            workingFile = file,
            originalLocalFile = file,
            displayName = name,
            sizeBytes = file.length(),
            docKey = docKey,
            sourceUriString = null,
        )
    }

    suspend fun loadFromUri(uri: Uri): AiDocumentLoadOutcome = withContext(Dispatchers.IO) {
        val (displayName, reportedSize) = queryUriMetadata(uri)
        val workingFile = copyUriToWorkFile(uri, displayName)
            ?: return@withContext AiDocumentLoadOutcome.Failure(AiErrorReason.CORRUPTED_FILE)
        val actualSize = if (workingFile.length() > 0L) workingFile.length() else reportedSize
        val docKey = "uri:$displayName:$actualSize"
        extractFromFileInternal(
            workingFile = workingFile,
            originalLocalFile = null,
            displayName = displayName,
            sizeBytes = actualSize,
            docKey = docKey,
            sourceUriString = uri.toString(),
        )
    }

    private suspend fun extractFromFileInternal(
        workingFile: File,
        originalLocalFile: File?,
        displayName: String,
        sizeBytes: Long,
        docKey: String,
        sourceUriString: String?,
    ): AiDocumentLoadOutcome {
        ensurePdfBoxInitialized()
        return try {
            val (totalPages, extractedPages) = PDDocument.load(
                workingFile,
                MemoryUsageSetting.setupTempFileOnly(),
            ).use { document ->
                if (document.isEncrypted) {
                    return AiDocumentLoadOutcome.Failure(AiErrorReason.PASSWORD_PROTECTED)
                }
                val count = document.numberOfPages
                if (count <= 0) {
                    return AiDocumentLoadOutcome.Failure(AiErrorReason.CORRUPTED_FILE)
                }
                val stripper = PDFTextStripper().apply {
                    sortByPosition = true
                }
                val pagesToRead = count.coerceAtMost(200)
                val pages = ArrayList<AiPdfPage>(pagesToRead)
                var accumulatedChars = 0
                val maxTotalChars = 500_000
                for (pageNum in 1..pagesToRead) {
                    coroutineContext.ensureActive()
                    if (accumulatedChars >= maxTotalChars) break
                    stripper.startPage = pageNum
                    stripper.endPage = pageNum
                    val raw = runCatching { stripper.getText(document) }.getOrDefault("")
                    val remaining = (maxTotalChars - accumulatedChars).coerceAtLeast(0)
                    val cleaned = normalizePageText(raw).take(remaining)
                    accumulatedChars += cleaned.length
                    pages.add(AiPdfPage(pageNumber = pageNum, text = cleaned))
                }
                count to pages
            }

            val meaningfulCount = countMeaningfulChars(extractedPages)
            if (meaningfulCount >= MIN_MEANINGFUL_CHARS) {
                val totalChars = extractedPages.sumOf { it.text.length }
                return AiDocumentLoadOutcome.Ready(
                    AiDocumentContext(
                        docKey = docKey,
                        workingFile = workingFile,
                        originalLocalFile = originalLocalFile,
                        displayName = displayName,
                        sizeBytes = sizeBytes,
                        totalPages = totalPages,
                        pages = extractedPages,
                        textSource = AiTextSource.PDF_TEXT_LAYER,
                        totalChars = totalChars,
                        isLargeDocument = totalChars > MAX_CHAT_CONTEXT_CHARS || totalPages > 30,
                    ),
                )
            }

            // Fallback: check existing saved OCR record in OcrDocumentStore
            val savedOcr = findSavedOcr(originalLocalFile, sourceUriString, displayName)
            if (savedOcr != null && savedOcr.pages.any { it.text.isNotBlank() }) {
                val ocrPages = savedOcr.pages.map {
                    AiPdfPage(pageNumber = it.pageNumber, text = normalizePageText(it.text))
                }
                val totalChars = ocrPages.sumOf { it.text.length }
                return AiDocumentLoadOutcome.Ready(
                    AiDocumentContext(
                        docKey = docKey,
                        workingFile = workingFile,
                        originalLocalFile = originalLocalFile,
                        displayName = displayName,
                        sizeBytes = sizeBytes,
                        totalPages = totalPages,
                        pages = ocrPages,
                        textSource = AiTextSource.SAVED_OCR,
                        totalChars = totalChars,
                        isLargeDocument = totalChars > MAX_CHAT_CONTEXT_CHARS || totalPages > 30,
                    ),
                )
            }

            // Scanned PDF with no saved OCR yet — offer on-device OCR without auto-uploading anything
            AiDocumentLoadOutcome.Ready(
                AiDocumentContext(
                    docKey = docKey,
                    workingFile = workingFile,
                    originalLocalFile = originalLocalFile,
                    displayName = displayName,
                    sizeBytes = sizeBytes,
                    totalPages = totalPages,
                    pages = extractedPages,
                    textSource = AiTextSource.SCANNED_NEEDS_OCR,
                    totalChars = 0,
                    isLargeDocument = totalPages > 30,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: InvalidPasswordException) {
            AiDocumentLoadOutcome.Failure(AiErrorReason.PASSWORD_PROTECTED)
        } catch (_: OutOfMemoryError) {
            AiDocumentLoadOutcome.Failure(AiErrorReason.CORRUPTED_FILE)
        } catch (_: Exception) {
            AiDocumentLoadOutcome.Failure(AiErrorReason.CORRUPTED_FILE)
        }
    }

    suspend fun runOnDeviceOcrForDocument(
        document: AiDocumentContext,
        onProgress: (current: Int, total: Int) -> Unit,
    ): AiDocumentLoadOutcome = withContext(Dispatchers.IO) {
        when (val outcome = ocrEngine.runOcrOnPdfFile(document.workingFile, OcrLanguage.AUTO_BOTH, onProgress)) {
            is OcrBatchOutcome.Success -> {
                val pages = outcome.pages.map {
                    AiPdfPage(pageNumber = it.pageNumber, text = normalizePageText(it.text))
                }
                val meaningful = countMeaningfulChars(pages)
                if (meaningful < 5) {
                    return@withContext AiDocumentLoadOutcome.Failure(AiErrorReason.EMPTY_TEXT)
                }
                // Save extracted OCR record locally if it belongs to My Documents so reuse is instant
                document.originalLocalFile?.let { localFile ->
                    val record = SavedOcrRecord(
                        documentKey = ocrStore.documentKeyForMyDocumentFile(localFile),
                        documentName = document.displayName,
                        linkedFileName = localFile.name,
                        sourceUriString = null,
                        language = OcrLanguage.AUTO_BOTH,
                        updatedAtMs = System.currentTimeMillis(),
                        pages = outcome.pages,
                        isEmbeddedInPdf = false,
                    )
                    ocrStore.saveRecord(record)
                }
                val totalChars = pages.sumOf { it.text.length }
                AiDocumentLoadOutcome.Ready(
                    document.copy(
                        pages = pages,
                        textSource = AiTextSource.ON_DEVICE_OCR,
                        totalChars = totalChars,
                        isLargeDocument = totalChars > MAX_CHAT_CONTEXT_CHARS || document.totalPages > 30,
                    ),
                )
            }

            is OcrBatchOutcome.Failure -> {
                val reason = when (outcome.reason) {
                    OcrFailureReason.CANCELLED -> AiErrorReason.CANCELLED
                    OcrFailureReason.NO_TEXT_FOUND,
                    OcrFailureReason.BLURRY_NO_TEXT -> AiErrorReason.EMPTY_TEXT
                    else -> AiErrorReason.CORRUPTED_FILE
                }
                AiDocumentLoadOutcome.Failure(reason)
            }
        }
    }

    /**
     * Builds the text payload for Chat with PDF. For large PDFs, prioritizes opening pages plus
     * pages matching keywords in the user's question so answers remain accurate within free-tier limits.
     */
    fun prepareChatContext(
        document: AiDocumentContext,
        userQuestion: String,
    ): PreparedChatContext {
        val nonEmpty = document.pages.filter { it.text.isNotBlank() }
        if (nonEmpty.isEmpty()) {
            return PreparedChatContext(
                documentText = "",
                notice = AiInclusionNotice(
                    includedPagesCount = 0,
                    totalPages = document.totalPages,
                    isTruncated = false,
                ),
            )
        }

        val fullBuilder = StringBuilder()
        var fitsCompletely = true
        for (page in nonEmpty) {
            val block = formatPageBlock(page)
            if (fullBuilder.length + block.length > MAX_CHAT_CONTEXT_CHARS) {
                fitsCompletely = false
                break
            }
            fullBuilder.append(block)
        }

        if (fitsCompletely) {
            return PreparedChatContext(
                documentText = fullBuilder.toString().trim(),
                notice = AiInclusionNotice(
                    includedPagesCount = document.totalPages,
                    totalPages = document.totalPages,
                    chunkCount = 1,
                    isTruncated = false,
                    pageRangeSummary = "1–${document.totalPages}",
                ),
            )
        }

        // Large PDF: score pages against user query keywords + keep opening pages for document overview
        val keywords = extractKeywords(userQuestion)
        val scored = nonEmpty.mapIndexed { idx, page ->
            val lower = page.text.lowercase(Locale.getDefault())
            val keywordHits = keywords.sumOf { kw -> if (lower.contains(kw)) 1 else 0 }
            val introBonus = if (idx < 3) 3 else 0
            page to (keywordHits * 5 + introBonus)
        }

        val selectedPages = mutableListOf<AiPdfPage>()
        var charBudget = 0
        // Prioritize highest-scoring pages first, then fill sequentially from start
        val prioritized = scored.sortedWith(
            compareByDescending<Pair<AiPdfPage, Int>> { it.second }.thenBy { it.first.pageNumber },
        )
        for ((page, _) in prioritized) {
            val block = formatPageBlock(page)
            if (charBudget + block.length <= MAX_CHAT_CONTEXT_CHARS) {
                selectedPages.add(page)
                charBudget += block.length
            } else if (selectedPages.isEmpty()) {
                val clipped = page.text.take(MAX_CHAT_CONTEXT_CHARS - 64)
                selectedPages.add(page.copy(text = clipped))
                charBudget = MAX_CHAT_CONTEXT_CHARS
                break
            }
        }
        selectedPages.sortBy { it.pageNumber }

        val text = buildString {
            selectedPages.forEach { append(formatPageBlock(it)) }
        }.trim()

        val rangeSummary = buildPageRangeSummary(selectedPages.map { it.pageNumber })
        return PreparedChatContext(
            documentText = text,
            notice = AiInclusionNotice(
                includedPagesCount = selectedPages.size,
                totalPages = document.totalPages,
                chunkCount = 1,
                isTruncated = selectedPages.size < document.totalPages,
                pageRangeSummary = rangeSummary,
            ),
        )
    }

    /**
     * Builds single or multi-chunk payloads for AI Summary.
     * Supports up to [SUMMARY_MAX_CHUNKS] chunks (up to ~105,000 characters / 120 pages).
     */
    fun prepareSummaryChunks(document: AiDocumentContext): PreparedSummaryChunks {
        val nonEmpty = document.pages
            .filter { it.text.isNotBlank() }
            .take(MAX_SUMMARY_PAGES)
        if (nonEmpty.isEmpty()) {
            return PreparedSummaryChunks(
                chunks = emptyList(),
                notice = AiInclusionNotice(0, document.totalPages, chunkCount = 0, isTruncated = false),
            )
        }

        val totalLen = nonEmpty.sumOf { it.text.length + 20 }
        if (totalLen <= SUMMARY_DIRECT_MAX_CHARS) {
            val text = buildString {
                nonEmpty.forEach { append(formatPageBlock(it)) }
            }.trim()
            val includedCount = nonEmpty.size
            val truncated = includedCount < document.nonEmptyPageCount || document.totalPages > MAX_SUMMARY_PAGES
            return PreparedSummaryChunks(
                chunks = listOf(text),
                notice = AiInclusionNotice(
                    includedPagesCount = if (truncated) includedCount else document.totalPages,
                    totalPages = document.totalPages,
                    chunkCount = 1,
                    isTruncated = truncated,
                    pageRangeSummary = buildPageRangeSummary(nonEmpty.map { it.pageNumber }),
                ),
            )
        }

        val chunks = mutableListOf<String>()
        val includedPageNumbers = mutableListOf<Int>()
        val currentChunk = StringBuilder()

        for (page in nonEmpty) {
            val block = formatPageBlock(page)
            if (currentChunk.isNotEmpty() && currentChunk.length + block.length > SUMMARY_CHUNK_CHARS) {
                chunks.add(currentChunk.toString().trim())
                currentChunk.clear()
                if (chunks.size >= SUMMARY_MAX_CHUNKS) {
                    break
                }
            }
            if (block.length > SUMMARY_CHUNK_CHARS && currentChunk.isEmpty()) {
                currentChunk.append(block.take(SUMMARY_CHUNK_CHARS))
                includedPageNumbers.add(page.pageNumber)
                chunks.add(currentChunk.toString().trim())
                currentChunk.clear()
                if (chunks.size >= SUMMARY_MAX_CHUNKS) {
                    break
                }
            } else {
                currentChunk.append(block)
                includedPageNumbers.add(page.pageNumber)
            }
        }
        if (currentChunk.isNotEmpty() && chunks.size < SUMMARY_MAX_CHUNKS) {
            chunks.add(currentChunk.toString().trim())
        }

        val includedCount = includedPageNumbers.size
        val truncated = includedCount < document.totalPages
        return PreparedSummaryChunks(
            chunks = chunks,
            notice = AiInclusionNotice(
                includedPagesCount = includedCount,
                totalPages = document.totalPages,
                chunkCount = chunks.size,
                isTruncated = truncated,
                pageRangeSummary = buildPageRangeSummary(includedPageNumbers),
            ),
        )
    }

    fun estimateIncludedPagesForConsent(document: AiDocumentContext, isSummary: Boolean): Pair<Int, Boolean> {
        return if (isSummary) {
            val prepared = prepareSummaryChunks(document)
            prepared.notice.includedPagesCount to prepared.notice.isTruncated
        } else {
            val prepared = prepareChatContext(document, "")
            prepared.notice.includedPagesCount to prepared.notice.isTruncated
        }
    }

    private fun formatPageBlock(page: AiPdfPage): String {
        return "[Page ${page.pageNumber}]\n${page.text}\n\n"
    }

    private fun extractKeywords(question: String): List<String> {
        val stopWords = setOf(
            "the", "and", "for", "that", "this", "with", "what", "from", "about", "into",
            "are", "was", "were", "have", "has", "can", "you", "your", "please", "tell",
            "give", "explain", "document", "pdf", "page", "pages", "क्या", "है", "हैं", "में", "का", "की", "के",
        )
        return question
            .lowercase(Locale.getDefault())
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 3 && it !in stopWords }
            .distinct()
            .take(12)
    }

    private fun buildPageRangeSummary(pageNumbers: List<Int>): String {
        if (pageNumbers.isEmpty()) return ""
        val sorted = pageNumbers.distinct().sorted()
        val parts = mutableListOf<String>()
        var start = sorted.first()
        var prev = start
        for (i in 1 until sorted.size) {
            val cur = sorted[i]
            if (cur == prev + 1) {
                prev = cur
            } else {
                parts.add(if (start == prev) "$start" else "$start–$prev")
                start = cur
                prev = cur
            }
        }
        parts.add(if (start == prev) "$start" else "$start–$prev")
        return parts.take(4).joinToString(", ") + if (parts.size > 4) "…" else ""
    }

    private fun findSavedOcr(
        localFile: File?,
        sourceUriString: String?,
        displayName: String,
    ): SavedOcrRecord? {
        if (localFile != null) {
            ocrStore.loadRecordForMyDocumentBlocking(localFile)?.let { return it }
        }
        if (!sourceUriString.isNullOrBlank()) {
            ocrStore.loadRecordBlocking("doc_uri:$sourceUriString")?.let { return it }
        }
        return ocrStore.listAllRecordsBlocking().firstOrNull {
            it.linkedFileName.equals(displayName, ignoreCase = true) ||
                it.documentName.equals(displayName, ignoreCase = true)
        }
    }

    private fun queryUriMetadata(uri: Uri): Pair<String, Long> {
        var name = "document.pdf"
        var size = 0L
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
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) {
                        cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { name = it }
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                    }
                }
            }
        }
        if (!name.lowercase(Locale.US).endsWith(".pdf")) {
            name = "$name.pdf"
        }
        return name to size
    }

    private fun copyUriToWorkFile(uri: Uri, displayName: String): File? {
        val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(60)
        val outFile = File(workDir, "${UUID.randomUUID().toString().take(8)}_$safeName")
        return runCatching {
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output, bufferSize = 16 * 1024)
                    output.flush()
                }
            } ?: return null
            if (outFile.exists() && outFile.length() > 0L) outFile else null
        }.getOrNull()
    }

    private fun normalizePageText(raw: String): String {
        return raw
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace(Regex("[ \t]+"), " ")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }

    private fun countMeaningfulChars(pages: List<AiPdfPage>): Int {
        var count = 0
        for (page in pages) {
            for (ch in page.text) {
                if (Character.isLetterOrDigit(ch)) {
                    count++
                }
            }
        }
        return count
    }

    fun close() {
        ocrEngine.close()
    }
}
