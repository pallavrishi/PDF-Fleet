package com.example.manage

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.SafeFileShareHelper
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LockedPdfUiState(
    val pendingLockSourceFile: File? = null,
    val pendingLockDisplayName: String? = null,
    val pendingUnlockFile: File? = null,
    val pendingUnlockDisplayName: String? = null,
    val isPendingTempFile: Boolean = false,
    val unlockWrongPassword: Boolean = false,
    val isBusy: Boolean = false,
    val isImporting: Boolean = false,
    val savedResult: ManageSavedResult? = null,
)

class LockedPdfViewModel(
    private val appContext: Context,
) : ViewModel() {

    private val engine = PdfManageEngine(appContext)

    private val _uiState = MutableStateFlow(LockedPdfUiState())
    val uiState: StateFlow<LockedPdfUiState> = _uiState.asStateFlow()

    private val _events = MutableStateFlow<ManageEvent?>(null)
    val events: StateFlow<ManageEvent?> = _events.asStateFlow()

    fun consumeEvent() {
        _events.value = null
    }

    fun pickFileToLockFromUri(uri: Uri) {
        _uiState.update { it.copy(isImporting = true) }
        viewModelScope.launch {
            when (val res = engine.inspectPdfFromUri(uri)) {
                is ManagePdfInspectionResult.Success -> {
                    cleanupPendingTempFiles()
                    _uiState.update {
                        it.copy(
                            pendingLockSourceFile = res.source.file,
                            pendingLockDisplayName = res.source.displayName,
                            isPendingTempFile = true,
                            isImporting = false,
                        )
                    }
                }
                is ManagePdfInspectionResult.PasswordProtected -> {
                    engine.deleteTempFiles(listOf(res.file))
                    _uiState.update { it.copy(isImporting = false) }
                    _events.value = ManageEvent.Error(ManageFailureReason.ALREADY_PASSWORD_PROTECTED)
                }
                is ManagePdfInspectionResult.Failure -> {
                    _uiState.update { it.copy(isImporting = false) }
                    _events.value = ManageEvent.Error(res.reason)
                }
            }
        }
    }

    fun startLockLocalFile(file: File) {
        _uiState.update { it.copy(isImporting = true) }
        viewModelScope.launch {
            when (val res = engine.inspectLocalFile(file)) {
                is ManagePdfInspectionResult.Success -> {
                    cleanupPendingTempFiles()
                    _uiState.update {
                        it.copy(
                            pendingLockSourceFile = res.source.file,
                            pendingLockDisplayName = res.source.displayName,
                            isPendingTempFile = false,
                            isImporting = false,
                        )
                    }
                }
                is ManagePdfInspectionResult.PasswordProtected -> {
                    _uiState.update { it.copy(isImporting = false) }
                    _events.value = ManageEvent.Error(ManageFailureReason.ALREADY_PASSWORD_PROTECTED)
                }
                is ManagePdfInspectionResult.Failure -> {
                    _uiState.update { it.copy(isImporting = false) }
                    _events.value = ManageEvent.Error(res.reason)
                }
            }
        }
    }

    fun confirmLock(
        password: String,
        onSavedToDocuments: () -> Unit,
    ) {
        val state = _uiState.value
        val sourceFile = state.pendingLockSourceFile ?: return
        val displayName = state.pendingLockDisplayName ?: sourceFile.name
        if (state.isBusy) return

        val base = displayName.substringBeforeLast('.', displayName)
        val outputBase = "${base}_Locked"

        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            when (val res = engine.lockPdf(sourceFile, password, outputBase)) {
                is ManageOperationResult.Success -> {
                    cleanupPendingTempFiles()
                    val file = res.savedFile
                    val uri = SafeFileShareHelper.getContentUri(appContext, file)
                    _uiState.update {
                        it.copy(
                            pendingLockSourceFile = null,
                            pendingLockDisplayName = null,
                            isPendingTempFile = false,
                            isBusy = false,
                            savedResult = ManageSavedResult(
                                displayName = file.name,
                                fileSizeBytes = file.length(),
                                viewerUri = uri,
                                shareFile = file,
                                createdCount = 1,
                                isLocked = true,
                            ),
                        )
                    }
                    onSavedToDocuments()
                }
                is ManageOperationResult.Failure -> {
                    cleanupPendingTempFiles()
                    _uiState.update {
                        it.copy(
                            pendingLockSourceFile = null,
                            pendingLockDisplayName = null,
                            isPendingTempFile = false,
                            isBusy = false,
                        )
                    }
                    _events.value = ManageEvent.Error(res.reason)
                }
            }
        }
    }

    fun pickFileToUnlockFromUri(uri: Uri) {
        _uiState.update { it.copy(isImporting = true) }
        viewModelScope.launch {
            when (val res = engine.inspectPdfFromUri(uri)) {
                is ManagePdfInspectionResult.PasswordProtected -> {
                    cleanupPendingTempFiles()
                    _uiState.update {
                        it.copy(
                            pendingUnlockFile = res.file,
                            pendingUnlockDisplayName = res.displayName,
                            isPendingTempFile = true,
                            unlockWrongPassword = false,
                            isImporting = false,
                        )
                    }
                }
                is ManagePdfInspectionResult.Success -> {
                    engine.deleteTempFiles(listOf(res.source.file))
                    _uiState.update { it.copy(isImporting = false) }
                    _events.value = ManageEvent.Error(ManageFailureReason.NOT_PASSWORD_PROTECTED)
                }
                is ManagePdfInspectionResult.Failure -> {
                    _uiState.update { it.copy(isImporting = false) }
                    _events.value = ManageEvent.Error(res.reason)
                }
            }
        }
    }

    fun startUnlockLocalFile(file: File) {
        _uiState.update { it.copy(isImporting = true) }
        viewModelScope.launch {
            when (val res = engine.inspectLocalFile(file)) {
                is ManagePdfInspectionResult.PasswordProtected -> {
                    cleanupPendingTempFiles()
                    _uiState.update {
                        it.copy(
                            pendingUnlockFile = res.file,
                            pendingUnlockDisplayName = res.displayName,
                            isPendingTempFile = false,
                            unlockWrongPassword = false,
                            isImporting = false,
                        )
                    }
                }
                is ManagePdfInspectionResult.Success -> {
                    _uiState.update { it.copy(isImporting = false) }
                    _events.value = ManageEvent.Error(ManageFailureReason.NOT_PASSWORD_PROTECTED)
                }
                is ManagePdfInspectionResult.Failure -> {
                    _uiState.update { it.copy(isImporting = false) }
                    _events.value = ManageEvent.Error(res.reason)
                }
            }
        }
    }

    fun confirmUnlock(
        password: String,
        onSavedToDocuments: () -> Unit,
    ) {
        val state = _uiState.value
        val sourceFile = state.pendingUnlockFile ?: return
        val displayName = state.pendingUnlockDisplayName ?: sourceFile.name
        if (state.isBusy) return

        val base = displayName.substringBeforeLast('.', displayName)
        val stripped = base.removeSuffix("_Locked").removeSuffix("_locked").ifBlank { base }
        val outputBase = "${stripped}_Unlocked"

        _uiState.update { it.copy(isBusy = true, unlockWrongPassword = false) }
        viewModelScope.launch {
            when (val res = engine.unlockPdf(sourceFile, password, outputBase)) {
                is ManageOperationResult.Success -> {
                    cleanupPendingTempFiles()
                    val file = res.savedFile
                    val uri = SafeFileShareHelper.getContentUri(appContext, file)
                    _uiState.update {
                        it.copy(
                            pendingUnlockFile = null,
                            pendingUnlockDisplayName = null,
                            isPendingTempFile = false,
                            unlockWrongPassword = false,
                            isBusy = false,
                            savedResult = ManageSavedResult(
                                displayName = file.name,
                                fileSizeBytes = file.length(),
                                viewerUri = uri,
                                shareFile = file,
                                createdCount = 1,
                                isLocked = false,
                            ),
                        )
                    }
                    onSavedToDocuments()
                }
                is ManageOperationResult.Failure -> {
                    if (res.reason == ManageFailureReason.WRONG_PASSWORD) {
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                unlockWrongPassword = true,
                            )
                        }
                    } else {
                        cleanupPendingTempFiles()
                        _uiState.update {
                            it.copy(
                                pendingUnlockFile = null,
                                pendingUnlockDisplayName = null,
                                isPendingTempFile = false,
                                unlockWrongPassword = false,
                                isBusy = false,
                            )
                        }
                        _events.value = ManageEvent.Error(res.reason)
                    }
                }
            }
        }
    }

    fun dismissLockPrompt() {
        cleanupPendingTempFiles()
        _uiState.update {
            it.copy(
                pendingLockSourceFile = null,
                pendingLockDisplayName = null,
                isPendingTempFile = false,
            )
        }
    }

    fun dismissUnlockPrompt() {
        cleanupPendingTempFiles()
        _uiState.update {
            it.copy(
                pendingUnlockFile = null,
                pendingUnlockDisplayName = null,
                isPendingTempFile = false,
                unlockWrongPassword = false,
            )
        }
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

    private fun cleanupPendingTempFiles() {
        val state = _uiState.value
        if (state.isPendingTempFile) {
            val tempFiles = listOfNotNull(state.pendingLockSourceFile, state.pendingUnlockFile)
            engine.deleteTempFiles(tempFiles)
        }
    }

    override fun onCleared() {
        super.onCleared()
        engine.clearWorkDirBlocking()
    }

    class Factory(private val appContext: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(LockedPdfViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return LockedPdfViewModel(appContext) as T
        }
    }
}
