package com.example.signature

import android.net.Uri
import java.io.File
import java.util.UUID

enum class SignatureSourceType {
    DRAW,
    TYPE,
    IMAGE,
}

enum class TypedSignatureStyle {
    CLASSIC_SCRIPT,
    ELEGANT_CURSIVE,
    FORMAL_SERIF,
    MODERN_CLEAN,
}

data class SignaturePoint(
    val x: Float,
    val y: Float,
)

data class SignatureStroke(
    val points: List<SignaturePoint>,
    val colorArgb: Int,
    val strokeWidthPx: Float,
)

data class SavedSignature(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val fileName: String,
    val sourceType: SignatureSourceType,
    val createdAtMs: Long = System.currentTimeMillis(),
    val aspectRatio: Float = 2.6f,
)

enum class SignatureFailureReason {
    EMPTY_SIGNATURE,
    IMAGE_READ_FAILED,
    LOW_STORAGE,
    OUT_OF_MEMORY,
    SAVE_FAILED,
}

sealed interface SignatureEvent {
    data object Saved : SignatureEvent
    data object Deleted : SignatureEvent
    data class Error(val reason: SignatureFailureReason) : SignatureEvent
}

object SignatureInkPalette {
    val colors: List<Int> = listOf(
        0xFF111827.toInt(), // Deep Ink Black
        0xFF1D4ED8.toInt(), // Royal Signature Blue
        0xFF1E3A8A.toInt(), // Classic Navy Ink
        0xFF047857.toInt(), // Dark Emerald Green
        0xFFDC2626.toInt(), // Stamp Crimson Red
    )
}

data class CreateSignUiState(
    val savedSignatures: List<SavedSignature> = emptyList(),
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val activeTab: SignatureSourceType = SignatureSourceType.DRAW,
    val signatureName: String = "",
    val inkColorArgb: Int = SignatureInkPalette.colors.first(),
    val drawStrokeWidthDp: Float = 3.5f,
    val typedText: String = "",
    val typedStyle: TypedSignatureStyle = TypedSignatureStyle.CLASSIC_SCRIPT,
    val pickedImageUri: Uri? = null,
    val removeImageBackground: Boolean = true,
    val backgroundThreshold: Int = 205,
    val isCreatorSheetOpen: Boolean = false,
    val lastSavedFile: File? = null,
)
