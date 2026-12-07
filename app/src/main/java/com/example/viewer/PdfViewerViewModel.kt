package com.example.viewer

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.DocumentOrganizationStore
import com.example.core.SafeFileShareHelper
import com.example.ocr.OcrPdfLaunchRequest
import java.io.File
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class PdfViewMode {
    CONTINUOUS,
    SINGLE_PAGE,
}

enum class PdfFitMode {
    FIT_WIDTH,
    FIT_PAGE,
}

data class RecentPdfItem(
    val uriString: String,
    val displayName: String,
    val pageCount: Int,
    val fileSizeBytes: Long,
)

sealed interface PdfDocumentState {
    data object Empty : PdfDocumentState
    data object Loading : PdfDocumentState
    data class PasswordPrompt(
        val displayName: String,
        val isWrongPassword: Boolean,
        val isUnlocking: Boolean = false,
    ) : PdfDocumentState

    data class Loaded(val metadata: PdfDocumentMetadata) : PdfDocumentState
    data class Error(val reason: PdfOpenFailureReason) : PdfDocumentState
}

data class PdfSearchState(
    val isBarVisible: Boolean = false,
    val query: String = "",
    val isSearching: Boolean = false,
    val scannedPages: Int = 0,
    val totalPages: Int = 0,
    val matches: List<PdfSearchMatch> = emptyList(),
    val activeMatchIndex: Int = -1,
    val hasNoTextLayer: Boolean = false,
    val hasCompletedSearch: Boolean = false,
) {
    val activeMatch: PdfSearchMatch?
        get() = matches.getOrNull(activeMatchIndex)
}

data class PageJumpRequest(
    val pageIndex: Int,
    val token: Long,
)

data class PdfViewerUiState(
    val documentState: PdfDocumentState = PdfDocumentState.Empty,
    val viewMode: PdfViewMode = PdfViewMode.CONTINUOUS,
    val fitMode: PdfFitMode = PdfFitMode.FIT_WIDTH,
    val currentPage: Int = 0,
    val zoomScale: Float = 1f,
    val searchState: PdfSearchState = PdfSearchState(),
    val isThumbnailsOpen: Boolean = false,
    val isGoToPageOpen: Boolean = false,
    val pageJumpRequest: PageJumpRequest? = null,
    val recentDocuments: List<RecentPdfItem> = emptyList(),
)

class PdfViewerViewModel(
    private val appContext: Context,
) : ViewModel() {

    private val engine = PdfDocumentEngine(appContext)
    private val organizationStore = DocumentOrganizationStore(appContext)
    private val _uiState = MutableStateFlow(PdfViewerUiState())
    val uiState: StateFlow<PdfViewerUiState> = _uiState.asStateFlow()

    private var openJob: Job? = null
    private var searchJob: Job? = null
    private var savePositionJob: Job? = null
    private var jumpTokenCounter = 0L
    private var pendingInitialPage: Int? = null

    fun openDocumentAtPage(uri: Uri, initialPage: Int) {
        pendingInitialPage = initialPage.coerceAtLeast(0)
        openDocumentInternal(uri)
    }

    fun openDocument(uri: Uri) {
        pendingInitialPage = null
        openDocumentInternal(uri)
    }

    private fun openDocumentInternal(uri: Uri) {
        // Attempt persistable read permission for SAF URIs (safe no-op if provider doesn't support it)
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }

        openJob?.cancel()
        searchJob?.cancel()
        _uiState.update {
            it.copy(
                documentState = PdfDocumentState.Loading,
                currentPage = 0,
                zoomScale = 1f,
                searchState = PdfSearchState(),
                isThumbnailsOpen = false,
                isGoToPageOpen = false,
            )
        }

        openJob = viewModelScope.launch {
            handleOpenOutcome(engine.openDocument(uri))
        }
    }

    fun submitPassword(password: String) {
        val currentPrompt = _uiState.value.documentState as? PdfDocumentState.PasswordPrompt ?: return
        openJob?.cancel()
        _uiState.update {
            it.copy(
                documentState = currentPrompt.copy(
                    isUnlocking = true,
                    isWrongPassword = false,
                ),
            )
        }
        openJob = viewModelScope.launch {
            handleOpenOutcome(engine.unlockPendingDocument(password))
        }
    }

    fun cancelPasswordPrompt() {
        openJob?.cancel()
        viewModelScope.launch {
            engine.closeSession()
        }
        _uiState.update {
            it.copy(
                documentState = PdfDocumentState.Empty,
                searchState = PdfSearchState(),
            )
        }
    }

    private suspend fun handleOpenOutcome(outcome: PdfOpenOutcome) {
        when (outcome) {
            is PdfOpenOutcome.Success -> {
                val meta = outcome.metadata
                val explicitPage = pendingInitialPage
                pendingInitialPage = null
                val startPage = if (explicitPage != null) {
                    explicitPage.coerceIn(0, (meta.pageCount - 1).coerceAtLeast(0))
                } else {
                    val savedPos = organizationStore.getReadingPosition(
                        organizationStore.documentReadingKeyForName(meta.displayName),
                        meta.sourceUri.toString(),
                    )
                    (savedPos?.pageIndex ?: 0).coerceIn(0, (meta.pageCount - 1).coerceAtLeast(0))
                }
                val recentItem = RecentPdfItem(
                    uriString = meta.sourceUri.toString(),
                    displayName = meta.displayName,
                    pageCount = meta.pageCount,
                    fileSizeBytes = meta.fileSizeBytes,
                )
                _uiState.update { state ->
                    val updatedRecent = (listOf(recentItem) + state.recentDocuments
                        .filterNot { it.uriString == recentItem.uriString })
                        .take(5)
                    state.copy(
                        documentState = PdfDocumentState.Loaded(meta),
                        currentPage = startPage,
                        zoomScale = 1f,
                        searchState = PdfSearchState(),
                        recentDocuments = updatedRecent,
                        pageJumpRequest = PageJumpRequest(startPage, ++jumpTokenCounter),
                    )
                }
            }

            is PdfOpenOutcome.PasswordRequired -> {
                _uiState.update {
                    it.copy(
                        documentState = PdfDocumentState.PasswordPrompt(
                            displayName = outcome.displayName,
                            isWrongPassword = outcome.wrongPasswordAttempt,
                            isUnlocking = false,
                        ),
                    )
                }
            }

            is PdfOpenOutcome.Failure -> {
                _uiState.update {
                    it.copy(
                        documentState = PdfDocumentState.Error(outcome.reason),
                    )
                }
            }
        }
    }

    fun toggleViewMode() {
        _uiState.update { state ->
            val next = if (state.viewMode == PdfViewMode.CONTINUOUS) {
                PdfViewMode.SINGLE_PAGE
            } else {
                PdfViewMode.CONTINUOUS
            }
            state.copy(
                viewMode = next,
                zoomScale = 1f,
                pageJumpRequest = PageJumpRequest(state.currentPage, ++jumpTokenCounter),
            )
        }
    }

    fun toggleFitMode() {
        _uiState.update { state ->
            val next = if (state.fitMode == PdfFitMode.FIT_WIDTH) {
                PdfFitMode.FIT_PAGE
            } else {
                PdfFitMode.FIT_WIDTH
            }
            state.copy(
                fitMode = next,
                zoomScale = 1f,
            )
        }
    }

    fun onCurrentPageChanged(pageIndex: Int) {
        val loaded = _uiState.value.documentState as? PdfDocumentState.Loaded ?: return
        val clamped = pageIndex.coerceIn(0, (loaded.metadata.pageCount - 1).coerceAtLeast(0))
        if (_uiState.value.currentPage != clamped) {
            _uiState.update { it.copy(currentPage = clamped) }
            persistReadingPosition(loaded.metadata, clamped)
        }
    }

    fun jumpToPage(pageIndex: Int) {
        val loaded = _uiState.value.documentState as? PdfDocumentState.Loaded ?: return
        val clamped = pageIndex.coerceIn(0, (loaded.metadata.pageCount - 1).coerceAtLeast(0))
        _uiState.update {
            it.copy(
                currentPage = clamped,
                isThumbnailsOpen = false,
                isGoToPageOpen = false,
                pageJumpRequest = PageJumpRequest(clamped, ++jumpTokenCounter),
            )
        }
        persistReadingPosition(loaded.metadata, clamped)
    }

    private fun persistReadingPosition(meta: PdfDocumentMetadata, pageIndex: Int) {
        if (meta.pageCount <= 1) return
        savePositionJob?.cancel()
        savePositionJob = viewModelScope.launch {
            val isLocalDoc = meta.sourceUri.authority == SafeFileShareHelper.getFileProviderAuthority(appContext)
            val key = if (isLocalDoc) {
                organizationStore.documentReadingKeyForName(meta.displayName)
            } else {
                meta.sourceUri.toString()
            }
            organizationStore.saveReadingPosition(
                docKey = key,
                pageIndex = pageIndex,
                totalPages = meta.pageCount,
            )
        }
    }

    fun updateZoomScale(scale: Float) {
        val clamped = scale.coerceIn(1f, 4f)
        _uiState.update { it.copy(zoomScale = clamped) }
    }

    fun setThumbnailsOpen(open: Boolean) {
        _uiState.update { it.copy(isThumbnailsOpen = open) }
    }

    fun setGoToPageOpen(open: Boolean) {
        _uiState.update { it.copy(isGoToPageOpen = open) }
    }

    fun setSearchBarVisible(visible: Boolean) {
        if (!visible) {
            searchJob?.cancel()
            _uiState.update { it.copy(searchState = PdfSearchState(isBarVisible = false)) }
        } else {
            _uiState.update { it.copy(searchState = it.searchState.copy(isBarVisible = true)) }
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update {
            it.copy(
                searchState = it.searchState.copy(
                    query = query,
                    hasCompletedSearch = if (query.isBlank()) false else it.searchState.hasCompletedSearch,
                    matches = if (query.isBlank()) emptyList() else it.searchState.matches,
                    activeMatchIndex = if (query.isBlank()) -1 else it.searchState.activeMatchIndex,
                    hasNoTextLayer = if (query.isBlank()) false else it.searchState.hasNoTextLayer,
                ),
            )
        }
    }

    fun runSearch() {
        val loaded = _uiState.value.documentState as? PdfDocumentState.Loaded ?: return
        val query = _uiState.value.searchState.query.trim()
        searchJob?.cancel()
        if (query.isEmpty()) {
            _uiState.update {
                it.copy(
                    searchState = it.searchState.copy(
                        isSearching = false,
                        matches = emptyList(),
                        activeMatchIndex = -1,
                        hasNoTextLayer = false,
                        hasCompletedSearch = false,
                    ),
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                searchState = it.searchState.copy(
                    isSearching = true,
                    scannedPages = 0,
                    totalPages = loaded.metadata.pageCount,
                    matches = emptyList(),
                    activeMatchIndex = -1,
                    hasNoTextLayer = false,
                    hasCompletedSearch = false,
                ),
            )
        }

        searchJob = viewModelScope.launch {
            val outcome = engine.searchText(query) { scanned, total ->
                _uiState.update { state ->
                    state.copy(
                        searchState = state.searchState.copy(
                            scannedPages = scanned,
                            totalPages = total,
                        ),
                    )
                }
            }

            when (outcome) {
                is PdfSearchOutcome.NoTextLayer -> {
                    _uiState.update { state ->
                        state.copy(
                            searchState = state.searchState.copy(
                                isSearching = false,
                                matches = emptyList(),
                                activeMatchIndex = -1,
                                hasNoTextLayer = true,
                                hasCompletedSearch = true,
                            ),
                        )
                    }
                }

                is PdfSearchOutcome.Results -> {
                    val firstIndex = if (outcome.matches.isNotEmpty()) 0 else -1
                    val firstPage = outcome.matches.firstOrNull()?.pageIndex
                    _uiState.update { state ->
                        state.copy(
                            searchState = state.searchState.copy(
                                isSearching = false,
                                matches = outcome.matches,
                                activeMatchIndex = firstIndex,
                                hasNoTextLayer = false,
                                hasCompletedSearch = true,
                            ),
                            currentPage = firstPage ?: state.currentPage,
                            pageJumpRequest = firstPage?.let { PageJumpRequest(it, ++jumpTokenCounter) }
                                ?: state.pageJumpRequest,
                        )
                    }
                }

                is PdfSearchOutcome.EmptyQuery -> {
                    _uiState.update { state ->
                        state.copy(searchState = state.searchState.copy(isSearching = false))
                    }
                }
            }
        }
    }

    fun navigateSearchMatch(delta: Int) {
        val search = _uiState.value.searchState
        if (search.matches.isEmpty()) return
        val size = search.matches.size
        val nextIndex = ((search.activeMatchIndex + delta) % size + size) % size
        val targetPage = search.matches[nextIndex].pageIndex
        _uiState.update { state ->
            state.copy(
                searchState = state.searchState.copy(activeMatchIndex = nextIndex),
                currentPage = targetPage,
                pageJumpRequest = PageJumpRequest(targetPage, ++jumpTokenCounter),
            )
        }
    }

    suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): Bitmap? {
        return engine.renderPage(pageIndex, targetWidthPx)
    }

    suspend fun renderThumbnail(pageIndex: Int): Bitmap? {
        return engine.renderThumbnail(pageIndex)
    }

    fun saveCopy(destinationUri: Uri, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val saved = engine.saveCopyToUri(destinationUri)
            onResult(saved)
        }
    }

    fun getShareableFile(): File? = engine.getShareableFile()

    fun getPrintableFile(): File? = engine.getPrintableFile()

    fun getEditableSessionInfo(): Triple<File, String, Int>? {
        val loaded = _uiState.value.documentState as? PdfDocumentState.Loaded ?: return null
        val file = engine.getPrintableFile() ?: engine.getShareableFile() ?: return null
        if (!file.exists()) return null
        return Triple(file, loaded.metadata.displayName, _uiState.value.currentPage)
    }

    fun suggestedCopyFileName(): String {
        val loaded = _uiState.value.documentState as? PdfDocumentState.Loaded
        val name = loaded?.metadata?.displayName ?: "document.pdf"
        val base = name.removeSuffix(".pdf").removeSuffix(".PDF")
        return "${base}_copy.pdf"
    }

    fun buildOcrLaunchRequest(): OcrPdfLaunchRequest? {
        val loaded = _uiState.value.documentState as? PdfDocumentState.Loaded ?: return null
        val renderFile = engine.getPrintableFile() ?: engine.getShareableFile() ?: return null
        if (!renderFile.exists()) return null

        val sourceUri = loaded.metadata.sourceUri
        val linkedName = if (sourceUri.authority == SafeFileShareHelper.getFileProviderAuthority(appContext)) {
            val candidate = sourceUri.lastPathSegment
            val docsDir = SafeFileShareHelper.getDocumentsDir(appContext)
            if (!candidate.isNullOrBlank() && File(docsDir, candidate).exists()) {
                candidate
            } else {
                null
            }
        } else {
            null
        }

        return OcrPdfLaunchRequest(
            pdfFile = renderFile,
            displayName = loaded.metadata.displayName,
            sourceUri = sourceUri,
            linkedFileName = linkedName,
        )
    }

    override fun onCleared() {
        super.onCleared()
        openJob?.cancel()
        searchJob?.cancel()
        engine.closeBlocking()
    }

    class Factory(private val appContext: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(PdfViewerViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return PdfViewerViewModel(appContext) as T
        }
    }
}
