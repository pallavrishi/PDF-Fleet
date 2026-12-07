package com.example.stage5b

import android.net.Uri
import com.example.convert.CompressionLevel
import com.example.manage.ManagePdfSource
import com.example.tools.PageNumberFormat
import com.example.tools.PageNumberPosition
import com.example.tools.WatermarkColorPreset
import com.example.tools.WatermarkPosition
import java.io.File
import java.util.UUID

// ==================== SHARED STAGE 5b MODELS ====================

enum class Stage5bFailureReason {
    CORRUPTED_FILE,
    PASSWORD_PROTECTED,
    LOW_STORAGE,
    OUT_OF_MEMORY,
    READ_FAILED,
    SAVE_FAILED,
    EMPTY_INPUT,
    NO_INTERNET,
    INVALID_URL,
    PAGE_LOAD_FAILED,
    TTS_INIT_FAILED,
    NO_READABLE_TEXT,
    NO_FILES_SELECTED,
    PASSWORDS_MISMATCH,
    EMPTY_HTML,
    HTML_TOO_LARGE,
}

sealed interface Stage5bEvent {
    data object Cancelled : Stage5bEvent
    data class Error(val reason: Stage5bFailureReason) : Stage5bEvent
}

data class Stage5bProgress(
    val currentStep: Int,
    val totalSteps: Int,
    val detailLabel: String = "",
)

data class Stage5bSavedResult(
    val displayName: String,
    val savedFiles: List<File>,
    val primaryViewerUri: Uri,
    val fileSizeBytes: Long,
    val customTitle: String? = null,
    val subtitleNote: String? = null,
    val isLocked: Boolean = false,
) {
    val primaryFile: File?
        get() = savedFiles.firstOrNull()
}

// ==================== 1. READ ALOUD MODELS ====================

enum class ReadAloudLanguage(val localeTag: String) {
    ENGLISH("en-US"),
    HINDI("hi-IN"),
}

enum class ReadAloudTextSource {
    PDF_TEXT,
    SAVED_OCR,
    TXT_FILE,
}

enum class ReadAloudPlaybackState {
    IDLE,
    PLAYING,
    PAUSED,
    FINISHED,
}

data class ReadAloudPageText(
    val pageNumber: Int, // 1-based
    val text: String,
)

data class ReadAloudDocumentData(
    val displayName: String,
    val sourceFile: File,
    val isFromMyDocuments: Boolean,
    val isTxtFile: Boolean,
    val pageCount: Int,
    val pdfTextPages: List<ReadAloudPageText>,
    val ocrTextPages: List<ReadAloudPageText>,
    val activeSource: ReadAloudTextSource,
) {
    val hasPdfText: Boolean
        get() = pdfTextPages.any { it.text.isNotBlank() }

    val hasOcrText: Boolean
        get() = ocrTextPages.any { it.text.isNotBlank() }

    val activePages: List<ReadAloudPageText>
        get() = when (activeSource) {
            ReadAloudTextSource.PDF_TEXT -> pdfTextPages
            ReadAloudTextSource.SAVED_OCR -> ocrTextPages
            ReadAloudTextSource.TXT_FILE -> pdfTextPages
        }

    val hasAnyReadableText: Boolean
        get() = activePages.any { it.text.isNotBlank() }
}

// ==================== 2. SMART SEARCH MODELS ====================

enum class SmartSearchSourceType {
    PDF_TEXT,
    OCR_TEXT,
    TXT_FILE,
}

data class SmartSearchResultItem(
    val id: String = UUID.randomUUID().toString(),
    val file: File,
    val displayName: String,
    val contentUri: Uri,
    val isPdf: Boolean,
    val isTxt: Boolean,
    val pageNumber: Int, // 1-based
    val pageIndex: Int, // 0-based
    val snippet: String,
    val highlightStart: Int,
    val highlightEnd: Int,
    val sourceType: SmartSearchSourceType,
    val matchCountOnPage: Int,
)

data class SmartSearchOutcome(
    val query: String,
    val results: List<SmartSearchResultItem>,
    val searchedDocumentCount: Int,
    val skippedLockedCount: Int,
    val skippedUnreadableCount: Int,
)

// ==================== 3. BATCH PROCESSING MODELS ====================

enum class BatchActionType {
    COMPRESS,
    ROTATE,
    WATERMARK,
    PAGE_NUMBERS,
    LOCK,
}

enum class BatchRotateAngle(val degrees: Int) {
    CW_90(90),
    DEG_180(180),
    CCW_90(270),
}

data class BatchActionConfig(
    val action: BatchActionType = BatchActionType.COMPRESS,
    val compressionLevel: CompressionLevel = CompressionLevel.BALANCED,
    val rotateAngle: BatchRotateAngle = BatchRotateAngle.CW_90,
    val watermarkText: String = "CONFIDENTIAL",
    val watermarkOpacity: Float = 0.30f,
    val watermarkColor: WatermarkColorPreset = WatermarkColorPreset.GRAY,
    val watermarkPosition: WatermarkPosition = WatermarkPosition.CENTER_DIAGONAL,
    val pageNumberPosition: PageNumberPosition = PageNumberPosition.BOTTOM_CENTER,
    val pageNumberFormat: PageNumberFormat = PageNumberFormat.PAGE_N_OF_TOTAL,
    val lockPassword: String = "",
    val lockConfirmPassword: String = "",
)

data class BatchInputItem(
    val source: ManagePdfSource,
)

data class BatchItemResult(
    val sourceName: String,
    val success: Boolean,
    val outputFile: File? = null,
    val outputUri: Uri? = null,
    val outputSizeBytes: Long = 0L,
    val failureReason: Stage5bFailureReason? = null,
)

data class BatchRunSummary(
    val action: BatchActionType,
    val items: List<BatchItemResult>,
) {
    val doneItems: List<BatchItemResult>
        get() = items.filter { it.success && it.outputFile != null }

    val failedItems: List<BatchItemResult>
        get() = items.filter { !it.success }

    val doneCount: Int
        get() = doneItems.size

    val failedCount: Int
        get() = failedItems.size
}

// ==================== 4 & 5. WEB & HTML TO PDF MODELS ====================

sealed interface HtmlLoadOutcome {
    data class Success(val htmlContent: String, val displayName: String) : HtmlLoadOutcome
    data class Failure(val reason: Stage5bFailureReason) : HtmlLoadOutcome
}

sealed interface WebViewPdfExportOutcome {
    data class Success(val savedFile: File, val pageCount: Int) : WebViewPdfExportOutcome
    data class Failure(val reason: Stage5bFailureReason) : WebViewPdfExportOutcome
}
