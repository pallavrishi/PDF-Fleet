package com.example.convert

import android.net.Uri
import java.io.File

enum class ConvertFailureReason {
    CORRUPTED_FILE,
    PASSWORD_PROTECTED,
    LOW_STORAGE,
    OUT_OF_MEMORY,
    EMPTY_INPUT,
    SAVE_FAILED,
    READ_FAILED,
}

enum class CompressionLevel(
    val maxImageDimPx: Int,
    val jpegQuality: Float,
    val rasterMaxDimPx: Int,
    val rasterJpegQuality: Float,
) {
    HIGH(
        maxImageDimPx = 960,
        jpegQuality = 0.45f,
        rasterMaxDimPx = 1100,
        rasterJpegQuality = 0.48f,
    ),
    BALANCED(
        maxImageDimPx = 1400,
        jpegQuality = 0.68f,
        rasterMaxDimPx = 1500,
        rasterJpegQuality = 0.68f,
    ),
    LOW(
        maxImageDimPx = 1920,
        jpegQuality = 0.84f,
        rasterMaxDimPx = 1920,
        rasterJpegQuality = 0.85f,
    ),
}

data class CompressionStats(
    val originalBytes: Long,
    val compressedBytes: Long,
    val savedBytes: Long,
    val savedPercent: Int,
    val wasReduced: Boolean,
    val imagesOptimizedCount: Int = 0,
)

enum class PdfImageFormat(val extension: String, val mimeType: String) {
    JPG(extension = "jpg", mimeType = "image/jpeg"),
    PNG(extension = "png", mimeType = "image/png"),
}

enum class PdfImageQuality(
    val maxDimensionPx: Int,
    val jpegQualityPercent: Int,
) {
    HIGH(maxDimensionPx = 2000, jpegQualityPercent = 94),
    MEDIUM(maxDimensionPx = 1450, jpegQualityPercent = 82),
    STANDARD(maxDimensionPx = 1050, jpegQualityPercent = 66),
}

enum class TextPdfPageSize(val widthPt: Int, val heightPt: Int) {
    A4(widthPt = 595, heightPt = 842),
    LETTER(widthPt = 612, heightPt = 792),
}

enum class TextPdfFontSize(val sizePt: Float, val label: String) {
    SMALL(10f, "10 pt"),
    NORMAL(12f, "12 pt"),
    MEDIUM(14f, "14 pt"),
    LARGE(16f, "16 pt"),
    XLARGE(20f, "20 pt"),
}

data class ConvertProgress(
    val currentStep: Int,
    val totalSteps: Int,
)

data class ConvertSavedResult(
    val displayName: String,
    val fileSizeBytes: Long,
    val viewerUri: Uri,
    val shareFiles: List<File>,
    val mimeType: String,
    val isPdf: Boolean,
    val isTxt: Boolean = false,
    val isImage: Boolean = false,
    val createdCount: Int = 1,
    val subtitleNote: String? = null,
) {
    val primaryFile: File?
        get() = shareFiles.firstOrNull()
}

sealed interface ConvertEvent {
    data object Cancelled : ConvertEvent
    data class Error(val reason: ConvertFailureReason) : ConvertEvent
}

sealed interface CompressOutcome {
    data class Reduced(
        val savedFile: File,
        val stats: CompressionStats,
    ) : CompressOutcome

    data class NotReducible(
        val stats: CompressionStats,
    ) : CompressOutcome

    data class Failure(val reason: ConvertFailureReason) : CompressOutcome
}

sealed interface PdfToImagesOutcome {
    data class Success(val savedFiles: List<File>) : PdfToImagesOutcome
    data class Failure(val reason: ConvertFailureReason) : PdfToImagesOutcome
}

sealed interface PdfToTxtOutcome {
    data class Success(
        val pageTexts: List<String>,
        val combinedText: String,
        val blankPageCount: Int,
        val totalPages: Int,
    ) : PdfToTxtOutcome

    data class ScannedNoTextLayer(val totalPages: Int) : PdfToTxtOutcome
    data class Failure(val reason: ConvertFailureReason) : PdfToTxtOutcome
}

sealed interface TextToPdfOutcome {
    data class Success(
        val savedFile: File,
        val pageCount: Int,
    ) : TextToPdfOutcome

    data class Failure(val reason: ConvertFailureReason) : TextToPdfOutcome
}
