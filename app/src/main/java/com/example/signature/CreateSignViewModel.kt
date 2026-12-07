package com.example.signature

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class CreateSignViewModel(
    private val appContext: Context,
) : ViewModel() {

    private val repository = SignatureRepository(appContext)

    private val _uiState = MutableStateFlow(CreateSignUiState())
    val uiState: StateFlow<CreateSignUiState> = _uiState.asStateFlow()

    private val _events = MutableStateFlow<SignatureEvent?>(null)
    val events: StateFlow<SignatureEvent?> = _events.asStateFlow()

    init {
        refreshSignatures()
    }

    fun consumeEvent() {
        _events.value = null
    }

    fun refreshSignatures() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val list = repository.loadSignatures()
            _uiState.update { it.copy(savedSignatures = list, isLoading = false) }
        }
    }

    fun openCreator(initialTab: SignatureSourceType = SignatureSourceType.DRAW) {
        _uiState.update {
            it.copy(
                isCreatorSheetOpen = true,
                activeTab = initialTab,
                signatureName = "",
                typedText = "",
                pickedImageUri = null,
            )
        }
    }

    fun closeCreator() {
        _uiState.update { it.copy(isCreatorSheetOpen = false, pickedImageUri = null) }
    }

    fun selectTab(tab: SignatureSourceType) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun updateSignatureName(name: String) {
        _uiState.update { it.copy(signatureName = name) }
    }

    fun updateInkColor(argb: Int) {
        _uiState.update { it.copy(inkColorArgb = argb) }
    }

    fun updateStrokeWidth(widthDp: Float) {
        _uiState.update { it.copy(drawStrokeWidthDp = widthDp.coerceIn(1.5f, 9f)) }
    }

    fun updateTypedText(text: String) {
        _uiState.update { it.copy(typedText = text) }
    }

    fun updateTypedStyle(style: TypedSignatureStyle) {
        _uiState.update { it.copy(typedStyle = style) }
    }

    fun setPickedImageUri(uri: Uri?) {
        _uiState.update { it.copy(pickedImageUri = uri, activeTab = SignatureSourceType.IMAGE) }
    }

    fun updateRemoveBackground(enabled: Boolean) {
        _uiState.update { it.copy(removeImageBackground = enabled) }
    }

    fun updateBackgroundThreshold(threshold: Int) {
        _uiState.update { it.copy(backgroundThreshold = threshold.coerceIn(130, 240)) }
    }

    fun saveDrawnSignature(
        strokes: List<SignatureStroke>,
        canvasW: Float,
        canvasH: Float,
        onSaved: (() -> Unit)? = null,
    ) {
        if (strokes.isEmpty()) {
            _events.value = SignatureEvent.Error(SignatureFailureReason.EMPTY_SIGNATURE)
            return
        }
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            when (val res = repository.saveDrawnSignature(strokes, canvasW, canvasH, state.signatureName)) {
                is SignatureSaveOutcome.Success -> {
                    val refreshed = repository.loadSignatures()
                    _uiState.update {
                        it.copy(
                            savedSignatures = refreshed,
                            isSaving = false,
                            isCreatorSheetOpen = false,
                            signatureName = "",
                            lastSavedFile = res.file,
                        )
                    }
                    _events.value = SignatureEvent.Saved
                    onSaved?.invoke()
                }
                is SignatureSaveOutcome.Failure -> {
                    _uiState.update { it.copy(isSaving = false) }
                    _events.value = SignatureEvent.Error(res.reason)
                }
            }
        }
    }

    fun saveTypedSignature(onSaved: (() -> Unit)? = null) {
        val state = _uiState.value
        if (state.typedText.isBlank()) {
            _events.value = SignatureEvent.Error(SignatureFailureReason.EMPTY_SIGNATURE)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            when (
                val res = repository.saveTypedSignature(
                    text = state.typedText,
                    style = state.typedStyle,
                    colorArgb = state.inkColorArgb,
                    name = state.signatureName.ifBlank { state.typedText.trim().take(24) },
                )
            ) {
                is SignatureSaveOutcome.Success -> {
                    val refreshed = repository.loadSignatures()
                    _uiState.update {
                        it.copy(
                            savedSignatures = refreshed,
                            isSaving = false,
                            isCreatorSheetOpen = false,
                            typedText = "",
                            signatureName = "",
                            lastSavedFile = res.file,
                        )
                    }
                    _events.value = SignatureEvent.Saved
                    onSaved?.invoke()
                }
                is SignatureSaveOutcome.Failure -> {
                    _uiState.update { it.copy(isSaving = false) }
                    _events.value = SignatureEvent.Error(res.reason)
                }
            }
        }
    }

    fun saveImageSignature(onSaved: (() -> Unit)? = null) {
        val state = _uiState.value
        val uri = state.pickedImageUri
        if (uri == null) {
            _events.value = SignatureEvent.Error(SignatureFailureReason.EMPTY_SIGNATURE)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            when (
                val res = repository.saveImageSignature(
                    uri = uri,
                    removeWhiteBackground = state.removeImageBackground,
                    threshold = state.backgroundThreshold,
                    name = state.signatureName,
                )
            ) {
                is SignatureSaveOutcome.Success -> {
                    val refreshed = repository.loadSignatures()
                    _uiState.update {
                        it.copy(
                            savedSignatures = refreshed,
                            isSaving = false,
                            isCreatorSheetOpen = false,
                            pickedImageUri = null,
                            signatureName = "",
                            lastSavedFile = res.file,
                        )
                    }
                    _events.value = SignatureEvent.Saved
                    onSaved?.invoke()
                }
                is SignatureSaveOutcome.Failure -> {
                    _uiState.update { it.copy(isSaving = false) }
                    _events.value = SignatureEvent.Error(res.reason)
                }
            }
        }
    }

    fun deleteSignature(id: String) {
        viewModelScope.launch {
            val updated = repository.deleteSignature(id)
            _uiState.update { it.copy(savedSignatures = updated) }
            _events.value = SignatureEvent.Deleted
        }
    }

    fun renameSignature(id: String, newName: String) {
        viewModelScope.launch {
            val updated = repository.renameSignature(id, newName)
            _uiState.update { it.copy(savedSignatures = updated) }
        }
    }

    suspend fun loadSignatureBitmap(fileName: String): Bitmap? {
        return repository.loadSignatureBitmap(fileName)
    }

    suspend fun previewImageSignature(uri: Uri, removeBg: Boolean, threshold: Int): Bitmap? {
        return repository.renderImageSignatureBitmap(uri, removeBg, threshold)
    }

    suspend fun previewTypedSignature(text: String, style: TypedSignatureStyle, colorArgb: Int): Bitmap? {
        return repository.renderTypedSignatureBitmap(text, style, colorArgb)
    }

    class Factory(private val appContext: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(CreateSignViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return CreateSignViewModel(appContext) as T
        }
    }
}
