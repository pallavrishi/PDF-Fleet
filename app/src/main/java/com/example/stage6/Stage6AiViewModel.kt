package com.example.stage6

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.AppLanguage
import com.example.core.UserPreferencesRepository
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "Stage6AiViewModel"

class Stage6AiViewModel(
    private val appContext: Context,
    private val preferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    private sealed interface PendingAiAction {
        data class SendChatQuestion(
            val document: AiDocumentContext,
            val question: String,
        ) : PendingAiAction

        data class RunSummary(
            val document: AiDocumentContext,
            val summaryType: AiSummaryType,
            val outputLanguage: AiOutputLanguage,
        ) : PendingAiAction
    }

    private val extractor = AiPdfTextExtractor(appContext)
    private val historyStore = AiChatHistoryStore(appContext)
    private val aiService = GeminiAiService(appContext)
    private val quotaGuard = AiFreeTierGuard.getInstance(appContext)
    private val cacheStore = AiLocalCacheStore(appContext)

    private val _chatState = MutableStateFlow(
        AiChatUiState(
            dailyRemaining = quotaGuard.status.value.remainingToday,
            dailyLimit = quotaGuard.status.value.dailyLimit,
        ),
    )
    val chatState: StateFlow<AiChatUiState> = _chatState.asStateFlow()

    private val _summaryState = MutableStateFlow(
        AiSummaryUiState(
            dailyRemaining = quotaGuard.status.value.remainingToday,
            dailyLimit = quotaGuard.status.value.dailyLimit,
        ),
    )
    val summaryState: StateFlow<AiSummaryUiState> = _summaryState.asStateFlow()

    private val _consentModalState = MutableStateFlow<AiConsentModalState>(AiConsentModalState.None)
    val consentModalState: StateFlow<AiConsentModalState> = _consentModalState.asStateFlow()

    private val _events = MutableStateFlow<Stage6Event?>(null)
    val events: StateFlow<Stage6Event?> = _events.asStateFlow()

    private var hasGrantedGlobalConsent: Boolean = false
    private val confirmedDocumentKeys = mutableSetOf<String>()
    private var pendingAction: PendingAiAction? = null

    private var chatLoadJob: Job? = null
    private var chatOcrJob: Job? = null
    private var chatGenerateJob: Job? = null

    private var summaryLoadJob: Job? = null
    private var summaryOcrJob: Job? = null
    private var summaryGenerateJob: Job? = null
    private var summarySaveJob: Job? = null

    init {
        viewModelScope.launch {
            preferencesRepository.userPreferencesFlow.collect { prefs ->
                val wasGranted = hasGrantedGlobalConsent
                hasGrantedGlobalConsent = prefs.hasGrantedCloudAiConsent
                if (wasGranted && !hasGrantedGlobalConsent) {
                    confirmedDocumentKeys.clear()
                }
            }
        }
        viewModelScope.launch {
            quotaGuard.status.collect { quota ->
                _chatState.update {
                    it.copy(
                        dailyRemaining = quota.remainingToday,
                        dailyLimit = quota.dailyLimit,
                    )
                }
                _summaryState.update {
                    it.copy(
                        dailyRemaining = quota.remainingToday,
                        dailyLimit = quota.dailyLimit,
                    )
                }
            }
        }
    }

    fun consumeEvent() {
        _events.value = null
    }

    // ==================== ENTRY POINTS ====================

    fun openChatScreen(
        preselectedFile: File? = null,
        displayNameOverride: String? = null,
    ) {
        quotaGuard.refreshStatus()
        if (preselectedFile != null) {
            loadChatLocalFile(preselectedFile, displayNameOverride)
        } else {
            _chatState.update { it.copy(errorReason = null, errorDetail = null) }
        }
    }

    fun openSummaryScreen(
        preselectedFile: File? = null,
        displayNameOverride: String? = null,
        defaultLanguage: AppLanguage = AppLanguage.ENGLISH,
    ) {
        quotaGuard.refreshStatus()
        val outLang = if (defaultLanguage == AppLanguage.HINDI) {
            AiOutputLanguage.HINDI
        } else {
            AiOutputLanguage.ENGLISH
        }
        _summaryState.update {
            it.copy(
                outputLanguage = outLang,
                errorReason = null,
                errorDetail = null,
            )
        }
        if (preselectedFile != null) {
            loadSummaryLocalFile(preselectedFile, displayNameOverride)
        }
    }

    // ==================== DOCUMENT LOADING (100% LOCAL) ====================

    fun loadChatLocalFile(file: File, displayNameOverride: String? = null) {
        cancelChatOperations()
        chatLoadJob = viewModelScope.launch {
            _chatState.update {
                it.copy(
                    isLoadingDocument = true,
                    errorReason = null,
                    errorDetail = null,
                    streamingAnswer = "",
                    inclusionNotice = null,
                )
            }
            when (val outcome = extractor.loadFromLocalFile(file, displayNameOverride)) {
                is AiDocumentLoadOutcome.Ready -> onChatDocumentLoaded(outcome.document)
                is AiDocumentLoadOutcome.Failure -> {
                    _chatState.update {
                        it.copy(
                            isLoadingDocument = false,
                            errorReason = outcome.reason,
                            errorDetail = null,
                        )
                    }
                    _events.value = Stage6Event.Error(outcome.reason)
                }
            }
        }
    }

    fun loadChatFromUri(uri: Uri) {
        cancelChatOperations()
        chatLoadJob = viewModelScope.launch {
            _chatState.update {
                it.copy(
                    isLoadingDocument = true,
                    errorReason = null,
                    errorDetail = null,
                    streamingAnswer = "",
                    inclusionNotice = null,
                )
            }
            when (val outcome = extractor.loadFromUri(uri)) {
                is AiDocumentLoadOutcome.Ready -> onChatDocumentLoaded(outcome.document)
                is AiDocumentLoadOutcome.Failure -> {
                    _chatState.update {
                        it.copy(
                            isLoadingDocument = false,
                            errorReason = outcome.reason,
                            errorDetail = null,
                        )
                    }
                    _events.value = Stage6Event.Error(outcome.reason)
                }
            }
        }
    }

    private suspend fun onChatDocumentLoaded(document: AiDocumentContext) {
        val savedHistory = historyStore.loadMessages(document.docKey)
        val previewNotice = if (document.hasUsableText) {
            extractor.prepareChatContext(document, "").notice
        } else {
            null
        }
        _chatState.update {
            it.copy(
                document = document,
                isLoadingDocument = false,
                messages = savedHistory,
                inputText = "",
                isGenerating = false,
                streamingAnswer = "",
                inclusionNotice = previewNotice,
                errorReason = null,
                errorDetail = null,
                followUpSuggestions = emptyList(),
            )
        }
    }

    fun loadSummaryLocalFile(file: File, displayNameOverride: String? = null) {
        cancelSummaryOperations()
        summaryLoadJob = viewModelScope.launch {
            _summaryState.update {
                it.copy(
                    isLoadingDocument = true,
                    errorReason = null,
                    errorDetail = null,
                    streamingSummary = "",
                    summaryText = "",
                    inclusionNotice = null,
                    lastSavedFile = null,
                )
            }
            when (val outcome = extractor.loadFromLocalFile(file, displayNameOverride)) {
                is AiDocumentLoadOutcome.Ready -> onSummaryDocumentLoaded(outcome.document)
                is AiDocumentLoadOutcome.Failure -> {
                    _summaryState.update {
                        it.copy(
                            isLoadingDocument = false,
                            errorReason = outcome.reason,
                            errorDetail = null,
                        )
                    }
                    _events.value = Stage6Event.Error(outcome.reason)
                }
            }
        }
    }

    fun loadSummaryFromUri(uri: Uri) {
        cancelSummaryOperations()
        summaryLoadJob = viewModelScope.launch {
            _summaryState.update {
                it.copy(
                    isLoadingDocument = true,
                    errorReason = null,
                    errorDetail = null,
                    streamingSummary = "",
                    summaryText = "",
                    inclusionNotice = null,
                    lastSavedFile = null,
                )
            }
            when (val outcome = extractor.loadFromUri(uri)) {
                is AiDocumentLoadOutcome.Ready -> onSummaryDocumentLoaded(outcome.document)
                is AiDocumentLoadOutcome.Failure -> {
                    _summaryState.update {
                        it.copy(
                            isLoadingDocument = false,
                            errorReason = outcome.reason,
                            errorDetail = null,
                        )
                    }
                    _events.value = Stage6Event.Error(outcome.reason)
                }
            }
        }
    }

    private fun onSummaryDocumentLoaded(document: AiDocumentContext) {
        val previewNotice = if (document.hasUsableText) {
            extractor.prepareSummaryChunks(document).notice
        } else {
            null
        }
        _summaryState.update {
            it.copy(
                document = document,
                isLoadingDocument = false,
                streamingSummary = "",
                summaryText = "",
                isLoadedFromCache = false,
                inclusionNotice = previewNotice,
                lastSavedFile = null,
                errorReason = null,
                errorDetail = null,
            )
        }
    }

    // ==================== ON-DEVICE OCR FOR SCANNED PDFS ====================

    fun runOcrForChatDocument() {
        val doc = _chatState.value.document ?: return
        if (_chatState.value.isRunningOcr) return
        chatOcrJob?.cancel()
        chatOcrJob = viewModelScope.launch {
            _chatState.update {
                it.copy(
                    isRunningOcr = true,
                    ocrProgress = AiProgressInfo(1, doc.totalPages.coerceAtLeast(1), isOcr = true),
                    errorReason = null,
                    errorDetail = null,
                )
            }
            try {
                val outcome = extractor.runOnDeviceOcrForDocument(doc) { current, total ->
                    _chatState.update {
                        it.copy(ocrProgress = AiProgressInfo(current, total, isOcr = true))
                    }
                }
                when (outcome) {
                    is AiDocumentLoadOutcome.Ready -> {
                        val notice = extractor.prepareChatContext(outcome.document, "").notice
                        _chatState.update {
                            it.copy(
                                document = outcome.document,
                                isRunningOcr = false,
                                ocrProgress = null,
                                inclusionNotice = notice,
                                errorReason = null,
                            )
                        }
                    }

                    is AiDocumentLoadOutcome.Failure -> {
                        _chatState.update {
                            it.copy(
                                isRunningOcr = false,
                                ocrProgress = null,
                                errorReason = outcome.reason,
                            )
                        }
                        _events.value = Stage6Event.Error(outcome.reason)
                    }
                }
            } catch (e: CancellationException) {
                _chatState.update { it.copy(isRunningOcr = false, ocrProgress = null) }
                _events.value = Stage6Event.RequestCancelled
                throw e
            }
        }
    }

    fun cancelChatOcr() {
        chatOcrJob?.cancel()
        chatOcrJob = null
        _chatState.update { it.copy(isRunningOcr = false, ocrProgress = null) }
        _events.value = Stage6Event.RequestCancelled
    }

    fun runOcrForSummaryDocument() {
        val doc = _summaryState.value.document ?: return
        if (_summaryState.value.isRunningOcr) return
        summaryOcrJob?.cancel()
        summaryOcrJob = viewModelScope.launch {
            _summaryState.update {
                it.copy(
                    isRunningOcr = true,
                    ocrProgress = AiProgressInfo(1, doc.totalPages.coerceAtLeast(1), isOcr = true),
                    errorReason = null,
                    errorDetail = null,
                )
            }
            try {
                val outcome = extractor.runOnDeviceOcrForDocument(doc) { current, total ->
                    _summaryState.update {
                        it.copy(ocrProgress = AiProgressInfo(current, total, isOcr = true))
                    }
                }
                when (outcome) {
                    is AiDocumentLoadOutcome.Ready -> {
                        val notice = extractor.prepareSummaryChunks(outcome.document).notice
                        _summaryState.update {
                            it.copy(
                                document = outcome.document,
                                isRunningOcr = false,
                                ocrProgress = null,
                                inclusionNotice = notice,
                                errorReason = null,
                            )
                        }
                    }

                    is AiDocumentLoadOutcome.Failure -> {
                        _summaryState.update {
                            it.copy(
                                isRunningOcr = false,
                                ocrProgress = null,
                                errorReason = outcome.reason,
                            )
                        }
                        _events.value = Stage6Event.Error(outcome.reason)
                    }
                }
            } catch (e: CancellationException) {
                _summaryState.update { it.copy(isRunningOcr = false, ocrProgress = null) }
                _events.value = Stage6Event.RequestCancelled
                throw e
            }
        }
    }

    fun cancelSummaryOcr() {
        summaryOcrJob?.cancel()
        summaryOcrJob = null
        _summaryState.update { it.copy(isRunningOcr = false, ocrProgress = null) }
        _events.value = Stage6Event.RequestCancelled
    }

    // ==================== CONSENT & PER-DOCUMENT CONFIRMATION ====================

    fun updateChatInput(text: String) {
        _chatState.update { it.copy(inputText = text) }
    }

    fun requestSendChatQuestion(explicitQuestion: String? = null) {
        val state = _chatState.value
        val doc = state.document ?: return
        if (state.isGenerating || state.isRunningOcr) return

        val question = (explicitQuestion ?: state.inputText).trim()
        if (question.isBlank()) return

        if (doc.textSource == AiTextSource.SCANNED_NEEDS_OCR) {
            _chatState.update { it.copy(errorReason = AiErrorReason.SCANNED_NEEDS_OCR, errorDetail = null) }
            _events.value = Stage6Event.Error(AiErrorReason.SCANNED_NEEDS_OCR)
            return
        }
        if (!doc.hasUsableText) {
            _chatState.update { it.copy(errorReason = AiErrorReason.EMPTY_TEXT, errorDetail = null) }
            _events.value = Stage6Event.Error(AiErrorReason.EMPTY_TEXT)
            return
        }

        beginConsentGate(PendingAiAction.SendChatQuestion(doc, question))
    }

    fun setSummaryType(type: AiSummaryType) {
        _summaryState.update { it.copy(summaryType = type, isLoadedFromCache = false) }
    }

    fun setSummaryOutputLanguage(language: AiOutputLanguage) {
        _summaryState.update { it.copy(outputLanguage = language, isLoadedFromCache = false) }
    }

    fun requestGenerateSummary(forceRefresh: Boolean = false) {
        val state = _summaryState.value
        val doc = state.document ?: return
        if (state.isGenerating || state.isRunningOcr) return

        if (doc.textSource == AiTextSource.SCANNED_NEEDS_OCR) {
            _summaryState.update { it.copy(errorReason = AiErrorReason.SCANNED_NEEDS_OCR, errorDetail = null) }
            _events.value = Stage6Event.Error(AiErrorReason.SCANNED_NEEDS_OCR)
            return
        }
        if (!doc.hasUsableText) {
            _summaryState.update { it.copy(errorReason = AiErrorReason.EMPTY_TEXT, errorDetail = null) }
            _events.value = Stage6Event.Error(AiErrorReason.EMPTY_TEXT)
            return
        }

        val summaryType = state.summaryType
        val outputLanguage = state.outputLanguage

        if (!forceRefresh) {
            summaryGenerateJob?.cancel()
            summaryGenerateJob = viewModelScope.launch {
                val cacheKey = cacheStore.buildSummaryCacheKey(doc, summaryType, outputLanguage)
                val cached = cacheStore.loadSummary(cacheKey)
                if (cached != null) {
                    _summaryState.update {
                        it.copy(
                            isGenerating = false,
                            summaryProgress = null,
                            streamingSummary = "",
                            summaryText = cached.summaryText,
                            isLoadedFromCache = true,
                            inclusionNotice = cached.inclusionNotice ?: it.inclusionNotice,
                            lastSavedFile = null,
                            errorReason = null,
                            errorDetail = null,
                        )
                    }
                    return@launch
                }
                beginConsentGate(
                    PendingAiAction.RunSummary(
                        document = doc,
                        summaryType = summaryType,
                        outputLanguage = outputLanguage,
                    ),
                )
            }
            return
        }

        beginConsentGate(
            PendingAiAction.RunSummary(
                document = doc,
                summaryType = summaryType,
                outputLanguage = outputLanguage,
            ),
        )
    }

    private fun beginConsentGate(action: PendingAiAction) {
        pendingAction = action
        if (!hasGrantedGlobalConsent) {
            _consentModalState.value = AiConsentModalState.FirstUseConsent
            return
        }
        checkPerDocumentConfirmationOrRun(action)
    }

    fun onFirstUseConsentAllowed() {
        viewModelScope.launch {
            preferencesRepository.setCloudAiConsentGranted(true)
            hasGrantedGlobalConsent = true
            val action = pendingAction
            if (action != null) {
                checkPerDocumentConfirmationOrRun(action)
            } else {
                _consentModalState.value = AiConsentModalState.None
            }
        }
    }

    fun onConsentCancelled() {
        pendingAction = null
        _consentModalState.value = AiConsentModalState.None
    }

    fun onDocumentSendConfirmed() {
        val action = pendingAction ?: run {
            _consentModalState.value = AiConsentModalState.None
            return
        }
        val docKey = when (action) {
            is PendingAiAction.SendChatQuestion -> action.document.docKey
            is PendingAiAction.RunSummary -> action.document.docKey
        }
        confirmedDocumentKeys.add(docKey)
        pendingAction = null
        _consentModalState.value = AiConsentModalState.None
        executeAction(action)
    }

    private fun checkPerDocumentConfirmationOrRun(action: PendingAiAction) {
        val (doc, isSummary) = when (action) {
            is PendingAiAction.SendChatQuestion -> action.document to false
            is PendingAiAction.RunSummary -> action.document to true
        }
        if (!confirmedDocumentKeys.contains(doc.docKey)) {
            val (includedCount, isTruncated) = extractor.estimateIncludedPagesForConsent(doc, isSummary)
            _consentModalState.value = AiConsentModalState.DocumentSendConfirm(
                displayName = doc.displayName,
                totalPages = doc.totalPages,
                includedPagesCount = includedCount,
                isTruncated = isTruncated,
                isSummaryAction = isSummary,
            )
            return
        }
        pendingAction = null
        _consentModalState.value = AiConsentModalState.None
        executeAction(action)
    }

    private fun executeAction(action: PendingAiAction) {
        when (action) {
            is PendingAiAction.SendChatQuestion -> executeSendChatQuestion(action.document, action.question)
            is PendingAiAction.RunSummary -> executeGenerateSummary(
                action.document,
                action.summaryType,
                action.outputLanguage,
            )
        }
    }

    // ==================== CHAT EXECUTION ====================

    private fun executeSendChatQuestion(document: AiDocumentContext, question: String) {
        if (!aiService.isNetworkAvailable()) {
            _chatState.update { it.copy(errorReason = AiErrorReason.NO_INTERNET, errorDetail = null) }
            _events.value = Stage6Event.Error(AiErrorReason.NO_INTERNET)
            return
        }

        when (val quotaCheck = quotaGuard.tryAcquireRequestSlot(enforceCooldown = true)) {
            is AiQuotaCheckResult.DailyLimitReached -> {
                val detail = quotaCheck.dailyLimit.toString()
                _chatState.update {
                    it.copy(errorReason = AiErrorReason.DAILY_LIMIT_REACHED, errorDetail = detail)
                }
                _events.value = Stage6Event.Error(AiErrorReason.DAILY_LIMIT_REACHED, detail)
                return
            }

            is AiQuotaCheckResult.CooldownActive -> {
                val detail = quotaCheck.remainingSeconds.toString()
                _chatState.update {
                    it.copy(errorReason = AiErrorReason.COOLDOWN_ACTIVE, errorDetail = detail)
                }
                _events.value = Stage6Event.Error(AiErrorReason.COOLDOWN_ACTIVE, detail)
                return
            }

            AiQuotaCheckResult.Allowed -> Unit
        }

        val priorHistory = _chatState.value.messages
        val userMsg = AiChatMessage(
            id = UUID.randomUUID().toString(),
            isUser = true,
            text = question,
        )
        val updatedWithUser = priorHistory + userMsg

        _chatState.update {
            it.copy(
                messages = updatedWithUser,
                inputText = "",
                isGenerating = true,
                streamingAnswer = "",
                errorReason = null,
                errorDetail = null,
            )
        }

        chatGenerateJob?.cancel()
        chatGenerateJob = viewModelScope.launch {
            try {
                val prepared = extractor.prepareChatContext(document, question)
                if (prepared.documentText.isBlank()) {
                    _chatState.update {
                        it.copy(
                            isGenerating = false,
                            errorReason = AiErrorReason.EMPTY_TEXT,
                        )
                    }
                    _events.value = Stage6Event.Error(AiErrorReason.EMPTY_TEXT)
                    return@launch
                }
                _chatState.update { it.copy(inclusionNotice = prepared.notice) }

                val replyText = aiService.askDocumentQuestionStream(
                    documentName = document.displayName,
                    documentText = prepared.documentText,
                    priorMessages = priorHistory,
                    userQuestion = question,
                    onChunk = { accumulated ->
                        _chatState.update { it.copy(streamingAnswer = accumulated) }
                    },
                )
                quotaGuard.recordSuccessfulRequest()

                val pageRefs = GeminiAiService.extractPageReferences(replyText, document.totalPages)
                val aiMsg = AiChatMessage(
                    id = UUID.randomUUID().toString(),
                    isUser = false,
                    text = replyText,
                    pageReferences = pageRefs,
                )
                val finalMessages = updatedWithUser + aiMsg
                historyStore.saveMessages(document.docKey, document.displayName, finalMessages)
                val followUps = buildContextualFollowUps(question)

                _chatState.update {
                    it.copy(
                        messages = finalMessages,
                        isGenerating = false,
                        streamingAnswer = "",
                        followUpSuggestions = followUps,
                        errorReason = null,
                        errorDetail = null,
                    )
                }
            } catch (e: CancellationException) {
                // Save the user message only if they had prior history; keep clean state
                _chatState.update {
                    it.copy(
                        isGenerating = false,
                        streamingAnswer = "",
                    )
                }
                throw e
            } catch (e: AiServiceException) {
                Log.e(TAG, "Chat generation failed: ${e.reason}", e)
                _chatState.update {
                    it.copy(
                        isGenerating = false,
                        streamingAnswer = "",
                        errorReason = e.reason,
                        errorDetail = e.detail,
                    )
                }
                _events.value = Stage6Event.Error(e.reason, e.detail)
            } catch (e: Exception) {
                Log.e(TAG, "Unexpected chat error", e)
                _chatState.update {
                    it.copy(
                        isGenerating = false,
                        streamingAnswer = "",
                        errorReason = AiErrorReason.SERVER_ERROR,
                        errorDetail = e.localizedMessage,
                    )
                }
                _events.value = Stage6Event.Error(AiErrorReason.SERVER_ERROR, e.localizedMessage)
            }
        }
    }

    fun cancelChatGeneration() {
        if (chatGenerateJob?.isActive == true) {
            chatGenerateJob?.cancel()
            chatGenerateJob = null
            _chatState.update {
                it.copy(
                    isGenerating = false,
                    streamingAnswer = "",
                    errorReason = AiErrorReason.CANCELLED,
                    errorDetail = null,
                )
            }
            _events.value = Stage6Event.RequestCancelled
        }
    }

    fun clearChatHistory() {
        val doc = _chatState.value.document ?: return
        cancelChatGeneration()
        viewModelScope.launch {
            historyStore.clearMessages(doc.docKey)
            _chatState.update {
                it.copy(
                    messages = emptyList(),
                    streamingAnswer = "",
                    followUpSuggestions = emptyList(),
                    errorReason = null,
                    errorDetail = null,
                )
            }
            _events.value = Stage6Event.ChatCleared
        }
    }

    fun clearAllChatHistory(onComplete: (Int) -> Unit) {
        cancelChatGeneration()
        viewModelScope.launch {
            val clearedCount = historyStore.clearAllHistories()
            _chatState.update {
                it.copy(
                    messages = emptyList(),
                    streamingAnswer = "",
                    followUpSuggestions = emptyList(),
                    errorReason = null,
                    errorDetail = null,
                )
            }
            onComplete(clearedCount)
        }
    }

    fun clearAllSavedAiData(onComplete: (Boolean) -> Unit) {
        cancelChatOperations()
        cancelSummaryOperations()
        confirmedDocumentKeys.clear()
        pendingAction = null
        _consentModalState.value = AiConsentModalState.None
        viewModelScope.launch {
            val clearedChats = historyStore.clearAllHistories()
            val clearedCachedAi = cacheStore.clearAll()
            val clearedSummaries = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                var removed = 0
                val workDir = File(appContext.cacheDir, "stage6_ai_work")
                if (workDir.exists()) {
                    workDir.listFiles()?.forEach { if (it.deleteRecursively()) removed++ }
                }
                val docsDir = com.example.core.SafeFileShareHelper.getDocumentsDir(appContext)
                docsDir.listFiles()?.forEach { file ->
                    if (file.isFile && com.example.core.SafeFileShareHelper.isAiSummaryDocumentName(file.name)) {
                        com.example.core.DocumentThumbnailLoader.invalidate(file)
                        if (file.delete()) removed++
                    }
                }
                removed
            }
            _chatState.update {
                it.copy(
                    messages = emptyList(),
                    streamingAnswer = "",
                    followUpSuggestions = emptyList(),
                    isGenerating = false,
                    errorReason = null,
                    errorDetail = null,
                )
            }
            _summaryState.update {
                it.copy(
                    streamingSummary = "",
                    summaryText = "",
                    isLoadedFromCache = false,
                    lastSavedFile = null,
                    isGenerating = false,
                    errorReason = null,
                    errorDetail = null,
                )
            }
            onComplete(clearedChats > 0 || clearedSummaries > 0 || clearedCachedAi > 0)
        }
    }

    fun dismissChatError() {
        _chatState.update { it.copy(errorReason = null, errorDetail = null) }
    }

    fun retryLastChatQuestion() {
        val lastUserMsg = _chatState.value.messages.lastOrNull { it.isUser } ?: return
        val doc = _chatState.value.document ?: return
        // Remove trailing unanswered user message before retrying to avoid duplicate bubble
        val trimmed = if (_chatState.value.messages.lastOrNull()?.isUser == true) {
            _chatState.value.messages.dropLast(1)
        } else {
            _chatState.value.messages
        }
        _chatState.update { it.copy(messages = trimmed, errorReason = null, errorDetail = null) }
        beginConsentGate(PendingAiAction.SendChatQuestion(doc, lastUserMsg.text))
    }

    // ==================== SUMMARY EXECUTION & EXPORT ====================

    private fun executeGenerateSummary(
        document: AiDocumentContext,
        summaryType: AiSummaryType,
        outputLanguage: AiOutputLanguage,
    ) {
        if (!aiService.isNetworkAvailable()) {
            _summaryState.update { it.copy(errorReason = AiErrorReason.NO_INTERNET, errorDetail = null) }
            _events.value = Stage6Event.Error(AiErrorReason.NO_INTERNET)
            return
        }

        when (val quotaCheck = quotaGuard.tryAcquireRequestSlot(enforceCooldown = true)) {
            is AiQuotaCheckResult.DailyLimitReached -> {
                val detail = quotaCheck.dailyLimit.toString()
                _summaryState.update {
                    it.copy(errorReason = AiErrorReason.DAILY_LIMIT_REACHED, errorDetail = detail)
                }
                _events.value = Stage6Event.Error(AiErrorReason.DAILY_LIMIT_REACHED, detail)
                return
            }

            is AiQuotaCheckResult.CooldownActive -> {
                val detail = quotaCheck.remainingSeconds.toString()
                _summaryState.update {
                    it.copy(errorReason = AiErrorReason.COOLDOWN_ACTIVE, errorDetail = detail)
                }
                _events.value = Stage6Event.Error(AiErrorReason.COOLDOWN_ACTIVE, detail)
                return
            }

            AiQuotaCheckResult.Allowed -> Unit
        }

        summaryGenerateJob?.cancel()
        summaryGenerateJob = viewModelScope.launch {
            val prepared = extractor.prepareSummaryChunks(document)
            if (prepared.chunks.isEmpty()) {
                _summaryState.update { it.copy(errorReason = AiErrorReason.EMPTY_TEXT) }
                _events.value = Stage6Event.Error(AiErrorReason.EMPTY_TEXT)
                return@launch
            }

            _summaryState.update {
                it.copy(
                    isGenerating = true,
                    summaryProgress = AiProgressInfo(
                        currentStep = 1,
                        totalSteps = if (prepared.chunks.size > 1) prepared.chunks.size + 1 else 1,
                        isChunkedSummary = prepared.chunks.size > 1,
                    ),
                    streamingSummary = "",
                    summaryText = "",
                    isLoadedFromCache = false,
                    inclusionNotice = prepared.notice,
                    lastSavedFile = null,
                    errorReason = null,
                    errorDetail = null,
                )
            }

            try {
                val finalSummary = aiService.generateSummaryStream(
                    documentName = document.displayName,
                    chunks = prepared.chunks,
                    summaryType = summaryType,
                    outputLanguage = outputLanguage,
                    onChunkProgress = { step, total ->
                        _summaryState.update {
                            it.copy(
                                summaryProgress = AiProgressInfo(
                                    currentStep = step,
                                    totalSteps = total,
                                    isChunkedSummary = total > 1,
                                ),
                            )
                        }
                    },
                    onStreamingText = { accumulated ->
                        _summaryState.update { it.copy(streamingSummary = accumulated) }
                    },
                )
                quotaGuard.recordSuccessfulRequest()
                val cacheKey = cacheStore.buildSummaryCacheKey(document, summaryType, outputLanguage)
                cacheStore.saveSummary(
                    cacheKey = cacheKey,
                    documentName = document.displayName,
                    summaryType = summaryType,
                    outputLanguage = outputLanguage,
                    summaryText = finalSummary,
                    inclusionNotice = prepared.notice,
                )

                _summaryState.update {
                    it.copy(
                        isGenerating = false,
                        summaryProgress = null,
                        streamingSummary = "",
                        summaryText = finalSummary,
                        isLoadedFromCache = false,
                        errorReason = null,
                        errorDetail = null,
                    )
                }
            } catch (e: CancellationException) {
                _summaryState.update {
                    it.copy(
                        isGenerating = false,
                        summaryProgress = null,
                        streamingSummary = "",
                    )
                }
                throw e
            } catch (e: AiServiceException) {
                Log.e(TAG, "Summary generation failed: ${e.reason}", e)
                _summaryState.update {
                    it.copy(
                        isGenerating = false,
                        summaryProgress = null,
                        streamingSummary = "",
                        errorReason = e.reason,
                        errorDetail = e.detail,
                    )
                }
                _events.value = Stage6Event.Error(e.reason, e.detail)
            } catch (e: Exception) {
                Log.e(TAG, "Unexpected summary error", e)
                _summaryState.update {
                    it.copy(
                        isGenerating = false,
                        summaryProgress = null,
                        streamingSummary = "",
                        errorReason = AiErrorReason.SERVER_ERROR,
                        errorDetail = e.localizedMessage,
                    )
                }
                _events.value = Stage6Event.Error(AiErrorReason.SERVER_ERROR, e.localizedMessage)
            }
        }
    }

    fun cancelSummaryGeneration() {
        if (summaryGenerateJob?.isActive == true) {
            summaryGenerateJob?.cancel()
            summaryGenerateJob = null
            _summaryState.update {
                it.copy(
                    isGenerating = false,
                    summaryProgress = null,
                    streamingSummary = "",
                    errorReason = AiErrorReason.CANCELLED,
                    errorDetail = null,
                )
            }
            _events.value = Stage6Event.RequestCancelled
        }
    }

    fun dismissSummaryError() {
        _summaryState.update { it.copy(errorReason = null, errorDetail = null) }
    }

    fun saveSummaryAsTxt(onSavedToDocuments: () -> Unit) {
        val state = _summaryState.value
        val doc = state.document ?: return
        val text = state.summaryText.trim()
        if (text.isBlank() || state.isSavingFile) return

        summarySaveJob?.cancel()
        summarySaveJob = viewModelScope.launch {
            _summaryState.update { it.copy(isSavingFile = true) }
            val saved = aiService.saveSummaryAsTxt(
                documentDisplayName = doc.displayName,
                summaryType = state.summaryType,
                summaryText = text,
            )
            _summaryState.update {
                it.copy(
                    isSavingFile = false,
                    lastSavedFile = saved ?: it.lastSavedFile,
                )
            }
            if (saved != null) {
                onSavedToDocuments()
                _events.value = Stage6Event.SavedSummaryFile(saved)
            } else {
                _events.value = Stage6Event.Error(AiErrorReason.SAVE_FAILED)
            }
        }
    }

    fun saveSummaryAsPdf(
        summaryHeader: String,
        disclaimerText: String,
        onSavedToDocuments: () -> Unit,
    ) {
        val state = _summaryState.value
        val doc = state.document ?: return
        val text = state.summaryText.trim()
        if (text.isBlank() || state.isSavingFile) return

        summarySaveJob?.cancel()
        summarySaveJob = viewModelScope.launch {
            _summaryState.update { it.copy(isSavingFile = true) }
            val saved = aiService.saveSummaryAsPdf(
                documentDisplayName = doc.displayName,
                summaryType = state.summaryType,
                summaryHeader = summaryHeader,
                summaryText = text,
                disclaimerText = disclaimerText,
            )
            _summaryState.update {
                it.copy(
                    isSavingFile = false,
                    lastSavedFile = saved ?: it.lastSavedFile,
                )
            }
            if (saved != null) {
                onSavedToDocuments()
                _events.value = Stage6Event.SavedSummaryFile(saved)
            } else {
                _events.value = Stage6Event.Error(AiErrorReason.SAVE_FAILED)
            }
        }
    }

    fun copyText(text: String) {
        if (text.isNotBlank()) {
            _events.value = Stage6Event.CopyText(text)
        }
    }

    fun shareText(text: String, subject: String) {
        if (text.isNotBlank()) {
            _events.value = Stage6Event.ShareText(text, subject)
        }
    }

    fun getPagePreviewText(pageNumber: Int): String? {
        val doc = _chatState.value.document ?: return null
        return doc.pages.firstOrNull { it.pageNumber == pageNumber }?.text?.take(600)
    }

    private fun buildContextualFollowUps(lastQuestion: String): List<String> {
        val isHindi = lastQuestion.any { it in '\u0900'..'\u097F' }
        return if (isHindi) {
            listOf(
                "इसे और सरल भाषा में समझाएँ",
                "इसमें मुख्य तारीखें, संख्याएँ और नाम क्या हैं?",
                "अगले मुख्य कदम या निष्कर्ष बताएँ",
            )
        } else {
            listOf(
                "Explain this in simpler terms",
                "List key dates, numbers, and names",
                "What are the main conclusions or action items?",
            )
        }
    }

    private fun cancelChatOperations() {
        chatLoadJob?.cancel()
        chatOcrJob?.cancel()
        chatGenerateJob?.cancel()
    }

    private fun cancelSummaryOperations() {
        summaryLoadJob?.cancel()
        summaryOcrJob?.cancel()
        summaryGenerateJob?.cancel()
        summarySaveJob?.cancel()
    }

    override fun onCleared() {
        cancelChatOperations()
        cancelSummaryOperations()
        extractor.close()
        super.onCleared()
    }

    class Factory(
        private val appContext: Context,
        private val preferencesRepository: UserPreferencesRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(Stage6AiViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return Stage6AiViewModel(appContext, preferencesRepository) as T
        }
    }
}
