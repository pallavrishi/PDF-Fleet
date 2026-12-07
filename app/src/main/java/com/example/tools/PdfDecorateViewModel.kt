package com.example.tools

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

data class WatermarkUiState(
    val source: ManagePdfSource? = null,
    val config: WatermarkConfig = WatermarkConfig(),
    val outputFileName: String = "",
    val isImporting: Boolean = false,
    val isProcessing: Boolean = false,
    val progress: Stage3cProgress? = null,
    val savedResult: Stage3cSavedResult? = null,
)

data class PageNumbersUiState(
    val source: ManagePdfSource? = null,
    val config: PageNumberConfig = PageNumberConfig(),
    val outputFileName: String = "",
    val isImporting: Boolean = false,
    val isProcessing: Boolean = false,
    val progress: Stage3cProgress? = null,
    val savedResult: Stage3cSavedResult? = null,
)

data class HeaderFooterUiState(
    val source: ManagePdfSource? = null,
    val config: HeaderFooterConfig = HeaderFooterConfig(),
    val outputFileName: String = "",
    val isImporting: Boolean = false,
    val isProcessing: Boolean = false,
    val progress: Stage3cProgress? = null,
    val savedResult: Stage3cSavedResult? = null,
)

class PdfDecorateViewModel(
    private val appContext: Context,
) : ViewModel() {

    private val manageEngine = PdfManageEngine(appContext)
    private val stampEngine = PdfStampEngine(appContext)

    private val _watermarkState = MutableStateFlow(WatermarkUiState())
    val watermarkState: StateFlow<WatermarkUiState> = _watermarkState.asStateFlow()

    private val _pageNumbersState = MutableStateFlow(PageNumbersUiState())
    val pageNumbersState: StateFlow<PageNumbersUiState> = _pageNumbersState.asStateFlow()

    private val _headerFooterState = MutableStateFlow(HeaderFooterUiState())
    val headerFooterState: StateFlow<HeaderFooterUiState> = _headerFooterState.asStateFlow()

    private val _events = MutableStateFlow<Stage3cEvent?>(null)
    val events: StateFlow<Stage3cEvent?> = _events.asStateFlow()

    private var activeJob: Job? = null

    fun consumeEvent() {
        _events.value = null
    }

    // ==================== WATERMARK ====================

    fun startFreshWatermark(localFile: File?) {
        activeJob?.cancel()
        cleanupSource(_watermarkState.value.source)
        _watermarkState.value = WatermarkUiState()
        if (localFile != null) {
            setWatermarkSourceLocal(localFile)
        }
    }

    fun setWatermarkSourceUri(uri: Uri) {
        activeJob?.cancel()
        viewModelScope.launch {
            _watermarkState.update { it.copy(isImporting = true) }
            handleWatermarkInspection(manageEngine.inspectPdfFromUri(uri))
        }
    }

    fun setWatermarkSourceLocal(file: File) {
        activeJob?.cancel()
        viewModelScope.launch {
            _watermarkState.update { it.copy(isImporting = true) }
            handleWatermarkInspection(manageEngine.inspectLocalFile(file))
        }
    }

    private fun handleWatermarkInspection(res: ManagePdfInspectionResult) {
        when (res) {
            is ManagePdfInspectionResult.Success -> {
                cleanupSource(_watermarkState.value.source)
                val base = stampEngine.sanitizeBaseName(res.source.displayName)
                val allSet = (0 until res.source.pageCount).toSet()
                _watermarkState.update { state ->
                    state.copy(
                        source = res.source,
                        outputFileName = "${base}_watermarked",
                        config = state.config.copy(
                            applyToAllPages = true,
                            selectedPageIndices = allSet,
                        ),
                        isImporting = false,
                    )
                }
            }
            is ManagePdfInspectionResult.PasswordProtected -> {
                deleteTempIfExternal(res.file)
                _watermarkState.update { it.copy(isImporting = false) }
                _events.value = Stage3cEvent.Error(Stage3cFailureReason.PASSWORD_PROTECTED)
            }
            is ManagePdfInspectionResult.Failure -> {
                _watermarkState.update { it.copy(isImporting = false) }
                _events.value = Stage3cEvent.Error(mapManageFailure(res.reason))
            }
        }
    }

    fun updateWatermarkConfig(transform: (WatermarkConfig) -> WatermarkConfig) {
        _watermarkState.update { it.copy(config = transform(it.config)) }
    }

    fun toggleWatermarkPage(index: Int) {
        _watermarkState.update { state ->
            val current = state.config.selectedPageIndices.toMutableSet()
            if (current.contains(index)) current.remove(index) else current.add(index)
            state.copy(config = state.config.copy(selectedPageIndices = current))
        }
    }

    fun selectAllWatermarkPages() {
        val count = _watermarkState.value.source?.pageCount ?: 0
        _watermarkState.update {
            it.copy(config = it.config.copy(selectedPageIndices = (0 until count).toSet()))
        }
    }

    fun clearWatermarkPages() {
        _watermarkState.update {
            it.copy(config = it.config.copy(selectedPageIndices = emptySet()))
        }
    }

    fun updateWatermarkFileName(name: String) {
        _watermarkState.update { it.copy(outputFileName = name) }
    }

    suspend fun renderWatermarkPageThumbnail(pageIndex: Int): Bitmap? {
        val file = _watermarkState.value.source?.file ?: return null
        return manageEngine.renderPageThumbnail(file, pageIndex, targetWidthPx = 220)
    }

    fun executeWatermark(
        buildSubtitleNote: (Int) -> String,
        onSavedToDocuments: () -> Unit,
    ) {
        val state = _watermarkState.value
        val source = state.source ?: return
        val outName = state.outputFileName.ifBlank {
            "${stampEngine.sanitizeBaseName(source.displayName)}_watermarked"
        }

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _watermarkState.update {
                it.copy(
                    isProcessing = true,
                    progress = Stage3cProgress(1, source.pageCount.coerceAtLeast(1)),
                )
            }
            try {
                when (
                    val outcome = stampEngine.applyWatermark(
                        sourceFile = source.file,
                        config = state.config,
                        outputBaseName = outName,
                        onProgress = { cur, tot ->
                            _watermarkState.update { it.copy(progress = Stage3cProgress(cur, tot)) }
                        },
                    )
                ) {
                    is PdfStampOutcome.Success -> {
                        val uri = SafeFileShareHelper.getContentUri(appContext, outcome.savedFile)
                        onSavedToDocuments()
                        _watermarkState.update {
                            it.copy(
                                isProcessing = false,
                                progress = null,
                                savedResult = Stage3cSavedResult(
                                    displayName = outcome.savedFile.name,
                                    fileSizeBytes = outcome.savedFile.length(),
                                    viewerUri = uri,
                                    shareFiles = listOf(outcome.savedFile),
                                    mimeType = "application/pdf",
                                    isPdf = true,
                                    createdCount = 1,
                                    subtitleNote = buildSubtitleNote(outcome.affectedPages),
                                ),
                            )
                        }
                    }
                    is PdfStampOutcome.Failure -> {
                        _watermarkState.update { it.copy(isProcessing = false, progress = null) }
                        _events.value = Stage3cEvent.Error(outcome.reason)
                    }
                }
            } catch (_: CancellationException) {
                _watermarkState.update { it.copy(isProcessing = false, progress = null) }
                _events.value = Stage3cEvent.Cancelled
            }
        }
    }

    fun dismissWatermarkSaved() {
        _watermarkState.update { it.copy(savedResult = null) }
    }

    fun updateWatermarkSavedFile(newFile: File) {
        val uri = runCatching { SafeFileShareHelper.getContentUri(appContext, newFile) }.getOrNull()
        _watermarkState.update { state ->
            val current = state.savedResult ?: return@update state
            state.copy(
                savedResult = current.copy(
                    displayName = newFile.name,
                    fileSizeBytes = newFile.length(),
                    viewerUri = uri ?: current.viewerUri,
                    shareFiles = listOf(newFile),
                ),
            )
        }
    }

    // ==================== PAGE NUMBERS ====================

    fun startFreshPageNumbers(localFile: File?) {
        activeJob?.cancel()
        cleanupSource(_pageNumbersState.value.source)
        _pageNumbersState.value = PageNumbersUiState()
        if (localFile != null) {
            setPageNumbersSourceLocal(localFile)
        }
    }

    fun setPageNumbersSourceUri(uri: Uri) {
        activeJob?.cancel()
        viewModelScope.launch {
            _pageNumbersState.update { it.copy(isImporting = true) }
            handlePageNumbersInspection(manageEngine.inspectPdfFromUri(uri))
        }
    }

    fun setPageNumbersSourceLocal(file: File) {
        activeJob?.cancel()
        viewModelScope.launch {
            _pageNumbersState.update { it.copy(isImporting = true) }
            handlePageNumbersInspection(manageEngine.inspectLocalFile(file))
        }
    }

    private fun handlePageNumbersInspection(res: ManagePdfInspectionResult) {
        when (res) {
            is ManagePdfInspectionResult.Success -> {
                cleanupSource(_pageNumbersState.value.source)
                val base = stampEngine.sanitizeBaseName(res.source.displayName)
                _pageNumbersState.update {
                    it.copy(
                        source = res.source,
                        outputFileName = "${base}_numbered",
                        isImporting = false,
                    )
                }
            }
            is ManagePdfInspectionResult.PasswordProtected -> {
                deleteTempIfExternal(res.file)
                _pageNumbersState.update { it.copy(isImporting = false) }
                _events.value = Stage3cEvent.Error(Stage3cFailureReason.PASSWORD_PROTECTED)
            }
            is ManagePdfInspectionResult.Failure -> {
                _pageNumbersState.update { it.copy(isImporting = false) }
                _events.value = Stage3cEvent.Error(mapManageFailure(res.reason))
            }
        }
    }

    fun updatePageNumberConfig(transform: (PageNumberConfig) -> PageNumberConfig) {
        _pageNumbersState.update { it.copy(config = transform(it.config)) }
    }

    fun updatePageNumbersFileName(name: String) {
        _pageNumbersState.update { it.copy(outputFileName = name) }
    }

    fun executePageNumbers(
        pageWord: String,
        ofWord: String,
        buildSubtitleNote: (Int) -> String,
        onSavedToDocuments: () -> Unit,
    ) {
        val state = _pageNumbersState.value
        val source = state.source ?: return
        val outName = state.outputFileName.ifBlank {
            "${stampEngine.sanitizeBaseName(source.displayName)}_numbered"
        }

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _pageNumbersState.update {
                it.copy(
                    isProcessing = true,
                    progress = Stage3cProgress(1, source.pageCount.coerceAtLeast(1)),
                )
            }
            try {
                when (
                    val outcome = stampEngine.applyPageNumbers(
                        sourceFile = source.file,
                        config = state.config,
                        pageWord = pageWord,
                        ofWord = ofWord,
                        outputBaseName = outName,
                        onProgress = { cur, tot ->
                            _pageNumbersState.update { it.copy(progress = Stage3cProgress(cur, tot)) }
                        },
                    )
                ) {
                    is PdfStampOutcome.Success -> {
                        val uri = SafeFileShareHelper.getContentUri(appContext, outcome.savedFile)
                        onSavedToDocuments()
                        _pageNumbersState.update {
                            it.copy(
                                isProcessing = false,
                                progress = null,
                                savedResult = Stage3cSavedResult(
                                    displayName = outcome.savedFile.name,
                                    fileSizeBytes = outcome.savedFile.length(),
                                    viewerUri = uri,
                                    shareFiles = listOf(outcome.savedFile),
                                    mimeType = "application/pdf",
                                    isPdf = true,
                                    createdCount = 1,
                                    subtitleNote = buildSubtitleNote(outcome.affectedPages),
                                ),
                            )
                        }
                    }
                    is PdfStampOutcome.Failure -> {
                        _pageNumbersState.update { it.copy(isProcessing = false, progress = null) }
                        _events.value = Stage3cEvent.Error(outcome.reason)
                    }
                }
            } catch (_: CancellationException) {
                _pageNumbersState.update { it.copy(isProcessing = false, progress = null) }
                _events.value = Stage3cEvent.Cancelled
            }
        }
    }

    fun dismissPageNumbersSaved() {
        _pageNumbersState.update { it.copy(savedResult = null) }
    }

    fun updatePageNumbersSavedFile(newFile: File) {
        val uri = runCatching { SafeFileShareHelper.getContentUri(appContext, newFile) }.getOrNull()
        _pageNumbersState.update { state ->
            val current = state.savedResult ?: return@update state
            state.copy(
                savedResult = current.copy(
                    displayName = newFile.name,
                    fileSizeBytes = newFile.length(),
                    viewerUri = uri ?: current.viewerUri,
                    shareFiles = listOf(newFile),
                ),
            )
        }
    }

    // ==================== HEADER & FOOTER ====================

    fun startFreshHeaderFooter(localFile: File?) {
        activeJob?.cancel()
        cleanupSource(_headerFooterState.value.source)
        _headerFooterState.value = HeaderFooterUiState()
        if (localFile != null) {
            setHeaderFooterSourceLocal(localFile)
        }
    }

    fun setHeaderFooterSourceUri(uri: Uri) {
        activeJob?.cancel()
        viewModelScope.launch {
            _headerFooterState.update { it.copy(isImporting = true) }
            handleHeaderFooterInspection(manageEngine.inspectPdfFromUri(uri))
        }
    }

    fun setHeaderFooterSourceLocal(file: File) {
        activeJob?.cancel()
        viewModelScope.launch {
            _headerFooterState.update { it.copy(isImporting = true) }
            handleHeaderFooterInspection(manageEngine.inspectLocalFile(file))
        }
    }

    private fun handleHeaderFooterInspection(res: ManagePdfInspectionResult) {
        when (res) {
            is ManagePdfInspectionResult.Success -> {
                cleanupSource(_headerFooterState.value.source)
                val base = stampEngine.sanitizeBaseName(res.source.displayName)
                _headerFooterState.update {
                    it.copy(
                        source = res.source,
                        outputFileName = "${base}_header_footer",
                        isImporting = false,
                    )
                }
            }
            is ManagePdfInspectionResult.PasswordProtected -> {
                deleteTempIfExternal(res.file)
                _headerFooterState.update { it.copy(isImporting = false) }
                _events.value = Stage3cEvent.Error(Stage3cFailureReason.PASSWORD_PROTECTED)
            }
            is ManagePdfInspectionResult.Failure -> {
                _headerFooterState.update { it.copy(isImporting = false) }
                _events.value = Stage3cEvent.Error(mapManageFailure(res.reason))
            }
        }
    }

    fun updateHeaderFooterConfig(transform: (HeaderFooterConfig) -> HeaderFooterConfig) {
        _headerFooterState.update { it.copy(config = transform(it.config)) }
    }

    fun updateHeaderFooterFileName(name: String) {
        _headerFooterState.update { it.copy(outputFileName = name) }
    }

    fun executeHeaderFooter(
        buildSubtitleNote: (Int) -> String,
        onSavedToDocuments: () -> Unit,
    ) {
        val state = _headerFooterState.value
        val source = state.source ?: return
        val outName = state.outputFileName.ifBlank {
            "${stampEngine.sanitizeBaseName(source.displayName)}_header_footer"
        }

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _headerFooterState.update {
                it.copy(
                    isProcessing = true,
                    progress = Stage3cProgress(1, source.pageCount.coerceAtLeast(1)),
                )
            }
            try {
                when (
                    val outcome = stampEngine.applyHeaderFooter(
                        sourceFile = source.file,
                        config = state.config,
                        outputBaseName = outName,
                        onProgress = { cur, tot ->
                            _headerFooterState.update { it.copy(progress = Stage3cProgress(cur, tot)) }
                        },
                    )
                ) {
                    is PdfStampOutcome.Success -> {
                        val uri = SafeFileShareHelper.getContentUri(appContext, outcome.savedFile)
                        onSavedToDocuments()
                        _headerFooterState.update {
                            it.copy(
                                isProcessing = false,
                                progress = null,
                                savedResult = Stage3cSavedResult(
                                    displayName = outcome.savedFile.name,
                                    fileSizeBytes = outcome.savedFile.length(),
                                    viewerUri = uri,
                                    shareFiles = listOf(outcome.savedFile),
                                    mimeType = "application/pdf",
                                    isPdf = true,
                                    createdCount = 1,
                                    subtitleNote = buildSubtitleNote(outcome.affectedPages),
                                ),
                            )
                        }
                    }
                    is PdfStampOutcome.Failure -> {
                        _headerFooterState.update { it.copy(isProcessing = false, progress = null) }
                        _events.value = Stage3cEvent.Error(outcome.reason)
                    }
                }
            } catch (_: CancellationException) {
                _headerFooterState.update { it.copy(isProcessing = false, progress = null) }
                _events.value = Stage3cEvent.Cancelled
            }
        }
    }

    fun dismissHeaderFooterSaved() {
        _headerFooterState.update { it.copy(savedResult = null) }
    }

    fun updateHeaderFooterSavedFile(newFile: File) {
        val uri = runCatching { SafeFileShareHelper.getContentUri(appContext, newFile) }.getOrNull()
        _headerFooterState.update { state ->
            val current = state.savedResult ?: return@update state
            state.copy(
                savedResult = current.copy(
                    displayName = newFile.name,
                    fileSizeBytes = newFile.length(),
                    viewerUri = uri ?: current.viewerUri,
                    shareFiles = listOf(newFile),
                ),
            )
        }
    }

    fun cancelActiveJob() {
        activeJob?.cancel()
        activeJob = null
        _watermarkState.update { it.copy(isProcessing = false, progress = null) }
        _pageNumbersState.update { it.copy(isProcessing = false, progress = null) }
        _headerFooterState.update { it.copy(isProcessing = false, progress = null) }
        _events.value = Stage3cEvent.Cancelled
    }

    private fun cleanupSource(source: ManagePdfSource?) {
        if (source != null && !source.isFromMyDocuments) {
            manageEngine.deleteTempFiles(listOf(source.file))
        }
    }

    private fun deleteTempIfExternal(file: File) {
        if (!file.absolutePath.startsWith(SafeFileShareHelper.getDocumentsDir(appContext).absolutePath)) {
            file.delete()
        }
    }

    private fun mapManageFailure(reason: ManageFailureReason): Stage3cFailureReason = when (reason) {
        ManageFailureReason.CORRUPTED_FILE -> Stage3cFailureReason.CORRUPTED_FILE
        ManageFailureReason.PASSWORD_PROTECTED,
        ManageFailureReason.ALREADY_PASSWORD_PROTECTED,
        ManageFailureReason.WRONG_PASSWORD,
        -> Stage3cFailureReason.PASSWORD_PROTECTED
        ManageFailureReason.LOW_STORAGE -> Stage3cFailureReason.LOW_STORAGE
        ManageFailureReason.SAVE_FAILED -> Stage3cFailureReason.SAVE_FAILED
        else -> Stage3cFailureReason.READ_FAILED
    }

    override fun onCleared() {
        activeJob?.cancel()
        cleanupSource(_watermarkState.value.source)
        cleanupSource(_pageNumbersState.value.source)
        cleanupSource(_headerFooterState.value.source)
        super.onCleared()
    }

    class Factory(private val appContext: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(PdfDecorateViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return PdfDecorateViewModel(appContext) as T
        }
    }
}
