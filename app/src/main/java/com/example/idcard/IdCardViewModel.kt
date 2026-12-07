package com.example.idcard

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.SafeFileShareHelper
import com.example.scanner.ScanFilter
import com.example.scanner.ScanQuad
import com.example.scanner.ScannedPageItem
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class IdCardViewModel(
    private val appContext: Context,
) : ViewModel() {

    private val engine = IdCardEngine(appContext)

    private val _uiState = MutableStateFlow(IdCardUiState())
    val uiState: StateFlow<IdCardUiState> = _uiState.asStateFlow()

    private val _events = MutableStateFlow<IdCardEvent?>(null)
    val events: StateFlow<IdCardEvent?> = _events.asStateFlow()

    private var exportJob: Job? = null
    private var pendingGallerySide: IdCardSide = IdCardSide.FRONT

    fun consumeEvent() {
        _events.value = null
    }

    fun setPendingGallerySide(side: IdCardSide) {
        pendingGallerySide = side
    }

    fun openCameraFor(side: IdCardSide) {
        _uiState.update {
            it.copy(
                activeCameraSide = side,
                cameraErrorMessage = null,
                isCapturing = false,
            )
        }
    }

    fun closeCamera() {
        _uiState.update {
            it.copy(
                activeCameraSide = null,
                isTorchEnabled = false,
                isCapturing = false,
            )
        }
    }

    fun syncCameraPermission(granted: Boolean) {
        _uiState.update { it.copy(hasCameraPermission = granted) }
    }

    fun onPermissionResult(granted: Boolean) {
        _uiState.update {
            it.copy(
                hasCameraPermission = granted,
                permissionRequestedOnce = true,
            )
        }
        if (!granted) {
            _events.value = IdCardEvent.Error(IdCardFailureReason.PERMISSION_DENIED)
        }
    }

    fun toggleTorch() {
        _uiState.update { it.copy(isTorchEnabled = !it.isTorchEnabled) }
    }

    fun onCameraUnavailable(message: String?) {
        _uiState.update { it.copy(cameraErrorMessage = message ?: "Camera unavailable") }
        _events.value = IdCardEvent.Error(IdCardFailureReason.CAMERA_UNAVAILABLE)
    }

    fun prepareCaptureFile(): File? {
        val side = _uiState.value.activeCameraSide ?: return null
        if (!engine.hasEnoughStorage(4L * 1024L * 1024L)) {
            _events.value = IdCardEvent.Error(IdCardFailureReason.LOW_STORAGE)
            return null
        }
        return engine.createCaptureTempFile(side)
    }

    fun onCaptureStarted() {
        _uiState.update { it.copy(isCapturing = true) }
    }

    fun onCaptureFailed() {
        _uiState.update { it.copy(isCapturing = false) }
        _events.value = IdCardEvent.Error(IdCardFailureReason.CAPTURE_FAILED)
    }

    fun onPhotoCaptured(file: File) {
        val side = _uiState.value.activeCameraSide ?: IdCardSide.FRONT
        _uiState.update {
            it.copy(
                isCapturing = false,
                isProcessingCapture = true,
                activeCameraSide = null,
                isTorchEnabled = false,
            )
        }
        viewModelScope.launch {
            val prepared = engine.prepareCapturedFile(file, side)
            if (prepared == null) {
                file.delete()
                _uiState.update { it.copy(isProcessingCapture = false) }
                _events.value = IdCardEvent.Error(IdCardFailureReason.CAPTURE_FAILED)
                return@launch
            }
            assignSideItem(side, prepared)
        }
    }

    fun importGalleryUri(uri: Uri) {
        val side = pendingGallerySide
        _uiState.update { it.copy(isProcessingCapture = true) }
        viewModelScope.launch {
            val prepared = engine.importFromGalleryUri(uri, side)
            if (prepared == null) {
                _uiState.update { it.copy(isProcessingCapture = false) }
                _events.value = IdCardEvent.Error(IdCardFailureReason.IMAGE_READ_FAILED)
                return@launch
            }
            assignSideItem(side, prepared)
        }
    }

    private fun assignSideItem(side: IdCardSide, item: ScannedPageItem) {
        _uiState.update { state ->
            when (side) {
                IdCardSide.FRONT -> state.copy(
                    frontItem = item,
                    isProcessingCapture = false,
                    activeCropSide = IdCardSide.FRONT,
                )
                IdCardSide.BACK -> state.copy(
                    backItem = item,
                    isProcessingCapture = false,
                    activeCropSide = IdCardSide.BACK,
                )
            }
        }
    }

    fun openCrop(side: IdCardSide) {
        _uiState.update { it.copy(activeCropSide = side) }
    }

    fun closeCrop() {
        _uiState.update { it.copy(activeCropSide = null) }
    }

    fun applyCrop(quad: ScanQuad) {
        val side = _uiState.value.activeCropSide ?: return
        _uiState.update { state ->
            when (side) {
                IdCardSide.FRONT -> state.copy(
                    frontItem = state.frontItem?.copy(
                        cropQuad = quad,
                        version = (state.frontItem.version) + 1,
                    ),
                    activeCropSide = null,
                )
                IdCardSide.BACK -> state.copy(
                    backItem = state.backItem?.copy(
                        cropQuad = quad,
                        version = (state.backItem.version) + 1,
                    ),
                    activeCropSide = null,
                )
            }
        }
    }

    fun rotateSide(side: IdCardSide) {
        _uiState.update { state ->
            when (side) {
                IdCardSide.FRONT -> state.copy(
                    frontItem = state.frontItem?.let { item ->
                        item.copy(
                            userRotationDegrees = (item.userRotationDegrees + 90) % 360,
                            cropQuad = item.cropQuad.rotatedClockwise90(),
                            version = item.version + 1,
                        )
                    },
                )
                IdCardSide.BACK -> state.copy(
                    backItem = state.backItem?.let { item ->
                        item.copy(
                            userRotationDegrees = (item.userRotationDegrees + 90) % 360,
                            cropQuad = item.cropQuad.rotatedClockwise90(),
                            version = item.version + 1,
                        )
                    },
                )
            }
        }
    }

    fun setSideFilter(side: IdCardSide, filter: ScanFilter) {
        _uiState.update { state ->
            when (side) {
                IdCardSide.FRONT -> state.copy(
                    frontItem = state.frontItem?.copy(filter = filter, version = state.frontItem.version + 1),
                )
                IdCardSide.BACK -> state.copy(
                    backItem = state.backItem?.copy(filter = filter, version = state.backItem.version + 1),
                )
            }
        }
    }

    fun swapSides() {
        _uiState.update { state ->
            state.copy(frontItem = state.backItem, backItem = state.frontItem)
        }
    }

    fun clearSide(side: IdCardSide) {
        _uiState.update { state ->
            when (side) {
                IdCardSide.FRONT -> state.copy(frontItem = null)
                IdCardSide.BACK -> state.copy(backItem = null)
            }
        }
    }

    fun updateOutputFileName(name: String) {
        _uiState.update { it.copy(outputFileName = name) }
    }

    fun setPreviewOpen(open: Boolean) {
        _uiState.update { it.copy(isPreviewOpen = open) }
    }

    fun saveAsA4Pdf(onSavedToDocuments: () -> Unit) {
        val state = _uiState.value
        val front = state.frontItem
        val back = state.backItem
        if (front == null || back == null) {
            _events.value = IdCardEvent.Error(IdCardFailureReason.MISSING_SIDES)
            return
        }

        exportJob?.cancel()
        _uiState.update { it.copy(isExporting = true, isPreviewOpen = false) }
        exportJob = viewModelScope.launch {
            try {
                when (
                    val outcome = engine.exportIdCardA4Pdf(
                        frontItem = front,
                        backItem = back,
                        outputBaseName = state.outputFileName.ifBlank { "ID_Card" },
                    )
                ) {
                    is IdCardPdfOutcome.Success -> {
                        onSavedToDocuments()
                        val file = outcome.savedFile
                        _uiState.update {
                            it.copy(
                                isExporting = false,
                                savedResult = IdCardSavedResult(
                                    savedFile = file,
                                    viewerUri = SafeFileShareHelper.getContentUri(appContext, file),
                                    displayName = file.name,
                                    sizeBytes = file.length(),
                                    lastModifiedMs = file.lastModified(),
                                ),
                            )
                        }
                    }
                    is IdCardPdfOutcome.Failure -> {
                        _uiState.update { it.copy(isExporting = false) }
                        _events.value = IdCardEvent.Error(outcome.reason)
                    }
                }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(isExporting = false) }
                _events.value = IdCardEvent.Cancelled
            }
        }
    }

    fun cancelExport() {
        exportJob?.cancel()
        exportJob = null
        _uiState.update { it.copy(isExporting = false) }
    }

    fun updateSavedFileAfterRename(renamed: File) {
        _uiState.update { state ->
            val current = state.savedResult ?: return@update state
            state.copy(
                savedResult = current.copy(
                    savedFile = renamed,
                    viewerUri = SafeFileShareHelper.getContentUri(appContext, renamed),
                    displayName = renamed.name,
                    sizeBytes = renamed.length(),
                    lastModifiedMs = renamed.lastModified(),
                ),
            )
        }
    }

    fun dismissSavedResult() {
        _uiState.update { it.copy(savedResult = null) }
    }

    fun resetSession() {
        exportJob?.cancel()
        _uiState.value = IdCardUiState()
    }

    suspend fun loadUncroppedBitmap(item: ScannedPageItem): Bitmap? {
        return engine.renderUncroppedBitmap(item)
    }

    suspend fun loadProcessedSideBitmap(item: ScannedPageItem): Bitmap? {
        return engine.renderProcessedSide(item)
    }

    suspend fun detectQuad(item: ScannedPageItem): ScanQuad? {
        return engine.detectSuggestedQuad(item)
    }

    suspend fun renderCombinedA4Preview(): Bitmap? {
        val state = _uiState.value
        return engine.renderCombinedA4Preview(state.frontItem, state.backItem)
    }

    override fun onCleared() {
        super.onCleared()
        exportJob?.cancel()
        engine.clearSessionWorkBlocking()
    }

    class Factory(private val appContext: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(IdCardViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return IdCardViewModel(appContext) as T
        }
    }
}
