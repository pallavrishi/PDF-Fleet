package com.example.manage

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.SafeFileShareHelper
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SplitMode {
    PAGE_RANGE,
    SINGLE_PAGES,
}

sealed interface ManageEvent {
    data class Error(val reason: ManageFailureReason) : ManageEvent
    data object Cancelled : ManageEvent
}

data class MergePdfUiState(
    val sources: List<ManagePdfSource> = emptyList(),
    val outputFileName: String = defaultMergeName(),
    val isImporting: Boolean = false,
    val progress: ManageProgress? = null,
    val savedResult: ManageSavedResult? = null,
) {
    val totalPages: Int get() = sources.sumOf { it.pageCount }

    companion object {
        fun defaultMergeName(): String {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
            return "SmartDoc_Merged_$stamp"
        }
    }
}

data class SplitPdfUiState(
    val source: ManagePdfSource? = null,
    val splitMode: SplitMode = SplitMode.PAGE_RANGE,
    val rangeInput: String = "",
    val outputBaseName: String = defaultSplitName(),
    val isImporting: Boolean = false,
    val progress: ManageProgress? = null,
    val savedResult: ManageSavedResult? = null,
) {
    val isRangeValid: Boolean
        get() {
            val src = source ?: return false
            return PdfManageEngine.parsePageRanges(rangeInput, src.pageCount) != null
        }

    companion object {
        fun defaultSplitName(): String {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
            return "SmartDoc_Split_$stamp"
        }
    }
}

class MergeSplitPdfViewModel(
    private val appContext: Context,
) : ViewModel() {

    private val engine = PdfManageEngine(appContext)

    private val _mergeState = MutableStateFlow(MergePdfUiState())
    val mergeState: StateFlow<MergePdfUiState> = _mergeState.asStateFlow()

    private val _splitState = MutableStateFlow(SplitPdfUiState())
    val splitState: StateFlow<SplitPdfUiState> = _splitState.asStateFlow()

    private val _events = MutableStateFlow<ManageEvent?>(null)
    val events: StateFlow<ManageEvent?> = _events.asStateFlow()

    private var activeMergeJob: Job? = null
    private var activeSplitJob: Job? = null

    fun consumeEvent() {
        _events.value = null
    }

    // ---- MERGE PDF ----

    fun startFreshMergeWithLocalFile(file: File?) {
        val prevTemp = _mergeState.value.sources.filterNot { it.isFromMyDocuments }.map { it.file }
        engine.deleteTempFiles(prevTemp)
        _mergeState.value = MergePdfUiState()
        if (file != null) {
            addLocalPdfToMerge(file)
        }
    }

    fun addUrisToMerge(uris: List<Uri>) {
        if (uris.isEmpty()) return
        _mergeState.update { it.copy(isImporting = true) }
        viewModelScope.launch {
            val added = mutableListOf<ManagePdfSource>()
            var lastError: ManageFailureReason? = null
            for (uri in uris) {
                when (val res = engine.inspectPdfFromUri(uri)) {
                    is ManagePdfInspectionResult.Success -> added.add(res.source)
                    is ManagePdfInspectionResult.PasswordProtected -> {
                        engine.deleteTempFiles(listOf(res.file))
                        lastError = ManageFailureReason.PASSWORD_PROTECTED
                    }
                    is ManagePdfInspectionResult.Failure -> {
                        lastError = res.reason
                    }
                }
            }
            _mergeState.update { state ->
                state.copy(
                    sources = state.sources + added,
                    isImporting = false,
                )
            }
            if (lastError != null) {
                _events.value = ManageEvent.Error(lastError)
            }
        }
    }

    fun addLocalPdfToMerge(file: File) {
        _mergeState.update { it.copy(isImporting = true) }
        viewModelScope.launch {
            when (val res = engine.inspectLocalFile(file)) {
                is ManagePdfInspectionResult.Success -> {
                    _mergeState.update { state ->
                        state.copy(
                            sources = state.sources + res.source,
                            isImporting = false,
                        )
                    }
                }
                is ManagePdfInspectionResult.PasswordProtected -> {
                    _mergeState.update { it.copy(isImporting = false) }
                    _events.value = ManageEvent.Error(ManageFailureReason.PASSWORD_PROTECTED)
                }
                is ManagePdfInspectionResult.Failure -> {
                    _mergeState.update { it.copy(isImporting = false) }
                    _events.value = ManageEvent.Error(res.reason)
                }
            }
        }
    }

    fun moveMergeSource(fromIndex: Int, toIndex: Int) {
        _mergeState.update { state ->
            val list = state.sources
            if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) {
                return@update state
            }
            val mutable = list.toMutableList()
            val item = mutable.removeAt(fromIndex)
            mutable.add(toIndex, item)
            state.copy(sources = mutable)
        }
    }

    fun removeMergeSource(id: String) {
        _mergeState.update { state ->
            val target = state.sources.firstOrNull { it.id == id }
            if (target != null && !target.isFromMyDocuments) {
                engine.deleteTempFiles(listOf(target.file))
            }
            state.copy(sources = state.sources.filterNot { it.id == id })
        }
    }

    fun updateMergeOutputFileName(name: String) {
        _mergeState.update { it.copy(outputFileName = name) }
    }

    fun executeMerge(onSavedToDocuments: () -> Unit) {
        val state = _mergeState.value
        if (state.sources.size < 2 || state.progress != null) return

        activeMergeJob?.cancel()
        _mergeState.update { it.copy(progress = ManageProgress(0, state.sources.size)) }

        activeMergeJob = viewModelScope.launch {
            try {
                val res = engine.mergePdfs(
                    sources = state.sources,
                    outputBaseName = state.outputFileName,
                ) { step, total ->
                    _mergeState.update { it.copy(progress = ManageProgress(step, total)) }
                }
                when (res) {
                    is ManageOperationResult.Success -> {
                        val file = res.savedFile
                        val uri = SafeFileShareHelper.getContentUri(appContext, file)
                        _mergeState.update {
                            it.copy(
                                progress = null,
                                savedResult = ManageSavedResult(
                                    displayName = file.name,
                                    fileSizeBytes = file.length(),
                                    viewerUri = uri,
                                    shareFile = file,
                                    createdCount = 1,
                                ),
                            )
                        }
                        onSavedToDocuments()
                    }
                    is ManageOperationResult.Failure -> {
                        _mergeState.update { it.copy(progress = null) }
                        _events.value = ManageEvent.Error(res.reason)
                    }
                }
            } catch (_: CancellationException) {
                _mergeState.update { it.copy(progress = null) }
            }
        }
    }

    fun cancelMerge() {
        activeMergeJob?.cancel()
        activeMergeJob = null
        _mergeState.update { it.copy(progress = null) }
        _events.value = ManageEvent.Cancelled
    }

    fun dismissMergeSavedResult() {
        _mergeState.update { it.copy(savedResult = null) }
    }

    // ---- SPLIT PDF ----

    fun startFreshSplitWithLocalFile(file: File?) {
        _splitState.value.source?.let { prev ->
            if (!prev.isFromMyDocuments) engine.deleteTempFiles(listOf(prev.file))
        }
        _splitState.value = SplitPdfUiState()
        if (file != null) {
            setSplitLocalFile(file)
        }
    }

    fun setSplitUri(uri: Uri) {
        _splitState.update { it.copy(isImporting = true) }
        viewModelScope.launch {
            when (val res = engine.inspectPdfFromUri(uri)) {
                is ManagePdfInspectionResult.Success -> applySplitSource(res.source)
                is ManagePdfInspectionResult.PasswordProtected -> {
                    engine.deleteTempFiles(listOf(res.file))
                    _splitState.update { it.copy(isImporting = false) }
                    _events.value = ManageEvent.Error(ManageFailureReason.PASSWORD_PROTECTED)
                }
                is ManagePdfInspectionResult.Failure -> {
                    _splitState.update { it.copy(isImporting = false) }
                    _events.value = ManageEvent.Error(res.reason)
                }
            }
        }
    }

    fun setSplitLocalFile(file: File) {
        _splitState.update { it.copy(isImporting = true) }
        viewModelScope.launch {
            when (val res = engine.inspectLocalFile(file)) {
                is ManagePdfInspectionResult.Success -> applySplitSource(res.source)
                is ManagePdfInspectionResult.PasswordProtected -> {
                    _splitState.update { it.copy(isImporting = false) }
                    _events.value = ManageEvent.Error(ManageFailureReason.PASSWORD_PROTECTED)
                }
                is ManagePdfInspectionResult.Failure -> {
                    _splitState.update { it.copy(isImporting = false) }
                    _events.value = ManageEvent.Error(res.reason)
                }
            }
        }
    }

    private fun applySplitSource(source: ManagePdfSource) {
        val old = _splitState.value.source
        if (old != null && !old.isFromMyDocuments) {
            engine.deleteTempFiles(listOf(old.file))
        }
        val baseName = source.displayName.substringBeforeLast('.', source.displayName)
        val defaultRange = if (source.pageCount > 1) "1-${source.pageCount / 2}" else "1"
        _splitState.update {
            it.copy(
                source = source,
                rangeInput = defaultRange,
                outputBaseName = "${baseName}_Split",
                isImporting = false,
            )
        }
    }

    fun setSplitMode(mode: SplitMode) {
        _splitState.update { it.copy(splitMode = mode) }
    }

    fun updateSplitRangeInput(input: String) {
        _splitState.update { it.copy(rangeInput = input) }
    }

    fun updateSplitOutputBaseName(name: String) {
        _splitState.update { it.copy(outputBaseName = name) }
    }

    fun executeSplit(onSavedToDocuments: () -> Unit) {
        val state = _splitState.value
        val source = state.source ?: return
        if (state.progress != null) return

        val ranges = if (state.splitMode == SplitMode.PAGE_RANGE) {
            PdfManageEngine.parsePageRanges(state.rangeInput, source.pageCount)
                ?: run {
                    _events.value = ManageEvent.Error(ManageFailureReason.INVALID_PAGE_RANGE)
                    return
                }
        } else {
            null
        }

        val totalSteps = ranges?.size ?: source.pageCount
        activeSplitJob?.cancel()
        _splitState.update { it.copy(progress = ManageProgress(0, totalSteps)) }

        activeSplitJob = viewModelScope.launch {
            try {
                val res = if (state.splitMode == SplitMode.PAGE_RANGE && ranges != null) {
                    engine.splitPdfByRanges(
                        sourceFile = source.file,
                        ranges = ranges,
                        baseOutputName = state.outputBaseName,
                    ) { step, total ->
                        _splitState.update { it.copy(progress = ManageProgress(step, total)) }
                    }
                } else {
                    engine.splitPdfIntoSinglePages(
                        sourceFile = source.file,
                        baseOutputName = state.outputBaseName,
                    ) { step, total ->
                        _splitState.update { it.copy(progress = ManageProgress(step, total)) }
                    }
                }

                when (res) {
                    is ManageMultiOperationResult.Success -> {
                        val firstFile = res.savedFiles.first()
                        val uri = SafeFileShareHelper.getContentUri(appContext, firstFile)
                        _splitState.update {
                            it.copy(
                                progress = null,
                                savedResult = ManageSavedResult(
                                    displayName = firstFile.name,
                                    fileSizeBytes = firstFile.length(),
                                    viewerUri = uri,
                                    shareFile = firstFile,
                                    createdCount = res.savedFiles.size,
                                ),
                            )
                        }
                        onSavedToDocuments()
                    }
                    is ManageMultiOperationResult.Failure -> {
                        _splitState.update { it.copy(progress = null) }
                        _events.value = ManageEvent.Error(res.reason)
                    }
                }
            } catch (_: CancellationException) {
                _splitState.update { it.copy(progress = null) }
            }
        }
    }

    fun cancelSplit() {
        activeSplitJob?.cancel()
        activeSplitJob = null
        _splitState.update { it.copy(progress = null) }
        _events.value = ManageEvent.Cancelled
    }

    fun dismissSplitSavedResult() {
        _splitState.update { it.copy(savedResult = null) }
    }

    fun updateMergeSavedFile(renamed: File) {
        val uri = SafeFileShareHelper.getContentUri(appContext, renamed)
        _mergeState.update { state ->
            state.copy(
                savedResult = state.savedResult?.copy(
                    displayName = renamed.name,
                    fileSizeBytes = renamed.length(),
                    viewerUri = uri,
                    shareFile = renamed,
                ),
            )
        }
    }

    fun updateSplitSavedFile(renamed: File) {
        val uri = SafeFileShareHelper.getContentUri(appContext, renamed)
        _splitState.update { state ->
            state.copy(
                savedResult = state.savedResult?.copy(
                    displayName = renamed.name,
                    fileSizeBytes = renamed.length(),
                    viewerUri = uri,
                    shareFile = renamed,
                ),
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        activeMergeJob?.cancel()
        activeSplitJob?.cancel()
        engine.clearWorkDirBlocking()
    }

    class Factory(private val appContext: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(MergeSplitPdfViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return MergeSplitPdfViewModel(appContext) as T
        }
    }
}
