package com.example.ocr

import android.net.Uri
import java.io.File

enum class OcrLanguage {
    AUTO_BOTH,
    ENGLISH,
    HINDI,
}

enum class OcrTranslationMode {
    ORIGINAL,
    HINDI,
    ENGLISH,
}

enum class OcrSourceType {
    NONE,
    SCANNED_PAGES,
    GALLERY_IMAGES,
    PDF_DOCUMENT,
    SAVED_IMAGE,
    SAVED_RECORD,
}

data class OcrPageResult(
    val pageNumber: Int,
    val text: String,
    val isBlurryWarning: Boolean = false,
    val blurScore: Double = 100.0,
    val hasError: Boolean = false,
) {
    val hasText: Boolean get() = text.isNotBlank()
}

/**
 * Structured on-device OCR record persisted separately alongside a document in My Documents.
 * Stored as JSON so future stages (Search & Chat with PDF) can load page-by-page text directly.
 */
data class SavedOcrRecord(
    val documentKey: String,
    val documentName: String,
    val linkedFileName: String? = null,
    val sourceUriString: String? = null,
    val language: OcrLanguage = OcrLanguage.AUTO_BOTH,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val pages: List<OcrPageResult> = emptyList(),
    val isEmbeddedInPdf: Boolean = false,
) {
    val fullText: String
        get() = pages.mapNotNull { page ->
            val trimmed = page.text.trim()
            if (trimmed.isEmpty()) null else trimmed
        }.joinToString("\n\n")
}

data class OcrProgress(
    val currentPage: Int,
    val totalPages: Int,
    val language: OcrLanguage,
)

enum class OcrFailureReason {
    NO_TEXT_FOUND,
    BLURRY_NO_TEXT,
    MODEL_UNAVAILABLE,
    CANCELLED,
    LOW_MEMORY,
    UNREADABLE_INPUT,
    PERMISSION_LOST,
    IMAGE_TOO_LARGE,
    UNSUPPORTED_FORMAT,
    FILE_NOT_FOUND,
    CORRUPTED_FILE,
    PDF_PASSWORD_PROTECTED,
    SAVE_FAILED,
}

data class OcrUiState(
    val sourceType: OcrSourceType = OcrSourceType.NONE,
    val documentKey: String = "",
    val documentName: String = "",
    val linkedFileName: String? = null,
    val sourceUriString: String? = null,
    val selectedLanguage: OcrLanguage = OcrLanguage.AUTO_BOTH,
    val pages: List<OcrPageResult> = emptyList(),
    val translationMode: OcrTranslationMode = OcrTranslationMode.ORIGINAL,
    val translatedPages: Map<Int, String> = emptyMap(),
    val isTranslating: Boolean = false,
    val isDownloadingTranslationModel: Boolean = false,
    val translatingPageNumber: Int? = null,
    val translationErrorReason: com.example.stage6.AiErrorReason? = null,
    val translationErrorDetail: String? = null,
    val isProcessing: Boolean = false,
    val progress: OcrProgress? = null,
    val errorReason: OcrFailureReason? = null,
    val hasBlurryPages: Boolean = false,
    val isSavedWithDocument: Boolean = false,
    val hasUnsavedEdits: Boolean = false,
    val canRerunSource: Boolean = false,
    val isSaveSheetOpen: Boolean = false,
    val suggestedTxtFileName: String = "",
    val aiDailyRemaining: Int = com.example.stage6.AiFreeTierGuard.DEFAULT_DAILY_LIMIT,
    val aiDailyLimit: Int = com.example.stage6.AiFreeTierGuard.DEFAULT_DAILY_LIMIT,
) {
    val displayedPages: List<OcrPageResult>
        get() = if (translationMode == OcrTranslationMode.ORIGINAL) {
            pages
        } else {
            pages.map { page ->
                val translated = translatedPages[page.pageNumber]
                if (translated != null) page.copy(text = translated) else page
            }
        }

    val hasAnyExtractedText: Boolean
        get() = pages.any { it.text.isNotBlank() }

    val totalCharacterCount: Int
        get() = displayedPages.sumOf { it.text.trim().length }

    /**
     * True when the user picked Hindi under OCR Language on an image whose extracted text
     * contains only English/Latin script (no Devanagari), indicating they likely want Hindi translation.
     */
    val showHindiTranslationHint: Boolean
        get() {
            if (selectedLanguage != OcrLanguage.HINDI) return false
            if (translationMode != OcrTranslationMode.ORIGINAL) return false
            if (isProcessing || isTranslating || !hasAnyExtractedText) return false
            val combined = pages.joinToString(" ") { it.text }
            val hasDevanagari = combined.any { it in '\u0900'..'\u097F' }
            val hasLatin = combined.any { it in 'A'..'Z' || it in 'a'..'z' }
            return !hasDevanagari && hasLatin
        }
}

sealed interface OcrEvent {
    data class CopyText(val text: String, val isSinglePage: Boolean) : OcrEvent
    data class SharePlainText(val text: String, val subject: String) : OcrEvent
    data class ShareTxtFile(val file: File) : OcrEvent
    data class SavedTxtSuccess(val displayName: String, val sizeBytes: Long) : OcrEvent
    data class SavedWithDocumentSuccess(val documentName: String) : OcrEvent
    data class Notice(val reason: OcrFailureReason) : OcrEvent
    data class Error(val reason: OcrFailureReason) : OcrEvent
}

data class OcrPdfLaunchRequest(
    val pdfFile: File,
    val displayName: String,
    val sourceUri: Uri?,
    val linkedFileName: String?,
)
