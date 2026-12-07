package com.example.tools

import android.net.Uri
import com.example.ocr.OcrLanguage
import java.io.File

const val LONG_IMAGE_MAX_PAGES = 10

enum class Stage3cFailureReason {
    CORRUPTED_FILE,
    PASSWORD_PROTECTED,
    LOW_STORAGE,
    OUT_OF_MEMORY,
    EMPTY_INPUT,
    NO_IMAGES_FOUND,
    NO_TEXT_FOUND,
    PAGE_LIMIT_EXCEEDED,
    INVALID_PAGE_SELECTION,
    SAVE_FAILED,
    READ_FAILED,
    PRINT_FAILED,
}

sealed interface Stage3cEvent {
    data object Cancelled : Stage3cEvent
    data class Error(val reason: Stage3cFailureReason) : Stage3cEvent
}

data class Stage3cProgress(
    val currentStep: Int,
    val totalSteps: Int,
    val isOcrPhase: Boolean = false,
)

data class Stage3cSavedResult(
    val displayName: String,
    val fileSizeBytes: Long,
    val viewerUri: Uri,
    val shareFiles: List<File>,
    val mimeType: String,
    val isPdf: Boolean = false,
    val isImage: Boolean = false,
    val isOffice: Boolean = false,
    val officeTarget: OfficeConversionTarget? = null,
    val createdCount: Int = 1,
    val subtitleNote: String? = null,
) {
    val primaryFile: File?
        get() = shareFiles.firstOrNull()
}

// --- Watermark ---

enum class WatermarkType {
    TEXT,
    IMAGE,
}

enum class WatermarkPosition {
    CENTER_DIAGONAL,
    CENTER_HORIZONTAL,
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
    TILE,
}

enum class WatermarkColorPreset(val argb: Int) {
    GRAY(0xFF64748B.toInt()),
    RED(0xFFDC2626.toInt()),
    GREEN(0xFF00BF63.toInt()),
    BLUE(0xFF2563EB.toInt()),
    ORANGE(0xFFEA580C.toInt()),
    BLACK(0xFF111827.toInt()),
}

enum class WatermarkImageScale(val pageWidthFraction: Float) {
    SMALL(0.22f),
    MEDIUM(0.38f),
    LARGE(0.58f),
}

data class WatermarkConfig(
    val type: WatermarkType = WatermarkType.TEXT,
    val text: String = "CONFIDENTIAL",
    val fontSizePt: Float = 36f,
    val colorPreset: WatermarkColorPreset = WatermarkColorPreset.GRAY,
    val opacity: Float = 0.30f,
    val position: WatermarkPosition = WatermarkPosition.CENTER_DIAGONAL,
    val imageUri: Uri? = null,
    val imageScale: WatermarkImageScale = WatermarkImageScale.MEDIUM,
    val applyToAllPages: Boolean = true,
    val selectedPageIndices: Set<Int> = emptySet(),
)

// --- Page Numbers ---

enum class PageNumberPosition {
    TOP_LEFT,
    TOP_CENTER,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_CENTER,
    BOTTOM_RIGHT,
}

enum class PageNumberFormat {
    NUMBER_ONLY,      // 1
    PAGE_N,           // Page 1
    N_SLASH_TOTAL,    // 1 / 10
    PAGE_N_OF_TOTAL,  // Page 1 of 10
    DASH_N_DASH,      // - 1 -
}

enum class StampFontSize(val sizePt: Float) {
    SMALL(9.5f),
    NORMAL(11.5f),
    LARGE(14f),
}

data class PageNumberConfig(
    val position: PageNumberPosition = PageNumberPosition.BOTTOM_CENTER,
    val startNumber: Int = 1,
    val format: PageNumberFormat = PageNumberFormat.PAGE_N_OF_TOTAL,
    val fontSize: StampFontSize = StampFontSize.NORMAL,
)

// --- Header & Footer ---

enum class HorizontalAlignmentOption {
    LEFT,
    CENTER,
    RIGHT,
}

data class HeaderFooterConfig(
    val headerText: String = "",
    val footerText: String = "",
    val headerAlignment: HorizontalAlignmentOption = HorizontalAlignmentOption.CENTER,
    val footerAlignment: HorizontalAlignmentOption = HorizontalAlignmentOption.CENTER,
    val fontSize: StampFontSize = StampFontSize.NORMAL,
    val colorPreset: WatermarkColorPreset = WatermarkColorPreset.GRAY,
)

// --- Office Conversions ---

enum class OfficeConversionTarget(
    val extension: String,
    val mimeType: String,
    val suffix: String,
) {
    WORD_DOCX(
        extension = "docx",
        mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        suffix = "word",
    ),
    EXCEL_XLSX(
        extension = "xlsx",
        mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        suffix = "excel",
    ),
    PPT_PPTX(
        extension = "pptx",
        mimeType = "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        suffix = "slides",
    );

    companion object {
        fun fromName(name: String?): OfficeConversionTarget {
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: WORD_DOCX
        }
    }
}

// --- Outcomes ---

sealed interface PdfStampOutcome {
    data class Success(val savedFile: File, val affectedPages: Int) : PdfStampOutcome
    data class Failure(val reason: Stage3cFailureReason) : PdfStampOutcome
}

sealed interface ExtractImagesOutcome {
    data class Success(val savedFiles: List<File>) : ExtractImagesOutcome
    data object NoImagesFound : ExtractImagesOutcome
    data class Failure(val reason: Stage3cFailureReason) : ExtractImagesOutcome
}

sealed interface LongImageOutcome {
    data class Success(val savedFile: File, val stitchedPages: Int) : LongImageOutcome
    data class Failure(val reason: Stage3cFailureReason) : LongImageOutcome
}

sealed interface OfficeConvertOutcome {
    data class Success(
        val savedFile: File,
        val pageCount: Int,
        val usedOcr: Boolean,
        val ocrLanguage: OcrLanguage? = null,
    ) : OfficeConvertOutcome

    data class Failure(val reason: Stage3cFailureReason) : OfficeConvertOutcome
}
