package com.example.gallery

import android.net.Uri
import java.io.File

data class NormalizedCropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
) {
    val isDefault: Boolean
        get() = left <= 0.005f && top <= 0.005f && right >= 0.995f && bottom >= 0.995f

    val widthFraction: Float get() = (right - left).coerceAtLeast(0.05f)
    val heightFraction: Float get() = (bottom - top).coerceAtLeast(0.05f)

    fun rotatedClockwise90(): NormalizedCropRect {
        if (isDefault) return this
        return NormalizedCropRect(
            left = (1f - bottom).coerceIn(0f, 1f),
            top = left.coerceIn(0f, 1f),
            right = (1f - top).coerceIn(0f, 1f),
            bottom = right.coerceIn(0f, 1f),
        )
    }

    fun rotatedCounterClockwise90(): NormalizedCropRect {
        if (isDefault) return this
        return NormalizedCropRect(
            left = top.coerceIn(0f, 1f),
            top = (1f - right).coerceIn(0f, 1f),
            right = bottom.coerceIn(0f, 1f),
            bottom = (1f - left).coerceIn(0f, 1f),
        )
    }
}

data class GalleryImageItem(
    val id: String,
    val localFile: File,
    val displayName: String,
    val rawWidth: Int,
    val rawHeight: Int,
    val exifRotationDegrees: Int,
    val exifFlipHorizontal: Boolean,
    val rotationDegrees: Int = 0,
    val cropRect: NormalizedCropRect = NormalizedCropRect(),
    val version: Int = 0,
) {
    val totalRotationDegrees: Int
        get() = ((exifRotationDegrees + rotationDegrees) % 360 + 360) % 360

    val orientedWidth: Int
        get() = if (totalRotationDegrees == 90 || totalRotationDegrees == 270) rawHeight else rawWidth

    val orientedHeight: Int
        get() = if (totalRotationDegrees == 90 || totalRotationDegrees == 270) rawWidth else rawHeight

    val croppedAspectRatio: Float
        get() {
            val w = orientedWidth * cropRect.widthFraction
            val h = orientedHeight * cropRect.heightFraction
            return if (h > 0f) (w / h).coerceIn(0.2f, 5f) else 0.75f
        }
}

enum class PdfPageSizeOption {
    A4,
    LETTER,
    ORIGINAL,
}

enum class PdfOrientationOption {
    PORTRAIT,
    LANDSCAPE,
}

enum class PdfMarginOption(val points: Float) {
    NONE(0f),
    SMALL(20f),
    LARGE(48f),
}

enum class PdfQualityOption(
    val maxDimensionPx: Int,
    val jpegQuality: Int,
) {
    HIGH(maxDimensionPx = 2200, jpegQuality = 92),
    MEDIUM(maxDimensionPx = 1550, jpegQuality = 75),
    LOW(maxDimensionPx = 1050, jpegQuality = 50),
}

data class GalleryPdfSettings(
    val pageSize: PdfPageSizeOption = PdfPageSizeOption.A4,
    val orientation: PdfOrientationOption = PdfOrientationOption.PORTRAIT,
    val margin: PdfMarginOption = PdfMarginOption.SMALL,
    val quality: PdfQualityOption = PdfQualityOption.MEDIUM,
)

data class GeneratedPdfArtifact(
    val file: File,
    val pageCount: Int,
    val fileSizeBytes: Long,
    val signature: String,
)

data class SavedPdfResult(
    val displayName: String,
    val fileSizeBytes: Long,
    val viewerUri: Uri,
    val shareFile: File,
)
