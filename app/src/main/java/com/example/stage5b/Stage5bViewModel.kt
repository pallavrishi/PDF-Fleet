package com.example.stage5b

import android.content.Context
import android.net.Uri
import android.webkit.WebView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.SafeFileShareHelper
import com.example.manage.ManageFailureReason
import com.example.manage.ManagePdfInspectionResult
import com.example.manage.PdfManageEngine
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// ==================== UI STATES ====================

data class ReadAloudUiState(
    val document: ReadAloudDocumentData? = null,
    val isLoadingDocument: Boolean = false,
    val isTtsReady: Boolean = false,
    val isHindiVoiceMissing: Boolean = false,
    val language: ReadAloudLanguage = ReadAloudLanguage.ENGLISH,
    val speed: Float = 1.0f,
    val currentPageIndex: Int = 0,
    val autoAdvancePages: Boolean = true,
    val playbackState: ReadAloudPlaybackState = ReadAloudPlaybackState.IDLE,
    val currentChunks: List<String> = emptyList(),
    val currentChunkIndex: Int = 0,
) {
    val currentPageText: String
        get() = document?.activePages?.getOrNull(currentPageIndex)?.text.orEmpty()
}

data class SmartSearchUiState(
    val query: String = "",
    val isSearching: Boolean = false,
    val progress: Stage5bProgress? = null,
    val outcome: SmartSearchOutcome? = null,
)

data class BatchProcessUiState(
    val selectedFiles: List<BatchInputItem> = emptyList(),
    val isImporting: Boolean = false,
    val config: BatchActionConfig = BatchActionConfig(),
    val isProcessing: Boolean = false,
    val progress: Stage5bProgress? = null,
    val summary: BatchRunSummary? = null,
    val savedResult: Stage5bSavedResult? = null,
)

data class WebToPdfUiState(
    val urlInput: String = "",
    val loadedUrl: String? = null,
    val pageTitle: String = "",
    val isOffline: Boolean = false,
    val isLoadingPage: Boolean = false,
    val loadProgressPercent: Int = 0,
    val hasPageLoaded: Boolean = false,
    val loadErrorOccurred: Boolean = false,
    val outputFileName: String = "webpage_pdf",
    val isExporting: Boolean = false,
    val exportProgress: Stage5bProgress? = null,
    val savedResult: Stage5bSavedResult? = null,
)

data class HtmlToPdfUiState(
    val htmlInput: String = "",
    val loadedFileName: String? = null,
    val isPreviewTab: Boolean = false,
    val previewRevision: Int = 0,
    val outputFileName: String = "html_document",
    val isImporting: Boolean = false,
    val isExporting: Boolean = false,
    val exportProgress: Stage5bProgress? = null,
    val savedResult: Stage5bSavedResult? = null,
)

// ==================== VIEWMODEL ====================

class Stage5bViewModel(
    private val appContext: Context,
) : ViewModel() {

    private val manageEngine = PdfManageEngine(appContext)
    private val readAloudController = ReadAloudController(appContext)
    private val smartSearchEngine = SmartSearchEngine(appContext)
    private val batchProcessEngine = BatchProcessEngine(appContext)
    private val webHtmlEngine = WebAndHtmlPdfEngine(appContext)

    private val _readAloudState = MutableStateFlow(ReadAloudUiState())
    val readAloudState: StateFlow<ReadAloudUiState> = _readAloudState.asStateFlow()

    private val _smartSearchState = MutableStateFlow(SmartSearchUiState())
    val smartSearchState: StateFlow<SmartSearchUiState> = _smartSearchState.asStateFlow()

    private val _batchState = MutableStateFlow(BatchProcessUiState())
    val batchState: StateFlow<BatchProcessUiState> = _batchState.asStateFlow()

    private val _webToPdfState = MutableStateFlow(WebToPdfUiState())
    val webToPdfState: StateFlow<WebToPdfUiState> = _webToPdfState.asStateFlow()

    private val _htmlToPdfState = MutableStateFlow(HtmlToPdfUiState())
    val htmlToPdfState: StateFlow<HtmlToPdfUiState> = _htmlToPdfState.asStateFlow()

    private val _events = MutableStateFlow<Stage5bEvent?>(null)
    val events: StateFlow<Stage5bEvent?> = _events.asStateFlow()

    private var searchJob: Job? = null
    private var batchJob: Job? = null
    private var webExportJob: Job? = null
    private var htmlExportJob: Job? = null

    fun consumeEvent() {
        _events.value = null
    }

    // ==================== 1. READ ALOUD ====================

    fun startFreshReadAloud(preselectedFile: File?, defaultHindi: Boolean) {
        readAloudController.stopSpeaking()
        val prev = _readAloudState.value.document
        if (prev != null && !prev.isFromMyDocuments) {
            readAloudController.deleteTempFileIfExternal(prev.sourceFile)
        }
        val initialLang = if (defaultHindi) ReadAloudLanguage.HINDI else ReadAloudLanguage.ENGLISH
        _readAloudState.value = ReadAloudUiState(language = initialLang)
        ensureTtsInitialized()
        if (preselectedFile != null) {
            loadReadAloudLocalFile(preselectedFile)
        }
    }

    private fun ensureTtsInitialized() {
        readAloudController.initializeTts(
            onReady = { ok ->
                viewModelScope.launch {
                    if (ok) {
                        val hindiMissing = !readAloudController.isHindiOfflineVoiceAvailable()
                        _readAloudState.update {
                            it.copy(
                                isTtsReady = true,
                                isHindiVoiceMissing = hindiMissing,
                            )
                        }
                    } else {
                        _readAloudState.update { it.copy(isTtsReady = false) }
                        _events.value = Stage5bEvent.Error(Stage5bFailureReason.TTS_INIT_FAILED)
                    }
                }
            },
            onChunkStart = { idx ->
                viewModelScope.launch {
                    _readAloudState.update {
                        it.copy(
                            playbackState = ReadAloudPlaybackState.PLAYING,
                            currentChunkIndex = idx,
                        )
                    }
                }
            },
            onChunkDone = { idx ->
                viewModelScope.launch {
                    handleTtsChunkCompleted(idx)
                }
            },
            onChunkError = { _ ->
                viewModelScope.launch {
                    _readAloudState.update { it.copy(playbackState = ReadAloudPlaybackState.PAUSED) }
                }
            },
        )
    }

    fun recheckReadAloudVoices() {
        val hindiMissing = !readAloudController.isHindiOfflineVoiceAvailable()
        _readAloudState.update { it.copy(isHindiVoiceMissing = hindiMissing) }
    }

    fun loadReadAloudLocalFile(file: File) {
        readAloudController.stopSpeaking()
        ensureTtsInitialized()
        viewModelScope.launch {
            _readAloudState.update {
                it.copy(
                    isLoadingDocument = true,
                    playbackState = ReadAloudPlaybackState.IDLE,
                )
            }
            handleReadAloudLoadOutcome(readAloudController.loadLocalDocument(file))
        }
    }

    fun loadReadAloudUri(uri: Uri) {
        readAloudController.stopSpeaking()
        ensureTtsInitialized()
        viewModelScope.launch {
            _readAloudState.update {
                it.copy(
                    isLoadingDocument = true,
                    playbackState = ReadAloudPlaybackState.IDLE,
                )
            }
            handleReadAloudLoadOutcome(readAloudController.loadFromUri(uri))
        }
    }

    private fun handleReadAloudLoadOutcome(outcome: ReadAloudController.LoadDocumentOutcome) {
        when (outcome) {
            is ReadAloudController.LoadDocumentOutcome.Success -> {
                val prev = _readAloudState.value.document
                if (prev != null && !prev.isFromMyDocuments) {
                    readAloudController.deleteTempFileIfExternal(prev.sourceFile)
                }
                val doc = outcome.data
                val firstText = doc.activePages.firstOrNull()?.text.orEmpty()
                val chunks = ReadAloudController.splitTextIntoSpeechChunks(firstText)
                _readAloudState.update {
                    it.copy(
                        document = doc,
                        isLoadingDocument = false,
                        currentPageIndex = 0,
                        playbackState = ReadAloudPlaybackState.IDLE,
                        currentChunks = chunks,
                        currentChunkIndex = 0,
                    )
                }
            }
            is ReadAloudController.LoadDocumentOutcome.Failure -> {
                _readAloudState.update { it.copy(isLoadingDocument = false) }
                _events.value = Stage5bEvent.Error(outcome.reason)
            }
        }
    }

    fun switchReadAloudSource(source: ReadAloudTextSource) {
        val doc = _readAloudState.value.document ?: return
        readAloudController.stopSpeaking()
        val updatedDoc = doc.copy(activeSource = source)
        val clampedPage = _readAloudState.value.currentPageIndex
            .coerceIn(0, (updatedDoc.activePages.size - 1).coerceAtLeast(0))
        val text = updatedDoc.activePages.getOrNull(clampedPage)?.text.orEmpty()
        _readAloudState.update {
            it.copy(
                document = updatedDoc,
                currentPageIndex = clampedPage,
                playbackState = ReadAloudPlaybackState.IDLE,
                currentChunks = ReadAloudController.splitTextIntoSpeechChunks(text),
                currentChunkIndex = 0,
            )
        }
    }

    fun setReadAloudLanguage(language: ReadAloudLanguage) {
        val wasPlaying = _readAloudState.value.playbackState == ReadAloudPlaybackState.PLAYING
        if (wasPlaying) readAloudController.stopSpeaking()
        val hindiMissing = !readAloudController.isHindiOfflineVoiceAvailable()
        _readAloudState.update {
            it.copy(
                language = language,
                isHindiVoiceMissing = hindiMissing,
                playbackState = if (wasPlaying) ReadAloudPlaybackState.PAUSED else it.playbackState,
            )
        }
        if (wasPlaying && (language != ReadAloudLanguage.HINDI || !hindiMissing)) {
            playOrResumeReadAloud()
        }
    }

    fun setReadAloudSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        val wasPlaying = _readAloudState.value.playbackState == ReadAloudPlaybackState.PLAYING
        _readAloudState.update { it.copy(speed = clamped) }
        if (wasPlaying) {
            readAloudController.stopSpeaking()
            speakCurrentChunk()
        }
    }

    fun setReadAloudAutoAdvance(enabled: Boolean) {
        _readAloudState.update { it.copy(autoAdvancePages = enabled) }
    }

    fun selectReadAloudPage(pageIndex: Int) {
        val doc = _readAloudState.value.document ?: return
        val maxIdx = (doc.activePages.size - 1).coerceAtLeast(0)
        val clamped = pageIndex.coerceIn(0, maxIdx)
        val wasPlaying = _readAloudState.value.playbackState == ReadAloudPlaybackState.PLAYING
        readAloudController.stopSpeaking()
        val text = doc.activePages.getOrNull(clamped)?.text.orEmpty()
        val chunks = ReadAloudController.splitTextIntoSpeechChunks(text)
        _readAloudState.update {
            it.copy(
                currentPageIndex = clamped,
                currentChunks = chunks,
                currentChunkIndex = 0,
                playbackState = ReadAloudPlaybackState.IDLE,
            )
        }
        if (wasPlaying && chunks.isNotEmpty()) {
            playOrResumeReadAloud()
        }
    }

    fun playOrResumeReadAloud() {
        val state = _readAloudState.value
        if (!state.isTtsReady) {
            ensureTtsInitialized()
            _events.value = Stage5bEvent.Error(Stage5bFailureReason.TTS_INIT_FAILED)
            return
        }
        if (state.language == ReadAloudLanguage.HINDI && state.isHindiVoiceMissing) {
            // Re-check once in case user just installed Hindi voice from system TTS settings
            val stillMissing = !readAloudController.isHindiOfflineVoiceAvailable()
            _readAloudState.update { it.copy(isHindiVoiceMissing = stillMissing) }
            if (stillMissing) return
        }

        var chunks = state.currentChunks
        if (chunks.isEmpty()) {
            chunks = ReadAloudController.splitTextIntoSpeechChunks(state.currentPageText)
            if (chunks.isEmpty()) {
                _events.value = Stage5bEvent.Error(Stage5bFailureReason.NO_READABLE_TEXT)
                return
            }
            _readAloudState.update { it.copy(currentChunks = chunks, currentChunkIndex = 0) }
        }

        val startIdx = if (state.playbackState == ReadAloudPlaybackState.FINISHED) {
            0
        } else {
            state.currentChunkIndex.coerceIn(0, chunks.lastIndex)
        }
        _readAloudState.update {
            it.copy(
                currentChunkIndex = startIdx,
                playbackState = ReadAloudPlaybackState.PLAYING,
            )
        }
        speakCurrentChunk()
    }

    fun pauseReadAloud() {
        if (_readAloudState.value.playbackState != ReadAloudPlaybackState.PLAYING) return
        readAloudController.stopSpeaking()
        _readAloudState.update { it.copy(playbackState = ReadAloudPlaybackState.PAUSED) }
    }

    fun stopReadAloud() {
        readAloudController.stopSpeaking()
        _readAloudState.update {
            it.copy(
                playbackState = ReadAloudPlaybackState.IDLE,
                currentChunkIndex = 0,
            )
        }
    }

    private fun speakCurrentChunk() {
        val state = _readAloudState.value
        val chunk = state.currentChunks.getOrNull(state.currentChunkIndex) ?: return
        val ok = readAloudController.speakChunk(
            chunkIndex = state.currentChunkIndex,
            text = chunk,
            language = state.language,
            speed = state.speed,
        )
        if (!ok) {
            _readAloudState.update { it.copy(playbackState = ReadAloudPlaybackState.IDLE) }
            _events.value = Stage5bEvent.Error(Stage5bFailureReason.TTS_INIT_FAILED)
        }
    }

    private fun handleTtsChunkCompleted(completedIndex: Int) {
        val state = _readAloudState.value
        if (state.playbackState != ReadAloudPlaybackState.PLAYING) return

        val nextChunk = completedIndex + 1
        if (nextChunk < state.currentChunks.size) {
            _readAloudState.update { it.copy(currentChunkIndex = nextChunk) }
            speakCurrentChunk()
            return
        }

        // End of current page
        val doc = state.document
        if (doc != null && state.autoAdvancePages && state.currentPageIndex + 1 < doc.activePages.size) {
            var nextPage = state.currentPageIndex + 1
            while (nextPage < doc.activePages.size) {
                val nextChunks = ReadAloudController.splitTextIntoSpeechChunks(
                    doc.activePages[nextPage].text,
                )
                if (nextChunks.isNotEmpty()) {
                    _readAloudState.update {
                        it.copy(
                            currentPageIndex = nextPage,
                            currentChunks = nextChunks,
                            currentChunkIndex = 0,
                            playbackState = ReadAloudPlaybackState.PLAYING,
                        )
                    }
                    speakCurrentChunk()
                    return
                }
                nextPage++
            }
        }

        _readAloudState.update {
            it.copy(
                playbackState = ReadAloudPlaybackState.FINISHED,
                currentChunkIndex = 0,
            )
        }
    }

    // ==================== 2. SMART SEARCH ====================

    fun startFreshSmartSearch() {
        searchJob?.cancel()
        _smartSearchState.value = SmartSearchUiState()
    }

    fun updateSmartSearchQuery(query: String) {
        _smartSearchState.update { it.copy(query = query) }
    }

    fun runSmartSearch() {
        val query = _smartSearchState.value.query.trim()
        if (query.isEmpty()) {
            _events.value = Stage5bEvent.Error(Stage5bFailureReason.EMPTY_INPUT)
            return
        }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _smartSearchState.update {
                it.copy(
                    isSearching = true,
                    progress = Stage5bProgress(1, 1),
                    outcome = null,
                )
            }
            try {
                val outcome = smartSearchEngine.searchAllSavedDocuments(query) { scanned, total, name ->
                    _smartSearchState.update {
                        it.copy(
                            progress = Stage5bProgress(
                                currentStep = scanned,
                                totalSteps = maxOf(1, total),
                                detailLabel = name,
                            ),
                        )
                    }
                }
                _smartSearchState.update {
                    it.copy(
                        isSearching = false,
                        progress = null,
                        outcome = outcome,
                    )
                }
            } catch (_: CancellationException) {
                _smartSearchState.update { it.copy(isSearching = false, progress = null) }
            }
        }
    }

    fun cancelSmartSearch() {
        searchJob?.cancel()
        searchJob = null
        _smartSearchState.update { it.copy(isSearching = false, progress = null) }
        _events.value = Stage5bEvent.Cancelled
    }

    // ==================== 3. BATCH PROCESSING ====================

    fun startFreshBatchProcess(preselectedFile: File?) {
        batchJob?.cancel()
        cleanupBatchTempSources()
        _batchState.value = BatchProcessUiState()
        if (preselectedFile != null) {
            addBatchLocalFiles(listOf(preselectedFile))
        }
    }

    fun addBatchLocalFiles(files: List<File>) {
        if (files.isEmpty()) return
        viewModelScope.launch {
            _batchState.update { it.copy(isImporting = true, summary = null) }
            val existingPaths = _batchState.value.selectedFiles.map { it.source.file.absolutePath }.toMutableSet()
            val added = mutableListOf<BatchInputItem>()
            var lastError: Stage5bFailureReason? = null

            for (file in files) {
                if (existingPaths.contains(file.absolutePath)) continue
                when (val res = manageEngine.inspectLocalFile(file)) {
                    is ManagePdfInspectionResult.Success -> {
                        existingPaths.add(res.source.file.absolutePath)
                        added.add(BatchInputItem(res.source))
                    }
                    is ManagePdfInspectionResult.PasswordProtected -> {
                        lastError = Stage5bFailureReason.PASSWORD_PROTECTED
                    }
                    is ManagePdfInspectionResult.Failure -> {
                        lastError = mapManageFailure(res.reason)
                    }
                }
            }
            _batchState.update { state ->
                state.copy(
                    selectedFiles = state.selectedFiles + added,
                    isImporting = false,
                )
            }
            if (added.isEmpty() && lastError != null) {
                _events.value = Stage5bEvent.Error(lastError)
            }
        }
    }

    fun addBatchUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _batchState.update { it.copy(isImporting = true, summary = null) }
            val added = mutableListOf<BatchInputItem>()
            var lastError: Stage5bFailureReason? = null

            for (uri in uris) {
                when (val res = manageEngine.inspectPdfFromUri(uri)) {
                    is ManagePdfInspectionResult.Success -> {
                        added.add(BatchInputItem(res.source))
                    }
                    is ManagePdfInspectionResult.PasswordProtected -> {
                        manageEngine.deleteTempFiles(listOf(res.file))
                        lastError = Stage5bFailureReason.PASSWORD_PROTECTED
                    }
                    is ManagePdfInspectionResult.Failure -> {
                        lastError = mapManageFailure(res.reason)
                    }
                }
            }
            _batchState.update { state ->
                state.copy(
                    selectedFiles = state.selectedFiles + added,
                    isImporting = false,
                )
            }
            if (added.isEmpty() && lastError != null) {
                _events.value = Stage5bEvent.Error(lastError)
            }
        }
    }

    fun removeBatchFile(id: String) {
        val removed = _batchState.value.selectedFiles.firstOrNull { it.source.id == id }
        if (removed != null && !removed.source.isFromMyDocuments) {
            manageEngine.deleteTempFiles(listOf(removed.source.file))
        }
        _batchState.update { state ->
            state.copy(
                selectedFiles = state.selectedFiles.filterNot { it.source.id == id },
                summary = null,
            )
        }
    }

    fun clearBatchFiles() {
        cleanupBatchTempSources()
        _batchState.update { it.copy(selectedFiles = emptyList(), summary = null) }
    }

    fun updateBatchConfig(transform: (BatchActionConfig) -> BatchActionConfig) {
        _batchState.update { it.copy(config = transform(it.config), summary = null) }
    }

    fun runBatchProcess(
        pageWord: String,
        ofWord: String,
        buildSuccessTitle: (Int) -> String,
        buildSuccessSubtitle: (Int, Int) -> String,
        onSavedToDocuments: () -> Unit,
    ) {
        val state = _batchState.value
        if (state.selectedFiles.isEmpty()) {
            _events.value = Stage5bEvent.Error(Stage5bFailureReason.NO_FILES_SELECTED)
            return
        }
        if (state.config.action == BatchActionType.WATERMARK && state.config.watermarkText.isBlank()) {
            _events.value = Stage5bEvent.Error(Stage5bFailureReason.EMPTY_INPUT)
            return
        }
        if (state.config.action == BatchActionType.LOCK) {
            if (state.config.lockPassword.isBlank()) {
                _events.value = Stage5bEvent.Error(Stage5bFailureReason.EMPTY_INPUT)
                return
            }
            if (state.config.lockPassword != state.config.lockConfirmPassword) {
                _events.value = Stage5bEvent.Error(Stage5bFailureReason.PASSWORDS_MISMATCH)
                return
            }
        }

        batchJob?.cancel()
        batchJob = viewModelScope.launch {
            _batchState.update {
                it.copy(
                    isProcessing = true,
                    summary = null,
                    progress = Stage5bProgress(1, state.selectedFiles.size, state.selectedFiles.first().source.displayName),
                )
            }
            try {
                val summary = batchProcessEngine.runBatch(
                    inputs = state.selectedFiles,
                    config = state.config,
                    pageWord = pageWord,
                    ofWord = ofWord,
                    onProgress = { idx, total, name ->
                        _batchState.update {
                            it.copy(progress = Stage5bProgress(idx, total, name))
                        }
                    },
                )
                val doneFiles = summary.doneItems.mapNotNull { it.outputFile }
                val firstDone = summary.doneItems.firstOrNull()
                if (doneFiles.isNotEmpty()) {
                    onSavedToDocuments()
                }
                val savedDialogResult = if (firstDone != null && firstDone.outputFile != null && firstDone.outputUri != null) {
                    Stage5bSavedResult(
                        displayName = firstDone.outputFile.name,
                        savedFiles = doneFiles,
                        primaryViewerUri = firstDone.outputUri,
                        fileSizeBytes = firstDone.outputSizeBytes,
                        customTitle = buildSuccessTitle(doneFiles.size),
                        subtitleNote = buildSuccessSubtitle(summary.doneCount, summary.failedCount),
                        isLocked = state.config.action == BatchActionType.LOCK,
                    )
                } else {
                    null
                }
                _batchState.update {
                    it.copy(
                        isProcessing = false,
                        progress = null,
                        summary = summary,
                        savedResult = savedDialogResult,
                    )
                }
            } catch (_: CancellationException) {
                _batchState.update { it.copy(isProcessing = false, progress = null) }
            }
        }
    }

    fun cancelBatchProcess() {
        batchJob?.cancel()
        batchJob = null
        _batchState.update { it.copy(isProcessing = false, progress = null) }
        _events.value = Stage5bEvent.Cancelled
    }

    fun dismissBatchSavedResult() {
        _batchState.update { it.copy(savedResult = null) }
    }

    fun updateBatchSavedAfterRename(renamed: File) {
        val uri = SafeFileShareHelper.getContentUri(appContext, renamed)
        _batchState.update { state ->
            val current = state.savedResult ?: return@update state
            val updatedList = current.savedFiles.mapIndexed { idx, f -> if (idx == 0) renamed else f }
            state.copy(
                savedResult = current.copy(
                    displayName = renamed.name,
                    savedFiles = updatedList,
                    primaryViewerUri = uri,
                    fileSizeBytes = renamed.length(),
                ),
            )
        }
    }

    private fun cleanupBatchTempSources() {
        val tempFiles = _batchState.value.selectedFiles
            .filter { !it.source.isFromMyDocuments }
            .map { it.source.file }
        if (tempFiles.isNotEmpty()) {
            manageEngine.deleteTempFiles(tempFiles)
        }
    }

    // ==================== 4. WEB TO PDF ====================

    fun startFreshWebToPdf() {
        webExportJob?.cancel()
        val offline = !webHtmlEngine.isNetworkAvailable()
        _webToPdfState.value = WebToPdfUiState(isOffline = offline)
    }

    fun updateWebUrlInput(input: String) {
        _webToPdfState.update { it.copy(urlInput = input) }
    }

    fun updateWebOutputFileName(name: String) {
        _webToPdfState.update { it.copy(outputFileName = name) }
    }

    fun refreshWebConnectivity(): Boolean {
        val online = webHtmlEngine.isNetworkAvailable()
        _webToPdfState.update { it.copy(isOffline = !online) }
        return online
    }

    fun requestLoadWebUrl(): String? {
        if (!webHtmlEngine.isNetworkAvailable()) {
            _webToPdfState.update {
                it.copy(
                    isOffline = true,
                    isLoadingPage = false,
                )
            }
            _events.value = Stage5bEvent.Error(Stage5bFailureReason.NO_INTERNET)
            return null
        }

        val normalized = WebAndHtmlPdfEngine.validateAndNormalizeWebUrl(_webToPdfState.value.urlInput)
        if (normalized == null) {
            _events.value = Stage5bEvent.Error(Stage5bFailureReason.INVALID_URL)
            return null
        }

        _webToPdfState.update {
            it.copy(
                urlInput = normalized,
                loadedUrl = normalized,
                isOffline = false,
                isLoadingPage = true,
                loadProgressPercent = 5,
                hasPageLoaded = false,
                loadErrorOccurred = false,
                outputFileName = webHtmlEngine.suggestNameForUrl(normalized),
            )
        }
        return normalized
    }

    fun onWebPageProgress(progress: Int, title: String?) {
        _webToPdfState.update {
            it.copy(
                loadProgressPercent = progress.coerceIn(0, 100),
                pageTitle = title?.takeIf { t -> t.isNotBlank() } ?: it.pageTitle,
                isLoadingPage = progress < 100,
                hasPageLoaded = if (progress >= 90 && !it.loadErrorOccurred) true else it.hasPageLoaded,
            )
        }
    }

    fun onWebPageFinished(url: String?, title: String?) {
        _webToPdfState.update {
            it.copy(
                loadedUrl = url ?: it.loadedUrl,
                pageTitle = title?.takeIf { t -> t.isNotBlank() } ?: it.pageTitle,
                isLoadingPage = false,
                loadProgressPercent = 100,
                hasPageLoaded = !it.loadErrorOccurred,
            )
        }
    }

    fun onWebPageLoadError() {
        val offline = !webHtmlEngine.isNetworkAvailable()
        _webToPdfState.update {
            it.copy(
                isOffline = offline,
                isLoadingPage = false,
                hasPageLoaded = false,
                loadErrorOccurred = true,
            )
        }
        _events.value = Stage5bEvent.Error(
            if (offline) Stage5bFailureReason.NO_INTERNET else Stage5bFailureReason.PAGE_LOAD_FAILED,
        )
    }

    fun saveWebViewAsPdf(
        webView: WebView,
        buildSubtitleNote: (Int) -> String,
        onSavedToDocuments: () -> Unit,
    ) {
        val state = _webToPdfState.value
        val outName = state.outputFileName.ifBlank { "webpage_pdf" }
        webExportJob?.cancel()
        webExportJob = viewModelScope.launch {
            _webToPdfState.update {
                it.copy(
                    isExporting = true,
                    exportProgress = Stage5bProgress(1, 1),
                )
            }
            try {
                when (
                    val outcome = webHtmlEngine.exportWebViewToPdf(
                        webView = webView,
                        outputBaseName = outName,
                        onProgress = { cur, tot ->
                            _webToPdfState.update {
                                it.copy(exportProgress = Stage5bProgress(cur, tot))
                            }
                        },
                    )
                ) {
                    is WebViewPdfExportOutcome.Success -> {
                        val uri = SafeFileShareHelper.getContentUri(appContext, outcome.savedFile)
                        onSavedToDocuments()
                        _webToPdfState.update {
                            it.copy(
                                isExporting = false,
                                exportProgress = null,
                                savedResult = Stage5bSavedResult(
                                    displayName = outcome.savedFile.name,
                                    savedFiles = listOf(outcome.savedFile),
                                    primaryViewerUri = uri,
                                    fileSizeBytes = outcome.savedFile.length(),
                                    subtitleNote = buildSubtitleNote(outcome.pageCount),
                                ),
                            )
                        }
                    }
                    is WebViewPdfExportOutcome.Failure -> {
                        _webToPdfState.update { it.copy(isExporting = false, exportProgress = null) }
                        _events.value = Stage5bEvent.Error(outcome.reason)
                    }
                }
            } catch (_: CancellationException) {
                _webToPdfState.update { it.copy(isExporting = false, exportProgress = null) }
            }
        }
    }

    fun cancelWebExport() {
        webExportJob?.cancel()
        webExportJob = null
        _webToPdfState.update { it.copy(isExporting = false, exportProgress = null) }
        _events.value = Stage5bEvent.Cancelled
    }

    fun dismissWebSavedResult() {
        _webToPdfState.update { it.copy(savedResult = null) }
    }

    fun updateWebSavedAfterRename(renamed: File) {
        val uri = SafeFileShareHelper.getContentUri(appContext, renamed)
        _webToPdfState.update { state ->
            state.copy(
                savedResult = state.savedResult?.copy(
                    displayName = renamed.name,
                    savedFiles = listOf(renamed),
                    primaryViewerUri = uri,
                    fileSizeBytes = renamed.length(),
                ),
            )
        }
    }

    // ==================== 5. HTML TO PDF ====================

    fun startFreshHtmlToPdf() {
        htmlExportJob?.cancel()
        _htmlToPdfState.value = HtmlToPdfUiState()
    }

    fun updateHtmlInput(html: String) {
        _htmlToPdfState.update { it.copy(htmlInput = html) }
    }

    fun loadSampleHtml() {
        _htmlToPdfState.update {
            it.copy(
                htmlInput = WebAndHtmlPdfEngine.sampleBilingualHtml(),
                loadedFileName = null,
                outputFileName = "smartdoc_html_sample",
                isPreviewTab = true,
                previewRevision = it.previewRevision + 1,
            )
        }
    }

    fun clearHtmlInput() {
        _htmlToPdfState.update {
            it.copy(
                htmlInput = "",
                loadedFileName = null,
                isPreviewTab = false,
            )
        }
    }

    fun setHtmlPreviewTab(isPreview: Boolean) {
        if (isPreview && _htmlToPdfState.value.htmlInput.isBlank()) {
            _events.value = Stage5bEvent.Error(Stage5bFailureReason.EMPTY_HTML)
            return
        }
        _htmlToPdfState.update {
            it.copy(
                isPreviewTab = isPreview,
                previewRevision = if (isPreview) it.previewRevision + 1 else it.previewRevision,
            )
        }
    }

    fun updateHtmlOutputFileName(name: String) {
        _htmlToPdfState.update { it.copy(outputFileName = name) }
    }

    fun importHtmlFromUri(uri: Uri) {
        viewModelScope.launch {
            _htmlToPdfState.update { it.copy(isImporting = true) }
            when (val outcome = webHtmlEngine.loadHtmlFileFromUri(uri)) {
                is HtmlLoadOutcome.Success -> {
                    val base = webHtmlEngine.sanitizeBaseName(outcome.displayName, "html_document")
                    _htmlToPdfState.update {
                        it.copy(
                            htmlInput = outcome.htmlContent,
                            loadedFileName = outcome.displayName,
                            outputFileName = base,
                            isImporting = false,
                            isPreviewTab = true,
                            previewRevision = it.previewRevision + 1,
                        )
                    }
                }
                is HtmlLoadOutcome.Failure -> {
                    _htmlToPdfState.update { it.copy(isImporting = false) }
                    _events.value = Stage5bEvent.Error(outcome.reason)
                }
            }
        }
    }

    fun saveHtmlWebViewAsPdf(
        webView: WebView,
        buildSubtitleNote: (Int) -> String,
        onSavedToDocuments: () -> Unit,
    ) {
        val state = _htmlToPdfState.value
        if (state.htmlInput.isBlank()) {
            _events.value = Stage5bEvent.Error(Stage5bFailureReason.EMPTY_HTML)
            return
        }
        val outName = state.outputFileName.ifBlank { "html_document" }
        htmlExportJob?.cancel()
        htmlExportJob = viewModelScope.launch {
            _htmlToPdfState.update {
                it.copy(
                    isExporting = true,
                    exportProgress = Stage5bProgress(1, 1),
                )
            }
            try {
                when (
                    val outcome = webHtmlEngine.exportWebViewToPdf(
                        webView = webView,
                        outputBaseName = outName,
                        onProgress = { cur, tot ->
                            _htmlToPdfState.update {
                                it.copy(exportProgress = Stage5bProgress(cur, tot))
                            }
                        },
                    )
                ) {
                    is WebViewPdfExportOutcome.Success -> {
                        val uri = SafeFileShareHelper.getContentUri(appContext, outcome.savedFile)
                        onSavedToDocuments()
                        _htmlToPdfState.update {
                            it.copy(
                                isExporting = false,
                                exportProgress = null,
                                savedResult = Stage5bSavedResult(
                                    displayName = outcome.savedFile.name,
                                    savedFiles = listOf(outcome.savedFile),
                                    primaryViewerUri = uri,
                                    fileSizeBytes = outcome.savedFile.length(),
                                    subtitleNote = buildSubtitleNote(outcome.pageCount),
                                ),
                            )
                        }
                    }
                    is WebViewPdfExportOutcome.Failure -> {
                        _htmlToPdfState.update { it.copy(isExporting = false, exportProgress = null) }
                        _events.value = Stage5bEvent.Error(outcome.reason)
                    }
                }
            } catch (_: CancellationException) {
                _htmlToPdfState.update { it.copy(isExporting = false, exportProgress = null) }
            }
        }
    }

    fun cancelHtmlExport() {
        htmlExportJob?.cancel()
        htmlExportJob = null
        _htmlToPdfState.update { it.copy(isExporting = false, exportProgress = null) }
        _events.value = Stage5bEvent.Cancelled
    }

    fun dismissHtmlSavedResult() {
        _htmlToPdfState.update { it.copy(savedResult = null) }
    }

    fun updateHtmlSavedAfterRename(renamed: File) {
        val uri = SafeFileShareHelper.getContentUri(appContext, renamed)
        _htmlToPdfState.update { state ->
            state.copy(
                savedResult = state.savedResult?.copy(
                    displayName = renamed.name,
                    savedFiles = listOf(renamed),
                    primaryViewerUri = uri,
                    fileSizeBytes = renamed.length(),
                ),
            )
        }
    }

    private fun mapManageFailure(reason: ManageFailureReason): Stage5bFailureReason = when (reason) {
        ManageFailureReason.CORRUPTED_FILE -> Stage5bFailureReason.CORRUPTED_FILE
        ManageFailureReason.PASSWORD_PROTECTED,
        ManageFailureReason.ALREADY_PASSWORD_PROTECTED,
        -> Stage5bFailureReason.PASSWORD_PROTECTED
        ManageFailureReason.LOW_STORAGE -> Stage5bFailureReason.LOW_STORAGE
        ManageFailureReason.SAVE_FAILED -> Stage5bFailureReason.SAVE_FAILED
        ManageFailureReason.READ_FAILED -> Stage5bFailureReason.READ_FAILED
        else -> Stage5bFailureReason.CORRUPTED_FILE
    }

    override fun onCleared() {
        super.onCleared()
        searchJob?.cancel()
        batchJob?.cancel()
        webExportJob?.cancel()
        htmlExportJob?.cancel()
        readAloudController.shutdown()
        cleanupBatchTempSources()
    }

    class Factory(private val appContext: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(Stage5bViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return Stage5bViewModel(appContext) as T
        }
    }
}
