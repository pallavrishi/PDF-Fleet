package com.example.scanner

import android.content.Context
import android.graphics.Bitmap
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

class ScanToPdfViewModel(
    private val appContext: Context,
) : ViewModel() {

    private val engine = ScanProcessingEngine(appContext)
    private val _uiState = MutableStateFlow(ScanToPdfUiState())
    val uiState: StateFlow<ScanToPdfUiState> = _uiState.asStateFlow()

    private val _events = MutableStateFlow<ScanEvent?>(null)
    val events: StateFlow<ScanEvent?> = _events.asStateFlow()

    private var activeBuildJob: Job? = null

    fun consumeEvent() {
        _events.value = null
    }

    fun syncCameraPermission(granted: Boolean) {
        _uiState.update { state ->
            state.copy(
                hasCameraPermission = granted,
                cameraErrorMessage = if (granted) null else state.cameraErrorMessage,
            )
        }
    }

    fun markPermissionRequested(granted: Boolean) {
        _uiState.update {
            it.copy(
                hasCameraPermission = granted,
                permissionRequestedOnce = true,
            )
        }
        if (!granted) {
            _events.value = ScanEvent.Error(ScanFailureReason.PERMISSION_DENIED)
        }
    }

    fun setScanMode(mode: ScanMode) {
        if (mode == ScanMode.AUTO && !_uiState.value.autoScannerAvailable) {
            _events.value = ScanEvent.InfoNotice(ScanFailureReason.AUTO_SCAN_FALLBACK_MANUAL)
            return
        }
        _uiState.update {
            it.copy(
                mode = mode,
                liveDetection = LiveDocumentDetection(),
            )
        }
    }

    fun onAutoScannerUnavailable() {
        _uiState.update {
            it.copy(
                autoScannerAvailable = false,
                mode = ScanMode.MANUAL,
                liveDetection = LiveDocumentDetection(),
            )
        }
        _events.value = ScanEvent.InfoNotice(ScanFailureReason.AUTO_SCAN_FALLBACK_MANUAL)
    }

    fun onCameraUnavailable(errorText: String?) {
        _uiState.update {
            it.copy(
                isCapturing = false,
                cameraErrorMessage = errorText ?: "Camera unavailable",
            )
        }
        _events.value = ScanEvent.Error(ScanFailureReason.CAMERA_UNAVAILABLE)
    }

    fun retryCamera() {
        _uiState.update {
            it.copy(
                cameraErrorMessage = null,
                liveDetection = LiveDocumentDetection(),
            )
        }
    }

    fun toggleTorch() {
        _uiState.update { it.copy(isTorchEnabled = !it.isTorchEnabled) }
    }

    fun onLiveDetectionUpdated(detection: LiveDocumentDetection) {
        if (_uiState.value.mode != ScanMode.AUTO || _uiState.value.step != ScanStep.CAMERA) return
        _uiState.update { it.copy(liveDetection = detection) }
    }

    fun prepareCaptureOutputFile(): File? {
        if (!_engineCheckStorage()) {
            _events.value = ScanEvent.Error(ScanFailureReason.LOW_STORAGE)
            return null
        }
        return engine.createCaptureTempFile()
    }

    private fun _engineCheckStorage(): Boolean = engine.hasSufficientStorage()

    private var lastCapturedLiveQuad: ScanQuad? = null

    fun onCaptureStarted() {
        val current = _uiState.value
        lastCapturedLiveQuad = if (current.mode == ScanMode.AUTO) current.liveDetection.quad else null
        _uiState.update {
            it.copy(
                isCapturing = true,
                liveDetection = LiveDocumentDetection(frameAspectRatio = it.liveDetection.frameAspectRatio),
            )
        }
    }

    fun onCaptureFailed(cancelled: Boolean = false) {
        lastCapturedLiveQuad = null
        _uiState.update {
            it.copy(
                isCapturing = false,
                isProcessingCapture = false,
                liveDetection = LiveDocumentDetection(frameAspectRatio = it.liveDetection.frameAspectRatio),
            )
        }
        _events.value = ScanEvent.Error(
            if (cancelled) ScanFailureReason.CAPTURE_CANCELLED else ScanFailureReason.CAPTURE_FAILED,
        )
    }

    fun onPhotoCaptured(file: File) {
        val current = _uiState.value
        val pageNum = if (current.retakeTargetPageId != null) {
            val idx = current.pages.indexOfFirst { it.id == current.retakeTargetPageId }
            if (idx >= 0) idx + 1 else current.pages.size + 1
        } else {
            current.pages.size + 1
        }
        val runAutoCrop = current.mode == ScanMode.AUTO
        val fallbackQuad = if (runAutoCrop) lastCapturedLiveQuad ?: current.liveDetection.quad else null
        lastCapturedLiveQuad = null

        _uiState.update {
            it.copy(
                isCapturing = false,
                isProcessingCapture = true,
                liveDetection = LiveDocumentDetection(frameAspectRatio = it.liveDetection.frameAspectRatio),
            )
        }

        viewModelScope.launch {
            when (
                val result = engine.prepareCapturedFile(
                    file = file,
                    pageNumber = pageNum,
                    runAutoEdgeDetection = runAutoCrop,
                    defaultFilter = _uiState.value.defaultBatchFilter,
                    fallbackLiveQuad = fallbackQuad,
                )
            ) {
                is ScanPrepareResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isProcessingCapture = false,
                            pendingCapture = result.item,
                            step = ScanStep.SINGLE_PREVIEW,
                            isTorchEnabled = false,
                        )
                    }
                }

                is ScanPrepareResult.Failure -> {
                    engine.deleteFileQuietly(file)
                    _uiState.update { it.copy(isProcessingCapture = false) }
                    _events.value = ScanEvent.Error(result.reason)
                }
            }
        }
    }

    fun rotatePendingLeft() {
        updatePending { item ->
            item.copy(
                userRotationDegrees = (item.userRotationDegrees + 270) % 360,
                cropQuad = item.cropQuad.rotatedCounterClockwise90(),
                version = item.version + 1,
            )
        }
    }

    fun rotatePendingRight() {
        updatePending { item ->
            item.copy(
                userRotationDegrees = (item.userRotationDegrees + 90) % 360,
                cropQuad = item.cropQuad.rotatedClockwise90(),
                version = item.version + 1,
            )
        }
    }

    fun setPendingFilter(filter: ScanFilter) {
        updatePending { item ->
            item.copy(filter = filter, version = item.version + 1)
        }
    }

    fun openCropForPending() {
        val pending = _uiState.value.pendingCapture ?: return
        _uiState.update {
            it.copy(
                activeCropPage = pending,
                isCroppingPendingCapture = true,
            )
        }
    }

    fun retakePendingCapture() {
        val old = _uiState.value.pendingCapture
        engine.deleteFileQuietly(old?.rawFile)
        _uiState.update {
            it.copy(
                pendingCapture = null,
                step = ScanStep.CAMERA,
                liveDetection = LiveDocumentDetection(),
            )
        }
    }

    fun cancelPendingAndReturnToBatchIfPossible() {
        val state = _uiState.value
        val old = state.pendingCapture
        engine.deleteFileQuietly(old?.rawFile)
        _uiState.update {
            it.copy(
                pendingCapture = null,
                retakeTargetPageId = null,
                step = if (it.pages.isNotEmpty()) ScanStep.BATCH_REVIEW else ScanStep.CAMERA,
                liveDetection = LiveDocumentDetection(),
            )
        }
    }

    fun acceptPendingCapture(scanAnother: Boolean) {
        val state = _uiState.value
        val pending = state.pendingCapture ?: return
        val retakeId = state.retakeTargetPageId

        val updatedPages = if (retakeId != null) {
            state.pages.map { existing ->
                if (existing.id == retakeId) {
                    engine.deleteFileQuietly(existing.rawFile)
                    pending.copy(displayName = existing.displayName)
                } else {
                    existing
                }
            }
        } else {
            state.pages + pending
        }

        _uiState.update {
            it.copy(
                pages = updatedPages,
                pendingCapture = null,
                retakeTargetPageId = null,
                previewPdfArtifact = null,
                step = if (scanAnother) ScanStep.CAMERA else ScanStep.BATCH_REVIEW,
                liveDetection = LiveDocumentDetection(),
            )
        }
    }

    fun returnToBatchReviewFromCamera() {
        if (_uiState.value.pages.isEmpty()) return
        _uiState.update {
            it.copy(
                retakeTargetPageId = null,
                step = ScanStep.BATCH_REVIEW,
                isTorchEnabled = false,
                liveDetection = LiveDocumentDetection(),
            )
        }
    }

    fun startAddMorePages() {
        _uiState.update {
            it.copy(
                retakeTargetPageId = null,
                step = ScanStep.CAMERA,
                liveDetection = LiveDocumentDetection(),
            )
        }
    }

    fun startRetakePage(pageId: String) {
        _uiState.update {
            it.copy(
                retakeTargetPageId = pageId,
                step = ScanStep.CAMERA,
                liveDetection = LiveDocumentDetection(),
            )
        }
    }

    fun movePage(fromIndex: Int, toIndex: Int) {
        val current = _uiState.value.pages
        if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) return
        val mutable = current.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        _uiState.update {
            it.copy(pages = mutable, previewPdfArtifact = null)
        }
    }

    fun rotatePageLeft(pageId: String) {
        updatePage(pageId) { item ->
            item.copy(
                userRotationDegrees = (item.userRotationDegrees + 270) % 360,
                cropQuad = item.cropQuad.rotatedCounterClockwise90(),
                version = item.version + 1,
            )
        }
    }

    fun rotatePageRight(pageId: String) {
        updatePage(pageId) { item ->
            item.copy(
                userRotationDegrees = (item.userRotationDegrees + 90) % 360,
                cropQuad = item.cropQuad.rotatedClockwise90(),
                version = item.version + 1,
            )
        }
    }

    fun setPageFilter(pageId: String, filter: ScanFilter) {
        updatePage(pageId) { item ->
            item.copy(filter = filter, version = item.version + 1)
        }
    }

    fun applyFilterToAllPages(filter: ScanFilter) {
        _uiState.update { state ->
            state.copy(
                defaultBatchFilter = filter,
                pages = state.pages.map { page ->
                    if (page.filter == filter) page else page.copy(filter = filter, version = page.version + 1)
                },
                previewPdfArtifact = null,
            )
        }
    }

    fun deletePage(pageId: String) {
        val target = _uiState.value.pages.firstOrNull { it.id == pageId }
        engine.deleteFileQuietly(target?.rawFile)
        _uiState.update { state ->
            val remaining = state.pages.filterNot { it.id == pageId }
            state.copy(
                pages = remaining,
                previewPdfArtifact = null,
                step = if (remaining.isEmpty()) ScanStep.CAMERA else state.step,
            )
        }
    }

    fun openCropForPage(pageId: String) {
        val page = _uiState.value.pages.firstOrNull { it.id == pageId } ?: return
        _uiState.update {
            it.copy(
                activeCropPage = page,
                isCroppingPendingCapture = false,
            )
        }
    }

    fun closeCropDialog() {
        _uiState.update {
            it.copy(activeCropPage = null, isCroppingPendingCapture = false)
        }
    }

    fun applyCropQuad(quad: ScanQuad) {
        val state = _uiState.value
        val cropPage = state.activeCropPage ?: return
        if (state.isCroppingPendingCapture) {
            _uiState.update {
                it.copy(
                    pendingCapture = it.pendingCapture?.copy(
                        cropQuad = quad,
                        version = it.pendingCapture.version + 1,
                    ),
                    activeCropPage = null,
                    isCroppingPendingCapture = false,
                )
            }
        } else {
            _uiState.update { current ->
                current.copy(
                    pages = current.pages.map { page ->
                        if (page.id == cropPage.id) {
                            page.copy(cropQuad = quad, version = page.version + 1)
                        } else {
                            page
                        }
                    },
                    activeCropPage = null,
                    isCroppingPendingCapture = false,
                    previewPdfArtifact = null,
                )
            }
        }
    }

    suspend fun detectQuadForPage(item: ScannedPageItem): ScanQuad? {
        return engine.detectSuggestedQuad(item)
    }

    suspend fun renderProcessedBitmap(item: ScannedPageItem, maxDimensionPx: Int): Bitmap? {
        return engine.renderProcessedBitmap(item, maxDimensionPx)
    }

    suspend fun renderUncroppedBitmap(item: ScannedPageItem, maxDimensionPx: Int): Bitmap? {
        return engine.renderOrientedUncroppedBitmap(item, maxDimensionPx)
    }

    suspend fun renderPdfPreviewPage(pageIndex: Int, targetWidthPx: Int): Bitmap? {
        return engine.renderPreviewPage(pageIndex, targetWidthPx)
    }

    fun buildAndOpenPdfPreview() {
        val pages = _uiState.value.pages
        if (pages.isEmpty()) return
        val signature = computeBatchSignature(pages)
        val cached = _uiState.value.previewPdfArtifact
        if (cached != null && cached.signature == signature && cached.file.exists()) {
            _uiState.update { it.copy(isPdfPreviewOpen = true) }
            return
        }
        launchPdfBuild(pages = pages, signature = signature) { artifact ->
            _uiState.update {
                it.copy(
                    previewPdfArtifact = artifact,
                    isPdfPreviewOpen = true,
                )
            }
        }
    }

    fun closePdfPreview() {
        _uiState.update { it.copy(isPdfPreviewOpen = false) }
    }

    fun openSaveSheet(fromPreview: Boolean = false) {
        val defaultName = _uiState.value.suggestedFileName.ifBlank { defaultTimestampedName() }
        _uiState.update {
            it.copy(
                suggestedFileName = defaultName,
                isPdfPreviewOpen = if (fromPreview) false else it.isPdfPreviewOpen,
                isSaveSheetOpen = true,
            )
        }
    }

    fun closeSaveSheet() {
        _uiState.update { it.copy(isSaveSheetOpen = false) }
    }

    fun setSaveFormat(format: ScanSaveFormat) {
        _uiState.update { it.copy(saveFormat = format) }
    }

    fun updateSuggestedFileName(name: String) {
        _uiState.update { it.copy(suggestedFileName = name) }
    }

    fun cancelActiveProcessing() {
        activeBuildJob?.cancel()
        activeBuildJob = null
        _uiState.update { it.copy(processingProgress = null) }
    }

    fun suggestedPdfSafFileName(): String {
        val base = _uiState.value.suggestedFileName.ifBlank { defaultTimestampedName() }
        return "${engine.sanitizeBaseName(base)}.pdf"
    }

    fun suggestedJpegSafFileName(): String {
        val base = _uiState.value.suggestedFileName.ifBlank { defaultTimestampedName() }
        return "${engine.sanitizeBaseName(base)}.jpg"
    }

    fun saveToMyDocuments(onDocumentsUpdated: () -> Unit) {
        val state = _uiState.value
        val pages = state.pages
        if (pages.isEmpty()) return
        val baseName = state.suggestedFileName.ifBlank { defaultTimestampedName() }

        if (state.saveFormat == ScanSaveFormat.PDF) {
            ensurePdfBuiltAndRun { artifact ->
                val savedFile = engine.savePdfToMyDocuments(artifact, baseName)
                if (savedFile != null) {
                    val uri = SafeFileShareHelper.getContentUri(appContext, savedFile)
                    onDocumentsUpdated()
                    _uiState.update {
                        it.copy(
                            isSaveSheetOpen = false,
                            isPdfPreviewOpen = false,
                            savedResult = ScanSaveResult(
                                format = ScanSaveFormat.PDF,
                                displayName = savedFile.name,
                                fileCount = 1,
                                totalSizeBytes = savedFile.length(),
                                viewerUri = uri,
                                shareFiles = listOf(savedFile),
                            ),
                        )
                    }
                } else {
                    _events.value = ScanEvent.Error(ScanFailureReason.SAVE_FAILED)
                }
            }
        } else {
            activeBuildJob?.cancel()
            activeBuildJob = viewModelScope.launch {
                _uiState.update {
                    it.copy(
                        processingProgress = ScanProgress(0, pages.size, isExportingJpeg = true),
                    )
                }
                try {
                    when (
                        val result = engine.exportJpegsToMyDocuments(pages, baseName) { done, total ->
                            _uiState.update {
                                it.copy(
                                    processingProgress = ScanProgress(done, total, isExportingJpeg = true),
                                )
                            }
                        }
                    ) {
                        is ScanExportJpegResult.Success -> {
                            onDocumentsUpdated()
                            _uiState.update {
                                it.copy(
                                    processingProgress = null,
                                    isSaveSheetOpen = false,
                                    savedResult = ScanSaveResult(
                                        format = ScanSaveFormat.JPEG,
                                        displayName = result.savedFiles.first().name,
                                        fileCount = result.savedFiles.size,
                                        totalSizeBytes = result.totalSizeBytes,
                                        viewerUri = null,
                                        shareFiles = result.savedFiles,
                                    ),
                                )
                            }
                        }

                        is ScanExportJpegResult.Failure -> {
                            _uiState.update { it.copy(processingProgress = null) }
                            _events.value = ScanEvent.Error(result.reason)
                        }
                    }
                } catch (_: CancellationException) {
                    _uiState.update { it.copy(processingProgress = null) }
                }
            }
        }
    }

    fun savePdfToSafUri(destinationUri: Uri, onDocumentsUpdated: () -> Unit) {
        val baseName = _uiState.value.suggestedFileName.ifBlank { defaultTimestampedName() }
        ensurePdfBuiltAndRun { artifact ->
            val ok = engine.savePdfToSafUri(artifact, destinationUri)
            val shareFile = engine.prepareShareablePdf(artifact, baseName)
            if (ok) {
                onDocumentsUpdated()
                _uiState.update {
                    it.copy(
                        isSaveSheetOpen = false,
                        isPdfPreviewOpen = false,
                        savedResult = ScanSaveResult(
                            format = ScanSaveFormat.PDF,
                            displayName = "${engine.sanitizeBaseName(baseName)}.pdf",
                            fileCount = 1,
                            totalSizeBytes = artifact.fileSizeBytes,
                            viewerUri = destinationUri,
                            shareFiles = listOfNotNull(shareFile),
                        ),
                    )
                }
            } else {
                _events.value = ScanEvent.Error(ScanFailureReason.SAVE_FAILED)
            }
        }
    }

    fun saveFirstJpegToSafUri(destinationUri: Uri, onDocumentsUpdated: () -> Unit) {
        val page = _uiState.value.pages.firstOrNull() ?: return
        val baseName = _uiState.value.suggestedFileName.ifBlank { defaultTimestampedName() }
        activeBuildJob?.cancel()
        activeBuildJob = viewModelScope.launch {
            _uiState.update {
                it.copy(processingProgress = ScanProgress(1, 1, isExportingJpeg = true))
            }
            val ok = engine.exportSingleJpegToUri(page, destinationUri)
            val shareRes = if (ok) {
                engine.exportJpegsForShare(listOf(page), baseName) { _, _ -> }
            } else {
                null
            }
            _uiState.update { it.copy(processingProgress = null) }
            if (ok) {
                onDocumentsUpdated()
                val shareSuccess = shareRes as? ScanExportJpegResult.Success
                _uiState.update {
                    it.copy(
                        isSaveSheetOpen = false,
                        savedResult = ScanSaveResult(
                            format = ScanSaveFormat.JPEG,
                            displayName = "${engine.sanitizeBaseName(baseName)}.jpg",
                            fileCount = 1,
                            totalSizeBytes = shareSuccess?.totalSizeBytes ?: 0L,
                            viewerUri = null,
                            shareFiles = shareSuccess?.savedFiles ?: emptyList(),
                        ),
                    )
                }
            } else {
                _events.value = ScanEvent.Error(ScanFailureReason.SAVE_FAILED)
            }
        }
    }

    fun shareCurrentScan(formatOverride: ScanSaveFormat? = null) {
        val state = _uiState.value
        val pages = state.pages
        if (pages.isEmpty()) return
        val format = formatOverride ?: state.saveFormat
        val baseName = state.suggestedFileName.ifBlank { defaultTimestampedName() }

        if (format == ScanSaveFormat.PDF) {
            ensurePdfBuiltAndRun { artifact ->
                val shareFile = engine.prepareShareablePdf(artifact, baseName)
                if (shareFile != null && shareFile.exists()) {
                    _events.value = ScanEvent.ReadyToShare(listOf(shareFile), "application/pdf")
                } else {
                    _events.value = ScanEvent.Error(ScanFailureReason.SAVE_FAILED)
                }
            }
        } else {
            activeBuildJob?.cancel()
            activeBuildJob = viewModelScope.launch {
                _uiState.update {
                    it.copy(processingProgress = ScanProgress(0, pages.size, isExportingJpeg = true))
                }
                when (
                    val res = engine.exportJpegsForShare(pages, baseName) { done, total ->
                        _uiState.update {
                            it.copy(processingProgress = ScanProgress(done, total, isExportingJpeg = true))
                        }
                    }
                ) {
                    is ScanExportJpegResult.Success -> {
                        _uiState.update { it.copy(processingProgress = null) }
                        _events.value = ScanEvent.ReadyToShare(res.savedFiles, "image/jpeg")
                    }

                    is ScanExportJpegResult.Failure -> {
                        _uiState.update { it.copy(processingProgress = null) }
                        _events.value = ScanEvent.Error(res.reason)
                    }
                }
            }
        }
    }

    fun dismissSavedResult() {
        _uiState.update { it.copy(savedResult = null) }
    }

    private fun ensurePdfBuiltAndRun(onReady: suspend (GeneratedScanPdfArtifact) -> Unit) {
        val pages = _uiState.value.pages
        if (pages.isEmpty()) return
        val sig = computeBatchSignature(pages)
        val cached = _uiState.value.previewPdfArtifact
        if (cached != null && cached.signature == sig && cached.file.exists()) {
            viewModelScope.launch { onReady(cached) }
            return
        }
        launchPdfBuild(pages = pages, signature = sig) { artifact ->
            _uiState.update { it.copy(previewPdfArtifact = artifact) }
            onReady(artifact)
        }
    }

    private fun launchPdfBuild(
        pages: List<ScannedPageItem>,
        signature: String,
        onBuilt: suspend (GeneratedScanPdfArtifact) -> Unit,
    ) {
        activeBuildJob?.cancel()
        activeBuildJob = viewModelScope.launch {
            _uiState.update {
                it.copy(processingProgress = ScanProgress(0, pages.size, isExportingJpeg = false))
            }
            try {
                when (
                    val result = engine.buildPdf(pages, signature) { done, total ->
                        _uiState.update {
                            it.copy(processingProgress = ScanProgress(done, total, isExportingJpeg = false))
                        }
                    }
                ) {
                    is ScanBuildPdfResult.Success -> {
                        _uiState.update { it.copy(processingProgress = null) }
                        onBuilt(result.artifact)
                    }

                    is ScanBuildPdfResult.Failure -> {
                        _uiState.update { it.copy(processingProgress = null) }
                        _events.value = ScanEvent.Error(result.reason)
                    }
                }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(processingProgress = null) }
            }
        }
    }

    private fun updatePending(transform: (ScannedPageItem) -> ScannedPageItem) {
        _uiState.update { state ->
            val current = state.pendingCapture ?: return@update state
            state.copy(pendingCapture = transform(current))
        }
    }

    private fun updatePage(pageId: String, transform: (ScannedPageItem) -> ScannedPageItem) {
        _uiState.update { state ->
            state.copy(
                pages = state.pages.map { if (it.id == pageId) transform(it) else it },
                previewPdfArtifact = null,
            )
        }
    }

    private fun computeBatchSignature(pages: List<ScannedPageItem>): String {
        return pages.joinToString("|") { it.signature }
    }

    private fun defaultTimestampedName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "SmartDoc_Scan_$stamp"
    }

    override fun onCleared() {
        activeBuildJob?.cancel()
        engine.clearAllSessionFilesBlocking()
        super.onCleared()
    }

    class Factory(
        private val appContext: Context,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(ScanToPdfViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return ScanToPdfViewModel(appContext) as T
        }
    }
}
