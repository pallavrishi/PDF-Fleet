package com.example.stage5a

import android.net.Uri
import java.io.File
import java.util.UUID

enum class Stage5aFailureReason {
    CORRUPTED_FILE,
    PASSWORD_PROTECTED,
    LOW_STORAGE,
    OUT_OF_MEMORY,
    READ_FAILED,
    SAVE_FAILED,
    EMPTY_INPUT,
    NO_REDACTIONS,
    INVALID_INPUT,
    FORM_ENCODING_UNSUPPORTED,
}

sealed interface Stage5aEvent {
    data object Cancelled : Stage5aEvent
    data class Error(val reason: Stage5aFailureReason) : Stage5aEvent
}

data class Stage5aProgress(
    val currentStep: Int,
    val totalSteps: Int,
)

data class Stage5aSavedResult(
    val displayName: String,
    val savedFile: File,
    val viewerUri: Uri,
    val fileSizeBytes: Long,
    val subtitleNote: String? = null,
)

// ==================== 1. PDF FORM FILLER ====================

enum class FormFieldType {
    TEXT,
    CHECKBOX,
    RADIO,
    DROPDOWN,
}

data class FormFieldOption(
    val exportValue: String,
    val displayLabel: String,
)

data class PdfFormFieldItem(
    val fullyQualifiedName: String,
    val displayLabel: String,
    val type: FormFieldType,
    val pageIndex: Int, // 0-based, or -1 if unknown
    val textValue: String = "",
    val isChecked: Boolean = false,
    val selectedOption: String = "",
    val options: List<FormFieldOption> = emptyList(),
    val isMultiline: Boolean = false,
    val isReadOnly: Boolean = false,
)

sealed interface FormInspectionOutcome {
    data class Success(val fields: List<PdfFormFieldItem>) : FormInspectionOutcome
    data class Failure(val reason: Stage5aFailureReason) : FormInspectionOutcome
}

sealed interface FormSaveOutcome {
    data class Success(val savedFile: File, val updatedCount: Int) : FormSaveOutcome
    data class Failure(val reason: Stage5aFailureReason) : FormSaveOutcome
}

// ==================== 2. SECURE REDACTION ====================

/**
 * Normalized coordinates in top-left visual page space [0f..1f].
 */
data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)

    fun isValid(): Boolean = width >= 0.004f && height >= 0.004f
}

data class RedactionBox(
    val id: String = UUID.randomUUID().toString(),
    val pageIndex: Int,
    val rect: NormalizedRect,
    val sourceLabel: String? = null,
)

data class RedactionSearchMatch(
    val id: String = UUID.randomUUID().toString(),
    val pageIndex: Int,
    val matchedText: String,
    val contextSnippet: String,
    val rect: NormalizedRect,
)

sealed interface RedactionSearchOutcome {
    data class Success(
        val matches: List<RedactionSearchMatch>,
        val hasNoTextLayer: Boolean,
    ) : RedactionSearchOutcome
    data class Failure(val reason: Stage5aFailureReason) : RedactionSearchOutcome
}

sealed interface RedactionSaveOutcome {
    data class Success(
        val savedFile: File,
        val redactedPageCount: Int,
        val totalBoxesCount: Int,
    ) : RedactionSaveOutcome
    data class Failure(val reason: Stage5aFailureReason) : RedactionSaveOutcome
}

// ==================== 3. BOOKMARKS & TOC ====================

data class PdfBookmarkItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val pageIndex: Int, // 0-based target page
    val level: Int = 0, // 0 = top-level, 1 = child indent
)

sealed interface BookmarksInspectionOutcome {
    data class Success(val bookmarks: List<PdfBookmarkItem>) : BookmarksInspectionOutcome
    data class Failure(val reason: Stage5aFailureReason) : BookmarksInspectionOutcome
}

sealed interface BookmarksSaveOutcome {
    data class Success(val savedFile: File, val bookmarkCount: Int) : BookmarksSaveOutcome
    data class Failure(val reason: Stage5aFailureReason) : BookmarksSaveOutcome
}

// ==================== 4. METADATA EDITOR ====================

data class PdfMetadataInfo(
    val title: String = "",
    val author: String = "",
    val subject: String = "",
    val keywords: String = "",
    val creator: String = "",
    val producer: String = "",
)

sealed interface MetadataInspectionOutcome {
    data class Success(val metadata: PdfMetadataInfo) : MetadataInspectionOutcome
    data class Failure(val reason: Stage5aFailureReason) : MetadataInspectionOutcome
}

sealed interface MetadataSaveOutcome {
    data class Success(val savedFile: File) : MetadataSaveOutcome
    data class Failure(val reason: Stage5aFailureReason) : MetadataSaveOutcome
}

// ==================== 5. COMPARE PDF ====================

enum class DiffLineType {
    UNCHANGED,
    ADDED,
    REMOVED,
}

data class DiffLine(
    val type: DiffLineType,
    val text: String,
)

data class PageCompareResult(
    val pageNumber: Int, // 1-based
    val existsInFirst: Boolean,
    val existsInSecond: Boolean,
    val firstCharCount: Int,
    val secondCharCount: Int,
    val lines: List<DiffLine>,
    val addedCount: Int,
    val removedCount: Int,
) {
    val hasDifferences: Boolean
        get() = addedCount > 0 || removedCount > 0 || !existsInFirst || !existsInSecond
}

data class PdfCompareSummary(
    val firstName: String,
    val secondName: String,
    val firstPageCount: Int,
    val secondPageCount: Int,
    val firstLikelyScanned: Boolean,
    val secondLikelyScanned: Boolean,
    val pages: List<PageCompareResult>,
    val totalAddedLines: Int,
    val totalRemovedLines: Int,
    val changedPageCount: Int,
)

sealed interface ComparePdfOutcome {
    data class Success(val summary: PdfCompareSummary) : ComparePdfOutcome
    data class Failure(val reason: Stage5aFailureReason) : ComparePdfOutcome
}

data class CompareReportLabels(
    val reportTitle: String,
    val disclaimer: String,
    val docALabel: String,
    val docBLabel: String,
    val summaryPagesFormat: String,
    val summaryChangesFormat: String,
    val pageHeaderFormat: String,
    val identicalLabel: String,
    val missingInALabel: String,
    val missingInBLabel: String,
)

sealed interface CompareReportSaveOutcome {
    data class Success(val savedFile: File) : CompareReportSaveOutcome
    data class Failure(val reason: Stage5aFailureReason) : CompareReportSaveOutcome
}
