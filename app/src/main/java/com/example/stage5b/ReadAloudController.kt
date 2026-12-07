package com.example.stage5b

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.core.SafeFileShareHelper
import com.example.ocr.OcrDocumentStore
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Local offline Read Aloud helper combining:
 * 1. Text extraction from PDF text layers, Stage 2c saved OCR records, or plain TXT files.
 * 2. Built-in Android TextToSpeech with play, pause, resume, stop, speed, page selection,
 *    and English / Hindi voice checking (offline voices only, no cloud uploads).
 */
class ReadAloudController(
    private val appContext: Context,
) {
    companion object {
        private const val MAX_IMPORT_BYTES = 120L * 1024L * 1024L
        private const val MAX_TXT_BYTES = 4L * 1024L * 1024L
        private const val MAX_CHUNK_CHARS = 320
        private val pdfBoxInitialized = AtomicBoolean(false)

        fun splitTextIntoSpeechChunks(rawText: String): List<String> {
            val normalized = rawText
                .replace("\r\n", "\n")
                .replace('\r', '\n')
                .trim()
            if (normalized.isEmpty()) return emptyList()

            val result = mutableListOf<String>()
            val paragraphs = normalized.split(Regex("\\n+"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            for (para in paragraphs) {
                if (para.length <= MAX_CHUNK_CHARS) {
                    result.add(para)
                    continue
                }
                // Split by sentence punctuation including Hindi purna viram (।)
                val sentences = para.split(Regex("(?<=[.!?।])\\s+"))
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }

                val buffer = StringBuilder()
                for (sentence in sentences) {
                    if (sentence.length > MAX_CHUNK_CHARS) {
                        if (buffer.isNotEmpty()) {
                            result.add(buffer.toString().trim())
                            buffer.clear()
                        }
                        // Hard-wrap very long sentences on word boundaries
                        var start = 0
                        while (start < sentence.length) {
                            val endCandidate = (start + MAX_CHUNK_CHARS).coerceAtMost(sentence.length)
                            val cut = if (endCandidate < sentence.length) {
                                val spaceIdx = sentence.lastIndexOf(' ', endCandidate)
                                if (spaceIdx > start + 40) spaceIdx else endCandidate
                            } else {
                                endCandidate
                            }
                            val piece = sentence.substring(start, cut).trim()
                            if (piece.isNotEmpty()) result.add(piece)
                            start = if (cut <= start) endCandidate else cut
                        }
                    } else if (buffer.length + sentence.length + 1 > MAX_CHUNK_CHARS) {
                        if (buffer.isNotEmpty()) {
                            result.add(buffer.toString().trim())
                            buffer.clear()
                        }
                        buffer.append(sentence)
                    } else {
                        if (buffer.isNotEmpty()) buffer.append(' ')
                        buffer.append(sentence)
                    }
                }
                if (buffer.isNotEmpty()) {
                    result.add(buffer.toString().trim())
                }
            }
            return result
        }
    }

    private val ocrStore = OcrDocumentStore(appContext)
    private val workDir: File
        get() = File(appContext.cacheDir, "stage5b_tts_work").apply { mkdirs() }

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var ttsInitFailed = false
    private var activeSessionToken: Long = 0L

    private var onTtsReadyCallback: ((Boolean) -> Unit)? = null
    private var onChunkStartCallback: ((Int) -> Unit)? = null
    private var onChunkDoneCallback: ((Int) -> Unit)? = null
    private var onChunkErrorCallback: ((Int) -> Unit)? = null

    private fun ensurePdfBoxInitialized() {
        if (pdfBoxInitialized.compareAndSet(false, true)) {
            PDFBoxResourceLoader.init(appContext)
        }
    }

    fun initializeTts(
        onReady: (Boolean) -> Unit,
        onChunkStart: (Int) -> Unit,
        onChunkDone: (Int) -> Unit,
        onChunkError: (Int) -> Unit,
    ) {
        onTtsReadyCallback = onReady
        onChunkStartCallback = onChunkStart
        onChunkDoneCallback = onChunkDone
        onChunkErrorCallback = onChunkError

        if (tts != null) {
            if (ttsReady) {
                onReady(true)
            } else if (ttsInitFailed) {
                onReady(false)
            }
            return
        }

        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                ttsInitFailed = false
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        val parsed = parseUtterance(utteranceId) ?: return
                        if (parsed.first == activeSessionToken) {
                            onChunkStartCallback?.invoke(parsed.second)
                        }
                    }

                    override fun onDone(utteranceId: String?) {
                        val parsed = parseUtterance(utteranceId) ?: return
                        if (parsed.first == activeSessionToken) {
                            onChunkDoneCallback?.invoke(parsed.second)
                        }
                    }

                    @Deprecated("Deprecated in Android API")
                    override fun onError(utteranceId: String?) {
                        val parsed = parseUtterance(utteranceId) ?: return
                        if (parsed.first == activeSessionToken) {
                            onChunkErrorCallback?.invoke(parsed.second)
                        }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        val parsed = parseUtterance(utteranceId) ?: return
                        if (parsed.first == activeSessionToken) {
                            onChunkErrorCallback?.invoke(parsed.second)
                        }
                    }
                })
                onTtsReadyCallback?.invoke(true)
            } else {
                ttsReady = false
                ttsInitFailed = true
                onTtsReadyCallback?.invoke(false)
            }
        }
    }

    fun isHindiOfflineVoiceAvailable(): Boolean {
        val engine = tts ?: return false
        if (!ttsReady) return false
        val hindiLocale = Locale("hi", "IN")
        val availability = runCatching { engine.isLanguageAvailable(hindiLocale) }
            .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        if (availability == TextToSpeech.LANG_MISSING_DATA || availability == TextToSpeech.LANG_NOT_SUPPORTED) {
            return false
        }
        val voices = runCatching { engine.voices }.getOrNull()
        if (!voices.isNullOrEmpty()) {
            val offlineHindiVoice = voices.firstOrNull { voice ->
                voice.locale?.language.equals("hi", ignoreCase = true) &&
                    !voice.isNetworkConnectionRequired
            }
            return offlineHindiVoice != null
        }
        return availability >= TextToSpeech.LANG_AVAILABLE
    }

    fun applyLanguageAndSpeed(language: ReadAloudLanguage, speed: Float): Boolean {
        val engine = tts ?: return false
        if (!ttsReady) return false
        val locale = when (language) {
            ReadAloudLanguage.ENGLISH -> Locale.US
            ReadAloudLanguage.HINDI -> Locale("hi", "IN")
        }
        engine.setSpeechRate(speed.coerceIn(0.5f, 2.0f))

        // Prefer an offline voice for the selected language when available
        val offlineVoice = runCatching {
            engine.voices?.firstOrNull { voice ->
                voice.locale?.language.equals(locale.language, ignoreCase = true) &&
                    !voice.isNetworkConnectionRequired
            }
        }.getOrNull()

        if (offlineVoice != null) {
            val result = runCatching { engine.setVoice(offlineVoice) }.getOrDefault(TextToSpeech.ERROR)
            if (result == TextToSpeech.SUCCESS) return true
        }

        val availability = runCatching { engine.isLanguageAvailable(locale) }
            .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        if (availability == TextToSpeech.LANG_MISSING_DATA || availability == TextToSpeech.LANG_NOT_SUPPORTED) {
            return false
        }
        val setRes = runCatching { engine.setLanguage(locale) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        return setRes != TextToSpeech.LANG_MISSING_DATA && setRes != TextToSpeech.LANG_NOT_SUPPORTED
    }

    fun speakChunk(
        chunkIndex: Int,
        text: String,
        language: ReadAloudLanguage,
        speed: Float,
    ): Boolean {
        val engine = tts ?: return false
        if (!ttsReady || text.isBlank()) return false
        applyLanguageAndSpeed(language, speed)
        activeSessionToken++
        val utteranceId = "${activeSessionToken}_$chunkIndex"
        val params = Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
        }
        val res = runCatching {
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        }.getOrDefault(TextToSpeech.ERROR)
        return res == TextToSpeech.SUCCESS
    }

    fun stopSpeaking() {
        activeSessionToken++
        runCatching { tts?.stop() }
    }

    fun shutdown() {
        activeSessionToken++
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        ttsReady = false
        runCatching { workDir.deleteRecursively() }
    }

    private fun parseUtterance(utteranceId: String?): Pair<Long, Int>? {
        if (utteranceId.isNullOrBlank()) return null
        val parts = utteranceId.split('_')
        if (parts.size != 2) return null
        val token = parts[0].toLongOrNull() ?: return null
        val idx = parts[1].toIntOrNull() ?: return null
        return token to idx
    }

    // ==================== TEXT LOADING ====================

    sealed interface LoadDocumentOutcome {
        data class Success(val data: ReadAloudDocumentData) : LoadDocumentOutcome
        data class Failure(val reason: Stage5bFailureReason) : LoadDocumentOutcome
    }

    suspend fun loadLocalDocument(file: File): LoadDocumentOutcome = withContext(Dispatchers.IO) {
        if (!file.exists() || !file.isFile || file.length() <= 0L) {
            return@withContext LoadDocumentOutcome.Failure(Stage5bFailureReason.READ_FAILED)
        }
        if (file.extension.equals("txt", ignoreCase = true)) {
            return@withContext loadTxtFileInternal(file, file.name, isFromMyDocuments = true)
        }
        loadPdfFileInternal(
            file = file,
            displayName = file.name,
            isFromMyDocuments = true,
            sourceUri = runCatching { SafeFileShareHelper.getContentUri(appContext, file) }.getOrNull(),
        )
    }

    suspend fun loadFromUri(uri: Uri): LoadDocumentOutcome = withContext(Dispatchers.IO) {
        val (displayName, size) = resolveUriMetadata(uri)
        val mime = runCatching { appContext.contentResolver.getType(uri) }.getOrNull().orEmpty()
        val isTxt = displayName.endsWith(".txt", ignoreCase = true) || mime.startsWith("text/plain")
        val maxLimit = if (isTxt) MAX_TXT_BYTES else MAX_IMPORT_BYTES
        if (size > maxLimit) {
            return@withContext LoadDocumentOutcome.Failure(Stage5bFailureReason.LOW_STORAGE)
        }
        val ext = if (isTxt) "txt" else "pdf"
        val tempFile = File(workDir, "tts_src_${UUID.randomUUID()}.$ext")
        try {
            var total = 0L
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buf = ByteArray(128 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        total += read
                        if (total > maxLimit) {
                            tempFile.delete()
                            return@withContext LoadDocumentOutcome.Failure(Stage5bFailureReason.LOW_STORAGE)
                        }
                        output.write(buf, 0, read)
                    }
                }
            } ?: return@withContext LoadDocumentOutcome.Failure(Stage5bFailureReason.READ_FAILED)
        } catch (_: OutOfMemoryError) {
            tempFile.delete()
            return@withContext LoadDocumentOutcome.Failure(Stage5bFailureReason.OUT_OF_MEMORY)
        } catch (_: Exception) {
            tempFile.delete()
            return@withContext LoadDocumentOutcome.Failure(Stage5bFailureReason.READ_FAILED)
        }

        val outcome = if (isTxt) {
            loadTxtFileInternal(tempFile, displayName, isFromMyDocuments = false)
        } else {
            loadPdfFileInternal(tempFile, displayName, isFromMyDocuments = false, sourceUri = uri)
        }
        if (outcome is LoadDocumentOutcome.Failure) {
            tempFile.delete()
        }
        outcome
    }

    private fun loadTxtFileInternal(
        file: File,
        displayName: String,
        isFromMyDocuments: Boolean,
    ): LoadDocumentOutcome {
        return try {
            if (file.length() > MAX_TXT_BYTES) {
                return LoadDocumentOutcome.Failure(Stage5bFailureReason.LOW_STORAGE)
            }
            val text = file.readText(Charsets.UTF_8).trim()
            val pages = listOf(ReadAloudPageText(pageNumber = 1, text = text))
            LoadDocumentOutcome.Success(
                ReadAloudDocumentData(
                    displayName = displayName,
                    sourceFile = file,
                    isFromMyDocuments = isFromMyDocuments,
                    isTxtFile = true,
                    pageCount = 1,
                    pdfTextPages = pages,
                    ocrTextPages = emptyList(),
                    activeSource = ReadAloudTextSource.TXT_FILE,
                ),
            )
        } catch (_: OutOfMemoryError) {
            LoadDocumentOutcome.Failure(Stage5bFailureReason.OUT_OF_MEMORY)
        } catch (_: IOException) {
            LoadDocumentOutcome.Failure(Stage5bFailureReason.READ_FAILED)
        }
    }

    private fun loadPdfFileInternal(
        file: File,
        displayName: String,
        isFromMyDocuments: Boolean,
        sourceUri: Uri?,
    ): LoadDocumentOutcome {
        ensurePdfBoxInitialized()
        if (!hasValidPdfHeader(file)) {
            return LoadDocumentOutcome.Failure(Stage5bFailureReason.CORRUPTED_FILE)
        }
        return try {
            val pdfPages = mutableListOf<ReadAloudPageText>()
            val totalPages: Int
            PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                if (doc.isEncrypted) {
                    return LoadDocumentOutcome.Failure(Stage5bFailureReason.PASSWORD_PROTECTED)
                }
                totalPages = doc.numberOfPages
                if (totalPages <= 0) {
                    return LoadDocumentOutcome.Failure(Stage5bFailureReason.CORRUPTED_FILE)
                }
                val stripper = PDFTextStripper()
                for (p in 1..totalPages) {
                    stripper.startPage = p
                    stripper.endPage = p
                    val pageText = runCatching { stripper.getText(doc) }.getOrDefault("").trim()
                    pdfPages.add(ReadAloudPageText(pageNumber = p, text = pageText))
                }
            }

            // Also look up Stage 2c saved OCR text for this document (if any)
            val savedOcr = if (isFromMyDocuments) {
                ocrStore.loadRecordForMyDocumentBlocking(file)
            } else {
                sourceUri?.let { ocrStore.loadRecordBlocking(ocrStore.documentKeyForUri(it)) }
            }
            val ocrPages = if (savedOcr != null && savedOcr.pages.isNotEmpty()) {
                val byNum = savedOcr.pages.associateBy { it.pageNumber }
                val count = maxOf(totalPages, savedOcr.pages.maxOf { it.pageNumber })
                (1..count).map { pageNum ->
                    ReadAloudPageText(
                        pageNumber = pageNum,
                        text = byNum[pageNum]?.text?.trim().orEmpty(),
                    )
                }
            } else {
                emptyList()
            }

            val hasPdf = pdfPages.any { it.text.isNotBlank() }
            val hasOcr = ocrPages.any { it.text.isNotBlank() }
            val defaultSource = when {
                hasPdf -> ReadAloudTextSource.PDF_TEXT
                hasOcr -> ReadAloudTextSource.SAVED_OCR
                else -> ReadAloudTextSource.PDF_TEXT
            }

            LoadDocumentOutcome.Success(
                ReadAloudDocumentData(
                    displayName = displayName,
                    sourceFile = file,
                    isFromMyDocuments = isFromMyDocuments,
                    isTxtFile = false,
                    pageCount = totalPages,
                    pdfTextPages = pdfPages,
                    ocrTextPages = ocrPages,
                    activeSource = defaultSource,
                ),
            )
        } catch (_: InvalidPasswordException) {
            LoadDocumentOutcome.Failure(Stage5bFailureReason.PASSWORD_PROTECTED)
        } catch (_: OutOfMemoryError) {
            LoadDocumentOutcome.Failure(Stage5bFailureReason.OUT_OF_MEMORY)
        } catch (_: Exception) {
            LoadDocumentOutcome.Failure(Stage5bFailureReason.CORRUPTED_FILE)
        }
    }

    fun deleteTempFileIfExternal(file: File?) {
        if (file == null) return
        if (file.parentFile?.absolutePath == workDir.absolutePath) {
            file.delete()
        }
    }

    private fun resolveUriMetadata(uri: Uri): Pair<String, Long> {
        var name = "document.pdf"
        var size = -1L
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
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        val queried = cursor.getString(nameIdx)
                        if (!queried.isNullOrBlank()) name = queried
                    }
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx)
                    }
                }
            }
        }
        return name to size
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
