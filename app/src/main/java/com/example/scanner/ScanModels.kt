package com.example.scanner

import android.net.Uri
import java.io.File
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

enum class ScanMode {
    AUTO,
    MANUAL,
}

enum class ScanFilter {
    COLOUR,
    GRAYSCALE,
    BLACK_WHITE,
}

enum class ScanSaveFormat {
    PDF,
    JPEG,
}

data class ScanPoint(
    val x: Float,
    val y: Float,
) {
    fun clamped(): ScanPoint = ScanPoint(
        x = x.coerceIn(0f, 1f),
        y = y.coerceIn(0f, 1f),
    )
}

/**
 * Normalized (0..1) quadrilateral corners in clockwise order starting from Top-Left.
 */
data class ScanQuad(
    val topLeft: ScanPoint = ScanPoint(0f, 0f),
    val topRight: ScanPoint = ScanPoint(1f, 0f),
    val bottomRight: ScanPoint = ScanPoint(1f, 1f),
    val bottomLeft: ScanPoint = ScanPoint(0f, 1f),
) {
    val isDefaultFull: Boolean
        get() = topLeft.x <= 0.01f && topLeft.y <= 0.01f &&
            topRight.x >= 0.99f && topRight.y <= 0.01f &&
            bottomRight.x >= 0.99f && bottomRight.y >= 0.99f &&
            bottomLeft.x <= 0.01f && bottomLeft.y >= 0.99f

    fun asList(): List<ScanPoint> = listOf(topLeft, topRight, bottomRight, bottomLeft)

    fun rotatedClockwise90(): ScanQuad {
        if (isDefaultFull) return this
        fun rot(p: ScanPoint) = ScanPoint(1f - p.y, p.x).clamped()
        return ScanQuad(
            topLeft = rot(bottomLeft),
            topRight = rot(topLeft),
            bottomRight = rot(topRight),
            bottomLeft = rot(bottomRight),
        )
    }

    fun rotatedCounterClockwise90(): ScanQuad {
        if (isDefaultFull) return this
        fun rot(p: ScanPoint) = ScanPoint(p.y, 1f - p.x).clamped()
        return ScanQuad(
            topLeft = rot(topRight),
            topRight = rot(bottomRight),
            bottomRight = rot(bottomLeft),
            bottomLeft = rot(topLeft),
        )
    }

    fun averageCornerDistanceTo(other: ScanQuad): Float {
        val d1 = hypot(topLeft.x - other.topLeft.x, topLeft.y - other.topLeft.y)
        val d2 = hypot(topRight.x - other.topRight.x, topRight.y - other.topRight.y)
        val d3 = hypot(bottomRight.x - other.bottomRight.x, bottomRight.y - other.bottomRight.y)
        val d4 = hypot(bottomLeft.x - other.bottomLeft.x, bottomLeft.y - other.bottomLeft.y)
        return (d1 + d2 + d3 + d4) / 4f
    }

    fun lerpTo(target: ScanQuad, alpha: Float): ScanQuad {
        val t = alpha.coerceIn(0f, 1f)
        fun lerpPt(a: ScanPoint, b: ScanPoint) = ScanPoint(
            x = a.x + (b.x - a.x) * t,
            y = a.y + (b.y - a.y) * t,
        ).clamped()
        return ScanQuad(
            topLeft = lerpPt(topLeft, target.topLeft),
            topRight = lerpPt(topRight, target.topRight),
            bottomRight = lerpPt(bottomRight, target.bottomRight),
            bottomLeft = lerpPt(bottomLeft, target.bottomLeft),
        )
    }

    fun estimatedAspectRatio(orientedWidth: Int, orientedHeight: Int): Float {
        val w = max(1, orientedWidth).toFloat()
        val h = max(1, orientedHeight).toFloat()
        val topW = hypot((topRight.x - topLeft.x) * w, (topRight.y - topLeft.y) * h)
        val botW = hypot((bottomRight.x - bottomLeft.x) * w, (bottomRight.y - bottomLeft.y) * h)
        val leftH = hypot((bottomLeft.x - topLeft.x) * w, (bottomLeft.y - topLeft.y) * h)
        val rightH = hypot((bottomRight.x - topRight.x) * w, (bottomRight.y - topRight.y) * h)
        val outW = max(topW, botW)
        val outH = max(1f, max(leftH, rightH))
        return (outW / outH).coerceIn(0.25f, 4f)
    }

    companion object {
        val FULL = ScanQuad()
        val DEFAULT_MANUAL_INSET = ScanQuad(
            topLeft = ScanPoint(0.06f, 0.06f),
            topRight = ScanPoint(0.94f, 0.06f),
            bottomRight = ScanPoint(0.94f, 0.94f),
            bottomLeft = ScanPoint(0.06f, 0.94f),
        )
    }
}

data class ScannedPageItem(
    val id: String,
    val rawFile: File,
    val displayName: String,
    val rawWidth: Int,
    val rawHeight: Int,
    val exifRotationDegrees: Int,
    val exifFlipHorizontal: Boolean,
    val userRotationDegrees: Int = 0,
    val cropQuad: ScanQuad = ScanQuad.FULL,
    val filter: ScanFilter = ScanFilter.COLOUR,
    val autoDetected: Boolean = false,
    val version: Int = 0,
) {
    val totalRotationDegrees: Int
        get() = ((exifRotationDegrees + userRotationDegrees) % 360 + 360) % 360

    val orientedWidth: Int
        get() = if (totalRotationDegrees == 90 || totalRotationDegrees == 270) rawHeight else rawWidth

    val orientedHeight: Int
        get() = if (totalRotationDegrees == 90 || totalRotationDegrees == 270) rawWidth else rawHeight

    val outputAspectRatio: Float
        get() = cropQuad.estimatedAspectRatio(orientedWidth, orientedHeight)

    val signature: String
        get() = "${id}_${version}_${filter.name}_${userRotationDegrees}"
}

data class LiveDocumentDetection(
    val quad: ScanQuad? = null,
    val confidence: Float = 0f,
    val stabilityProgress: Float = 0f,
    val isReadyToCapture: Boolean = false,
    val frameAspectRatio: Float = 0.75f,
)

enum class ScanStep {
    CAMERA,
    SINGLE_PREVIEW,
    BATCH_REVIEW,
}

enum class ScanFailureReason {
    PERMISSION_DENIED,
    CAMERA_UNAVAILABLE,
    AUTO_SCAN_FALLBACK_MANUAL,
    CAPTURE_FAILED,
    CAPTURE_CANCELLED,
    LOW_STORAGE,
    PROCESS_FAILED,
    SAVE_FAILED,
}

data class ScanProgress(
    val currentPage: Int,
    val totalPages: Int,
    val isExportingJpeg: Boolean = false,
)

data class GeneratedScanPdfArtifact(
    val file: File,
    val pageCount: Int,
    val fileSizeBytes: Long,
    val signature: String,
)

data class ScanSaveResult(
    val format: ScanSaveFormat,
    val displayName: String,
    val fileCount: Int,
    val totalSizeBytes: Long,
    val viewerUri: Uri?,
    val shareFiles: List<File>,
)

data class ScanToPdfUiState(
    val mode: ScanMode = ScanMode.AUTO,
    val step: ScanStep = ScanStep.CAMERA,
    val hasCameraPermission: Boolean = false,
    val permissionRequestedOnce: Boolean = false,
    val autoScannerAvailable: Boolean = true,
    val isTorchEnabled: Boolean = false,
    val isCapturing: Boolean = false,
    val isProcessingCapture: Boolean = false,
    val liveDetection: LiveDocumentDetection = LiveDocumentDetection(),
    val pages: List<ScannedPageItem> = emptyList(),
    val pendingCapture: ScannedPageItem? = null,
    val retakeTargetPageId: String? = null,
    val activeCropPage: ScannedPageItem? = null,
    val isCroppingPendingCapture: Boolean = false,
    val defaultBatchFilter: ScanFilter = ScanFilter.COLOUR,
    val processingProgress: ScanProgress? = null,
    val previewPdfArtifact: GeneratedScanPdfArtifact? = null,
    val isPdfPreviewOpen: Boolean = false,
    val isSaveSheetOpen: Boolean = false,
    val saveFormat: ScanSaveFormat = ScanSaveFormat.PDF,
    val suggestedFileName: String = "",
    val savedResult: ScanSaveResult? = null,
    val cameraErrorMessage: String? = null,
) {
    val isBusy: Boolean
        get() = isCapturing || isProcessingCapture || processingProgress != null
}

sealed interface ScanEvent {
    data class Error(val reason: ScanFailureReason) : ScanEvent
    data class InfoNotice(val reason: ScanFailureReason) : ScanEvent
    data class ReadyToShare(val files: List<File>, val mimeType: String) : ScanEvent
}
