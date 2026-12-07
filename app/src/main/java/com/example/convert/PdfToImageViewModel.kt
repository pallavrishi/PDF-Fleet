package com.example.convert

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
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

data class PdfToImageUiState(
    val source: ManagePdfSource? = null,
    val exportAllPages: Boolean = true,
    val selectedPageIndices: Set<Int> = emptySet(),
    val format: PdfImageFormat = PdfImageFormat.JPG,
    val quality: PdfImageQuality = PdfImageQuality.MEDIUM,
    val outputBaseName: String = "",
    val isImporting: Boolean = false,
    val isProcessing: Boolean = false,
    val progress: ConvertProgress? = null,
    val savedResult: ConvertSavedResult? = null,
)

class PdfToImageViewModel(
    private val appContext: Context,
) : ViewModel() {

    private val manageEngine = PdfManageEngine(appContext)
    private val convertEngine = PdfConvertEngine(appContext)

    private val _uiState = MutableStateFlow(PdfToImageUiState())
    val uiState: StateFlow<PdfToImageUiState> = _uiState.asStateFlow()

    private val _events = MutableStateFlow<ConvertEvent?>(null)
    val events: StateFlow<ConvertEvent?> = _events.asStateFlow()

    private val thumbnailCache = LruCache<String, Bitmap>(48)
    private var activeJob: Job? = null

    fun consumeEvent() {
        _events.value = null
    }

    fun startFreshWithLocalFile(file: File?) {
        activeJob?.cancel()
        cleanupPreviousSource()
        thumbnailCache.evictAll()
        _uiState.value = PdfToImageUiState()
        if (file != null) {
            setSourceFromLocalFile(file)
        }
    }

    fun setSourceFromUri(uri: Uri) {
        activeJob?.cancel()
        viewModelScope.launch {
            _uiState.update { it.copy(isImporting = true) }
            handleInspection(manageEngine.inspectPdfFromUri(uri))
        }
    }

    fun setSourceFromLocalFile(file: File) {
        activeJob?.cancel()
        viewModelScope.launch {
            _uiState.update { it.copy(isImporting = true) }
            handleInspection(manageEngine.inspectLocalFile(file))
        }
    }

    private fun handleInspection(res: ManagePdfInspectionResult) {
        when (res) {
            is ManagePdfInspectionResult.Success -> {
                cleanupPreviousSource()
                thumbnailCache.evictAll()
                val base = convertEngine.sanitizeBaseName(res.source.displayName)
                _uiState.update {
                    it.copy(
                        source = res.source,
                        exportAllPages = true,
                        selectedPageIndices = (0 until res.source.pageCount).toSet(),
                        outputBaseName = base,
                        isImporting = false,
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

    fun setExportAllPages(allPages: Boolean) {
        _uiState.update { it.copy(exportAllPages = allPages) }
    }

    fun togglePageSelection(pageIndex: Int) {
        _uiState.update { state ->
            val updated = state.selectedPageIndices.toMutableSet()
            if (!updated.add(pageIndex)) {
                updated.remove(pageIndex)
            }
            state.copy(selectedPageIndices = updated)
        }
    }

    fun selectAllPages() {
        val count = _uiState.value.source?.pageCount ?: 0
        _uiState.update { it.copy(selectedPageIndices = (0 until count).toSet()) }
    }

    fun clearPageSelection() {
        _uiState.update { it.copy(selectedPageIndices = emptySet()) }
    }

    fun setFormat(format: PdfImageFormat) {
        _uiState.update { it.copy(format = format) }
    }

    fun setQuality(quality: PdfImageQuality) {
        _uiState.update { it.copy(quality = quality) }
    }

    fun updateOutputBaseName(name: String) {
        _uiState.update { it.copy(outputBaseName = name) }
    }

    suspend fun renderThumbnail(pageIndex: Int): Bitmap? {
        val source = _uiState.value.source ?: return null
        val key = "${source.id}_$pageIndex"
        thumbnailCache.get(key)?.let { cached ->
            if (!cached.isRecycled) return cached
        }
        val bmp = manageEngine.renderPageThumbnail(source.file, pageIndex, targetWidthPx = 220)
        if (bmp != null && !bmp.isRecycled) {
            thumbnailCache.put(key, bmp)
        }
        return bmp
    }

    fun executeConvert(
        buildMultiNote: (Int, PdfImageFormat) -> String,
        onSavedToDocuments: () -> Unit,
    ) {
        val state = _uiState.value
        val source = state.source ?: return
        val pagesToExport = if (state.exportAllPages) {
            (0 until source.pageCount).toList()
        } else {
            state.selectedPageIndices.sorted()
        }
        if (pagesToExport.isEmpty()) {
            _events.value = ConvertEvent.Error(ConvertFailureReason.EMPTY_INPUT)
            return
        }
        val baseName = state.outputBaseName.ifBlank {
            convertEngine.sanitizeBaseName(source.displayName)
        }

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isProcessing = true,
                    progress = ConvertProgress(1, pagesToExport.size),
                )
            }
            try {
                when (
                    val outcome = convertEngine.exportPdfPagesToImages(
                        sourceFile = source.file,
                        pageIndices = pagesToExport,
                        format = state.format,
                        quality = state.quality,
                        outputBaseName = baseName,
                        onProgress = { cur, total ->
                            _uiState.update { it.copy(progress = ConvertProgress(cur, total)) }
                        },
                    )
                ) {
                    is PdfToImagesOutcome.Success -> {
                        val firstFile = outcome.savedFiles.first()
                        val uri = SafeFileShareHelper.getContentUri(appContext, firstFile)
                        onSavedToDocuments()
                        val subtitle = if (outcome.savedFiles.size > 1) {
                            buildMultiNote(outcome.savedFiles.size, state.format)
                        } else {
                            null
                        }
                        _uiState.update {
                            it.copy(
                                isProcessing = false,
                                progress = null,
                                savedResult = ConvertSavedResult(
                                    displayName = firstFile.name,
                                    fileSizeBytes = outcome.savedFiles.sumOf { f -> f.length() },
                                    viewerUri = uri,
                                    shareFiles = outcome.savedFiles,
                                    mimeType = state.format.mimeType,
                                    isPdf = false,
                                    isImage = true,
                                    createdCount = outcome.savedFiles.size,
                                    subtitleNote = subtitle,
                                ),
                            )
                        }
                    }
                    is PdfToImagesOutcome.Failure -> {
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
            val updatedList = current.shareFiles.toMutableList()
            if (updatedList.isNotEmpty()) {
                updatedList[0] = newFile
            } else {
                updatedList.add(newFile)
            }
            state.copy(
                savedResult = current.copy(
                    displayName = newFile.name,
                    viewerUri = uri ?: current.viewerUri,
                    shareFiles = updatedList,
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
        thumbnailCache.evictAll()
        cleanupPreviousSource()
        super.onCleared()
    }

    class Factory(private val appContext: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(PdfToImageViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return PdfToImageViewModel(appContext) as T
        }
    }
}
