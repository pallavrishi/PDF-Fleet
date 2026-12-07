package com.example.stage6

import android.net.Uri
import java.io.File

enum class AiTextSource {
    PDF_TEXT_LAYER,
    SAVED_OCR,
    ON_DEVICE_OCR,
    SCANNED_NEEDS_OCR,
    EMPTY,
}

enum class AiSummaryType {
    SHORT,
    DETAILED,
    KEY_POINTS,
    CHAPTER_WISE,
}

enum class AiOutputLanguage {
    ENGLISH,
    HINDI,
}

enum class AiErrorReason {
    NO_INTERNET,
    RATE_LIMIT_QUOTA,
    DAILY_LIMIT_REACHED,
    COOLDOWN_ACTIVE,
    EMPTY_TEXT,
    SCANNED_NEEDS_OCR,
    CANCELLED,
    PASSWORD_PROTECTED,
    CORRUPTED_FILE,
    TIMEOUT,
    APP_CHECK_OR_CONFIG,
    SERVER_ERROR,
    SAVE_FAILED,
}

data class AiPdfPage(
    val pageNumber: Int,
    val text: String,
)

data class AiDocumentContext(
    val docKey: String,
    val workingFile: File,
    val originalLocalFile: File? = null,
    val displayName: String,
    val sizeBytes: Long,
    val totalPages: Int,
    val pages: List<AiPdfPage>,
    val textSource: AiTextSource,
    val totalChars: Int,
    val isLargeDocument: Boolean = false,
) {
    val hasUsableText: Boolean
        get() = textSource != AiTextSource.SCANNED_NEEDS_OCR &&
            textSource != AiTextSource.EMPTY &&
            pages.any { it.text.isNotBlank() }

    val nonEmptyPageCount: Int
        get() = pages.count { it.text.isNotBlank() }
}

data class AiChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val pageReferences: List<Int> = emptyList(),
    val isError: Boolean = false,
)

data class AiInclusionNotice(
    val includedPagesCount: Int,
    val totalPages: Int,
    val chunkCount: Int = 1,
    val isTruncated: Boolean = false,
    val pageRangeSummary: String = "",
)

data class AiProgressInfo(
    val currentStep: Int,
    val totalSteps: Int,
    val isOcr: Boolean = false,
    val isChunkedSummary: Boolean = false,
)

data class AiSavedSummaryFile(
    val file: File,
    val viewerUri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val isPdf: Boolean,
)

data class AiChatUiState(
    val document: AiDocumentContext? = null,
    val isLoadingDocument: Boolean = false,
    val isRunningOcr: Boolean = false,
    val ocrProgress: AiProgressInfo? = null,
    val messages: List<AiChatMessage> = emptyList(),
    val inputText: String = "",
    val isGenerating: Boolean = false,
    val streamingAnswer: String = "",
    val inclusionNotice: AiInclusionNotice? = null,
    val errorReason: AiErrorReason? = null,
    val errorDetail: String? = null,
    val followUpSuggestions: List<String> = emptyList(),
    val dailyRemaining: Int = AiFreeTierGuard.DEFAULT_DAILY_LIMIT,
    val dailyLimit: Int = AiFreeTierGuard.DEFAULT_DAILY_LIMIT,
)

data class AiSummaryUiState(
    val document: AiDocumentContext? = null,
    val isLoadingDocument: Boolean = false,
    val isRunningOcr: Boolean = false,
    val ocrProgress: AiProgressInfo? = null,
    val summaryType: AiSummaryType = AiSummaryType.SHORT,
    val outputLanguage: AiOutputLanguage = AiOutputLanguage.ENGLISH,
    val isGenerating: Boolean = false,
    val summaryProgress: AiProgressInfo? = null,
    val streamingSummary: String = "",
    val summaryText: String = "",
    val isLoadedFromCache: Boolean = false,
    val inclusionNotice: AiInclusionNotice? = null,
    val isSavingFile: Boolean = false,
    val lastSavedFile: AiSavedSummaryFile? = null,
    val errorReason: AiErrorReason? = null,
    val errorDetail: String? = null,
    val dailyRemaining: Int = AiFreeTierGuard.DEFAULT_DAILY_LIMIT,
    val dailyLimit: Int = AiFreeTierGuard.DEFAULT_DAILY_LIMIT,
)

sealed interface AiConsentModalState {
    data object None : AiConsentModalState

    data object FirstUseConsent : AiConsentModalState

    data class DocumentSendConfirm(
        val displayName: String,
        val totalPages: Int,
        val includedPagesCount: Int,
        val isTruncated: Boolean,
        val isSummaryAction: Boolean,
    ) : AiConsentModalState
}

sealed interface Stage6Event {
    data class CopyText(val text: String) : Stage6Event
    data class ShareText(val text: String, val subject: String) : Stage6Event
    data class SavedSummaryFile(val saved: AiSavedSummaryFile) : Stage6Event
    data object ChatCleared : Stage6Event
    data object RequestCancelled : Stage6Event
    data object ConsentWithdrawn : Stage6Event
    data class Error(val reason: AiErrorReason, val detail: String? = null) : Stage6Event
}
