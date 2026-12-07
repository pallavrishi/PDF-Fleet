package com.example.manage

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.SafeFileShareHelper
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PageEditorItem(
    val id: String = UUID.randomUUID().toString(),
    val originalIndex: Int,
    val addedRotationDegrees: Int = 0,
    val isSelected: Boolean = false,
)

data class ManagePagesUiState(
    val mode: PdfPageToolMode = PdfPageToolMode.ROTATE,
    val source: ManagePdfSource? = null,
    val pages: List<PageEditorItem> = emptyList(),
    val outputFileName: String = "",
    val isImporting: Boolean = false,
    val progress: ManageProgress? = null,
    val savedResult: ManageSavedResult? = null,
)

class ManagePagesViewModel(
    private val appContext: Context,
) : ViewModel() {

    private val engine = PdfManageEngine(appContext)
    private val thumbnailCache = object : LruCache<String, Bitmap>(10 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount.coerceAtLeast(1)
    }

    private val _uiState = MutableStateFlow(ManagePagesUiState())
    val uiState: StateFlow<ManagePagesUiState> = _uiState.asStateFlow()

    private val _events = MutableStateFlow<ManageEvent?>(null)
    val events: StateFlow<ManageEvent?> = _events.asStateFlow()

    private var activeJob: Job? = null

    fun consumeEvent() {
        _events.value = null
    }

    fun startWithMode(
        mode: PdfPageToolMode,
        preselectedLocalFile: File? = null,
    ) {
        activeJob?.cancel()
        activeJob = null
        clearCurrentTempSource()
        thumbnailCache.evictAll()
        _uiState.value = ManagePagesUiState(mode = mode)
        if (preselectedLocalFile != null) {
            setSourceFromLocalFile(preselectedLocalFile)
        }
    }

    fun setSourceFromUri(uri: Uri) {
        _uiState.update { it.copy(isImporting = true) }
        viewModelScope.launch {
            when (val res = engine.inspectPdfFromUri(uri)) {
                is ManagePdfInspectionResult.Success -> applySource(res.source)
                is ManagePdfInspectionResult.PasswordProtected -> {
                    engine.deleteTempFiles(listOf(res.file))
                    _uiState.update { it.copy(isImporting = false) }
                    _events.value = ManageEvent.Error(ManageFailureReason.PASSWORD_PROTECTED)
                }
                is ManagePdfInspectionResult.Failure -> {
                    _uiState.update { it.copy(isImporting = false) }
                    _events.value = ManageEvent.Error(res.reason)
                }
            }
        }
    }

    fun setSourceFromLocalFile(file: File) {
        _uiState.update { it.copy(isImporting = true) }
        viewModelScope.launch {
            when (val res = engine.inspectLocalFile(file)) {
                is ManagePdfInspectionResult.Success -> applySource(res.source)
                is ManagePdfInspectionResult.PasswordProtected -> {
                    _uiState.update { it.copy(isImporting = false) }
                    _events.value = ManageEvent.Error(ManageFailureReason.PASSWORD_PROTECTED)
                }
                is ManagePdfInspectionResult.Failure -> {
                    _uiState.update { it.copy(isImporting = false) }
                    _events.value = ManageEvent.Error(res.reason)
                }
            }
        }
    }

    private fun applySource(source: ManagePdfSource) {
        clearCurrentTempSource()
        thumbnailCache.evictAll()
        val mode = _uiState.value.mode
        val base = source.displayName.substringBeforeLast('.', source.displayName)
        val suffix = when (mode) {
            PdfPageToolMode.ROTATE -> "Rotated"
            PdfPageToolMode.DELETE -> "Deleted"
            PdfPageToolMode.REORDER -> "Reordered"
            PdfPageToolMode.EXTRACT -> "Extracted"
        }
        val initialPages = (0 until source.pageCount).map { index ->
            PageEditorItem(originalIndex = index)
        }
        _uiState.update {
            it.copy(
                source = source,
                pages = initialPages,
                outputFileName = "${base}_$suffix",
                isImporting = false,
                progress = null,
                savedResult = null,
            )
        }
    }

    suspend fun renderThumbnail(originalPageIndex: Int): Bitmap? {
        val source = _uiState.value.source ?: return null
        val key = "${source.file.absolutePath}_${source.file.lastModified()}_$originalPageIndex"
        thumbnailCache.get(key)?.let { cached ->
            if (!cached.isRecycled) return cached
        }
        val bmp = engine.renderPageThumbnail(source.file, originalPageIndex, targetWidthPx = 220)
        if (bmp != null) {
            thumbnailCache.put(key, bmp)
        }
        return bmp
    }

    // ---- ROTATE ----

    fun rotatePageLeft(pageId: String) {
        _uiState.update { state ->
            state.copy(
                pages = state.pages.map { item ->
                    if (item.id == pageId) {
                        item.copy(addedRotationDegrees = ((item.addedRotationDegrees - 90) % 360 + 360) % 360)
                    } else {
                        item
                    }
                },
            )
        }
    }

    fun rotatePageRight(pageId: String) {
        _uiState.update { state ->
            state.copy(
                pages = state.pages.map { item ->
                    if (item.id == pageId) {
                        item.copy(addedRotationDegrees = (item.addedRotationDegrees + 90) % 360)
                    } else {
                        item
                    }
                },
            )
        }
    }

    fun rotateAllLeft() {
        _uiState.update { state ->
            state.copy(
                pages = state.pages.map { item ->
                    item.copy(addedRotationDegrees = ((item.addedRotationDegrees - 90) % 360 + 360) % 360)
                },
            )
        }
    }

    fun rotateAllRight() {
        _uiState.update { state ->
            state.copy(
                pages = state.pages.map { item ->
                    item.copy(addedRotationDegrees = (item.addedRotationDegrees + 90) % 360)
                },
            )
        }
    }

    fun resetRotations() {
        _uiState.update { state ->
            state.copy(pages = state.pages.map { it.copy(addedRotationDegrees = 0) })
        }
    }

    // ---- DELETE & EXTRACT SELECTION ----

    fun togglePageSelection(pageId: String) {
        _uiState.update { state ->
            state.copy(
                pages = state.pages.map { item ->
                    if (item.id == pageId) item.copy(isSelected = !item.isSelected) else item
                },
            )
        }
    }

    fun selectAllPages() {
        _uiState.update { state ->
            state.copy(pages = state.pages.map { it.copy(isSelected = true) })
        }
    }

    fun clearSelection() {
        _uiState.update { state ->
            state.copy(pages = state.pages.map { it.copy(isSelected = false) })
        }
    }

    // ---- REORDER ----

    fun movePage(fromIndex: Int, toIndex: Int) {
        _uiState.update { state ->
            val list = state.pages
            if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) {
                return@update state
            }
            val mutable = list.toMutableList()
            val moved = mutable.removeAt(fromIndex)
            mutable.add(toIndex, moved)
            state.copy(pages = mutable)
        }
    }

    fun updateOutputFileName(name: String) {
        _uiState.update { it.copy(outputFileName = name) }
    }

    // ---- EXECUTE SAVE ----

    fun executeSave(onSavedToDocuments: () -> Unit) {
        val state = _uiState.value
        val source = state.source ?: return
        if (state.progress != null) return

        val specs: List<PageTransformSpec> = when (state.mode) {
            PdfPageToolMode.ROTATE -> {
                state.pages.map { PageTransformSpec(it.originalIndex, it.addedRotationDegrees) }
            }
            PdfPageToolMode.DELETE -> {
                val remaining = state.pages.filterNot { it.isSelected }
                if (remaining.isEmpty()) {
                    _events.value = ManageEvent.Error(ManageFailureReason.EMPTY_RESULT)
                    return
                }
                remaining.map { PageTransformSpec(it.originalIndex, 0) }
            }
            PdfPageToolMode.REORDER -> {
                state.pages.map { PageTransformSpec(it.originalIndex, 0) }
            }
            PdfPageToolMode.EXTRACT -> {
                val chosen = state.pages.filter { it.isSelected }
                if (chosen.isEmpty()) {
                    _events.value = ManageEvent.Error(ManageFailureReason.EMPTY_RESULT)
                    return
                }
                chosen.map { PageTransformSpec(it.originalIndex, 0) }
            }
        }

        activeJob?.cancel()
        _uiState.update { it.copy(progress = ManageProgress(0, specs.size)) }

        activeJob = viewModelScope.launch {
            try {
                val res = engine.transformPdfPages(
                    sourceFile = source.file,
                    pageOps = specs,
                    outputBaseName = state.outputFileName,
                ) { step, total ->
                    _uiState.update { it.copy(progress = ManageProgress(step, total)) }
                }
                when (res) {
                    is ManageOperationResult.Success -> {
                        val file = res.savedFile
                        val uri = SafeFileShareHelper.getContentUri(appContext, file)
                        _uiState.update {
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
                        _uiState.update { it.copy(progress = null) }
                        _events.value = ManageEvent.Error(res.reason)
                    }
                }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(progress = null) }
            }
        }
    }

    fun cancelActiveJob() {
        activeJob?.cancel()
        activeJob = null
        _uiState.update { it.copy(progress = null) }
        _events.value = ManageEvent.Cancelled
    }

    fun dismissSavedResult() {
        _uiState.update { it.copy(savedResult = null) }
    }

    fun updateSavedFile(renamed: File) {
        val uri = SafeFileShareHelper.getContentUri(appContext, renamed)
        _uiState.update { state ->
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

    private fun clearCurrentTempSource() {
        _uiState.value.source?.let { src ->
            if (!src.isFromMyDocuments) {
                engine.deleteTempFiles(listOf(src.file))
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        activeJob?.cancel()
        thumbnailCache.evictAll()
        engine.clearWorkDirBlocking()
    }

    class Factory(private val appContext: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(ManagePagesViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return ManagePagesViewModel(appContext) as T
        }
    }
}
