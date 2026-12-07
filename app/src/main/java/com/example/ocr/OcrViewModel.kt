package com.example.ocr

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.scanner.ScanProcessingEngine
import com.example.scanner.ScannedPageItem
import com.example.stage6.AiErrorReason
import com.example.stage6.AiFreeTierGuard
import com.example.stage6.AiLocalCacheStore
import com.example.stage6.AiOutputLanguage
import com.example.stage6.AiQuotaCheckResult
import com.example.stage6.AiServiceException
import com.example.stage6.GeminiAiService
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface ActiveOcrSource {
    data object None : ActiveOcrSource
    data class ScannedPages(val pages: List<ScannedPageItem>) : ActiveOcrSource
    data class StagedImageFiles(val files: List<File>) : ActiveOcrSource
    data class PdfFile(val file: File) : ActiveOcrSource
    data class ImageFile(val file: File) : ActiveOcrSource
}

class OcrViewModel(
    private val appContext: Context,
) : ViewModel() {

    private val ocrEngine = OcrEngine(appContext)
    private val scanEngine = ScanProcessingEngine(appContext)
    private val store = OcrDocumentStore(appContext)
    private val geminiAiService by lazy { GeminiAiService(appContext) }
    private val quotaGuard = AiFreeTierGuard.getInstance(appContext)
    private val localCacheStore = AiLocalCacheStore(appContext)

    private val _uiState = MutableStateFlow(
        OcrUiState(
            aiDailyRemaining = quotaGuard.status.value.remainingToday,
            aiDailyLimit = quotaGuard.status.value.dailyLimit,
        ),
    )
    val uiState: StateFlow<OcrUiState> = _uiState.asStateFlow()

    private val _events = MutableStateFlow<OcrEvent?>(null)
    val events: StateFlow<OcrEvent?> = _events.asStateFlow()

    private var activeSource: ActiveOcrSource = ActiveOcrSource.None
    private var activeOcrJob: Job? = null
    private var activeTranslateJob: Job? = null
    private val translationCache = mutableMapOf<OcrTranslationMode, MutableMap<Int, String>>()

    init {
        viewModelScope.launch {
            quotaGuard.status.collect { quota ->
                _uiState.update {
                    it.copy(
                        aiDailyRemaining = quota.remainingToday,
                        aiDailyLimit = quota.dailyLimit,
                    )
                }
            }
        }
    }

    private fun clearTranslationState() {
        activeTranslateJob?.cancel()
        activeTranslateJob = null
        translationCache.clear()
    }

    fun consumeEvent() {
        _events.value = null
    }

    fun openForGallerySelection() {
        activeOcrJob?.cancel()
        if (_uiState.value.sourceType == OcrSourceType.NONE) {
            activeSource = ActiveOcrSource.None
        }
    }

    private fun clearPreviousStagedFiles() {
        val current = activeSource
        if (current is ActiveOcrSource.StagedImageFiles) {
            ocrEngine.cleanupStagedFiles(current.files)
        }
    }

    fun resetToEmpty() {
        activeOcrJob?.cancel()
        clearTranslationState()
        clearPreviousStagedFiles()
        activeSource = ActiveOcrSource.None
        val lang = _uiState.value.selectedLanguage
        val quota = quotaGuard.refreshStatus()
        _uiState.value = OcrUiState(
            selectedLanguage = lang,
            aiDailyRemaining = quota.remainingToday,
            aiDailyLimit = quota.dailyLimit,
        )
    }

    fun selectLanguage(language: OcrLanguage) {
        if (_uiState.value.selectedLanguage == language) return
        _uiState.update { it.copy(selectedLanguage = language) }
        if (activeSource != ActiveOcrSource.None && !_uiState.value.isProcessing) {
            rerunActiveSource(language)
        }
    }

    fun selectTranslationMode(mode: OcrTranslationMode) {
        val state = _uiState.value
        if (state.isProcessing || !state.hasAnyExtractedText) return

        if (mode == OcrTranslationMode.ORIGINAL) {
            activeTranslateJob?.cancel()
            activeTranslateJob = null
            _uiState.update {
                it.copy(
                    translationMode = OcrTranslationMode.ORIGINAL,
                    isTranslating = false,
                    isDownloadingTranslationModel = false,
                    translatingPageNumber = null,
                    translationErrorReason = null,
                    translationErrorDetail = null,
                )
            }
            return
        }

        val nonBlankPages = state.pages.filter { it.text.isNotBlank() }
        val cachedMap = translationCache[mode].orEmpty()
        if (nonBlankPages.all { cachedMap.containsKey(it.pageNumber) }) {
            activeTranslateJob?.cancel()
            activeTranslateJob = null
            _uiState.update {
                it.copy(
                    translationMode = mode,
                    translatedPages = cachedMap.toMap(),
                    isTranslating = false,
                    isDownloadingTranslationModel = false,
                    translatingPageNumber = null,
                    translationErrorReason = null,
                    translationErrorDetail = null,
                )
            }
            return
        }

        translateExtractedPages(mode)
    }

    fun retryTranslation() {
        val mode = _uiState.value.translationMode
        if (mode != OcrTranslationMode.ORIGINAL) {
            translateExtractedPages(mode)
        }
    }

    fun cancelTranslation() {
        activeTranslateJob?.cancel()
        activeTranslateJob = null
        _uiState.update {
            it.copy(
                translationMode = if (it.translatedPages.isEmpty()) OcrTranslationMode.ORIGINAL else it.translationMode,
                isTranslating = false,
                isDownloadingTranslationModel = false,
                translatingPageNumber = null,
                translationErrorReason = null,
                translationErrorDetail = null,
            )
        }
    }

    private fun translateExtractedPages(mode: OcrTranslationMode) {
        activeTranslateJob?.cancel()
        val pagesSnapshot = _uiState.value.pages.filter { it.text.isNotBlank() }
        if (pagesSnapshot.isEmpty()) return

        val targetLang = when (mode) {
            OcrTranslationMode.HINDI -> AiOutputLanguage.HINDI
            OcrTranslationMode.ENGLISH -> AiOutputLanguage.ENGLISH
            OcrTranslationMode.ORIGINAL -> return
        }

        val workingMap = translationCache.getOrPut(mode) { mutableMapOf() }.toMutableMap()

        _uiState.update {
            it.copy(
                translationMode = mode,
                translatedPages = workingMap.toMap(),
                isTranslating = true,
                isDownloadingTranslationModel = false,
                translatingPageNumber = pagesSnapshot.first().pageNumber,
                translationErrorReason = null,
                translationErrorDetail = null,
            )
        }

        activeTranslateJob = viewModelScope.launch {
            try {
                // First hydrate any already-cached translations from device storage (0 AI quota used).
                for (page in pagesSnapshot) {
                    if (workingMap.containsKey(page.pageNumber)) continue
                    val diskCached = localCacheStore.loadTranslation(page.text, targetLang)
                    if (diskCached != null) {
                        workingMap[page.pageNumber] = diskCached
                        translationCache.getOrPut(mode) { mutableMapOf() }[page.pageNumber] = diskCached
                    }
                }
                if (workingMap.isNotEmpty()) {
                    _uiState.update { cur ->
                        if (cur.translationMode == mode) {
                            cur.copy(translatedPages = workingMap.toMap())
                        } else {
                            cur
                        }
                    }
                }

                var hasDispatchedCloudCall = false
                for (page in pagesSnapshot) {
                    if (workingMap.containsKey(page.pageNumber)) continue

                    when (val quotaCheck = quotaGuard.tryAcquireRequestSlot(enforceCooldown = !hasDispatchedCloudCall)) {
                        is AiQuotaCheckResult.DailyLimitReached -> {
                            _uiState.update {
                                it.copy(
                                    isTranslating = false,
                                    isDownloadingTranslationModel = false,
                                    translatingPageNumber = null,
                                    translationErrorReason = AiErrorReason.DAILY_LIMIT_REACHED,
                                    translationErrorDetail = quotaCheck.dailyLimit.toString(),
                                )
                            }
                            return@launch
                        }

                        is AiQuotaCheckResult.CooldownActive -> {
                            _uiState.update {
                                it.copy(
                                    isTranslating = false,
                                    isDownloadingTranslationModel = false,
                                    translatingPageNumber = null,
                                    translationErrorReason = AiErrorReason.COOLDOWN_ACTIVE,
                                    translationErrorDetail = quotaCheck.remainingSeconds.toString(),
                                )
                            }
                            return@launch
                        }

                        AiQuotaCheckResult.Allowed -> Unit
                    }

                    _uiState.update { it.copy(translatingPageNumber = page.pageNumber) }
                    hasDispatchedCloudCall = true
                    val translated = geminiAiService.translateTextStream(
                        sourceText = page.text,
                        targetLanguage = targetLang,
                        onStreamingText = { partial ->
                            workingMap[page.pageNumber] = partial
                            _uiState.update { cur ->
                                if (cur.translationMode == mode) {
                                    cur.copy(translatedPages = workingMap.toMap())
                                } else {
                                    cur
                                }
                            }
                        },
                    )
                    quotaGuard.recordSuccessfulRequest()
                    localCacheStore.saveTranslation(page.text, targetLang, translated)
                    workingMap[page.pageNumber] = translated
                    translationCache.getOrPut(mode) { mutableMapOf() }[page.pageNumber] = translated
                    _uiState.update { cur ->
                        if (cur.translationMode == mode) {
                            cur.copy(
                                translatedPages = workingMap.toMap(),
                                isDownloadingTranslationModel = false,
                            )
                        } else {
                            cur
                        }
                    }
                }

                _uiState.update {
                    it.copy(
                        isTranslating = false,
                        isDownloadingTranslationModel = false,
                        translatingPageNumber = null,
                        translationErrorReason = null,
                        translationErrorDetail = null,
                    )
                }
            } catch (ce: CancellationException) {
                _uiState.update {
                    it.copy(
                        isTranslating = false,
                        isDownloadingTranslationModel = false,
                        translatingPageNumber = null,
                    )
                }
                throw ce
            } catch (e: AiServiceException) {
                Log.e("OcrViewModel", "OCR translation failed: ${e.reason}", e)
                _uiState.update {
                    it.copy(
                        isTranslating = false,
                        isDownloadingTranslationModel = false,
                        translatingPageNumber = null,
                        translationErrorReason = e.reason,
                        translationErrorDetail = e.detail,
                    )
                }
            } catch (e: Exception) {
                Log.e("OcrViewModel", "OCR translation unexpected failure", e)
                _uiState.update {
                    it.copy(
                        isTranslating = false,
                        isDownloadingTranslationModel = false,
                        translatingPageNumber = null,
                        translationErrorReason = AiErrorReason.SERVER_ERROR,
                        translationErrorDetail = e.localizedMessage,
                    )
                }
            }
        }
    }

    fun startOcrFromGalleryUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        activeOcrJob?.cancel()
        clearTranslationState()
        clearPreviousStagedFiles()
        activeSource = ActiveOcrSource.None

        val lang = _uiState.value.selectedLanguage
        val defaultName = defaultTimestampedName("Gallery_OCR")
        val docKey = store.documentKeyForBatchName(defaultName)

        _uiState.update {
            it.copy(
                sourceType = OcrSourceType.GALLERY_IMAGES,
                documentKey = docKey,
                documentName = defaultName,
                linkedFileName = null,
                sourceUriString = uris.firstOrNull()?.toString(),
                pages = emptyList(),
                translationMode = OcrTranslationMode.ORIGINAL,
                translatedPages = emptyMap(),
                isTranslating = false,
                isDownloadingTranslationModel = false,
                translatingPageNumber = null,
                translationErrorReason = null,
                translationErrorDetail = null,
                isProcessing = true,
                progress = OcrProgress(1, uris.size, lang),
                errorReason = null,
                hasBlurryPages = false,
                isSavedWithDocument = false,
                hasUnsavedEdits = false,
                canRerunSource = false,
                suggestedTxtFileName = defaultName,
            )
        }

        activeOcrJob = viewModelScope.launch {
            try {
                when (val staged = ocrEngine.stageGalleryUris(uris)) {
                    is OcrStageResult.Failure -> {
                        _uiState.update {
                            it.copy(
                                isProcessing = false,
                                progress = null,
                                errorReason = staged.reason,
                                canRerunSource = false,
                            )
                        }
                        _events.value = OcrEvent.Error(staged.reason)
                    }

                    is OcrStageResult.Success -> {
                        activeSource = ActiveOcrSource.StagedImageFiles(staged.stagedFiles)
                        _uiState.update { it.copy(canRerunSource = true) }
                        executeActiveSource(activeSource, lang)
                    }
                }
            } catch (_: CancellationException) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        progress = null,
                        errorReason = OcrFailureReason.CANCELLED,
                    )
                }
            }
        }
    }

    fun startOcrFromScannedPages(
        pages: List<ScannedPageItem>,
        documentName: String,
        linkedMyDocFile: File? = null,
    ) {
        if (pages.isEmpty()) return
        val lang = _uiState.value.selectedLanguage
        val cleanName = documentName.ifBlank { defaultTimestampedName("Scan_OCR") }
        val docKey = if (linkedMyDocFile != null) {
            store.documentKeyForMyDocumentFile(linkedMyDocFile)
        } else {
            store.documentKeyForBatchName(cleanName)
        }
        clearTranslationState()
        clearPreviousStagedFiles()
        activeSource = ActiveOcrSource.ScannedPages(pages)

        _uiState.update {
            it.copy(
                sourceType = OcrSourceType.SCANNED_PAGES,
                documentKey = docKey,
                documentName = cleanName,
                linkedFileName = linkedMyDocFile?.name,
                sourceUriString = null,
                pages = emptyList(),
                translationMode = OcrTranslationMode.ORIGINAL,
                translatedPages = emptyMap(),
                isTranslating = false,
                isDownloadingTranslationModel = false,
                translatingPageNumber = null,
                translationErrorReason = null,
                translationErrorDetail = null,
                errorReason = null,
                hasBlurryPages = false,
                isSavedWithDocument = false,
                hasUnsavedEdits = false,
                canRerunSource = true,
                suggestedTxtFileName = store.sanitizeBaseName(cleanName),
            )
        }
        runActiveOcrJob(lang)
    }

    fun startOcrFromPdf(request: OcrPdfLaunchRequest) {
        val lang = _uiState.value.selectedLanguage
        val cleanName = request.displayName.ifBlank { defaultTimestampedName("PDF_OCR") }
        val docKey = when {
            request.linkedFileName != null -> "doc_file:${request.linkedFileName}"
            request.sourceUri != null -> store.documentKeyForUri(request.sourceUri)
            else -> store.documentKeyForBatchName(cleanName)
        }
        clearTranslationState()
        clearPreviousStagedFiles()
        activeSource = ActiveOcrSource.PdfFile(request.pdfFile)

        _uiState.update {
            it.copy(
                sourceType = OcrSourceType.PDF_DOCUMENT,
                documentKey = docKey,
                documentName = cleanName,
                linkedFileName = request.linkedFileName,
                sourceUriString = request.sourceUri?.toString(),
                pages = emptyList(),
                translationMode = OcrTranslationMode.ORIGINAL,
                translatedPages = emptyMap(),
                isTranslating = false,
                isDownloadingTranslationModel = false,
                translatingPageNumber = null,
                translationErrorReason = null,
                translationErrorDetail = null,
                errorReason = null,
                hasBlurryPages = false,
                isSavedWithDocument = false,
                hasUnsavedEdits = false,
                canRerunSource = true,
                suggestedTxtFileName = store.sanitizeBaseName(cleanName),
            )
        }
        runActiveOcrJob(lang)
    }

    fun startOcrFromSavedImageFile(imageFile: File) {
        val lang = _uiState.value.selectedLanguage
        val docKey = store.documentKeyForMyDocumentFile(imageFile)
        clearTranslationState()
        clearPreviousStagedFiles()
        activeSource = ActiveOcrSource.ImageFile(imageFile)

        _uiState.update {
            it.copy(
                sourceType = OcrSourceType.SAVED_IMAGE,
                documentKey = docKey,
                documentName = imageFile.name,
                linkedFileName = imageFile.name,
                sourceUriString = null,
                pages = emptyList(),
                translationMode = OcrTranslationMode.ORIGINAL,
                translatedPages = emptyMap(),
                isTranslating = false,
                isDownloadingTranslationModel = false,
                translatingPageNumber = null,
                translationErrorReason = null,
                translationErrorDetail = null,
                errorReason = null,
                hasBlurryPages = false,
                isSavedWithDocument = false,
                hasUnsavedEdits = false,
                canRerunSource = true,
                suggestedTxtFileName = store.sanitizeBaseName(imageFile.name),
            )
        }
        runActiveOcrJob(lang)
    }

    fun openMyDocumentOcr(file: File, isPdf: Boolean) {
        activeOcrJob?.cancel()
        clearTranslationState()
        viewModelScope.launch {
            val existing = store.loadRecordForMyDocument(file)
            if (existing != null) {
                activeSource = if (isPdf) {
                    ActiveOcrSource.PdfFile(file)
                } else {
                    ActiveOcrSource.ImageFile(file)
                }
                _uiState.update {
                    it.copy(
                        sourceType = OcrSourceType.SAVED_RECORD,
                        documentKey = existing.documentKey,
                        documentName = existing.documentName,
                        linkedFileName = file.name,
                        sourceUriString = existing.sourceUriString,
                        selectedLanguage = existing.language,
                        pages = existing.pages,
                        translationMode = OcrTranslationMode.ORIGINAL,
                        translatedPages = emptyMap(),
                        isTranslating = false,
                        isDownloadingTranslationModel = false,
                        translatingPageNumber = null,
                        translationErrorReason = null,
                        translationErrorDetail = null,
                        isProcessing = false,
                        progress = null,
                        errorReason = null,
                        hasBlurryPages = existing.pages.any { p -> p.isBlurryWarning },
                        isSavedWithDocument = true,
                        hasUnsavedEdits = false,
                        canRerunSource = file.exists(),
                        suggestedTxtFileName = store.sanitizeBaseName(file.name),
                    )
                }
            } else if (isPdf) {
                startOcrFromPdf(
                    OcrPdfLaunchRequest(
                        pdfFile = file,
                        displayName = file.name,
                        sourceUri = null,
                        linkedFileName = file.name,
                    ),
                )
            } else {
                startOcrFromSavedImageFile(file)
            }
        }
    }

    fun openPlainTxtFile(file: File) {
        activeOcrJob?.cancel()
        clearTranslationState()
        activeSource = ActiveOcrSource.None
        viewModelScope.launch {
            val content = withContext(Dispatchers.IO) {
                runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
            }
            _uiState.update {
                it.copy(
                    sourceType = OcrSourceType.SAVED_RECORD,
                    documentKey = store.documentKeyForMyDocumentFile(file),
                    documentName = file.name,
                    linkedFileName = file.name,
                    sourceUriString = null,
                    pages = listOf(OcrPageResult(pageNumber = 1, text = content)),
                    translationMode = OcrTranslationMode.ORIGINAL,
                    translatedPages = emptyMap(),
                    isTranslating = false,
                    isDownloadingTranslationModel = false,
                    translatingPageNumber = null,
                    translationErrorReason = null,
                    translationErrorDetail = null,
                    isProcessing = false,
                    progress = null,
                    errorReason = if (content.isBlank()) OcrFailureReason.NO_TEXT_FOUND else null,
                    hasBlurryPages = false,
                    isSavedWithDocument = true,
                    hasUnsavedEdits = false,
                    canRerunSource = false,
                    suggestedTxtFileName = store.sanitizeBaseName(file.name),
                )
            }
        }
    }

    fun rerunActiveSource(language: OcrLanguage = _uiState.value.selectedLanguage) {
        if (activeSource == ActiveOcrSource.None) return
        clearTranslationState()
        _uiState.update {
            it.copy(
                selectedLanguage = language,
                translationMode = OcrTranslationMode.ORIGINAL,
                translatedPages = emptyMap(),
                isTranslating = false,
                isDownloadingTranslationModel = false,
                translatingPageNumber = null,
                translationErrorReason = null,
                translationErrorDetail = null,
                errorReason = null,
            )
        }
        runActiveOcrJob(language)
    }

    fun cancelActiveOcr() {
        activeOcrJob?.cancel()
        activeOcrJob = null
        _uiState.update {
            it.copy(
                isProcessing = false,
                progress = null,
                errorReason = OcrFailureReason.CANCELLED,
            )
        }
        _events.value = OcrEvent.Notice(OcrFailureReason.CANCELLED)
    }

    fun updatePageText(pageNumber: Int, updatedText: String) {
        val currentMode = _uiState.value.translationMode
        if (currentMode != OcrTranslationMode.ORIGINAL) {
            translationCache.getOrPut(currentMode) { mutableMapOf() }[pageNumber] = updatedText
            _uiState.update { state ->
                state.copy(
                    translatedPages = state.translatedPages + (pageNumber to updatedText),
                    hasUnsavedEdits = true,
                    isSavedWithDocument = false,
                )
            }
            return
        }

        // Original text edited -> invalidate cached translations for this page
        translationCache.values.forEach { it.remove(pageNumber) }
        _uiState.update { state ->
            state.copy(
                pages = state.pages.map { page ->
                    if (page.pageNumber == pageNumber) page.copy(text = updatedText) else page
                },
                translatedPages = state.translatedPages - pageNumber,
                hasUnsavedEdits = true,
                isSavedWithDocument = false,
                errorReason = if (updatedText.isNotBlank() &&
                    (state.errorReason == OcrFailureReason.NO_TEXT_FOUND ||
                        state.errorReason == OcrFailureReason.BLURRY_NO_TEXT)
                ) {
                    null
                } else {
                    state.errorReason
                },
            )
        }
    }

    fun copyAllText(pageHeaderPrefix: String) {
        val text = store.formatCombinedText(_uiState.value.displayedPages, pageHeaderPrefix)
        if (text.isBlank()) {
            _events.value = OcrEvent.Error(OcrFailureReason.NO_TEXT_FOUND)
            return
        }
        _events.value = OcrEvent.CopyText(text = text, isSinglePage = false)
    }

    fun copyPageText(pageNumber: Int) {
        val text = _uiState.value.displayedPages.firstOrNull { it.pageNumber == pageNumber }?.text?.trim().orEmpty()
        if (text.isBlank()) {
            _events.value = OcrEvent.Error(OcrFailureReason.NO_TEXT_FOUND)
            return
        }
        _events.value = OcrEvent.CopyText(text = text, isSinglePage = true)
    }

    fun shareAllText(pageHeaderPrefix: String) {
        val state = _uiState.value
        val text = store.formatCombinedText(state.displayedPages, pageHeaderPrefix)
        if (text.isBlank()) {
            _events.value = OcrEvent.Error(OcrFailureReason.NO_TEXT_FOUND)
            return
        }
        _events.value = OcrEvent.SharePlainText(
            text = text,
            subject = state.documentName.ifBlank { "PDF Fleet OCR" },
        )
    }

    fun sharePageText(pageNumber: Int) {
        val state = _uiState.value
        val text = state.displayedPages.firstOrNull { it.pageNumber == pageNumber }?.text?.trim().orEmpty()
        if (text.isBlank()) {
            _events.value = OcrEvent.Error(OcrFailureReason.NO_TEXT_FOUND)
            return
        }
        _events.value = OcrEvent.SharePlainText(
            text = text,
            subject = "${state.documentName} - $pageNumber",
        )
    }

    fun openSaveSheet() {
        val state = _uiState.value
        val suggested = state.suggestedTxtFileName.ifBlank {
            store.sanitizeBaseName(state.documentName.ifBlank { defaultTimestampedName("SmartDoc_OCR") })
        }
        _uiState.update {
            it.copy(
                isSaveSheetOpen = true,
                suggestedTxtFileName = suggested,
            )
        }
    }

    fun closeSaveSheet() {
        _uiState.update { it.copy(isSaveSheetOpen = false) }
    }

    fun updateSuggestedTxtFileName(name: String) {
        _uiState.update { it.copy(suggestedTxtFileName = name) }
    }

    fun suggestedSafTxtFileName(): String {
        val base = _uiState.value.suggestedTxtFileName.ifBlank {
            store.sanitizeBaseName(_uiState.value.documentName)
        }
        return "${store.sanitizeBaseName(base)}.txt"
    }

    fun saveOcrWithDocument(onDocumentsUpdated: () -> Unit) {
        val state = _uiState.value
        val activePages = state.displayedPages
        if (activePages.isEmpty()) return
        val docKey = state.documentKey.ifBlank {
            store.documentKeyForBatchName(state.documentName.ifBlank { defaultTimestampedName("OCR") })
        }
        val docName = state.documentName.ifBlank { defaultTimestampedName("OCR") }

        viewModelScope.launch {
            val saved = store.saveRecord(
                SavedOcrRecord(
                    documentKey = docKey,
                    documentName = docName,
                    linkedFileName = state.linkedFileName,
                    sourceUriString = state.sourceUriString,
                    language = state.selectedLanguage,
                    updatedAtMs = System.currentTimeMillis(),
                    pages = activePages,
                    isEmbeddedInPdf = false,
                ),
            )
            if (saved) {
                _uiState.update {
                    it.copy(
                        isSavedWithDocument = true,
                        hasUnsavedEdits = false,
                        isSaveSheetOpen = false,
                    )
                }
                onDocumentsUpdated()
                _events.value = OcrEvent.SavedWithDocumentSuccess(docName)
            } else {
                _events.value = OcrEvent.Error(OcrFailureReason.SAVE_FAILED)
            }
        }
    }

    fun saveAsTxtToMyDocuments(
        pageHeaderPrefix: String,
        onDocumentsUpdated: () -> Unit,
    ) {
        val state = _uiState.value
        val activePages = state.displayedPages
        val combined = store.formatCombinedText(activePages, pageHeaderPrefix)
        if (combined.isBlank()) {
            _events.value = OcrEvent.Error(OcrFailureReason.NO_TEXT_FOUND)
            return
        }
        val requestedName = state.suggestedTxtFileName.ifBlank { state.documentName }
        viewModelScope.launch {
            val savedFile = store.saveAsTxtInMyDocuments(requestedName, combined)
            if (savedFile != null) {
                // Also link the structured OCR record so future Search / Chat with PDF can load it
                val key = state.documentKey.ifBlank { store.documentKeyForMyDocumentFile(savedFile) }
                store.saveRecord(
                    SavedOcrRecord(
                        documentKey = key,
                        documentName = state.documentName.ifBlank { savedFile.name },
                        linkedFileName = state.linkedFileName ?: savedFile.name,
                        sourceUriString = state.sourceUriString,
                        language = state.selectedLanguage,
                        updatedAtMs = System.currentTimeMillis(),
                        pages = activePages,
                        isEmbeddedInPdf = false,
                    ),
                )
                _uiState.update {
                    it.copy(
                        isSaveSheetOpen = false,
                        isSavedWithDocument = true,
                        hasUnsavedEdits = false,
                    )
                }
                onDocumentsUpdated()
                _events.value = OcrEvent.SavedTxtSuccess(savedFile.name, savedFile.length())
            } else {
                _events.value = OcrEvent.Error(OcrFailureReason.SAVE_FAILED)
            }
        }
    }

    fun saveAsTxtToSafUri(destinationUri: Uri, pageHeaderPrefix: String) {
        val state = _uiState.value
        val combined = store.formatCombinedText(state.displayedPages, pageHeaderPrefix)
        if (combined.isBlank()) {
            _events.value = OcrEvent.Error(OcrFailureReason.NO_TEXT_FOUND)
            return
        }
        viewModelScope.launch {
            val ok = store.saveAsTxtToSafUri(destinationUri, combined)
            if (ok) {
                _uiState.update { it.copy(isSaveSheetOpen = false) }
                _events.value = OcrEvent.SavedTxtSuccess(
                    displayName = suggestedSafTxtFileName(),
                    sizeBytes = combined.toByteArray(Charsets.UTF_8).size.toLong(),
                )
            } else {
                _events.value = OcrEvent.Error(OcrFailureReason.SAVE_FAILED)
            }
        }
    }

    fun shareAsTxtFile(pageHeaderPrefix: String) {
        val state = _uiState.value
        val combined = store.formatCombinedText(state.displayedPages, pageHeaderPrefix)
        if (combined.isBlank()) {
            _events.value = OcrEvent.Error(OcrFailureReason.NO_TEXT_FOUND)
            return
        }
        val name = state.suggestedTxtFileName.ifBlank { state.documentName }
        viewModelScope.launch {
            val file = store.prepareShareableTxtFile(name, combined)
            if (file != null) {
                _uiState.update { it.copy(isSaveSheetOpen = false) }
                _events.value = OcrEvent.ShareTxtFile(file)
            } else {
                _events.value = OcrEvent.Error(OcrFailureReason.SAVE_FAILED)
            }
        }
    }

    private fun runActiveOcrJob(language: OcrLanguage) {
        activeOcrJob?.cancel()
        val source = activeSource
        if (source == ActiveOcrSource.None) return

        activeOcrJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isProcessing = true,
                    progress = OcrProgress(1, 1, language),
                    errorReason = null,
                    hasBlurryPages = false,
                )
            }

            try {
                executeActiveSource(source, language)
            } catch (_: CancellationException) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        progress = null,
                        errorReason = OcrFailureReason.CANCELLED,
                    )
                }
            }
        }
    }

    private suspend fun executeActiveSource(source: ActiveOcrSource, language: OcrLanguage) {
        val outcome = when (source) {
            is ActiveOcrSource.ScannedPages -> ocrEngine.runOcrOnScannedPages(
                pages = source.pages,
                scanEngine = scanEngine,
                language = language,
            ) { cur, total ->
                _uiState.update {
                    it.copy(progress = OcrProgress(cur, total, language))
                }
            }

            is ActiveOcrSource.StagedImageFiles -> ocrEngine.runOcrOnImageFiles(
                files = source.files,
                language = language,
            ) { cur, total ->
                _uiState.update {
                    it.copy(progress = OcrProgress(cur, total, language))
                }
            }

            is ActiveOcrSource.PdfFile -> ocrEngine.runOcrOnPdfFile(
                pdfFile = source.file,
                language = language,
            ) { cur, total ->
                _uiState.update {
                    it.copy(progress = OcrProgress(cur, total, language))
                }
            }

            is ActiveOcrSource.ImageFile -> ocrEngine.runOcrOnImageFile(
                imageFile = source.file,
                language = language,
            ) { cur, total ->
                _uiState.update {
                    it.copy(progress = OcrProgress(cur, total, language))
                }
            }

            ActiveOcrSource.None -> OcrBatchOutcome.Failure(OcrFailureReason.FILE_NOT_FOUND)
        }

        when (outcome) {
            is OcrBatchOutcome.Success -> {
                val hasBlurry = outcome.pages.any { it.isBlurryWarning }
                val stateNow = _uiState.value
                var autoSaved = false
                if (stateNow.linkedFileName != null && stateNow.documentKey.isNotBlank()) {
                    autoSaved = store.saveRecord(
                        SavedOcrRecord(
                            documentKey = stateNow.documentKey,
                            documentName = stateNow.documentName,
                            linkedFileName = stateNow.linkedFileName,
                            sourceUriString = stateNow.sourceUriString,
                            language = language,
                            updatedAtMs = System.currentTimeMillis(),
                            pages = outcome.pages,
                            isEmbeddedInPdf = false,
                        ),
                    )
                }
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        progress = null,
                        pages = outcome.pages,
                        errorReason = null,
                        hasBlurryPages = hasBlurry,
                        isSavedWithDocument = autoSaved,
                        hasUnsavedEdits = !autoSaved,
                    )
                }
            }

            is OcrBatchOutcome.Failure -> {
                val hasBlurry = outcome.partialPages.any { it.isBlurryWarning }
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        progress = null,
                        pages = outcome.partialPages,
                        errorReason = outcome.reason,
                        hasBlurryPages = hasBlurry,
                    )
                }
                _events.value = OcrEvent.Error(outcome.reason)
            }
        }
    }

    private fun defaultTimestampedName(prefix: String): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "${prefix}_$stamp"
    }

    override fun onCleared() {
        activeOcrJob?.cancel()
        clearTranslationState()
        clearPreviousStagedFiles()
        ocrEngine.close()
        super.onCleared()
    }

    class Factory(private val appContext: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(OcrViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return OcrViewModel(appContext) as T
        }
    }
}
