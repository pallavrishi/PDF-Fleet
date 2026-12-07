package com.example.stage6

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.example.convert.TextPdfFontSize
import com.example.convert.TextPdfPageSize
import com.example.convert.TextToPdfRenderer
import com.example.core.SafeFileShareHelper
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.google.firebase.appcheck.FirebaseAppCheck
import java.io.File
import java.io.IOException
import java.net.UnknownHostException
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

class AiServiceException(
    val reason: AiErrorReason,
    val detail: String? = null,
    cause: Throwable? = null,
) : Exception(detail ?: reason.name, cause)

/**
 * Firebase AI Logic (Gemini Developer API) wrapper for Smart Doc Stage 6.
 * Uses only free-tier models (gemini-4-hydrogen with ThinkingLevel.LOW and automatic
 * fallback to gemini-3.5-flash-lite with ThinkingLevel.MINIMAL). No API key is embedded.
 */
class GeminiAiService(private val appContext: Context) {

    companion object {
        private const val TAG = "SmartDocGeminiAi"
        private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
        private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private const val APP_CHECK_REFRESH_TIMEOUT_MS = 10_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val APP_CHECK_ERROR_PHRASES = listOf(
            "app check",
            "appcheck",
            "app attestation",
            "attestation failed",
            "token is invalid",
            "permission_denied",
            "recaptcha",
            "firebaseapp is not initialized",
            "default firebaseapp",
            "google-services.json",
        )
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded",
        )
        private val QUOTA_ERROR_PHRASES = listOf(
            "429",
            "quota",
            "rate limit",
            "resource exhausted",
            "resource_exhausted",
            "too many requests",
        )
        private val PAGE_REF_REGEX = Regex(
            "(?:Pages?|p\\.|पेज|पृष्ठ)\\s*(\\d{1,4})(?:\\s*[-–,]\\s*(\\d{1,4}))?",
            RegexOption.IGNORE_CASE,
        )

        fun extractPageReferences(text: String, maxPage: Int): List<Int> {
            if (text.isBlank() || maxPage <= 0) return emptyList()
            val found = linkedSetOf<Int>()
            PAGE_REF_REGEX.findAll(text).forEach { match ->
                val p1 = match.groupValues.getOrNull(1)?.toIntOrNull()
                val p2 = match.groupValues.getOrNull(2)?.toIntOrNull()
                if (p1 != null && p1 in 1..maxPage) {
                    found.add(p1)
                }
                if (p2 != null && p2 in 1..maxPage) {
                    found.add(p2)
                }
            }
            return found.sorted().take(8)
        }
    }

    private val textToPdfRenderer = TextToPdfRenderer(appContext)

    private val chatSystemInstruction = content {
        text(
            """
            You are PDF Fleet's helpful document assistant.
            Rules:
            1. Answer ONLY using the provided PDF document text. If the document does not contain the answer, clearly say so instead of guessing.
            2. ALWAYS reply in the exact language the user writes in:
               - If the user writes in Hindi (Devanagari) or asks in Hindi, respond in clear natural Hindi (Devanagari).
               - If the user writes in English, respond in clear natural English.
            3. Cite page numbers whenever possible using [Page X] (in English) or [पेज X] (in Hindi), matching the [Page N] markers in the text.
            4. Keep answers clear, well-structured, and easy to read on a mobile screen.
            """.trimIndent(),
        )
    }

    private val summarySystemInstruction = content {
        text(
            """
            You are PDF Fleet's document summarizer.
            Rules:
            1. Base your summary strictly on the provided document text. Do not invent facts.
            2. Follow the exact requested summary style (Short, Detailed, Key points, or Chapter-wise).
            3. Write the entire summary strictly in the requested output language (Hindi in Devanagari or English).
            4. Include page references like [Page X] or [पेज X] where helpful.
            5. Keep formatting clean and readable with headings and bullet points where appropriate.
            """.trimIndent(),
        )
    }

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstruction: Content,
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = systemInstruction,
    )

    private val primaryChatModel by lazy {
        createModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, chatSystemInstruction)
    }

    private val fallbackChatModel by lazy {
        createModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, chatSystemInstruction)
    }

    private val translationSystemInstruction = content {
        text(
            """
            You are PDF Fleet's accurate document text translator.
            Rules:
            1. Translate the provided OCR text accurately into the requested target language.
            2. When translating to Hindi, write clear, natural Hindi in Devanagari script (हिन्दी).
            3. When translating to English, write clear, natural English.
            4. Preserve line breaks, paragraph structure, bullet points, numbers, dates, and proper nouns cleanly.
            5. Output ONLY the translated text — do not add introductions, explanations, notes, or markdown code fences.
            """.trimIndent(),
        )
    }

    private val primarySummaryModel by lazy {
        createModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, summarySystemInstruction)
    }

    private val fallbackSummaryModel by lazy {
        createModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, summarySystemInstruction)
    }

    private val primaryTranslateModel by lazy {
        createModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, translationSystemInstruction)
    }

    private val fallbackTranslateModel by lazy {
        createModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, translationSystemInstruction)
    }

    fun isNetworkAvailable(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val activeNetwork = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun buildErrorMessageChain(t: Throwable): String {
        val parts = mutableListOf<String>()
        var current: Throwable? = t
        var depth = 0
        while (current != null && depth < 5) {
            current.message?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
            current = current.cause
            depth++
        }
        return parts.joinToString(" | ")
    }

    private fun isAppCheckOrAuthError(e: Exception): Boolean {
        val chain = buildErrorMessageChain(e).lowercase()
        return APP_CHECK_ERROR_PHRASES.any { it in chain } ||
            Regex("\\b(?:401|403)\\b").containsMatchIn(chain)
    }

    private data class AppCheckRefreshResult(
        val success: Boolean,
        val errorDetail: String? = null,
    )

    private suspend fun tryForceRefreshAppCheckToken(): AppCheckRefreshResult {
        return try {
            withTimeout(APP_CHECK_REFRESH_TIMEOUT_MS) {
                suspendCancellableCoroutine { cont ->
                    FirebaseAppCheck.getInstance()
                        .getAppCheckToken(/* forceRefresh = */ true)
                        .addOnSuccessListener { result ->
                            val hasToken = result?.token?.isNotBlank() == true
                            if (cont.isActive) {
                                cont.resume(
                                    AppCheckRefreshResult(
                                        success = hasToken,
                                        errorDetail = if (hasToken) null else "Empty App Check token returned.",
                                    ),
                                )
                            }
                        }
                        .addOnFailureListener { err ->
                            val msg = buildErrorMessageChain(err).ifBlank {
                                err.localizedMessage ?: "App Check token exchange failed."
                            }
                            Log.w(TAG, "App Check token refresh failed: $msg")
                            if (cont.isActive) {
                                cont.resume(AppCheckRefreshResult(success = false, errorDetail = msg))
                            }
                        }
                        .addOnCanceledListener {
                            if (cont.isActive) {
                                cont.resume(
                                    AppCheckRefreshResult(
                                        success = false,
                                        errorDetail = "App Check token request was cancelled.",
                                    ),
                                )
                            }
                        }
                }
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "App Check token refresh timed out after ${APP_CHECK_REFRESH_TIMEOUT_MS}ms")
            AppCheckRefreshResult(success = false, errorDetail = "App Check token request timed out.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "App Check token refresh threw an exception", e)
            AppCheckRefreshResult(
                success = false,
                errorDetail = buildErrorMessageChain(e).ifBlank { e.localizedMessage },
            )
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (isAppCheckOrAuthError(e)) {
            return false
        }
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = buildErrorMessageChain(e).lowercase()
            if (NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primaryProvider: () -> GenerativeModel,
        fallbackProvider: () -> GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        if (!isNetworkAvailable()) {
            throw AiServiceException(AiErrorReason.NO_INTERNET)
        }
        if (!ensureFirebaseAndAppCheckReady(appContext)) {
            throw AiServiceException(
                AiErrorReason.APP_CHECK_OR_CONFIG,
                "Firebase is not configured in this APK build (missing google-services.json resources). Rebuild the APK with app/google-services.json.",
            )
        }
        val primary = try {
            primaryProvider()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw mapException(e)
        }
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isAppCheckOrAuthError(e)) {
                Log.w(TAG, "App Check token rejected; attempting one forced App Check token refresh.")
                val refreshed = tryForceRefreshAppCheckToken()
                if (refreshed.success) {
                    return try {
                        withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
                    } catch (retryCancel: CancellationException) {
                        throw retryCancel
                    } catch (retryErr: Exception) {
                        throw mapException(retryErr)
                    }
                }
                val modeLabel = getActiveAppCheckModeLabel()
                val realDetail = refreshed.errorDetail
                    ?.takeIf { it.isNotBlank() }
                    ?.let { "[$modeLabel] $it" }
                    ?: "[$modeLabel] ${e.localizedMessage ?: "Firebase App Check token is invalid."}"
                throw AiServiceException(AiErrorReason.APP_CHECK_OR_CONFIG, realDetail, e)
            }
            if (!isTransientAiFailure(e)) {
                throw mapException(e)
            }
            Log.w(TAG, "Primary model hit transient failure; falling back to $FALLBACK_MODEL_NAME", e)
        }

        val fallback = try {
            fallbackProvider()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw mapException(e)
        }
        return try {
            withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.e(TAG, "Fallback model timed out after ${FALLBACK_TIMEOUT_MS}ms", e)
            throw AiServiceException(AiErrorReason.TIMEOUT, e.localizedMessage, e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw mapException(e)
        }
    }

    private fun mapException(e: Exception): AiServiceException {
        if (e is AiServiceException) return e
        Log.e(TAG, "Gemini AI request failed", e)
        val rawChain = buildErrorMessageChain(e)
        val msg = rawChain.lowercase()
        val cause = e.cause
        val detail = e.localizedMessage?.takeIf { it.isNotBlank() }
            ?: rawChain.takeIf { it.isNotBlank() }
        return when {
            e is UnknownHostException || cause is UnknownHostException ||
                e is IOException && ("unable to resolve host" in msg || "network" in msg) -> {
                AiServiceException(AiErrorReason.NO_INTERNET, detail, e)
            }
            e is QuotaExceededException || QUOTA_ERROR_PHRASES.any { it in msg } -> {
                AiServiceException(AiErrorReason.RATE_LIMIT_QUOTA, detail, e)
            }
            e is RequestTimeoutException || "timeout" in msg || "deadline exceeded" in msg -> {
                AiServiceException(AiErrorReason.TIMEOUT, detail, e)
            }
            isAppCheckOrAuthError(e) -> {
                AiServiceException(AiErrorReason.APP_CHECK_OR_CONFIG, detail, e)
            }
            else -> {
                AiServiceException(AiErrorReason.SERVER_ERROR, detail, e)
            }
        }
    }

    suspend fun askDocumentQuestionStream(
        documentName: String,
        documentText: String,
        priorMessages: List<AiChatMessage>,
        userQuestion: String,
        onChunk: (accumulatedText: String) -> Unit,
    ): String {
        val history = buildList {
            add(
                content("user") {
                    text(
                        "Here is the extracted text from the PDF \"$documentName\". " +
                            "Use ONLY this content to answer my questions and cite [Page X] where possible:\n\n" +
                            documentText,
                    )
                },
            )
            add(
                content("model") {
                    text(
                        "I have read the extracted text of \"$documentName\". " +
                            "Ask your question in English or Hindi and I will answer with page references.",
                    )
                },
            )
            // Keep recent conversation turns for follow-up context
            priorMessages.filterNot { it.isError }.takeLast(12).forEach { msg ->
                add(
                    content(if (msg.isUser) "user" else "model") {
                        text(msg.text)
                    },
                )
            }
        }

        val reply = runWithFallback({ primaryChatModel }, { fallbackChatModel }) { model ->
            val chat = model.startChat(history = history)
            val accumulated = StringBuilder()
            chat.sendMessageStream(userQuestion).collect { chunk ->
                currentCoroutineContext().ensureActive()
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onChunk(accumulated.toString())
                }
            }
            accumulated.toString().trim()
        }

        if (reply.isBlank()) {
            throw AiServiceException(AiErrorReason.SERVER_ERROR, "Empty AI response")
        }
        return reply
    }

    suspend fun generateSummaryStream(
        documentName: String,
        chunks: List<String>,
        summaryType: AiSummaryType,
        outputLanguage: AiOutputLanguage,
        onChunkProgress: (currentChunk: Int, totalChunks: Int) -> Unit,
        onStreamingText: (accumulatedText: String) -> Unit,
    ): String {
        if (chunks.isEmpty()) {
            throw AiServiceException(AiErrorReason.EMPTY_TEXT)
        }

        val languageDirective = when (outputLanguage) {
            AiOutputLanguage.ENGLISH -> "Write the entire response in clear, natural English."
            AiOutputLanguage.HINDI -> "Write the entire response in clear, natural Hindi using Devanagari script (हिन्दी)."
        }

        val styleDirective = when (summaryType) {
            AiSummaryType.SHORT ->
                "Write a SHORT summary: 1 concise overview paragraph (4–6 sentences) capturing the core purpose and main conclusion."
            AiSummaryType.DETAILED ->
                "Write a DETAILED summary: cover the context, main themes, important facts/figures, conclusions, and implications with clear section headings and page references."
            AiSummaryType.KEY_POINTS ->
                "Write a KEY POINTS summary: provide 6–12 crisp bullet points (using •) highlighting the most important takeaways, dates, numbers, and decisions with page references."
            AiSummaryType.CHAPTER_WISE ->
                "Write a CHAPTER-WISE / SECTION-WISE summary: group the document logically by its chapters, headings, or page ranges (e.g., Pages 1–3), summarizing each section clearly."
        }

        if (chunks.size == 1) {
            onChunkProgress(1, 1)
            val prompt = buildString {
                appendLine("Document: $documentName")
                appendLine(styleDirective)
                appendLine(languageDirective)
                appendLine()
                appendLine("Extracted Document Text:")
                append(chunks.first())
            }
            val result = runWithFallback({ primarySummaryModel }, { fallbackSummaryModel }) { model ->
                val accumulated = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    currentCoroutineContext().ensureActive()
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        onStreamingText(accumulated.toString())
                    }
                }
                accumulated.toString().trim()
            }
            if (result.isBlank()) {
                throw AiServiceException(AiErrorReason.SERVER_ERROR, "Empty summary response")
            }
            return result
        }

        // Large PDF: summarize each chunk first, then synthesize into the final formatted summary
        val totalSteps = chunks.size + 1
        val partialNotes = mutableListOf<String>()
        chunks.forEachIndexed { idx, chunkText ->
            currentCoroutineContext().ensureActive()
            onChunkProgress(idx + 1, totalSteps)
            val chunkPrompt = buildString {
                appendLine("Document: $documentName (Part ${idx + 1} of ${chunks.size})")
                appendLine("Extract the key ideas, section headings, facts, numbers, and page references from this part concisely.")
                appendLine()
                append(chunkText)
            }
            val partial = runWithFallback({ primarySummaryModel }, { fallbackSummaryModel }) { model ->
                val buf = StringBuilder()
                model.generateContentStream(chunkPrompt).collect { chunk ->
                    currentCoroutineContext().ensureActive()
                    chunk.text?.let { buf.append(it) }
                }
                buf.toString().trim()
            }
            if (partial.isNotBlank()) {
                partialNotes.add("--- Part ${idx + 1} ---\n$partial")
            }
        }

        currentCoroutineContext().ensureActive()
        onChunkProgress(totalSteps, totalSteps)
        val combinePrompt = buildString {
            appendLine("Document: $documentName")
            appendLine("Combine the following part-by-part notes into ONE cohesive final summary.")
            appendLine(styleDirective)
            appendLine(languageDirective)
            appendLine()
            append(partialNotes.joinToString("\n\n"))
        }

        val combined = runWithFallback({ primarySummaryModel }, { fallbackSummaryModel }) { model ->
            val accumulated = StringBuilder()
            model.generateContentStream(combinePrompt).collect { chunk ->
                currentCoroutineContext().ensureActive()
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onStreamingText(accumulated.toString())
                }
            }
            accumulated.toString().trim()
        }
        if (combined.isBlank()) {
            throw AiServiceException(AiErrorReason.SERVER_ERROR, "Empty summary response")
        }
        return combined
    }

    suspend fun translateTextStream(
        sourceText: String,
        targetLanguage: AiOutputLanguage,
        onStreamingText: (accumulatedText: String) -> Unit,
    ): String {
        val cleanSource = sourceText.trim()
        if (cleanSource.isBlank()) {
            throw AiServiceException(AiErrorReason.EMPTY_TEXT)
        }

        val targetDirective = when (targetLanguage) {
            AiOutputLanguage.HINDI ->
                "Translate the following extracted text into clear, natural Hindi (Devanagari script / हिन्दी). Output only the Hindi translation:"
            AiOutputLanguage.ENGLISH ->
                "Translate the following extracted text into clear, natural English. Output only the English translation:"
        }

        val prompt = buildString {
            appendLine(targetDirective)
            appendLine()
            append(cleanSource)
        }

        val translated = runWithFallback({ primaryTranslateModel }, { fallbackTranslateModel }) { model ->
            val accumulated = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                currentCoroutineContext().ensureActive()
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onStreamingText(accumulated.toString())
                }
            }
            accumulated.toString().trim()
        }

        if (translated.isBlank()) {
            throw AiServiceException(AiErrorReason.SERVER_ERROR, "Empty translation response")
        }
        return translated
    }

    suspend fun saveSummaryAsTxt(
        documentDisplayName: String,
        summaryType: AiSummaryType,
        summaryText: String,
    ): AiSavedSummaryFile? = withContext(Dispatchers.IO) {
        val docsDir = SafeFileShareHelper.getDocumentsDir(appContext)
        val stem = buildSummaryStem(documentDisplayName, summaryType)
        val target = resolveUniqueFile(docsDir, stem, "txt")
        runCatching {
            target.writeText(summaryText, Charsets.UTF_8)
            if (target.exists() && target.length() > 0L) {
                AiSavedSummaryFile(
                    file = target,
                    viewerUri = SafeFileShareHelper.getContentUri(appContext, target),
                    displayName = target.name,
                    sizeBytes = target.length(),
                    isPdf = false,
                )
            } else {
                null
            }
        }.getOrNull()
    }

    suspend fun saveSummaryAsPdf(
        documentDisplayName: String,
        summaryType: AiSummaryType,
        summaryHeader: String,
        summaryText: String,
        disclaimerText: String,
    ): AiSavedSummaryFile? = withContext(Dispatchers.IO) {
        val docsDir = SafeFileShareHelper.getDocumentsDir(appContext)
        val stem = buildSummaryStem(documentDisplayName, summaryType)
        val target = resolveUniqueFile(docsDir, stem, "pdf")
        val fullContent = buildString {
            appendLine(summaryHeader)
            appendLine()
            appendLine(summaryText.trim())
            appendLine()
            appendLine("—")
            append(disclaimerText)
        }
        runCatching {
            val pages = textToPdfRenderer.renderTextToPdfFile(
                text = fullContent,
                fontSize = TextPdfFontSize.NORMAL,
                pageSize = TextPdfPageSize.A4,
                targetFile = target,
                onProgress = { _, _ -> },
            )
            if (pages > 0 && target.exists() && target.length() > 0L) {
                AiSavedSummaryFile(
                    file = target,
                    viewerUri = SafeFileShareHelper.getContentUri(appContext, target),
                    displayName = target.name,
                    sizeBytes = target.length(),
                    isPdf = true,
                )
            } else {
                target.delete()
                null
            }
        }.getOrNull()
    }

    private fun buildSummaryStem(displayName: String, type: AiSummaryType): String {
        val base = displayName
            .substringBeforeLast('.', displayName)
            .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
            .trim()
            .take(40)
            .ifBlank { "SmartDoc" }
        val suffix = when (type) {
            AiSummaryType.SHORT -> "AI_Summary_Short"
            AiSummaryType.DETAILED -> "AI_Summary_Detailed"
            AiSummaryType.KEY_POINTS -> "AI_Key_Points"
            AiSummaryType.CHAPTER_WISE -> "AI_Chapters"
        }
        return "${base}_$suffix"
    }

    private fun resolveUniqueFile(dir: File, stem: String, ext: String): File {
        var candidate = File(dir, "$stem.$ext")
        var idx = 1
        while (candidate.exists()) {
            candidate = File(dir, "$stem ($idx).$ext")
            idx++
        }
        return candidate
    }
}
