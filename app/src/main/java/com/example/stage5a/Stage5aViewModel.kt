package com.example.stage5a

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.SafeFileShareHelper
import com.example.manage.ManageFailureReason
import com.example.manage.ManagePdfInspectionResult
import com.example.manage.ManagePdfSource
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

data class FormFillerUiState(
    val source: ManagePdfSource? = null,
    val fields: List<PdfFormFieldItem> = emptyList(),
    val hasInspected: Boolean = false,
    val flattenOnSave: Boolean = false,
    val outputFileName: String = "",
    val isImporting: Boolean = false,
    val isProcessing: Boolean = false,
    val progress: Stage5aProgress? = null,
    val savedResult: Stage5aSavedResult? = null,
)

data class RedactPdfUiState(
    val source: ManagePdfSource? = null,
    val currentPageIndex: Int = 0,
    val boxes: List<RedactionBox> = emptyList(),
    val searchQuery: String = "",
    val isSearching: Boolean = false,
    val searchMatches: List<RedactionSearchMatch> = emptyList(),
    val searchCompleted: Boolean = false,
    val searchHasNoTextLayer: Boolean = false,
    val outputFileName: String = "",
    val isImporting: Boolean = false,
    val isProcessing: Boolean = false,
    val progress: Stage5aProgress? = null,
    val savedResult: Stage5aSavedResult? = null,
)

data class BookmarksUiState(
    val source: ManagePdfSource? = null,
    val bookmarks: List<PdfBookmarkItem> = emptyList(),
    val hasInspected: Boolean = false,
    val previewPageIndex: Int? = null,
    val outputFileName: String = "",
    val isImporting: Boolean = false,
    val isProcessing: Boolean = false,
    val progress: Stage5aProgress? = null,
    val savedResult: Stage5aSavedResult? = null,
)

data class MetadataUiState(
    val source: ManagePdfSource? = null,
    val metadata: PdfMetadataInfo = PdfMetadataInfo(),
    val outputFileName: String = "",
    val isImporting: Boolean = false,
    val isProcessing: Boolean = false,
    val progress: Stage5aProgress? = null,
    val savedResult: Stage5aSavedResult? = null,
)

data class ComparePdfUiState(
    val firstSource: ManagePdfSource? = null,
    val secondSource: ManagePdfSource? = null,
    val isImportingFirst: Boolean = false,
    val isImportingSecond: Boolean = false,
    val isComparing: Boolean = false,
    val isExportingReport: Boolean = false,
    val progress: Stage5aProgress? = null,
    val summary: PdfCompareSummary? = null,
    val showChangedPagesOnly: Boolean = false,
    val outputFileName: String = "",
    val savedResult: Stage5aSavedResult? = null,
)

// ==================== VIEWMODEL ====================

class Stage5aViewModel(
    private val appContext: Context,
) : ViewModel() {

    private val manageEngine = PdfManageEngine(appContext)
    private val formMetaEngine = PdfFormAndMetadataEngine(appContext)
    private val redactionEngine = PdfRedactionEngine(appContext)
    private val compareEngine = PdfCompareEngine(appContext)

    private val _formFillerState = MutableStateFlow(FormFillerUiState())
    val formFillerState: StateFlow<FormFillerUiState> = _formFillerState.asStateFlow()

    private val _redactState = MutableStateFlow(RedactPdfUiState())
    val redactState: StateFlow<RedactPdfUiState> = _redactState.asStateFlow()

    private val _bookmarksState = MutableStateFlow(BookmarksUiState())
    val bookmarksState: StateFlow<BookmarksUiState> = _bookmarksState.asStateFlow()

    private val _metadataState = MutableStateFlow(MetadataUiState())
    val metadataState: StateFlow<MetadataUiState> = _metadataState.asStateFlow()

    private val _compareState = MutableStateFlow(ComparePdfUiState())
    val compareState: StateFlow<ComparePdfUiState> = _compareState.asStateFlow()

    private val _events = MutableStateFlow<Stage5aEvent?>(null)
    val events: StateFlow<Stage5aEvent?> = _events.asStateFlow()

    private var activeJob: Job? = null

    fun consumeEvent() {
        _events.value = null
    }

    fun cancelActiveJob() {
        activeJob?.cancel()
        activeJob = null
        _formFillerState.update { it.copy(isProcessing = false, progress = null) }
        _redactState.update { it.copy(isProcessing = false, isSearching = false, progress = null) }
        _bookmarksState.update { it.copy(isProcessing = false, progress = null) }
        _metadataState.update { it.copy(isProcessing = false, progress = null) }
        _compareState.update { it.copy(isComparing = false, isExportingReport = false, progress = null) }
        _events.value = Stage5aEvent.Cancelled
    }

    // ==================== 1. FORM FILLER ====================

    fun startFreshFormFiller(localFile: File?) {
        activeJob?.cancel()
        cleanupSource(_formFillerState.value.source)
        _formFillerState.value = FormFillerUiState()
        if (localFile != null) {
            setFormSourceLocal(localFile)
        }
    }

    fun setFormSourceUri(uri: Uri) {
        activeJob?.cancel()
        viewModelScope.launch {
            _formFillerState.update { it.copy(isImporting = true, hasInspected = false) }
            handleFormSourceInspection(manageEngine.inspectPdfFromUri(uri))
        }
    }

    fun setFormSourceLocal(file: File) {
        activeJob?.cancel()
        viewModelScope.launch {
            _formFillerState.update { it.copy(isImporting = true, hasInspected = false) }
            handleFormSourceInspection(manageEngine.inspectLocalFile(file))
        }
    }

    private suspend fun handleFormSourceInspection(res: ManagePdfInspectionResult) {
        when (res) {
            is ManagePdfInspectionResult.Success -> {
                cleanupSource(_formFillerState.value.source)
                val base = formMetaEngine.sanitizeBaseName(res.source.displayName)
                when (val fieldsOutcome = formMetaEngine.inspectFormFields(res.source.file)) {
                    is FormInspectionOutcome.Success -> {
                        _formFillerState.update {
                            it.copy(
                                source = res.source,
                                fields = fieldsOutcome.fields,
                                hasInspected = true,
                                outputFileName = "${base}_filled",
                                isImporting = false,
                            )
                        }
                    }
                    is FormInspectionOutcome.Failure -> {
                        cleanupSource(res.source)
                        _formFillerState.update { it.copy(isImporting = false) }
                        _events.value = Stage5aEvent.Error(fieldsOutcome.reason)
                    }
                }
            }
            is ManagePdfInspectionResult.PasswordProtected -> {
                deleteTempIfExternal(res.file)
                _formFillerState.update { it.copy(isImporting = false) }
                _events.value = Stage5aEvent.Error(Stage5aFailureReason.PASSWORD_PROTECTED)
            }
            is ManagePdfInspectionResult.Failure -> {
                _formFillerState.update { it.copy(isImporting = false) }
                _events.value = Stage5aEvent.Error(mapManageFailure(res.reason))
            }
        }
    }

    fun updateFormTextField(fqName: String, value: String) {
        _formFillerState.update { state ->
            state.copy(
                fields = state.fields.map { field ->
                    if (field.fullyQualifiedName == fqName) field.copy(textValue = value) else field
                },
            )
        }
    }

    fun updateFormCheckbox(fqName: String, checked: Boolean) {
        _formFillerState.update { state ->
            state.copy(
                fields = state.fields.map { field ->
                    if (field.fullyQualifiedName == fqName) field.copy(isChecked = checked) else field
                },
            )
        }
    }

    fun updateFormSelection(fqName: String, selectedOption: String) {
        _formFillerState.update { state ->
            state.copy(
                fields = state.fields.map { field ->
                    if (field.fullyQualifiedName == fqName) field.copy(selectedOption = selectedOption) else field
                },
            )
        }
    }

    fun setFormFlattenOnSave(flatten: Boolean) {
        _formFillerState.update { it.copy(flattenOnSave = flatten) }
    }

    fun updateFormOutputFileName(name: String) {
        _formFillerState.update { it.copy(outputFileName = name) }
    }

    fun saveFilledForm(
        buildSubtitleNote: (Int) -> String,
        onSavedToDocuments: () -> Unit,
    ) {
        val state = _formFillerState.value
        val source = state.source ?: return
        val outName = state.outputFileName.ifBlank {
            "${formMetaEngine.sanitizeBaseName(source.displayName)}_filled"
        }

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _formFillerState.update {
                it.copy(
                    isProcessing = true,
                    progress = Stage5aProgress(1, maxOf(1, state.fields.size)),
                )
            }
            try {
                when (
                    val outcome = formMetaEngine.saveFilledForm(
                        sourceFile = source.file,
                        fields = state.fields,
                        flattenForm = state.flattenOnSave,
                        outputBaseName = outName,
                        onProgress = { cur, tot ->
                            _formFillerState.update { it.copy(progress = Stage5aProgress(cur, tot)) }
                        },
                    )
                ) {
                    is FormSaveOutcome.Success -> {
                        val uri = SafeFileShareHelper.getContentUri(appContext, outcome.savedFile)
                        onSavedToDocuments()
                        _formFillerState.update {
                            it.copy(
                                isProcessing = false,
                                progress = null,
                                savedResult = Stage5aSavedResult(
                                    displayName = outcome.savedFile.name,
                                    savedFile = outcome.savedFile,
                                    viewerUri = uri,
                                    fileSizeBytes = outcome.savedFile.length(),
                                    subtitleNote = buildSubtitleNote(outcome.updatedCount),
                                ),
                            )
                        }
                    }
                    is FormSaveOutcome.Failure -> {
                        _formFillerState.update { it.copy(isProcessing = false, progress = null) }
                        _events.value = Stage5aEvent.Error(outcome.reason)
                    }
                }
            } catch (_: CancellationException) {
                _formFillerState.update { it.copy(isProcessing = false, progress = null) }
            }
        }
    }

    fun dismissFormSavedResult() {
        _formFillerState.update { it.copy(savedResult = null) }
    }

    fun updateFormSavedAfterRename(renamed: File) {
        val uri = SafeFileShareHelper.getContentUri(appContext, renamed)
        _formFillerState.update { state ->
            state.copy(
                savedResult = state.savedResult?.copy(
                    displayName = renamed.name,
                    savedFile = renamed,
                    viewerUri = uri,
                    fileSizeBytes = renamed.length(),
                ),
            )
        }
    }

    // ==================== 2. SECURE REDACTION ====================

    fun startFreshRedaction(localFile: File?) {
        activeJob?.cancel()
        cleanupSource(_redactState.value.source)
        _redactState.value = RedactPdfUiState()
        if (localFile != null) {
            setRedactSourceLocal(localFile)
        }
    }

    fun setRedactSourceUri(uri: Uri) {
        activeJob?.cancel()
        viewModelScope.launch {
            _redactState.update { it.copy(isImporting = true) }
            handleRedactInspection(manageEngine.inspectPdfFromUri(uri))
        }
    }

    fun setRedactSourceLocal(file: File) {
        activeJob?.cancel()
        viewModelScope.launch {
            _redactState.update { it.copy(isImporting = true) }
            handleRedactInspection(manageEngine.inspectLocalFile(file))
        }
    }

    private fun handleRedactInspection(res: ManagePdfInspectionResult) {
        when (res) {
            is ManagePdfInspectionResult.Success -> {
                cleanupSource(_redactState.value.source)
                val base = redactionEngine.sanitizeBaseName(res.source.displayName)
                _redactState.value = RedactPdfUiState(
                    source = res.source,
                    currentPageIndex = 0,
                    outputFileName = "${base}_redacted",
                    isImporting = false,
                )
            }
            is ManagePdfInspectionResult.PasswordProtected -> {
                deleteTempIfExternal(res.file)
                _redactState.update { it.copy(isImporting = false) }
                _events.value = Stage5aEvent.Error(Stage5aFailureReason.PASSWORD_PROTECTED)
            }
            is ManagePdfInspectionResult.Failure -> {
                _redactState.update { it.copy(isImporting = false) }
                _events.value = Stage5aEvent.Error(mapManageFailure(res.reason))
            }
        }
    }

    fun setRedactPage(pageIndex: Int) {
        val pageCount = _redactState.value.source?.pageCount ?: return
        val clamped = pageIndex.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        _redactState.update { it.copy(currentPageIndex = clamped) }
    }

    fun addRedactionBox(pageIndex: Int, rect: NormalizedRect, label: String? = null) {
        if (!rect.isValid()) return
        _redactState.update { state ->
            state.copy(
                boxes = state.boxes + RedactionBox(
                    pageIndex = pageIndex,
                    rect = rect,
                    sourceLabel = label,
                ),
            )
        }
    }

    fun removeRedactionBox(boxId: String) {
        _redactState.update { state ->
            state.copy(boxes = state.boxes.filterNot { it.id == boxId })
        }
    }

    fun undoLastRedactionOnCurrentPage() {
        _redactState.update { state ->
            val idx = state.boxes.indexOfLast { it.pageIndex == state.currentPageIndex }
            if (idx < 0) {
                state
            } else {
                val updated = state.boxes.toMutableList().apply { removeAt(idx) }
                state.copy(boxes = updated)
            }
        }
    }

    fun clearRedactionsOnCurrentPage() {
        _redactState.update { state ->
            state.copy(boxes = state.boxes.filterNot { it.pageIndex == state.currentPageIndex })
        }
    }

    fun clearAllRedactions() {
        _redactState.update { it.copy(boxes = emptyList()) }
    }

    fun updateRedactSearchQuery(query: String) {
        _redactState.update { it.copy(searchQuery = query) }
    }

    fun searchRedactText() {
        val state = _redactState.value
        val source = state.source ?: return
        val query = state.searchQuery.trim()
        if (query.isEmpty()) {
            _events.value = Stage5aEvent.Error(Stage5aFailureReason.EMPTY_INPUT)
            return
        }

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _redactState.update {
                it.copy(
                    isSearching = true,
                    searchCompleted = false,
                    searchMatches = emptyList(),
                    searchHasNoTextLayer = false,
                    progress = Stage5aProgress(1, maxOf(1, source.pageCount)),
                )
            }
            try {
                when (
                    val outcome = redactionEngine.searchTextToRedact(
                        sourceFile = source.file,
                        query = query,
                        onProgress = { cur, tot ->
                            _redactState.update { it.copy(progress = Stage5aProgress(cur, tot)) }
                        },
                    )
                ) {
                    is RedactionSearchOutcome.Success -> {
                        _redactState.update {
                            it.copy(
                                isSearching = false,
                                searchCompleted = true,
                                searchMatches = outcome.matches,
                                searchHasNoTextLayer = outcome.hasNoTextLayer,
                                progress = null,
                            )
                        }
                    }
                    is RedactionSearchOutcome.Failure -> {
                        _redactState.update { it.copy(isSearching = false, progress = null) }
                        _events.value = Stage5aEvent.Error(outcome.reason)
                    }
                }
            } catch (_: CancellationException) {
                _redactState.update { it.copy(isSearching = false, progress = null) }
            }
        }
    }

    fun addSearchMatchToRedactions(match: RedactionSearchMatch) {
        _redactState.update { state ->
            val alreadyExists = state.boxes.any {
                it.pageIndex == match.pageIndex &&
                    kotlin.math.abs(it.rect.left - match.rect.left) < 0.005f &&
                    kotlin.math.abs(it.rect.top - match.rect.top) < 0.005f &&
                    kotlin.math.abs(it.rect.right - match.rect.right) < 0.005f &&
                    kotlin.math.abs(it.rect.bottom - match.rect.bottom) < 0.005f
            }
            if (alreadyExists) {
                state.copy(currentPageIndex = match.pageIndex)
            } else {
                state.copy(
                    currentPageIndex = match.pageIndex,
                    boxes = state.boxes + RedactionBox(
                        pageIndex = match.pageIndex,
                        rect = match.rect,
                        sourceLabel = match.matchedText,
                    ),
                )
            }
        }
    }

    fun addAllSearchMatchesToRedactions() {
        val matches = _redactState.value.searchMatches
        if (matches.isEmpty()) return
        _redactState.update { state ->
            val mutable = state.boxes.toMutableList()
            matches.forEach { match ->
                val dup = mutable.any {
                    it.pageIndex == match.pageIndex &&
                        kotlin.math.abs(it.rect.left - match.rect.left) < 0.005f &&
                        kotlin.math.abs(it.rect.top - match.rect.top) < 0.005f &&
                        kotlin.math.abs(it.rect.right - match.rect.right) < 0.005f &&
                        kotlin.math.abs(it.rect.bottom - match.rect.bottom) < 0.005f
                }
                if (!dup) {
                    mutable.add(
                        RedactionBox(
                            pageIndex = match.pageIndex,
                            rect = match.rect,
                            sourceLabel = match.matchedText,
                        ),
                    )
                }
            }
            state.copy(
                boxes = mutable,
                currentPageIndex = matches.first().pageIndex,
            )
        }
    }

    fun updateRedactOutputFileName(name: String) {
        _redactState.update { it.copy(outputFileName = name) }
    }

    suspend fun renderRedactPage(pageIndex: Int): Bitmap? {
        val file = _redactState.value.source?.file ?: return null
        return redactionEngine.renderPageBitmap(file, pageIndex, targetWidthPx = 1080)
    }

    fun applyPermanentRedaction(
        buildSubtitleNote: (Int, Int) -> String,
        onSavedToDocuments: () -> Unit,
    ) {
        val state = _redactState.value
        val source = state.source ?: return
        if (state.boxes.isEmpty()) {
            _events.value = Stage5aEvent.Error(Stage5aFailureReason.NO_REDACTIONS)
            return
        }
        val outName = state.outputFileName.ifBlank {
            "${redactionEngine.sanitizeBaseName(source.displayName)}_redacted"
        }

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _redactState.update {
                it.copy(
                    isProcessing = true,
                    progress = Stage5aProgress(1, maxOf(1, source.pageCount)),
                )
            }
            try {
                when (
                    val outcome = redactionEngine.applyPermanentRedaction(
                        sourceFile = source.file,
                        boxes = state.boxes,
                        outputBaseName = outName,
                        onProgress = { cur, tot ->
                            _redactState.update { it.copy(progress = Stage5aProgress(cur, tot)) }
                        },
                    )
                ) {
                    is RedactionSaveOutcome.Success -> {
                        val uri = SafeFileShareHelper.getContentUri(appContext, outcome.savedFile)
                        onSavedToDocuments()
                        _redactState.update {
                            it.copy(
                                isProcessing = false,
                                progress = null,
                                savedResult = Stage5aSavedResult(
                                    displayName = outcome.savedFile.name,
                                    savedFile = outcome.savedFile,
                                    viewerUri = uri,
                                    fileSizeBytes = outcome.savedFile.length(),
                                    subtitleNote = buildSubtitleNote(
                                        outcome.redactedPageCount,
                                        outcome.totalBoxesCount,
                                    ),
                                ),
                            )
                        }
                    }
                    is RedactionSaveOutcome.Failure -> {
                        _redactState.update { it.copy(isProcessing = false, progress = null) }
                        _events.value = Stage5aEvent.Error(outcome.reason)
                    }
                }
            } catch (_: CancellationException) {
                _redactState.update { it.copy(isProcessing = false, progress = null) }
            }
        }
    }

    fun dismissRedactSavedResult() {
        _redactState.update { it.copy(savedResult = null) }
    }

    fun updateRedactSavedAfterRename(renamed: File) {
        val uri = SafeFileShareHelper.getContentUri(appContext, renamed)
        _redactState.update { state ->
            state.copy(
                savedResult = state.savedResult?.copy(
                    displayName = renamed.name,
                    savedFile = renamed,
                    viewerUri = uri,
                    fileSizeBytes = renamed.length(),
                ),
            )
        }
    }

    // ==================== 3. BOOKMARKS & TOC ====================

    fun startFreshBookmarks(localFile: File?) {
        activeJob?.cancel()
        cleanupSource(_bookmarksState.value.source)
        _bookmarksState.value = BookmarksUiState()
        if (localFile != null) {
            setBookmarksSourceLocal(localFile)
        }
    }

    fun setBookmarksSourceUri(uri: Uri) {
        activeJob?.cancel()
        viewModelScope.launch {
            _bookmarksState.update { it.copy(isImporting = true, hasInspected = false) }
            handleBookmarksInspection(manageEngine.inspectPdfFromUri(uri))
        }
    }

    fun setBookmarksSourceLocal(file: File) {
        activeJob?.cancel()
        viewModelScope.launch {
            _bookmarksState.update { it.copy(isImporting = true, hasInspected = false) }
            handleBookmarksInspection(manageEngine.inspectLocalFile(file))
        }
    }

    private suspend fun handleBookmarksInspection(res: ManagePdfInspectionResult) {
        when (res) {
            is ManagePdfInspectionResult.Success -> {
                cleanupSource(_bookmarksState.value.source)
                val base = formMetaEngine.sanitizeBaseName(res.source.displayName)
                when (val outcome = formMetaEngine.inspectBookmarks(res.source.file)) {
                    is BookmarksInspectionOutcome.Success -> {
                        _bookmarksState.value = BookmarksUiState(
                            source = res.source,
                            bookmarks = outcome.bookmarks,
                            hasInspected = true,
                            outputFileName = "${base}_bookmarks",
                            isImporting = false,
                        )
                    }
                    is BookmarksInspectionOutcome.Failure -> {
                        cleanupSource(res.source)
                        _bookmarksState.update { it.copy(isImporting = false) }
                        _events.value = Stage5aEvent.Error(outcome.reason)
                    }
                }
            }
            is ManagePdfInspectionResult.PasswordProtected -> {
                deleteTempIfExternal(res.file)
                _bookmarksState.update { it.copy(isImporting = false) }
                _events.value = Stage5aEvent.Error(Stage5aFailureReason.PASSWORD_PROTECTED)
            }
            is ManagePdfInspectionResult.Failure -> {
                _bookmarksState.update { it.copy(isImporting = false) }
                _events.value = Stage5aEvent.Error(mapManageFailure(res.reason))
            }
        }
    }

    fun addBookmark(title: String, pageOneBased: Int, level: Int) {
        val pageCount = _bookmarksState.value.source?.pageCount ?: return
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        val clampedIdx = (pageOneBased - 1).coerceIn(0, maxOf(0, pageCount - 1))
        _bookmarksState.update { state ->
            state.copy(
                bookmarks = state.bookmarks + PdfBookmarkItem(
                    title = cleanTitle,
                    pageIndex = clampedIdx,
                    level = level.coerceIn(0, 1),
                ),
            )
        }
    }

    fun updateBookmark(id: String, newTitle: String, pageOneBased: Int, level: Int) {
        val pageCount = _bookmarksState.value.source?.pageCount ?: return
        val cleanTitle = newTitle.trim()
        if (cleanTitle.isEmpty()) return
        val clampedIdx = (pageOneBased - 1).coerceIn(0, maxOf(0, pageCount - 1))
        _bookmarksState.update { state ->
            state.copy(
                bookmarks = state.bookmarks.map { item ->
                    if (item.id == id) {
                        item.copy(
                            title = cleanTitle,
                            pageIndex = clampedIdx,
                            level = level.coerceIn(0, 1),
                        )
                    } else {
                        item
                    }
                },
            )
        }
    }

    fun deleteBookmark(id: String) {
        _bookmarksState.update { state ->
            state.copy(bookmarks = state.bookmarks.filterNot { it.id == id })
        }
    }

    fun moveBookmark(index: Int, delta: Int) {
        _bookmarksState.update { state ->
            val target = index + delta
            if (index !in state.bookmarks.indices || target !in state.bookmarks.indices) {
                state
            } else {
                val mutable = state.bookmarks.toMutableList()
                val item = mutable.removeAt(index)
                mutable.add(target, item)
                state.copy(bookmarks = mutable)
            }
        }
    }

    fun setBookmarkPreviewPage(pageIndex: Int?) {
        _bookmarksState.update { it.copy(previewPageIndex = pageIndex) }
    }

    suspend fun renderBookmarkPreviewPage(pageIndex: Int): Bitmap? {
        val file = _bookmarksState.value.source?.file ?: return null
        return redactionEngine.renderPageBitmap(file, pageIndex, targetWidthPx = 960)
    }

    fun updateBookmarksOutputFileName(name: String) {
        _bookmarksState.update { it.copy(outputFileName = name) }
    }

    fun saveBookmarks(
        buildSubtitleNote: (Int) -> String,
        onSavedToDocuments: () -> Unit,
    ) {
        val state = _bookmarksState.value
        val source = state.source ?: return
        val outName = state.outputFileName.ifBlank {
            "${formMetaEngine.sanitizeBaseName(source.displayName)}_bookmarks"
        }

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _bookmarksState.update {
                it.copy(
                    isProcessing = true,
                    progress = Stage5aProgress(1, maxOf(1, state.bookmarks.size + 1)),
                )
            }
            try {
                when (
                    val outcome = formMetaEngine.saveBookmarks(
                        sourceFile = source.file,
                        bookmarks = state.bookmarks,
                        outputBaseName = outName,
                        onProgress = { cur, tot ->
                            _bookmarksState.update { it.copy(progress = Stage5aProgress(cur, tot)) }
                        },
                    )
                ) {
                    is BookmarksSaveOutcome.Success -> {
                        val uri = SafeFileShareHelper.getContentUri(appContext, outcome.savedFile)
                        onSavedToDocuments()
                        _bookmarksState.update {
                            it.copy(
                                isProcessing = false,
                                progress = null,
                                savedResult = Stage5aSavedResult(
                                    displayName = outcome.savedFile.name,
                                    savedFile = outcome.savedFile,
                                    viewerUri = uri,
                                    fileSizeBytes = outcome.savedFile.length(),
                                    subtitleNote = buildSubtitleNote(outcome.bookmarkCount),
                                ),
                            )
                        }
                    }
                    is BookmarksSaveOutcome.Failure -> {
                        _bookmarksState.update { it.copy(isProcessing = false, progress = null) }
                        _events.value = Stage5aEvent.Error(outcome.reason)
                    }
                }
            } catch (_: CancellationException) {
                _bookmarksState.update { it.copy(isProcessing = false, progress = null) }
            }
        }
    }

    fun dismissBookmarksSavedResult() {
        _bookmarksState.update { it.copy(savedResult = null) }
    }

    fun updateBookmarksSavedAfterRename(renamed: File) {
        val uri = SafeFileShareHelper.getContentUri(appContext, renamed)
        _bookmarksState.update { state ->
            state.copy(
                savedResult = state.savedResult?.copy(
                    displayName = renamed.name,
                    savedFile = renamed,
                    viewerUri = uri,
                    fileSizeBytes = renamed.length(),
                ),
            )
        }
    }

    // ==================== 4. METADATA EDITOR ====================

    fun startFreshMetadata(localFile: File?) {
        activeJob?.cancel()
        cleanupSource(_metadataState.value.source)
        _metadataState.value = MetadataUiState()
        if (localFile != null) {
            setMetadataSourceLocal(localFile)
        }
    }

    fun setMetadataSourceUri(uri: Uri) {
        activeJob?.cancel()
        viewModelScope.launch {
            _metadataState.update { it.copy(isImporting = true) }
            handleMetadataInspection(manageEngine.inspectPdfFromUri(uri))
        }
    }

    fun setMetadataSourceLocal(file: File) {
        activeJob?.cancel()
        viewModelScope.launch {
            _metadataState.update { it.copy(isImporting = true) }
            handleMetadataInspection(manageEngine.inspectLocalFile(file))
        }
    }

    private suspend fun handleMetadataInspection(res: ManagePdfInspectionResult) {
        when (res) {
            is ManagePdfInspectionResult.Success -> {
                cleanupSource(_metadataState.value.source)
                val base = formMetaEngine.sanitizeBaseName(res.source.displayName)
                when (val metaOutcome = formMetaEngine.inspectMetadata(res.source.file)) {
                    is MetadataInspectionOutcome.Success -> {
                        _metadataState.value = MetadataUiState(
                            source = res.source,
                            metadata = metaOutcome.metadata,
                            outputFileName = "${base}_metadata",
                            isImporting = false,
                        )
                    }
                    is MetadataInspectionOutcome.Failure -> {
                        cleanupSource(res.source)
                        _metadataState.update { it.copy(isImporting = false) }
                        _events.value = Stage5aEvent.Error(metaOutcome.reason)
                    }
                }
            }
            is ManagePdfInspectionResult.PasswordProtected -> {
                deleteTempIfExternal(res.file)
                _metadataState.update { it.copy(isImporting = false) }
                _events.value = Stage5aEvent.Error(Stage5aFailureReason.PASSWORD_PROTECTED)
            }
            is ManagePdfInspectionResult.Failure -> {
                _metadataState.update { it.copy(isImporting = false) }
                _events.value = Stage5aEvent.Error(mapManageFailure(res.reason))
            }
        }
    }

    fun updateMetadata(transform: (PdfMetadataInfo) -> PdfMetadataInfo) {
        _metadataState.update { it.copy(metadata = transform(it.metadata)) }
    }

    fun clearEditableMetadata() {
        _metadataState.update { state ->
            state.copy(
                metadata = state.metadata.copy(
                    title = "",
                    author = "",
                    subject = "",
                    keywords = "",
                ),
            )
        }
    }

    fun updateMetadataOutputFileName(name: String) {
        _metadataState.update { it.copy(outputFileName = name) }
    }

    fun saveMetadata(
        subtitleNote: String,
        onSavedToDocuments: () -> Unit,
    ) {
        val state = _metadataState.value
        val source = state.source ?: return
        val outName = state.outputFileName.ifBlank {
            "${formMetaEngine.sanitizeBaseName(source.displayName)}_metadata"
        }

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _metadataState.update {
                it.copy(
                    isProcessing = true,
                    progress = Stage5aProgress(1, 2),
                )
            }
            try {
                when (
                    val outcome = formMetaEngine.saveMetadata(
                        sourceFile = source.file,
                        metadata = state.metadata,
                        outputBaseName = outName,
                        onProgress = { cur, tot ->
                            _metadataState.update { it.copy(progress = Stage5aProgress(cur, tot)) }
                        },
                    )
                ) {
                    is MetadataSaveOutcome.Success -> {
                        val uri = SafeFileShareHelper.getContentUri(appContext, outcome.savedFile)
                        onSavedToDocuments()
                        _metadataState.update {
                            it.copy(
                                isProcessing = false,
                                progress = null,
                                savedResult = Stage5aSavedResult(
                                    displayName = outcome.savedFile.name,
                                    savedFile = outcome.savedFile,
                                    viewerUri = uri,
                                    fileSizeBytes = outcome.savedFile.length(),
                                    subtitleNote = subtitleNote,
                                ),
                            )
                        }
                    }
                    is MetadataSaveOutcome.Failure -> {
                        _metadataState.update { it.copy(isProcessing = false, progress = null) }
                        _events.value = Stage5aEvent.Error(outcome.reason)
                    }
                }
            } catch (_: CancellationException) {
                _metadataState.update { it.copy(isProcessing = false, progress = null) }
            }
        }
    }

    fun dismissMetadataSavedResult() {
        _metadataState.update { it.copy(savedResult = null) }
    }

    fun updateMetadataSavedAfterRename(renamed: File) {
        val uri = SafeFileShareHelper.getContentUri(appContext, renamed)
        _metadataState.update { state ->
            state.copy(
                savedResult = state.savedResult?.copy(
                    displayName = renamed.name,
                    savedFile = renamed,
                    viewerUri = uri,
                    fileSizeBytes = renamed.length(),
                ),
            )
        }
    }

    // ==================== 5. COMPARE PDF ====================

    fun startFreshCompare(preselectedFirstFile: File?) {
        activeJob?.cancel()
        cleanupSource(_compareState.value.firstSource)
        cleanupSource(_compareState.value.secondSource)
        _compareState.value = ComparePdfUiState()
        if (preselectedFirstFile != null) {
            setCompareFirstLocal(preselectedFirstFile)
        }
    }

    fun setCompareFirstUri(uri: Uri) {
        viewModelScope.launch {
            _compareState.update { it.copy(isImportingFirst = true, summary = null) }
            handleCompareInspection(isFirst = true, res = manageEngine.inspectPdfFromUri(uri))
        }
    }

    fun setCompareFirstLocal(file: File) {
        viewModelScope.launch {
            _compareState.update { it.copy(isImportingFirst = true, summary = null) }
            handleCompareInspection(isFirst = true, res = manageEngine.inspectLocalFile(file))
        }
    }

    fun setCompareSecondUri(uri: Uri) {
        viewModelScope.launch {
            _compareState.update { it.copy(isImportingSecond = true, summary = null) }
            handleCompareInspection(isFirst = false, res = manageEngine.inspectPdfFromUri(uri))
        }
    }

    fun setCompareSecondLocal(file: File) {
        viewModelScope.launch {
            _compareState.update { it.copy(isImportingSecond = true, summary = null) }
            handleCompareInspection(isFirst = false, res = manageEngine.inspectLocalFile(file))
        }
    }

    private fun handleCompareInspection(isFirst: Boolean, res: ManagePdfInspectionResult) {
        when (res) {
            is ManagePdfInspectionResult.Success -> {
                if (isFirst) {
                    cleanupSource(_compareState.value.firstSource)
                    _compareState.update { state ->
                        val baseA = formMetaEngine.sanitizeBaseName(res.source.displayName)
                        state.copy(
                            firstSource = res.source,
                            isImportingFirst = false,
                            summary = null,
                            outputFileName = state.outputFileName.ifBlank { "${baseA}_comparison" },
                        )
                    }
                } else {
                    cleanupSource(_compareState.value.secondSource)
                    _compareState.update { state ->
                        val baseA = state.firstSource?.let { formMetaEngine.sanitizeBaseName(it.displayName) }
                            ?: formMetaEngine.sanitizeBaseName(res.source.displayName)
                        state.copy(
                            secondSource = res.source,
                            isImportingSecond = false,
                            summary = null,
                            outputFileName = state.outputFileName.ifBlank { "${baseA}_comparison" },
                        )
                    }
                }
            }
            is ManagePdfInspectionResult.PasswordProtected -> {
                deleteTempIfExternal(res.file)
                _compareState.update {
                    if (isFirst) it.copy(isImportingFirst = false) else it.copy(isImportingSecond = false)
                }
                _events.value = Stage5aEvent.Error(Stage5aFailureReason.PASSWORD_PROTECTED)
            }
            is ManagePdfInspectionResult.Failure -> {
                _compareState.update {
                    if (isFirst) it.copy(isImportingFirst = false) else it.copy(isImportingSecond = false)
                }
                _events.value = Stage5aEvent.Error(mapManageFailure(res.reason))
            }
        }
    }

    fun swapCompareSources() {
        _compareState.update { state ->
            state.copy(
                firstSource = state.secondSource,
                secondSource = state.firstSource,
                summary = null,
            )
        }
    }

    fun toggleCompareChangedOnly() {
        _compareState.update { it.copy(showChangedPagesOnly = !it.showChangedPagesOnly) }
    }

    fun updateCompareOutputFileName(name: String) {
        _compareState.update { it.copy(outputFileName = name) }
    }

    fun runComparison() {
        val state = _compareState.value
        val first = state.firstSource ?: return
        val second = state.secondSource ?: return

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _compareState.update {
                it.copy(
                    isComparing = true,
                    summary = null,
                    progress = Stage5aProgress(1, maxOf(1, first.pageCount + second.pageCount)),
                )
            }
            try {
                when (
                    val outcome = compareEngine.comparePdfs(
                        firstFile = first.file,
                        firstName = first.displayName,
                        secondFile = second.file,
                        secondName = second.displayName,
                        onProgress = { cur, tot ->
                            _compareState.update { it.copy(progress = Stage5aProgress(cur, tot)) }
                        },
                    )
                ) {
                    is ComparePdfOutcome.Success -> {
                        _compareState.update {
                            it.copy(
                                isComparing = false,
                                progress = null,
                                summary = outcome.summary,
                            )
                        }
                    }
                    is ComparePdfOutcome.Failure -> {
                        _compareState.update { it.copy(isComparing = false, progress = null) }
                        _events.value = Stage5aEvent.Error(outcome.reason)
                    }
                }
            } catch (_: CancellationException) {
                _compareState.update { it.copy(isComparing = false, progress = null) }
            }
        }
    }

    fun exportCompareReportPdf(
        labels: CompareReportLabels,
        subtitleNote: String,
        onSavedToDocuments: () -> Unit,
    ) {
        val state = _compareState.value
        val summary = state.summary ?: return
        val outName = state.outputFileName.ifBlank {
            "${formMetaEngine.sanitizeBaseName(summary.firstName)}_comparison"
        }

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _compareState.update {
                it.copy(
                    isExportingReport = true,
                    progress = Stage5aProgress(1, maxOf(1, summary.pages.size)),
                )
            }
            try {
                when (
                    val outcome = compareEngine.exportComparisonReportPdf(
                        summary = summary,
                        outputBaseName = outName,
                        labels = labels,
                        onProgress = { cur, tot ->
                            _compareState.update { it.copy(progress = Stage5aProgress(cur, tot)) }
                        },
                    )
                ) {
                    is CompareReportSaveOutcome.Success -> {
                        val uri = SafeFileShareHelper.getContentUri(appContext, outcome.savedFile)
                        onSavedToDocuments()
                        _compareState.update {
                            it.copy(
                                isExportingReport = false,
                                progress = null,
                                savedResult = Stage5aSavedResult(
                                    displayName = outcome.savedFile.name,
                                    savedFile = outcome.savedFile,
                                    viewerUri = uri,
                                    fileSizeBytes = outcome.savedFile.length(),
                                    subtitleNote = subtitleNote,
                                ),
                            )
                        }
                    }
                    is CompareReportSaveOutcome.Failure -> {
                        _compareState.update { it.copy(isExportingReport = false, progress = null) }
                        _events.value = Stage5aEvent.Error(outcome.reason)
                    }
                }
            } catch (_: CancellationException) {
                _compareState.update { it.copy(isExportingReport = false, progress = null) }
            }
        }
    }

    fun dismissCompareSavedResult() {
        _compareState.update { it.copy(savedResult = null) }
    }

    fun updateCompareSavedAfterRename(renamed: File) {
        val uri = SafeFileShareHelper.getContentUri(appContext, renamed)
        _compareState.update { state ->
            state.copy(
                savedResult = state.savedResult?.copy(
                    displayName = renamed.name,
                    savedFile = renamed,
                    viewerUri = uri,
                    fileSizeBytes = renamed.length(),
                ),
            )
        }
    }

    // ==================== HELPERS ====================

    private fun cleanupSource(source: ManagePdfSource?) {
        if (source != null && !source.isFromMyDocuments) {
            manageEngine.deleteTempFiles(listOf(source.file))
        }
    }

    private fun deleteTempIfExternal(file: File) {
        manageEngine.deleteTempFiles(listOf(file))
    }

    private fun mapManageFailure(reason: ManageFailureReason): Stage5aFailureReason {
        return when (reason) {
            ManageFailureReason.CORRUPTED_FILE,
            ManageFailureReason.INVALID_PAGE_RANGE,
            -> Stage5aFailureReason.CORRUPTED_FILE
            ManageFailureReason.PASSWORD_PROTECTED,
            ManageFailureReason.ALREADY_PASSWORD_PROTECTED,
            ManageFailureReason.NOT_PASSWORD_PROTECTED,
            ManageFailureReason.WRONG_PASSWORD,
            -> Stage5aFailureReason.PASSWORD_PROTECTED
            ManageFailureReason.LOW_STORAGE -> Stage5aFailureReason.LOW_STORAGE
            ManageFailureReason.EMPTY_RESULT -> Stage5aFailureReason.EMPTY_INPUT
            ManageFailureReason.SAVE_FAILED -> Stage5aFailureReason.SAVE_FAILED
            ManageFailureReason.READ_FAILED -> Stage5aFailureReason.READ_FAILED
        }
    }

    override fun onCleared() {
        activeJob?.cancel()
        cleanupSource(_formFillerState.value.source)
        cleanupSource(_redactState.value.source)
        cleanupSource(_bookmarksState.value.source)
        cleanupSource(_metadataState.value.source)
        cleanupSource(_compareState.value.firstSource)
        cleanupSource(_compareState.value.secondSource)
        super.onCleared()
    }

    class Factory(
        private val appContext: Context,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return Stage5aViewModel(appContext = appContext) as T
        }
    }
}
