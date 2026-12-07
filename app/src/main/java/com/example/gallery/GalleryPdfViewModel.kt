package com.example.gallery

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

sealed interface GalleryEvent {
    data class UnreadableSome(val count: Int) : GalleryEvent
    data class Error(val reason: GalleryFailureReason) : GalleryEvent
    data object BuildCancelled : GalleryEvent
    data class ReadyToShare(val file: File) : GalleryEvent
}

data class GalleryBuildProgress(
    val currentPage: Int,
    val totalPages: Int,
)

data class GalleryToPdfUiState(
    val images: List<GalleryImageItem> = emptyList(),
    val settings: GalleryPdfSettings = GalleryPdfSettings(),
    val isImporting: Boolean = false,
    val buildProgress: GalleryBuildProgress? = null,
    val editingCropItemId: String? = null,
    val generatedArtifact: GeneratedPdfArtifact? = null,
    val isPreviewOpen: Boolean = false,
    val isSaveSheetOpen: Boolean = false,
    val suggestedFileName: String = defaultPdfFileName(),
    val savedResult: SavedPdfResult? = null,
) {
    val currentCropItem: GalleryImageItem?
        get() = images.firstOrNull { it.id == editingCropItemId }

    companion object {
        fun defaultPdfFileName(): String {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
            return "SmartDoc_$stamp"
        }
    }
}

class GalleryPdfViewModel(
    private val appContext: Context,
) : ViewModel() {

    private val engine = GalleryPdfEngine(appContext)
    private val _uiState = MutableStateFlow(GalleryToPdfUiState())
    val uiState: StateFlow<GalleryToPdfUiState> = _uiState.asStateFlow()

    private val _events = MutableStateFlow<GalleryEvent?>(null)
    val events: StateFlow<GalleryEvent?> = _events.asStateFlow()

    private var activeBuildJob: Job? = null

    fun consumeEvent() {
        _events.value = null
    }

    fun startFreshWithUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        activeBuildJob?.cancel()
        activeBuildJob = null
        val previousImages = _uiState.value.images
        if (previousImages.isNotEmpty()) {
            engine.deleteSessionFiles(previousImages)
        }
        _uiState.value = GalleryToPdfUiState()
        importPickedPhotos(uris)
    }

    fun importPickedPhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val existingCount = _uiState.value.images.size
        _uiState.update { it.copy(isImporting = true) }

        viewModelScope.launch {
            when (val result = engine.importPhotos(uris, existingCount)) {
                is GalleryImportResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            images = state.images + result.items,
                            isImporting = false,
                            generatedArtifact = null,
                        )
                    }
                    if (result.skippedCount > 0) {
                        _events.value = GalleryEvent.UnreadableSome(result.skippedCount)
                    }
                }

                is GalleryImportResult.Failure -> {
                    _uiState.update { it.copy(isImporting = false) }
                    _events.value = GalleryEvent.Error(result.reason)
                }
            }
        }
    }

    fun moveImage(fromIndex: Int, toIndex: Int) {
        _uiState.update { state ->
            val current = state.images
            if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) {
                return@update state
            }
            val mutable = current.toMutableList()
            val moved = mutable.removeAt(fromIndex)
            mutable.add(toIndex, moved)
            state.copy(
                images = mutable,
                generatedArtifact = null,
            )
        }
    }

    fun removeImage(itemId: String) {
        _uiState.update { state ->
            val target = state.images.firstOrNull { it.id == itemId }
            if (target != null) {
                engine.deleteSessionFiles(listOf(target))
            }
            state.copy(
                images = state.images.filterNot { it.id == itemId },
                editingCropItemId = if (state.editingCropItemId == itemId) null else state.editingCropItemId,
                generatedArtifact = null,
            )
        }
    }

    fun rotateImageLeft(itemId: String) {
        _uiState.update { state ->
            state.copy(
                images = state.images.map { item ->
                    if (item.id == itemId) {
                        item.copy(
                            rotationDegrees = (item.rotationDegrees + 270) % 360,
                            cropRect = item.cropRect.rotatedCounterClockwise90(),
                            version = item.version + 1,
                        )
                    } else item
                },
                generatedArtifact = null,
            )
        }
    }

    fun rotateImageRight(itemId: String) {
        _uiState.update { state ->
            state.copy(
                images = state.images.map { item ->
                    if (item.id == itemId) {
                        item.copy(
                            rotationDegrees = (item.rotationDegrees + 90) % 360,
                            cropRect = item.cropRect.rotatedClockwise90(),
                            version = item.version + 1,
                        )
                    } else item
                },
                generatedArtifact = null,
            )
        }
    }

    fun openCropDialog(itemId: String) {
        _uiState.update { it.copy(editingCropItemId = itemId) }
    }

    fun closeCropDialog() {
        _uiState.update { it.copy(editingCropItemId = null) }
    }

    fun applyCrop(itemId: String, cropRect: NormalizedCropRect) {
        _uiState.update { state ->
            state.copy(
                images = state.images.map { item ->
                    if (item.id == itemId) {
                        item.copy(
                            cropRect = cropRect,
                            version = item.version + 1,
                        )
                    } else item
                },
                editingCropItemId = null,
                generatedArtifact = null,
            )
        }
    }

    fun updatePageSize(size: PdfPageSizeOption) {
        _uiState.update {
            it.copy(
                settings = it.settings.copy(pageSize = size),
                generatedArtifact = null,
            )
        }
    }

    fun updateOrientation(orientation: PdfOrientationOption) {
        _uiState.update {
            it.copy(
                settings = it.settings.copy(orientation = orientation),
                generatedArtifact = null,
            )
        }
    }

    fun updateMargin(margin: PdfMarginOption) {
        _uiState.update {
            it.copy(
                settings = it.settings.copy(margin = margin),
                generatedArtifact = null,
            )
        }
    }

    fun updateQuality(quality: PdfQualityOption) {
        _uiState.update {
            it.copy(
                settings = it.settings.copy(quality = quality),
                generatedArtifact = null,
            )
        }
    }

    fun updateSuggestedFileName(name: String) {
        _uiState.update { it.copy(suggestedFileName = name) }
    }

    fun buildAndOpenPreview() {
        buildPdfThen { artifact ->
            _uiState.update {
                it.copy(
                    generatedArtifact = artifact,
                    isPreviewOpen = true,
                )
            }
        }
    }

    fun buildAndOpenSaveOptions() {
        buildPdfThen { artifact ->
            _uiState.update {
                it.copy(
                    generatedArtifact = artifact,
                    isSaveSheetOpen = true,
                )
            }
        }
    }

    fun buildAndSaveToMyDocuments(onSaved: () -> Unit) {
        buildPdfThen { artifact ->
            _uiState.update { it.copy(generatedArtifact = artifact) }
            saveToMyDocuments(onSaved)
        }
    }

    fun clearAllImages() {
        activeBuildJob?.cancel()
        activeBuildJob = null
        val previousImages = _uiState.value.images
        if (previousImages.isNotEmpty()) {
            engine.deleteSessionFiles(previousImages)
        }
        _uiState.update {
            GalleryToPdfUiState(settings = it.settings)
        }
    }

    fun closePreview() {
        _uiState.update { it.copy(isPreviewOpen = false) }
    }

    fun openSaveSheetFromPreview() {
        _uiState.update {
            it.copy(
                isPreviewOpen = false,
                isSaveSheetOpen = true,
            )
        }
    }

    fun closeSaveSheet() {
        _uiState.update { it.copy(isSaveSheetOpen = false) }
    }

    fun dismissSavedResult() {
        _uiState.update { it.copy(savedResult = null) }
    }

    fun cancelActiveBuild() {
        activeBuildJob?.cancel()
        activeBuildJob = null
        _uiState.update { it.copy(buildProgress = null) }
        _events.value = GalleryEvent.BuildCancelled
    }

    private fun buildPdfThen(onReady: (GeneratedPdfArtifact) -> Unit) {
        val state = _uiState.value
        if (state.images.isEmpty()) return

        val sig = computeSignature(state.images, state.settings)
        val cached = state.generatedArtifact
        if (cached != null && cached.signature == sig && cached.file.exists()) {
            onReady(cached)
            return
        }

        activeBuildJob?.cancel()
        _uiState.update { it.copy(buildProgress = GalleryBuildProgress(0, state.images.size)) }

        activeBuildJob = viewModelScope.launch {
            try {
                val result = engine.buildPdf(
                    items = state.images,
                    settings = state.settings,
                    signature = sig,
                ) { processed, total ->
                    _uiState.update { current ->
                        current.copy(buildProgress = GalleryBuildProgress(processed, total))
                    }
                }
                when (result) {
                    is GalleryBuildResult.Success -> {
                        _uiState.update { it.copy(buildProgress = null, generatedArtifact = result.artifact) }
                        onReady(result.artifact)
                    }

                    is GalleryBuildResult.Failure -> {
                        _uiState.update { it.copy(buildProgress = null) }
                        _events.value = GalleryEvent.Error(result.reason)
                    }
                }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(buildProgress = null) }
            }
        }
    }

    fun saveToSafUri(destinationUri: Uri, onSaved: () -> Unit) {
        val artifact = _uiState.value.generatedArtifact ?: return
        val name = engine.sanitizePdfName(_uiState.value.suggestedFileName)
        viewModelScope.launch {
            val ok = engine.saveArtifactToUri(artifact, destinationUri)
            if (ok) {
                val shareFile = engine.prepareShareableFile(artifact, name) ?: artifact.file
                _uiState.update {
                    it.copy(
                        isSaveSheetOpen = false,
                        isPreviewOpen = false,
                        savedResult = SavedPdfResult(
                            displayName = name,
                            fileSizeBytes = artifact.fileSizeBytes,
                            viewerUri = destinationUri,
                            shareFile = shareFile,
                        ),
                    )
                }
                onSaved()
            } else {
                _events.value = GalleryEvent.Error(GalleryFailureReason.SAVE_FAILED)
            }
        }
    }

    fun saveToMyDocuments(onSaved: () -> Unit) {
        val artifact = _uiState.value.generatedArtifact ?: return
        val requestedName = _uiState.value.suggestedFileName
        viewModelScope.launch {
            val savedFile = engine.saveArtifactToMyDocuments(artifact, requestedName)
            if (savedFile != null) {
                val contentUri = SafeFileShareHelper.getContentUri(appContext, savedFile)
                _uiState.update {
                    it.copy(
                        isSaveSheetOpen = false,
                        isPreviewOpen = false,
                        savedResult = SavedPdfResult(
                            displayName = savedFile.name,
                            fileSizeBytes = savedFile.length(),
                            viewerUri = contentUri,
                            shareFile = savedFile,
                        ),
                    )
                }
                onSaved()
            } else {
                _events.value = GalleryEvent.Error(GalleryFailureReason.LOW_STORAGE)
            }
        }
    }

    fun shareCurrentArtifact() {
        val artifact = _uiState.value.generatedArtifact
        if (artifact == null) {
            buildPdfThen { ready ->
                prepareAndEmitShare(ready)
            }
        } else {
            prepareAndEmitShare(artifact)
        }
    }

    private fun prepareAndEmitShare(artifact: GeneratedPdfArtifact) {
        val requestedName = _uiState.value.suggestedFileName
        viewModelScope.launch {
            val shareFile = engine.prepareShareableFile(artifact, requestedName)
            if (shareFile != null) {
                _events.value = GalleryEvent.ReadyToShare(shareFile)
            } else {
                _events.value = GalleryEvent.Error(GalleryFailureReason.SAVE_FAILED)
            }
        }
    }

    fun suggestedSafFileName(): String {
        return engine.sanitizePdfName(_uiState.value.suggestedFileName)
    }

    suspend fun renderItemThumbnail(item: GalleryImageItem, maxDimPx: Int = 360): Bitmap? {
        return engine.renderItemBitmap(item, maxDimPx)
    }

    suspend fun renderCropPreviewBitmap(item: GalleryImageItem): Bitmap? {
        // Render rotated without applying existing cropRect so user can adjust crop handles freely
        val uncropped = item.copy(cropRect = NormalizedCropRect())
        return engine.renderItemBitmap(uncropped, maxDimensionPx = 1280)
    }

    suspend fun renderPdfPreviewPage(pageIndex: Int, targetWidthPx: Int): Bitmap? {
        return engine.renderPreviewPage(pageIndex, targetWidthPx)
    }

    private fun computeSignature(
        images: List<GalleryImageItem>,
        settings: GalleryPdfSettings,
    ): String {
        val imgs = images.joinToString("|") { "${it.id}:${it.version}" }
        return "$imgs#${settings.pageSize.name}:${settings.orientation.name}:${settings.margin.name}:${settings.quality.name}"
    }

    override fun onCleared() {
        super.onCleared()
        activeBuildJob?.cancel()
        engine.clearAllSessionFilesBlocking()
    }

    class Factory(private val appContext: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(GalleryPdfViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return GalleryPdfViewModel(appContext) as T
        }
    }
}
