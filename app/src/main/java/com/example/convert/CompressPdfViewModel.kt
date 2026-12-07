package com.example.convert

import android.content.Context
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

data class CompressPdfUiState(
    val source: ManagePdfSource? = null,
    val selectedLevel: CompressionLevel = CompressionLevel.BALANCED,
    val outputFileName: String = "",
    val isImporting: Boolean = false,
    val isProcessing: Boolean = false,
    val progress: ConvertProgress? = null,
    val lastReducedStats: CompressionStats? = null,
    val notReducibleStats: CompressionStats? = null,
    val savedResult: ConvertSavedResult? = null,
)

class CompressPdfViewModel(
    private val appContext: Context,
) : ViewModel() {

    private val manageEngine = PdfManageEngine(appContext)
    private val convertEngine = PdfConvertEngine(appContext)

    private val _uiState = MutableStateFlow(CompressPdfUiState())
    val uiState: StateFlow<CompressPdfUiState> = _uiState.asStateFlow()

    private val _events = MutableStateFlow<ConvertEvent?>(null)
    val events: StateFlow<ConvertEvent?> = _events.asStateFlow()

    private var activeJob: Job? = null

    fun consumeEvent() {
        _events.value = null
    }

    fun startFreshWithLocalFile(file: File?) {
        activeJob?.cancel()
        cleanupPreviousSource()
        _uiState.value = CompressPdfUiState()
        if (file != null) {
            setSourceFromLocalFile(file)
        }
    }

    fun setSourceFromUri(uri: Uri) {
        activeJob?.cancel()
        viewModelScope.launch {
            _uiState.update { it.copy(isImporting = true, notReducibleStats = null, lastReducedStats = null) }
            handleInspection(manageEngine.inspectPdfFromUri(uri))
        }
    }

    fun setSourceFromLocalFile(file: File) {
        activeJob?.cancel()
        viewModelScope.launch {
            _uiState.update { it.copy(isImporting = true, notReducibleStats = null, lastReducedStats = null) }
            handleInspection(manageEngine.inspectLocalFile(file))
        }
    }

    private fun handleInspection(res: ManagePdfInspectionResult) {
        when (res) {
            is ManagePdfInspectionResult.Success -> {
                cleanupPreviousSource()
                val base = convertEngine.sanitizeBaseName(res.source.displayName)
                _uiState.update {
                    it.copy(
                        source = res.source,
                        outputFileName = "${base}_compressed",
                        isImporting = false,
                        notReducibleStats = null,
                        lastReducedStats = null,
                    )
                }
            }
            is ManagePdfInspectionResult.PasswordProtected -> {
                if (!res.file.absolutePath.startsWith(SafeFileShareHelper.getDocumentsDir(appContext).absolutePath)) {
                    res.file.delete()
                }
                _uiState.update { it.copy(isImporting = false) }
                _events.value = ConvertEvent.Error(ConvertFailureReason.PASSWORD_PROTECTED)
            }
            is ManagePdfInspectionResult.Failure -> {
                _uiState.update { it.copy(isImporting = false) }
                _events.value = ConvertEvent.Error(mapManageFailure(res.reason))
            }
        }
    }

    fun selectLevel(level: CompressionLevel) {
        _uiState.update { it.copy(selectedLevel = level, notReducibleStats = null) }
    }

    fun updateOutputFileName(name: String) {
        _uiState.update { it.copy(outputFileName = name) }
    }

    fun executeCompress(
        buildSubtitleNote: (CompressionStats) -> String,
        onSavedToDocuments: () -> Unit,
    ) {
        val state = _uiState.value
        val source = state.source ?: return
        val outName = state.outputFileName.ifBlank {
            "${convertEngine.sanitizeBaseName(source.displayName)}_compressed"
        }

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isProcessing = true,
                    progress = ConvertProgress(1, source.pageCount.coerceAtLeast(1)),
                    notReducibleStats = null,
                )
            }
            try {
                when (
                    val outcome = convertEngine.compressPdf(
                        sourceFile = source.file,
                        level = state.selectedLevel,
                        outputBaseName = outName,
                        onProgress = { cur, total ->
                            _uiState.update { it.copy(progress = ConvertProgress(cur, total)) }
                        },
                    )
                ) {
                    is CompressOutcome.Reduced -> {
                        val uri = SafeFileShareHelper.getContentUri(appContext, outcome.savedFile)
                        onSavedToDocuments()
                        _uiState.update {
                            it.copy(
                                isProcessing = false,
                                progress = null,
                                lastReducedStats = outcome.stats,
                                notReducibleStats = null,
                                savedResult = ConvertSavedResult(
                                    displayName = outcome.savedFile.name,
                                    fileSizeBytes = outcome.savedFile.length(),
                                    viewerUri = uri,
                                    shareFiles = listOf(outcome.savedFile),
                                    mimeType = "application/pdf",
                                    isPdf = true,
                                    createdCount = 1,
                                    subtitleNote = buildSubtitleNote(outcome.stats),
                                ),
                            )
                        }
                    }
                    is CompressOutcome.NotReducible -> {
                        _uiState.update {
                            it.copy(
                                isProcessing = false,
                                progress = null,
                                notReducibleStats = outcome.stats,
                            )
                        }
                    }
                    is CompressOutcome.Failure -> {
                        _uiState.update { it.copy(isProcessing = false, progress = null) }
                        _events.value = ConvertEvent.Error(outcome.reason)
                    }
                }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(isProcessing = false, progress = null) }
                _events.value = ConvertEvent.Cancelled
            }
        }
    }

    fun saveUnreducedCopyAnyway(
        subtitleNote: String,
        onSavedToDocuments: () -> Unit,
    ) {
        val state = _uiState.value
        val source = state.source ?: return
        val outName = state.outputFileName.ifBlank {
            "${convertEngine.sanitizeBaseName(source.displayName)}_copy"
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, progress = ConvertProgress(1, 1)) }
            val saved = convertEngine.saveUnreducedCopy(source.file, outName)
            if (saved != null) {
                val uri = SafeFileShareHelper.getContentUri(appContext, saved)
                onSavedToDocuments()
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        progress = null,
                        savedResult = ConvertSavedResult(
                            displayName = saved.name,
                            fileSizeBytes = saved.length(),
                            viewerUri = uri,
                            shareFiles = listOf(saved),
                            mimeType = "application/pdf",
                            isPdf = true,
                            createdCount = 1,
                            subtitleNote = subtitleNote,
                        ),
                    )
                }
            } else {
                _uiState.update { it.copy(isProcessing = false, progress = null) }
                _events.value = ConvertEvent.Error(ConvertFailureReason.SAVE_FAILED)
            }
        }
    }

    fun cancelActiveJob() {
        activeJob?.cancel()
        activeJob = null
        _uiState.update { it.copy(isProcessing = false, progress = null) }
        _events.value = ConvertEvent.Cancelled
    }

    fun dismissSavedResult() {
        _uiState.update { it.copy(savedResult = null) }
    }

    fun updateSavedFile(newFile: File) {
        val uri = runCatching { SafeFileShareHelper.getContentUri(appContext, newFile) }.getOrNull()
        _uiState.update { state ->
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

    private fun cleanupPreviousSource() {
        val prev = _uiState.value.source
        if (prev != null && !prev.isFromMyDocuments) {
            manageEngine.deleteTempFiles(listOf(prev.file))
        }
    }

    private fun mapManageFailure(reason: ManageFailureReason): ConvertFailureReason = when (reason) {
        ManageFailureReason.CORRUPTED_FILE -> ConvertFailureReason.CORRUPTED_FILE
        ManageFailureReason.PASSWORD_PROTECTED,
        ManageFailureReason.ALREADY_PASSWORD_PROTECTED,
        ManageFailureReason.WRONG_PASSWORD,
        -> ConvertFailureReason.PASSWORD_PROTECTED
        ManageFailureReason.LOW_STORAGE -> ConvertFailureReason.LOW_STORAGE
        ManageFailureReason.SAVE_FAILED -> ConvertFailureReason.SAVE_FAILED
        else -> ConvertFailureReason.READ_FAILED
    }

    override fun onCleared() {
        activeJob?.cancel()
        cleanupPreviousSource()
        super.onCleared()
    }

    class Factory(private val appContext: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(CompressPdfViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return CompressPdfViewModel(appContext) as T
        }
    }
}
