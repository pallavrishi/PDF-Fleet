package com.example.stage5b

import android.content.Context
import com.example.core.SafeFileShareHelper
import com.example.ocr.OcrDocumentStore
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * On-device Smart Search engine across all saved documents in Smart Doc:
 * - Searches PDF embedded text layers (page by page)
 * - Searches Stage 2c saved OCR text linked to saved documents
 * - Searches saved plain .txt documents
 *
 * Runs 100% on-device in background IO dispatcher with cancellation & OOM safety.
 */
class SmartSearchEngine(
    private val appContext: Context,
) {
    companion object {
        private const val MAX_RESULTS = 200
        private const val MAX_TXT_SIZE_BYTES = 4L * 1024L * 1024L
        private const val SNIPPET_RADIUS_BEFORE = 42
        private const val SNIPPET_RADIUS_AFTER = 88
        private val pdfBoxInitialized = AtomicBoolean(false)
    }

    private val ocrStore = OcrDocumentStore(appContext)

    private fun ensurePdfBoxInitialized() {
        if (pdfBoxInitialized.compareAndSet(false, true)) {
            PDFBoxResourceLoader.init(appContext)
        }
    }

    suspend fun searchAllSavedDocuments(
        rawQuery: String,
        onProgress: (scannedDocs: Int, totalDocs: Int, currentDocName: String) -> Unit,
    ): SmartSearchOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        val query = rawQuery.trim()
        if (query.isEmpty()) {
            return@withContext SmartSearchOutcome(
                query = "",
                results = emptyList(),
                searchedDocumentCount = 0,
                skippedLockedCount = 0,
                skippedUnreadableCount = 0,
            )
        }

        val docsDir = SafeFileShareHelper.getDocumentsDir(appContext)
        val savedFiles = docsDir.listFiles()
            ?.filter { it.isFile && it.length() > 0L }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()

        val searchableFiles = savedFiles.filter { file ->
            val ext = file.extension.lowercase()
            ext == "pdf" || ext == "txt" || ocrStore.hasOcrForMyDocumentBlocking(file)
        }

        val results = mutableListOf<SmartSearchResultItem>()
        var skippedLocked = 0
        var skippedUnreadable = 0
        val total = searchableFiles.size

        searchableFiles.forEachIndexed { index, file ->
            coroutineContext.ensureActive()
            onProgress(index + 1, total, file.name)
            if (results.size >= MAX_RESULTS) return@forEachIndexed

            val contentUri = runCatching { SafeFileShareHelper.getContentUri(appContext, file) }
                .getOrNull() ?: return@forEachIndexed
            val ext = file.extension.lowercase()

            when (ext) {
                "pdf" -> {
                    val matchedPdfPages = mutableSetOf<Int>()
                    if (hasValidPdfHeader(file)) {
                        try {
                            PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                                if (doc.isEncrypted) {
                                    skippedLocked++
                                } else {
                                    val pageCount = doc.numberOfPages
                                    val stripper = PDFTextStripper()
                                    for (pageNum in 1..pageCount) {
                                        coroutineContext.ensureActive()
                                        if (results.size >= MAX_RESULTS) break
                                        stripper.startPage = pageNum
                                        stripper.endPage = pageNum
                                        val pageText = runCatching { stripper.getText(doc) }.getOrDefault("")
                                        val match = findMatchSnippet(pageText, query)
                                        if (match != null) {
                                            matchedPdfPages.add(pageNum)
                                            results.add(
                                                SmartSearchResultItem(
                                                    file = file,
                                                    displayName = file.name,
                                                    contentUri = contentUri,
                                                    isPdf = true,
                                                    isTxt = false,
                                                    pageNumber = pageNum,
                                                    pageIndex = pageNum - 1,
                                                    snippet = match.snippet,
                                                    highlightStart = match.highlightStart,
                                                    highlightEnd = match.highlightEnd,
                                                    sourceType = SmartSearchSourceType.PDF_TEXT,
                                                    matchCountOnPage = match.matchCount,
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                        } catch (_: InvalidPasswordException) {
                            skippedLocked++
                        } catch (_: OutOfMemoryError) {
                            skippedUnreadable++
                        } catch (_: Exception) {
                            skippedUnreadable++
                        }
                    } else {
                        skippedUnreadable++
                    }

                    // Also search Stage 2c saved OCR text linked to this PDF (for pages not already matched via PDF text)
                    val ocrRecord = ocrStore.loadRecordForMyDocumentBlocking(file)
                    if (ocrRecord != null) {
                        for (page in ocrRecord.pages) {
                            coroutineContext.ensureActive()
                            if (results.size >= MAX_RESULTS) break
                            if (matchedPdfPages.contains(page.pageNumber)) continue
                            val match = findMatchSnippet(page.text, query)
                            if (match != null) {
                                results.add(
                                    SmartSearchResultItem(
                                        file = file,
                                        displayName = file.name,
                                        contentUri = contentUri,
                                        isPdf = true,
                                        isTxt = false,
                                        pageNumber = page.pageNumber.coerceAtLeast(1),
                                        pageIndex = (page.pageNumber - 1).coerceAtLeast(0),
                                        snippet = match.snippet,
                                        highlightStart = match.highlightStart,
                                        highlightEnd = match.highlightEnd,
                                        sourceType = SmartSearchSourceType.OCR_TEXT,
                                        matchCountOnPage = match.matchCount,
                                    ),
                                )
                            }
                        }
                    }
                }

                "txt" -> {
                    if (file.length() <= MAX_TXT_SIZE_BYTES) {
                        try {
                            val text = file.readText(Charsets.UTF_8)
                            val match = findMatchSnippet(text, query)
                            if (match != null) {
                                results.add(
                                    SmartSearchResultItem(
                                        file = file,
                                        displayName = file.name,
                                        contentUri = contentUri,
                                        isPdf = false,
                                        isTxt = true,
                                        pageNumber = 1,
                                        pageIndex = 0,
                                        snippet = match.snippet,
                                        highlightStart = match.highlightStart,
                                        highlightEnd = match.highlightEnd,
                                        sourceType = SmartSearchSourceType.TXT_FILE,
                                        matchCountOnPage = match.matchCount,
                                    ),
                                )
                            }
                        } catch (_: OutOfMemoryError) {
                            skippedUnreadable++
                        } catch (_: Exception) {
                            skippedUnreadable++
                        }
                    }
                }

                else -> {
                    // Saved image/other doc that has a linked Stage 2c OCR record
                    val ocrRecord = ocrStore.loadRecordForMyDocumentBlocking(file)
                    if (ocrRecord != null) {
                        for (page in ocrRecord.pages) {
                            coroutineContext.ensureActive()
                            if (results.size >= MAX_RESULTS) break
                            val match = findMatchSnippet(page.text, query)
                            if (match != null) {
                                results.add(
                                    SmartSearchResultItem(
                                        file = file,
                                        displayName = file.name,
                                        contentUri = contentUri,
                                        isPdf = false,
                                        isTxt = false,
                                        pageNumber = page.pageNumber.coerceAtLeast(1),
                                        pageIndex = (page.pageNumber - 1).coerceAtLeast(0),
                                        snippet = match.snippet,
                                        highlightStart = match.highlightStart,
                                        highlightEnd = match.highlightEnd,
                                        sourceType = SmartSearchSourceType.OCR_TEXT,
                                        matchCountOnPage = match.matchCount,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }

        SmartSearchOutcome(
            query = query,
            results = results,
            searchedDocumentCount = total,
            skippedLockedCount = skippedLocked,
            skippedUnreadableCount = skippedUnreadable,
        )
    }

    private data class SnippetMatch(
        val snippet: String,
        val highlightStart: Int,
        val highlightEnd: Int,
        val matchCount: Int,
    )

    private fun findMatchSnippet(rawText: String, query: String): SnippetMatch? {
        if (rawText.isBlank() || query.isBlank()) return null
        val normalized = rawText.replace(Regex("\\s+"), " ").trim()
        val firstIndex = normalized.indexOf(query, startIndex = 0, ignoreCase = true)
        if (firstIndex < 0) return null

        var count = 0
        var cursor = firstIndex
        while (cursor >= 0) {
            count++
            cursor = normalized.indexOf(query, startIndex = cursor + query.length, ignoreCase = true)
        }

        val start = (firstIndex - SNIPPET_RADIUS_BEFORE).coerceAtLeast(0)
        val end = (firstIndex + query.length + SNIPPET_RADIUS_AFTER).coerceAtMost(normalized.length)
        val prefix = if (start > 0) "…" else ""
        val suffix = if (end < normalized.length) "…" else ""
        val body = normalized.substring(start, end)
        val snippet = "$prefix$body$suffix"
        val hlStart = prefix.length + (firstIndex - start)
        val hlEnd = (hlStart + query.length).coerceAtMost(snippet.length)

        return SnippetMatch(
            snippet = snippet,
            highlightStart = hlStart,
            highlightEnd = hlEnd,
            matchCount = count,
        )
    }

    private fun hasValidPdfHeader(file: File): Boolean {
        val headerBytes = ByteArray(1024)
        val read = runCatching {
            FileInputStream(file).use { it.read(headerBytes) }
        }.getOrDefault(-1)
        if (read < 5) return false
        return String(headerBytes, 0, read, Charsets.ISO_8859_1).contains("%PDF-")
    }
}
