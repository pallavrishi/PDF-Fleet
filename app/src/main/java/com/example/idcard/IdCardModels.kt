package com.example.idcard

import android.net.Uri
import com.example.scanner.ScanFilter
import com.example.scanner.ScannedPageItem
import java.io.File

enum class IdCardSide {
    FRONT,
    BACK,
}

enum class IdCardFailureReason {
    PERMISSION_DENIED,
    CAMERA_UNAVAILABLE,
    CAPTURE_FAILED,
    IMAGE_READ_FAILED,
    LOW_STORAGE,
    OUT_OF_MEMORY,
    SAVE_FAILED,
    MISSING_SIDES,
}

sealed interface IdCardEvent {
    data object Cancelled : IdCardEvent
    data class Error(val reason: IdCardFailureReason) : IdCardEvent
}

data class IdCardSavedResult(
    val savedFile: File,
    val viewerUri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
)

data class IdCardUiState(
    val frontItem: ScannedPageItem? = null,
    val backItem: ScannedPageItem? = null,
    val activeCameraSide: IdCardSide? = null,
    val activeCropSide: IdCardSide? = null,
    val hasCameraPermission: Boolean = false,
    val permissionRequestedOnce: Boolean = false,
    val isTorchEnabled: Boolean = false,
    val isCapturing: Boolean = false,
    val isProcessingCapture: Boolean = false,
    val cameraErrorMessage: String? = null,
    val outputFileName: String = "ID_Card",
    val isExporting: Boolean = false,
    val isPreviewOpen: Boolean = false,
    val savedResult: IdCardSavedResult? = null,
) {
    val activeCropItem: ScannedPageItem?
        get() = when (activeCropSide) {
            IdCardSide.FRONT -> frontItem
            IdCardSide.BACK -> backItem
            null -> null
        }

    val canSavePdf: Boolean
        get() = frontItem != null && backItem != null && !isExporting && !isProcessingCapture

    val layoutSignature: String
        get() = "${frontItem?.signature ?: "none"}__${backItem?.signature ?: "none"}"
}
