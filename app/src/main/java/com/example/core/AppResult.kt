package com.example.core

import androidx.annotation.StringRes
import com.example.R

/**
 * Typed result wrapper for Stage 0+ asynchronous document, scanner, and storage operations.
 */
sealed interface AppResult<out T> {
    data object Loading : AppResult<Nothing>
    data class Success<T>(val data: T) : AppResult<T>
    data class Error(val error: AppError, val cause: Throwable? = null) : AppResult<Nothing>
}

/**
 * Domain-level errors mapped cleanly to localized English & Hindi user messages.
 */
sealed class AppError(@StringRes val messageRes: Int) {
    data object CorruptedFile : AppError(R.string.error_file_corrupted)
    data object PasswordProtected : AppError(R.string.error_file_password_protected)
    data object PermissionDenied : AppError(R.string.error_permission_denied)
    data object OperationCancelled : AppError(R.string.error_operation_cancelled)
    data object Unexpected : AppError(R.string.error_generic)
}
