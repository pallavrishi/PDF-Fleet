package com.example.stage6

import android.content.Context
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class CachedAiSummary(
    val summaryText: String,
    val savedAtMs: Long,
    val inclusionNotice: AiInclusionNotice? = null,
)

/**
 * Local-only disk cache for AI summaries and OCR translations inside app-private filesDir.
 *
 * Repeat requests for the same document + summary type + output language (or identical OCR text
 * + target language) are served instantly from device storage with 0 Firebase AI calls and
 * 0 daily quota consumed.
 */
class AiLocalCacheStore(
    private val appContext: Context,
    private val maxSummaryEntries: Int = DEFAULT_MAX_SUMMARY_ENTRIES,
    private val maxTranslationEntries: Int = DEFAULT_MAX_TRANSLATION_ENTRIES,
    private val ttlMs: Long = DEFAULT_TTL_MS,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
) {

    companion object {
        const val DEFAULT_MAX_SUMMARY_ENTRIES = 40
        const val DEFAULT_MAX_TRANSLATION_ENTRIES = 80
        const val DEFAULT_TTL_MS = 30L * 24L * 60L * 60L * 1_000L // 30 days
        private val ioLock = Any()
    }

    private val summaryCacheDir: File
        get() = File(appContext.filesDir, "ai_summary_cache").apply { mkdirs() }

    private val translationCacheDir: File
        get() = File(appContext.filesDir, "ai_translation_cache").apply { mkdirs() }

    fun buildSummaryCacheKey(
        document: AiDocumentContext,
        summaryType: AiSummaryType,
        outputLanguage: AiOutputLanguage,
    ): String {
        val textDigest = sha256Hex(
            buildString {
                document.pages.forEach { page ->
                    append(page.pageNumber)
                    append(':')
                    append(page.text.trim())
                    append('\n')
                }
            },
        )
        val raw = "${document.docKey}|${document.sizeBytes}|${document.totalPages}|$textDigest|${summaryType.name}|${outputLanguage.name}"
        return sha256Hex(raw).take(32)
    }

    fun buildTranslationCacheKey(
        sourceText: String,
        targetLanguage: AiOutputLanguage,
    ): String {
        val normalized = sourceText.trim()
        return sha256Hex("${targetLanguage.name}|$normalized").take(32)
    }

    suspend fun loadSummary(cacheKey: String): CachedAiSummary? = withContext(Dispatchers.IO) {
        synchronized(ioLock) {
            val file = File(summaryCacheDir, "sum_$cacheKey.json")
            if (!file.exists()) return@withContext null
            runCatching {
                val root = JSONObject(file.readText(Charsets.UTF_8))
                val savedAt = root.optLong("savedAtMs", 0L)
                if (savedAt <= 0L || nowProvider() - savedAt > ttlMs) {
                    file.delete()
                    return@runCatching null
                }
                val summaryText = root.optString("summaryText", "")
                if (summaryText.isBlank()) {
                    file.delete()
                    return@runCatching null
                }
                val noticeObj = root.optJSONObject("inclusionNotice")
                val notice = noticeObj?.let {
                    AiInclusionNotice(
                        includedPagesCount = it.optInt("includedPagesCount", 0),
                        totalPages = it.optInt("totalPages", 0),
                        chunkCount = it.optInt("chunkCount", 1),
                        isTruncated = it.optBoolean("isTruncated", false),
                        pageRangeSummary = it.optString("pageRangeSummary", ""),
                    )
                }
                // Refresh mtime for LRU ordering
                file.setLastModified(nowProvider())
                CachedAiSummary(
                    summaryText = summaryText,
                    savedAtMs = savedAt,
                    inclusionNotice = notice,
                )
            }.getOrNull()
        }
    }

    suspend fun saveSummary(
        cacheKey: String,
        documentName: String,
        summaryType: AiSummaryType,
        outputLanguage: AiOutputLanguage,
        summaryText: String,
        inclusionNotice: AiInclusionNotice?,
    ): Boolean = withContext(Dispatchers.IO) {
        if (summaryText.isBlank()) return@withContext false
        synchronized(ioLock) {
            runCatching {
                val now = nowProvider()
                val root = JSONObject().apply {
                    put("documentName", documentName)
                    put("summaryType", summaryType.name)
                    put("outputLanguage", outputLanguage.name)
                    put("summaryText", summaryText)
                    put("savedAtMs", now)
                    if (inclusionNotice != null) {
                        put(
                            "inclusionNotice",
                            JSONObject().apply {
                                put("includedPagesCount", inclusionNotice.includedPagesCount)
                                put("totalPages", inclusionNotice.totalPages)
                                put("chunkCount", inclusionNotice.chunkCount)
                                put("isTruncated", inclusionNotice.isTruncated)
                                put("pageRangeSummary", inclusionNotice.pageRangeSummary)
                            },
                        )
                    }
                }
                val target = File(summaryCacheDir, "sum_$cacheKey.json")
                writeAtomically(summaryCacheDir, target, root.toString())
                pruneDirectory(summaryCacheDir, maxSummaryEntries)
                true
            }.getOrDefault(false)
        }
    }

    suspend fun loadTranslation(
        sourceText: String,
        targetLanguage: AiOutputLanguage,
    ): String? = withContext(Dispatchers.IO) {
        if (sourceText.isBlank()) return@withContext null
        synchronized(ioLock) {
            val key = buildTranslationCacheKey(sourceText, targetLanguage)
            val file = File(translationCacheDir, "tr_$key.json")
            if (!file.exists()) return@withContext null
            runCatching {
                val root = JSONObject(file.readText(Charsets.UTF_8))
                val savedAt = root.optLong("savedAtMs", 0L)
                if (savedAt <= 0L || nowProvider() - savedAt > ttlMs) {
                    file.delete()
                    return@runCatching null
                }
                val translated = root.optString("translatedText", "")
                if (translated.isBlank()) {
                    file.delete()
                    return@runCatching null
                }
                file.setLastModified(nowProvider())
                translated
            }.getOrNull()
        }
    }

    suspend fun saveTranslation(
        sourceText: String,
        targetLanguage: AiOutputLanguage,
        translatedText: String,
    ): Boolean = withContext(Dispatchers.IO) {
        if (sourceText.isBlank() || translatedText.isBlank()) return@withContext false
        synchronized(ioLock) {
            runCatching {
                val key = buildTranslationCacheKey(sourceText, targetLanguage)
                val root = JSONObject().apply {
                    put("targetLanguage", targetLanguage.name)
                    put("translatedText", translatedText)
                    put("savedAtMs", nowProvider())
                }
                val target = File(translationCacheDir, "tr_$key.json")
                writeAtomically(translationCacheDir, target, root.toString())
                pruneDirectory(translationCacheDir, maxTranslationEntries)
                true
            }.getOrDefault(false)
        }
    }

    suspend fun clearAll(): Int = withContext(Dispatchers.IO) {
        synchronized(ioLock) {
            runCatching {
                var count = 0
                summaryCacheDir.listFiles()?.forEach { file ->
                    if (file.isFile && file.delete()) count++
                }
                translationCacheDir.listFiles()?.forEach { file ->
                    if (file.isFile && file.delete()) count++
                }
                count
            }.getOrDefault(0)
        }
    }

    private fun writeAtomically(dir: File, target: File, content: String) {
        val tmp = File(dir, "${target.name}.${UUID.randomUUID()}.tmp")
        tmp.writeText(content, Charsets.UTF_8)
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }

    private fun pruneDirectory(dir: File, maxEntries: Int) {
        val files = dir.listFiles()?.filter { it.isFile && it.name.endsWith(".json") } ?: return
        if (files.size <= maxEntries) return
        files.sortedBy { it.lastModified() }
            .take(files.size - maxEntries)
            .forEach { it.delete() }
    }

    private fun sha256Hex(input: String): String {
        return MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }
}
