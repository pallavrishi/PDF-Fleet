package com.example.editor

import android.net.Uri
import com.example.convert.CompressionLevel
import com.example.signature.SavedSignature
import com.example.tools.HeaderFooterConfig
import com.example.tools.PageNumberConfig
import com.example.tools.WatermarkColorPreset
import com.example.tools.WatermarkConfig
import com.example.tools.WatermarkImageScale
import com.example.tools.WatermarkPosition
import com.example.tools.WatermarkType
import com.example.viewer.PdfPageDimensions
import java.io.File
import java.util.UUID

enum class EditorTab {
    EDIT,
    PAGE,
    ANNOTATE,
    SIGN,
    EXPORT,
}

enum class EditorTool {
    SELECT,
    ADD_TEXT,
    EDIT_TEXT_OVERLAY,
    ADD_IMAGE,
    SHAPE_ARROW,
    SHAPE_RECT,
    SHAPE_CIRCLE,
    SHAPE_LINE,
    HIGHLIGHT,
    UNDERLINE,
    STRIKETHROUGH,
    DRAW,
    ERASER,
    COMMENT,
}

enum class EditorFontFamily {
    SANS,
    SERIF,
    MONO,
}

enum class EditorTextAlign {
    LEFT,
    CENTER,
    RIGHT,
}

enum class EditorShapeType {
    ARROW,
    RECTANGLE,
    CIRCLE,
    LINE,
}

enum class EditorMarkupType {
    HIGHLIGHT,
    UNDERLINE,
    STRIKETHROUGH,
}

data class NormalizedPoint(
    val x: Float,
    val y: Float,
)

/**
 * Base class for all objects & annotations placed on a PDF page.
 * All coordinates are normalized (0f..1f) relative to the visual page width and height
 * so they remain accurate across zoom levels, screen sizes, preview, and PDF export.
 */
sealed interface PdfEditorObject {
    val id: String
    val pageIndex: Int
}

data class TextBoxObject(
    override val id: String = UUID.randomUUID().toString(),
    override val pageIndex: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val text: String,
    val fontFamily: EditorFontFamily = EditorFontFamily.SANS,
    val fontSizePt: Float = 16f,
    val textColorArgb: Int = 0xFF111827.toInt(),
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val alignment: EditorTextAlign = EditorTextAlign.LEFT,
    /** 0 means transparent background (no box fill). */
    val backgroundColorArgb: Int = 0x00000000,
    /**
     * True when created via "Edit Text" (overlay mode): covers underlying PDF text
     * with an opaque cover rectangle and draws the new text on top.
     */
    val isOverlayCover: Boolean = false,
) : PdfEditorObject

data class ImageObject(
    override val id: String = UUID.randomUUID().toString(),
    override val pageIndex: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val rotationDeg: Float = 0f,
    /** Local filename inside the draft's images directory so autosave recovery works offline. */
    val imageFileName: String,
    /** True when placed as a signature from the Sign tab. */
    val isSignature: Boolean = false,
) : PdfEditorObject

enum class EditorStampPreset(val defaultColorArgb: Int) {
    APPROVED(0xFF00BF63.toInt()),
    CONFIDENTIAL(0xFFDC2626.toInt()),
    DRAFT(0xFFEA580C.toInt()),
    CUSTOM(0xFF2563EB.toInt()),
    DATE_TIME(0xFF1F2937.toInt()),
}

data class StampObject(
    override val id: String = UUID.randomUUID().toString(),
    override val pageIndex: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val rotationDeg: Float = -10f,
    val text: String,
    val preset: EditorStampPreset = EditorStampPreset.APPROVED,
    val colorArgb: Int = EditorStampPreset.APPROVED.defaultColorArgb,
    val showBorder: Boolean = true,
) : PdfEditorObject

data class ShapeObject(
    override val id: String = UUID.randomUUID().toString(),
    override val pageIndex: Int,
    val shapeType: EditorShapeType,
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val colorArgb: Int = 0xFF00BF63.toInt(),
    val strokeWidthPt: Float = 3f,
) : PdfEditorObject {
    val minX: Float get() = minOf(startX, endX)
    val maxX: Float get() = maxOf(startX, endX)
    val minY: Float get() = minOf(startY, endY)
    val maxY: Float get() = maxOf(startY, endY)
}

data class MarkupObject(
    override val id: String = UUID.randomUUID().toString(),
    override val pageIndex: Int,
    val markupType: EditorMarkupType,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val colorArgb: Int = 0xFFFFEB3B.toInt(),
) : PdfEditorObject

/**
 * Computes normalized bounding box for a Highlight, Underline, or Strikethrough drag gesture
 * so single-line horizontal drags align accurately to the finger trajectory instead of shifting below it.
 */
fun computeMarkupNormalizedBounds(
    markupType: EditorMarkupType,
    x1: Float,
    y1: Float,
    x2: Float,
    y2: Float,
): QuadBounds {
    val sx1 = if (x1.isFinite()) x1.coerceIn(0f, 1f) else 0.1f
    val sy1 = if (y1.isFinite()) y1.coerceIn(0f, 1f) else 0.1f
    val sx2 = if (x2.isFinite()) x2.coerceIn(0f, 1f) else sx1
    val sy2 = if (y2.isFinite()) y2.coerceIn(0f, 1f) else sy1
    val rawW = kotlin.math.abs(sx2 - sx1)
    val rawH = kotlin.math.abs(sy2 - sy1)
    val w = rawW.coerceIn(0.03f, 0.97f)
    val left = minOf(sx1, sx2).coerceIn(0.005f, (0.995f - w).coerceAtLeast(0.005f))

    val defaultStripH = when (markupType) {
        EditorMarkupType.HIGHLIGHT -> 0.028f
        EditorMarkupType.UNDERLINE -> 0.024f
        EditorMarkupType.STRIKETHROUGH -> 0.026f
    }
    val h: Float
    val top: Float
    if (rawH < defaultStripH) {
        h = defaultStripH
        val midY = (sy1 + sy2) * 0.5f
        val idealTop = when (markupType) {
            EditorMarkupType.UNDERLINE -> midY - h
            EditorMarkupType.HIGHLIGHT,
            EditorMarkupType.STRIKETHROUGH,
            -> midY - h * 0.5f
        }
        top = idealTop.coerceIn(0.005f, (0.995f - h).coerceAtLeast(0.005f))
    } else {
        h = rawH.coerceIn(0.02f, 0.97f)
        top = minOf(sy1, sy2).coerceIn(0.005f, (0.995f - h).coerceAtLeast(0.005f))
    }
    return QuadBounds(
        left = left,
        top = top,
        right = (left + w).coerceAtMost(0.995f),
        bottom = (top + h).coerceAtMost(0.995f),
    )
}

data class FreehandStrokeObject(
    override val id: String = UUID.randomUUID().toString(),
    override val pageIndex: Int,
    val points: List<NormalizedPoint>,
    val colorArgb: Int = 0xFFEF4444.toInt(),
    val strokeWidthPt: Float = 3f,
) : PdfEditorObject {
    fun bounds(): QuadBounds {
        if (points.isEmpty()) return QuadBounds(0f, 0f, 0f, 0f)
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (p in points) {
            if (p.x < minX) minX = p.x
            if (p.y < minY) minY = p.y
            if (p.x > maxX) maxX = p.x
            if (p.y > maxY) maxY = p.y
        }
        return QuadBounds(minX, minY, maxX, maxY)
    }
}

data class QuadBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

data class CommentNoteObject(
    override val id: String = UUID.randomUUID().toString(),
    override val pageIndex: Int,
    val x: Float,
    val y: Float,
    val text: String,
    val colorArgb: Int = 0xFFF59E0B.toInt(),
    val createdAtMs: Long = System.currentTimeMillis(),
) : PdfEditorObject

data class EditorDocumentSession(
    val draftId: String,
    val sourceKey: String,
    val sourceDisplayName: String,
    val workingPdfFile: File,
    val fileSizeBytes: Long,
    val pageCount: Int,
    val pageDimensions: List<PdfPageDimensions>,
)

data class EditorDraftSummary(
    val draftId: String,
    val sourceKey: String,
    val displayName: String,
    val updatedAtMs: Long,
    val objectCount: Int,
    val currentPage: Int,
)

data class EditorToolStyle(
    val fontFamily: EditorFontFamily = EditorFontFamily.SANS,
    val fontSizePt: Float = 16f,
    val textColorArgb: Int = 0xFF111827.toInt(),
    val textBackgroundArgb: Int = 0x00000000,
    val overlayCoverColorArgb: Int = 0xFFFFFFFF.toInt(),
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val textAlign: EditorTextAlign = EditorTextAlign.LEFT,
    val shapeColorArgb: Int = 0xFF00BF63.toInt(),
    val shapeStrokePt: Float = 3f,
    val markupColorArgb: Int = 0xFFFFEB3B.toInt(),
    val penColorArgb: Int = 0xFFEF4444.toInt(),
    val penSizePt: Float = 3f,
    val commentColorArgb: Int = 0xFFF59E0B.toInt(),
)

data class EditorProgress(
    val currentPage: Int,
    val totalPages: Int,
    val isExporting: Boolean = true,
)

data class EditorSavedResult(
    val savedFile: File,
    val viewerUri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val editedPagesCount: Int,
    val totalObjectsCount: Int,
)

enum class EditorFailureReason {
    CORRUPTED_FILE,
    PASSWORD_PROTECTED,
    LOW_STORAGE,
    OUT_OF_MEMORY,
    READ_FAILED,
    IMAGE_READ_FAILED,
    SAVE_FAILED,
    CANNOT_DELETE_LAST_PAGE,
    EMPTY_PASSWORD,
    INVALID_PAGE_SELECTION,
    PAGE_OPERATION_FAILED,
    PRINT_FAILED,
}

sealed interface EditorEvent {
    data object Cancelled : EditorEvent
    data class Error(val reason: EditorFailureReason) : EditorEvent
    data object DraftRecovered : EditorEvent
    data object DraftAutosaved : EditorEvent
    data class PageOperationDone(val messageRes: Int) : EditorEvent
    data class ExtractedPdfSaved(val file: File, val pageCount: Int) : EditorEvent
    data class ReadyToShareExport(val file: File) : EditorEvent
    data class ReadyToPrintExport(val file: File, val displayName: String, val pageCount: Int) : EditorEvent
}

// --- Stage 4b: Watermark (reuses Stage 3c WatermarkConfig), Page Tab & Export Tab models ---

data class EditorWatermarkState(
    val enabled: Boolean = false,
    val type: WatermarkType = WatermarkType.TEXT,
    val text: String = "CONFIDENTIAL",
    val fontSizePt: Float = 36f,
    val colorPreset: WatermarkColorPreset = WatermarkColorPreset.GRAY,
    val opacity: Float = 0.28f,
    val position: WatermarkPosition = WatermarkPosition.CENTER_DIAGONAL,
    val imageFileName: String? = null,
    val imageScale: WatermarkImageScale = WatermarkImageScale.MEDIUM,
    val applyToAllPages: Boolean = true,
    val targetPageIndex: Int? = null,
) {
    fun appliesToPage(pageIndex: Int): Boolean {
        if (!enabled) return false
        return applyToAllPages || targetPageIndex == pageIndex
    }

    fun toWatermarkConfig(totalPages: Int): WatermarkConfig {
        val selected = if (applyToAllPages) {
            emptySet()
        } else {
            val idx = (targetPageIndex ?: 0).coerceIn(0, (totalPages - 1).coerceAtLeast(0))
            setOf(idx)
        }
        return WatermarkConfig(
            type = type,
            text = text,
            fontSizePt = fontSizePt,
            colorPreset = colorPreset,
            opacity = opacity,
            position = position,
            imageUri = null,
            imageScale = imageScale,
            applyToAllPages = applyToAllPages,
            selectedPageIndices = selected,
        )
    }
}

data class EditorPageNumbersState(
    val enabled: Boolean = false,
    val config: PageNumberConfig = PageNumberConfig(),
)

data class EditorHeaderFooterState(
    val enabled: Boolean = false,
    val config: HeaderFooterConfig = HeaderFooterConfig(),
) {
    val hasActiveContent: Boolean
        get() = enabled && (config.headerText.isNotBlank() || config.footerText.isNotBlank())
}

enum class EditorPageSizePreset {
    KEEP_CURRENT,
    A4,
    LETTER,
    CUSTOM,
}

enum class EditorPageOrientation {
    PORTRAIT,
    LANDSCAPE,
}

enum class EditorPageMarginPreset(val marginPt: Float) {
    NONE(0f),
    SMALL(18f),
    MEDIUM(36f),
    LARGE(54f),
}

data class EditorPageCropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
) {
    val isFull: Boolean
        get() = left <= 0.005f && top <= 0.005f && right >= 0.995f && bottom >= 0.995f
}

data class EditorExportOptions(
    val compressEnabled: Boolean = false,
    val compressionLevel: CompressionLevel = CompressionLevel.BALANCED,
    val passwordProtectEnabled: Boolean = false,
    val password: String = "",
    val flattenAnnotations: Boolean = false,
)

data class PendingTextDialogRequest(
    val existingObjectId: String? = null,
    val isOverlayCover: Boolean = false,
    val pageIndex: Int,
    val normX: Float,
    val normY: Float,
    val initialWidth: Float? = null,
    val initialHeight: Float? = null,
    val detectedSource: DetectedTextSource? = null,
    val initialText: String = "",
    val fontFamily: EditorFontFamily = EditorFontFamily.SANS,
    val fontSizePt: Float = 16f,
    val textColorArgb: Int = 0xFF111827.toInt(),
    val backgroundColorArgb: Int = 0x00000000,
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val alignment: EditorTextAlign = EditorTextAlign.LEFT,
)

data class PendingCommentDialogRequest(
    val existingCommentId: String? = null,
    val pageIndex: Int,
    val normX: Float,
    val normY: Float,
    val initialText: String = "",
    val colorArgb: Int = 0xFFF59E0B.toInt(),
    val createdAtMs: Long = System.currentTimeMillis(),
)

data class PdfEditorUiState(
    val session: EditorDocumentSession? = null,
    val sessionRevision: Int = 0,
    val isLoadingDocument: Boolean = false,
    val currentPage: Int = 0,
    val zoomScale: Float = 1f,
    val activeTab: EditorTab = EditorTab.EDIT,
    val activeTool: EditorTool = EditorTool.SELECT,
    val style: EditorToolStyle = EditorToolStyle(),
    val objects: List<PdfEditorObject> = emptyList(),
    val watermark: EditorWatermarkState = EditorWatermarkState(),
    val pageNumbers: EditorPageNumbersState = EditorPageNumbersState(),
    val headerFooter: EditorHeaderFooterState = EditorHeaderFooterState(),
    val exportOptions: EditorExportOptions = EditorExportOptions(),
    val savedSignatures: List<SavedSignature> = emptyList(),
    val hasPageStructuralChanges: Boolean = false,
    val selectedObjectId: String? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val hasUnsavedChanges: Boolean = false,
    val lastAutosaveMs: Long? = null,
    val recoverableDraft: EditorDraftSummary? = null,
    val pendingTextDialog: PendingTextDialogRequest? = null,
    val pendingCommentDialog: PendingCommentDialogRequest? = null,
    val isDetectingText: Boolean = false,
    val pendingNoTextFoundAt: NormalizedPoint? = null,
    val isNotesListOpen: Boolean = false,
    val isPreviewOpen: Boolean = false,
    val outputFileName: String = "",
    val progress: EditorProgress? = null,
    val isPageOpInProgress: Boolean = false,
    val savedResult: EditorSavedResult? = null,
) {
    val currentPageObjects: List<PdfEditorObject>
        get() = objects.filter { it.pageIndex == currentPage }

    val selectedObject: PdfEditorObject?
        get() = selectedObjectId?.let { id -> objects.firstOrNull { it.id == id } }

    val currentPageComments: List<CommentNoteObject>
        get() = objects.filterIsInstance<CommentNoteObject>().filter { it.pageIndex == currentPage }
}

object EditorColorPalettes {
    val inkColors: List<Int> = listOf(
        0xFF111827.toInt(), // Charcoal Black
        0xFF00BF63.toInt(), // Smart Doc Green
        0xFF2563EB.toInt(), // Blue
        0xFFDC2626.toInt(), // Red
        0xFFEA580C.toInt(), // Orange
        0xFF7C3AED.toInt(), // Purple
        0xFF4B5563.toInt(), // Slate Gray
        0xFFFFFFFF.toInt(), // White
    )

    val textBackgroundColors: List<Int> = listOf(
        0x00000000,         // Transparent / None
        0xFFFFFFFF.toInt(), // Solid White
        0xFFFFFBEB.toInt(), // Warm Paper Cream
        0xFFE3F9ED.toInt(), // Soft Smart Green
        0xFFF3F4F6.toInt(), // Light Gray
        0xFFFEF3C7.toInt(), // Soft Yellow
        0xFF111827.toInt(), // Dark Charcoal
    )

    val overlayCoverColors: List<Int> = listOf(
        0xFFFFFFFF.toInt(), // Pure White (default)
        0xFFFAF9F6.toInt(), // Off-White Paper
        0xFFFFFBEB.toInt(), // Warm Cream Scan
        0xFFF3F4F6.toInt(), // Light Gray
        0xFFE3F9ED.toInt(), // Soft Green
    )

    val markupColors: List<Int> = listOf(
        0xFFFFEB3B.toInt(), // Yellow
        0xFF00BF63.toInt(), // Smart Green
        0xFF38BDF8.toInt(), // Sky Blue
        0xFFF472B6.toInt(), // Pink
        0xFFFB923C.toInt(), // Orange
        0xFFEF4444.toInt(), // Red
    )

    val pageBackgroundColors: List<Int> = listOf(
        0xFFFFFFFF.toInt(), // Pure White
        0xFFFFFBEB.toInt(), // Warm Cream
        0xFFF3F4F6.toInt(), // Soft Gray
        0xFFE8FAF0.toInt(), // Soft Mint Green
        0xFFEFF6FF.toInt(), // Soft Sky Blue
        0xFFFEF9C3.toInt(), // Soft Yellow
    )

    val stampColors: List<Int> = listOf(
        0xFF00BF63.toInt(), // Approved Green
        0xFFDC2626.toInt(), // Confidential Red
        0xFFEA580C.toInt(), // Draft Orange
        0xFF2563EB.toInt(), // Official Blue
        0xFF1F2937.toInt(), // Formal Charcoal
        0xFF7C3AED.toInt(), // Violet
    )
}
