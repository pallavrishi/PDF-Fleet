package com.example.manage

import android.net.Uri
import java.io.File

enum class ManageFailureReason {
    CORRUPTED_FILE,
    PASSWORD_PROTECTED,
    ALREADY_PASSWORD_PROTECTED,
    NOT_PASSWORD_PROTECTED,
    WRONG_PASSWORD,
    LOW_STORAGE,
    EMPTY_RESULT,
    INVALID_PAGE_RANGE,
    SAVE_FAILED,
    READ_FAILED,
}

enum class PdfPageToolMode {
    ROTATE,
    DELETE,
    REORDER,
    EXTRACT,
}

data class ManagePdfSource(
    val id: String,
    val file: File,
    val displayName: String,
    val sizeBytes: Long,
    val pageCount: Int,
    val isFromMyDocuments: Boolean = false,
    val sourceUri: Uri? = null,
)

data class PageTransformSpec(
    val originalPageIndex: Int,
    val addedRotationDegrees: Int = 0,
)

data class ManageProgress(
    val currentStep: Int,
    val totalSteps: Int,
)

data class ManageSavedResult(
    val displayName: String,
    val fileSizeBytes: Long,
    val viewerUri: Uri,
    val shareFile: File,
    val createdCount: Int = 1,
    val isLocked: Boolean = false,
)

sealed interface ManagePdfInspectionResult {
    data class Success(val source: ManagePdfSource) : ManagePdfInspectionResult
    data class PasswordProtected(
        val file: File,
        val displayName: String,
        val sizeBytes: Long,
    ) : ManagePdfInspectionResult
    data class Failure(val reason: ManageFailureReason) : ManagePdfInspectionResult
}

sealed interface ManageOperationResult {
    data class Success(val savedFile: File) : ManageOperationResult
    data class Failure(val reason: ManageFailureReason) : ManageOperationResult
}

sealed interface ManageMultiOperationResult {
    data class Success(val savedFiles: List<File>) : ManageMultiOperationResult
    data class Failure(val reason: ManageFailureReason) : ManageMultiOperationResult
}
