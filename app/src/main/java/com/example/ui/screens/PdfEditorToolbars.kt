package com.example.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowOutward
import androidx.compose.material.icons.filled.AutoFixNormal
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Comment
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.HorizontalRule
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Pages
import androidx.compose.material.icons.filled.PanoramaFishEye
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Rotate90DegreesCcw
import androidx.compose.material.icons.filled.Rotate90DegreesCw
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.editor.CommentNoteObject
import com.example.editor.EditorColorPalettes
import com.example.editor.EditorDocumentSession
import com.example.editor.EditorExportOptions
import com.example.editor.EditorHeaderFooterState
import com.example.editor.EditorPageNumbersState
import com.example.editor.EditorTab
import com.example.editor.EditorTool
import com.example.editor.EditorToolStyle
import com.example.editor.EditorWatermarkState
import com.example.editor.ImageObject
import com.example.editor.MarkupObject
import com.example.editor.PdfEditorObject
import com.example.editor.ShapeObject
import com.example.editor.StampObject
import com.example.editor.TextBoxObject
import com.example.ui.components.ComingSoonBadge
import com.example.ui.theme.LocalSmartDocColors
import kotlin.math.roundToInt

/**
 * Always-visible Top Workspace Bar: Back, Title, Autosave status, Undo, Redo, Preview/Save.
 */
@Composable
fun PdfEditorTopBar(
    documentTitle: String,
    canUndo: Boolean,
    canRedo: Boolean,
    hasAutosavedDraft: Boolean,
    onBack: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onPreviewSave: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(extended.softHeaderBrush)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("editor_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.viewer_back_desc),
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = documentTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (hasAutosavedDraft) {
                    Text(
                        text = stringResource(R.string.editor_autosave_saved_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }

            IconButton(
                onClick = onUndo,
                enabled = canUndo,
                modifier = Modifier
                    .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                    .testTag("editor_undo_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Undo,
                    contentDescription = stringResource(R.string.editor_action_undo),
                    tint = if (canUndo) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                )
            }

            IconButton(
                onClick = onRedo,
                enabled = canRedo,
                modifier = Modifier
                    .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                    .testTag("editor_redo_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Redo,
                    contentDescription = stringResource(R.string.editor_action_redo),
                    tint = if (canRedo) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                )
            }

            Button(
                onClick = onPreviewSave,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                ),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .padding(end = 6.dp)
                    .defaultMinSize(minHeight = 40.dp)
                    .testTag("editor_preview_save_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Save,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.editor_action_save),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        HorizontalDivider(color = extended.cardBorder)
    }
}

/**
 * Always-visible compact strip for Page Navigation (Prev, Page X/N, Next) and Zoom (-, %, +).
 */
@Composable
fun PdfEditorPageAndZoomStrip(
    currentPage: Int,
    pageCount: Int,
    zoomScale: Float,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onOpenGoToPage: () -> Unit,
    onZoomOut: () -> Unit,
    onZoomIn: () -> Unit,
    onResetZoom: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("editor_page_zoom_bar"),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                // Page navigation
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onPrevPage,
                        enabled = currentPage > 0,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                            .testTag("editor_prev_page_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = stringResource(R.string.viewer_action_prev_page),
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onOpenGoToPage)
                            .testTag("editor_page_indicator_chip"),
                    ) {
                        Text(
                            text = stringResource(R.string.viewer_page_indicator, currentPage + 1, pageCount),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                    IconButton(
                        onClick = onNextPage,
                        enabled = currentPage < pageCount - 1,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                            .testTag("editor_next_page_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.viewer_action_next_page),
                        )
                    }
                }

                // Zoom controls
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onZoomOut,
                        enabled = zoomScale > 1.01f,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                            .testTag("editor_zoom_out_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ZoomOut,
                            contentDescription = stringResource(R.string.viewer_action_zoom_out),
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onResetZoom)
                            .testTag("editor_zoom_reset_chip"),
                    ) {
                        Text(
                            text = "${(zoomScale * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                    }
                    IconButton(
                        onClick = onZoomIn,
                        enabled = zoomScale < 3.49f,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                            .testTag("editor_zoom_in_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ZoomIn,
                            contentDescription = stringResource(R.string.viewer_action_zoom_in),
                        )
                    }
                }
            }
            HorizontalDivider(color = extended.cardBorder)
        }
    }
}

/**
 * Bottom Dock containing contextual options + active tab tools + 5-tab bar (Edit, Page, Annotate, Sign, Export).
 */
@Composable
fun PdfEditorBottomDock(
    session: EditorDocumentSession,
    currentPage: Int,
    activeTab: EditorTab,
    activeTool: EditorTool,
    style: EditorToolStyle,
    watermark: EditorWatermarkState,
    pageNumbers: EditorPageNumbersState = EditorPageNumbersState(),
    headerFooter: EditorHeaderFooterState = EditorHeaderFooterState(),
    exportOptions: EditorExportOptions,
    selectedObject: PdfEditorObject?,
    pageCommentsCount: Int,
    isDetectingText: Boolean = false,
    onSelectTab: (EditorTab) -> Unit,
    onSelectTool: (EditorTool) -> Unit,
    onAddImageClick: () -> Unit,
    onQuickPlaceTextHere: (Boolean) -> Unit,
    onOpenNotesList: () -> Unit,
    onUpdateStyle: ((EditorToolStyle) -> EditorToolStyle) -> Unit,
    onApplyStyleToSelected: ((PdfEditorObject) -> PdfEditorObject) -> Unit,
    onEditSelectedObject: () -> Unit,
    onRotateSelectedImageBy: (Float) -> Unit,
    onDeleteSelected: () -> Unit,
    // Stage 4b: Page tab actions
    onPageCropClick: () -> Unit,
    onPageRotateLeftClick: () -> Unit,
    onPageRotateRightClick: () -> Unit,
    onPageResizeClick: () -> Unit,
    onPageMarginsClick: () -> Unit,
    onPageBackgroundClick: () -> Unit,
    onPageAddBlankClick: () -> Unit,
    onPageAddFromGalleryClick: () -> Unit,
    onPageDuplicateClick: () -> Unit,
    onPageDeleteClick: () -> Unit,
    onPageReorderClick: () -> Unit,
    onPageExtractClick: () -> Unit,
    onPageOpenWatermarkDialog: () -> Unit,
    onPageOpenPageNumbersDialog: () -> Unit,
    onPageOpenHeaderFooterDialog: () -> Unit,
    // Stage 4b: Sign tab actions
    onSignOpenSignaturePicker: () -> Unit,
    onSignOpenDateTimeDialog: () -> Unit,
    onSignOpenStampDialog: () -> Unit,
    onSignOpenWatermarkDialog: () -> Unit,
    onSignClearWatermark: () -> Unit,
    // Stage 4b: Export tab actions
    onExportSaveAsNewPdf: () -> Unit,
    onExportPreview: () -> Unit,
    onExportOpenOptions: () -> Unit,
    onExportShare: () -> Unit,
    onExportPrint: () -> Unit,
) {
    val extended = LocalSmartDocColors.current

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("editor_bottom_dock"),
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(color = extended.cardBorder)

            // 1. Contextual bar & tools row per active tab (all 5 tabs live)
            when (activeTab) {
                EditorTab.EDIT -> {
                    EditTabContextualBar(
                        activeTool = activeTool,
                        style = style,
                        selectedObject = selectedObject,
                        isDetectingText = isDetectingText,
                        onQuickPlaceTextHere = onQuickPlaceTextHere,
                        onUpdateStyle = onUpdateStyle,
                        onApplyStyleToSelected = onApplyStyleToSelected,
                        onEditSelectedObject = onEditSelectedObject,
                        onRotateSelectedImageBy = onRotateSelectedImageBy,
                        onDeleteSelected = onDeleteSelected,
                    )
                    EditTabToolsRow(
                        activeTool = activeTool,
                        onSelectTool = onSelectTool,
                        onAddImageClick = onAddImageClick,
                    )
                }

                EditorTab.PAGE -> {
                    PageTabContextualBar(
                        session = session,
                        currentPage = currentPage,
                        watermark = watermark,
                        pageNumbers = pageNumbers,
                        headerFooter = headerFooter,
                        onRotateLeft = onPageRotateLeftClick,
                        onRotateRight = onPageRotateRightClick,
                    )
                    PageTabToolsRow(
                        canDeletePage = session.pageCount > 1,
                        hasWatermark = watermark.enabled,
                        hasPageNumbers = pageNumbers.enabled,
                        hasHeaderFooter = headerFooter.hasActiveContent,
                        onCropClick = onPageCropClick,
                        onRotateLeftClick = onPageRotateLeftClick,
                        onRotateRightClick = onPageRotateRightClick,
                        onResizeClick = onPageResizeClick,
                        onMarginsClick = onPageMarginsClick,
                        onBackgroundClick = onPageBackgroundClick,
                        onAddBlankClick = onPageAddBlankClick,
                        onAddFromGalleryClick = onPageAddFromGalleryClick,
                        onDuplicateClick = onPageDuplicateClick,
                        onDeleteClick = onPageDeleteClick,
                        onReorderClick = onPageReorderClick,
                        onExtractClick = onPageExtractClick,
                        onWatermarkClick = onPageOpenWatermarkDialog,
                        onPageNumbersClick = onPageOpenPageNumbersDialog,
                        onHeaderFooterClick = onPageOpenHeaderFooterDialog,
                    )
                }

                EditorTab.ANNOTATE -> {
                    AnnotateTabContextualBar(
                        activeTool = activeTool,
                        style = style,
                        selectedObject = selectedObject,
                        pageCommentsCount = pageCommentsCount,
                        onOpenNotesList = onOpenNotesList,
                        onUpdateStyle = onUpdateStyle,
                        onApplyStyleToSelected = onApplyStyleToSelected,
                        onEditSelectedObject = onEditSelectedObject,
                        onDeleteSelected = onDeleteSelected,
                    )
                    AnnotateTabToolsRow(
                        activeTool = activeTool,
                        pageCommentsCount = pageCommentsCount,
                        onSelectTool = onSelectTool,
                    )
                }

                EditorTab.SIGN -> {
                    SignTabContextualBar(
                        selectedObject = selectedObject,
                        watermark = watermark,
                        onRotateSelectedBy = onRotateSelectedImageBy,
                        onDeleteSelected = onDeleteSelected,
                        onEditWatermark = onSignOpenWatermarkDialog,
                        onClearWatermark = onSignClearWatermark,
                    )
                    SignTabToolsRow(
                        activeTool = activeTool,
                        hasWatermark = watermark.enabled,
                        onSelectTool = onSelectTool,
                        onOpenSignaturePicker = onSignOpenSignaturePicker,
                        onOpenDateTimeDialog = onSignOpenDateTimeDialog,
                        onOpenStampDialog = onSignOpenStampDialog,
                        onOpenWatermarkDialog = onSignOpenWatermarkDialog,
                    )
                }

                EditorTab.EXPORT -> {
                    ExportTabContextualBar(
                        exportOptions = exportOptions,
                        onOpenExportOptions = onExportOpenOptions,
                    )
                    ExportTabToolsRow(
                        exportOptions = exportOptions,
                        onSaveAsNewPdf = onExportSaveAsNewPdf,
                        onPreview = onExportPreview,
                        onOpenExportOptions = onExportOpenOptions,
                        onShare = onExportShare,
                        onPrint = onExportPrint,
                    )
                }
            }

            HorizontalDivider(color = extended.cardBorder)

            // 2. Main 5-Tab Bar: Edit, Page, Annotate, Sign, Export
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EditorBottomTabItem(
                    label = stringResource(R.string.editor_tab_edit),
                    icon = Icons.Filled.EditNote,
                    selected = activeTab == EditorTab.EDIT,
                    onClick = { onSelectTab(EditorTab.EDIT) },
                    testTag = "editor_tab_edit",
                    modifier = Modifier.weight(1f),
                )
                EditorBottomTabItem(
                    label = stringResource(R.string.editor_tab_page),
                    icon = Icons.Filled.Pages,
                    selected = activeTab == EditorTab.PAGE,
                    onClick = { onSelectTab(EditorTab.PAGE) },
                    testTag = "editor_tab_page",
                    modifier = Modifier.weight(1f),
                )
                EditorBottomTabItem(
                    label = stringResource(R.string.editor_tab_annotate),
                    icon = Icons.Filled.BorderColor,
                    selected = activeTab == EditorTab.ANNOTATE,
                    onClick = { onSelectTab(EditorTab.ANNOTATE) },
                    testTag = "editor_tab_annotate",
                    modifier = Modifier.weight(1f),
                )
                EditorBottomTabItem(
                    label = stringResource(R.string.editor_tab_sign),
                    icon = Icons.Filled.Draw,
                    selected = activeTab == EditorTab.SIGN,
                    onClick = { onSelectTab(EditorTab.SIGN) },
                    testTag = "editor_tab_sign",
                    modifier = Modifier.weight(1f),
                )
                EditorBottomTabItem(
                    label = stringResource(R.string.editor_tab_export),
                    icon = Icons.Filled.IosShare,
                    selected = activeTab == EditorTab.EXPORT,
                    onClick = { onSelectTab(EditorTab.EXPORT) },
                    testTag = "editor_tab_export",
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun EditTabContextualBar(
    activeTool: EditorTool,
    style: EditorToolStyle,
    selectedObject: PdfEditorObject?,
    isDetectingText: Boolean,
    onQuickPlaceTextHere: (Boolean) -> Unit,
    onUpdateStyle: ((EditorToolStyle) -> EditorToolStyle) -> Unit,
    onApplyStyleToSelected: ((PdfEditorObject) -> PdfEditorObject) -> Unit,
    onEditSelectedObject: () -> Unit,
    onRotateSelectedImageBy: (Float) -> Unit,
    onDeleteSelected: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Explicit required note when Edit Text (Overlay) is active or an overlay box is selected
        if (activeTool == EditorTool.EDIT_TEXT_OVERLAY || (selectedObject as? TextBoxObject)?.isOverlayCover == true) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("editor_overlay_honest_note"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.editor_edit_text_overlay_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        // Contextual controls depending on active tool or selected object
        when {
            activeTool == EditorTool.ADD_TEXT -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.editor_hint_tap_add_text),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    SmallPillAction(
                        label = stringResource(R.string.editor_action_place_center),
                        onClick = { onQuickPlaceTextHere(false) },
                        testTag = "editor_place_text_center_button",
                    )
                }
            }

            activeTool == EditorTool.EDIT_TEXT_OVERLAY -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (isDetectingText) {
                        androidx.compose.material3.CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        text = stringResource(
                            if (isDetectingText) {
                                R.string.editor_detecting_text
                            } else {
                                R.string.editor_hint_tap_overlay_text
                            },
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            activeTool in listOf(
                EditorTool.SHAPE_ARROW,
                EditorTool.SHAPE_RECT,
                EditorTool.SHAPE_CIRCLE,
                EditorTool.SHAPE_LINE,
            ) || selectedObject is ShapeObject -> {
                val activeColor = (selectedObject as? ShapeObject)?.colorArgb ?: style.shapeColorArgb
                val activeStroke = (selectedObject as? ShapeObject)?.strokeWidthPt ?: style.shapeStrokePt
                ColorDotsRow(
                    colors = EditorColorPalettes.inkColors,
                    selectedArgb = activeColor,
                    onSelect = { color ->
                        onUpdateStyle { it.copy(shapeColorArgb = color) }
                        if (selectedObject is ShapeObject) {
                            onApplyStyleToSelected { (it as? ShapeObject)?.copy(colorArgb = color) ?: it }
                        }
                    },
                )
                StrokeSizeRow(
                    label = stringResource(R.string.editor_label_thickness),
                    valuePt = activeStroke,
                    range = 1f..12f,
                    onChange = { w ->
                        onUpdateStyle { it.copy(shapeStrokePt = w) }
                        if (selectedObject is ShapeObject) {
                            onApplyStyleToSelected { (it as? ShapeObject)?.copy(strokeWidthPt = w) ?: it }
                        }
                    },
                    onDelete = if (selectedObject != null) onDeleteSelected else null,
                )
            }

            selectedObject is ImageObject -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.editor_selected_image_label),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    SmallIconPill(
                        icon = Icons.Filled.Rotate90DegreesCcw,
                        contentDescription = stringResource(R.string.editor_action_rotate_left),
                        onClick = { onRotateSelectedImageBy(-90f) },
                        testTag = "editor_rotate_img_left",
                    )
                    SmallIconPill(
                        icon = Icons.Filled.Rotate90DegreesCw,
                        contentDescription = stringResource(R.string.editor_action_rotate_right),
                        onClick = { onRotateSelectedImageBy(90f) },
                        testTag = "editor_rotate_img_right",
                    )
                    SmallDeletePill(onClick = onDeleteSelected)
                }
            }

            selectedObject is TextBoxObject -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(
                            if (selectedObject.isOverlayCover) R.string.editor_tool_edit_text else R.string.editor_tool_add_text,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    SmallPillAction(
                        label = stringResource(R.string.editor_action_edit_content),
                        onClick = onEditSelectedObject,
                        testTag = "editor_selected_edit_text_button",
                    )
                    SmallDeletePill(onClick = onDeleteSelected)
                }
            }

            selectedObject != null -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.editor_selected_object_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    SmallDeletePill(onClick = onDeleteSelected)
                }
            }
        }
    }
}

@Composable
private fun EditTabToolsRow(
    activeTool: EditorTool,
    onSelectTool: (EditorTool) -> Unit,
    onAddImageClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EditorToolChip(
            label = stringResource(R.string.editor_tool_select),
            icon = Icons.Filled.TouchApp,
            selected = activeTool == EditorTool.SELECT,
            onClick = { onSelectTool(EditorTool.SELECT) },
            testTag = "editor_tool_select",
        )
        EditorToolChip(
            label = stringResource(R.string.editor_tool_add_text),
            icon = Icons.Filled.TextFields,
            selected = activeTool == EditorTool.ADD_TEXT,
            onClick = { onSelectTool(EditorTool.ADD_TEXT) },
            testTag = "editor_tool_add_text",
        )
        EditorToolChip(
            label = stringResource(R.string.editor_tool_edit_text),
            icon = Icons.Filled.Edit,
            selected = activeTool == EditorTool.EDIT_TEXT_OVERLAY,
            onClick = { onSelectTool(EditorTool.EDIT_TEXT_OVERLAY) },
            testTag = "editor_tool_edit_text",
        )
        EditorToolChip(
            label = stringResource(R.string.editor_tool_image),
            icon = Icons.Filled.AddPhotoAlternate,
            selected = false,
            onClick = onAddImageClick,
            testTag = "editor_tool_add_image",
        )
        EditorToolChip(
            label = stringResource(R.string.editor_shape_arrow),
            icon = Icons.Filled.ArrowOutward,
            selected = activeTool == EditorTool.SHAPE_ARROW,
            onClick = { onSelectTool(EditorTool.SHAPE_ARROW) },
            testTag = "editor_tool_shape_arrow",
        )
        EditorToolChip(
            label = stringResource(R.string.editor_shape_rect),
            icon = Icons.Filled.CropSquare,
            selected = activeTool == EditorTool.SHAPE_RECT,
            onClick = { onSelectTool(EditorTool.SHAPE_RECT) },
            testTag = "editor_tool_shape_rect",
        )
        EditorToolChip(
            label = stringResource(R.string.editor_shape_circle),
            icon = Icons.Filled.RadioButtonUnchecked,
            selected = activeTool == EditorTool.SHAPE_CIRCLE,
            onClick = { onSelectTool(EditorTool.SHAPE_CIRCLE) },
            testTag = "editor_tool_shape_circle",
        )
        EditorToolChip(
            label = stringResource(R.string.editor_shape_line),
            icon = Icons.Filled.HorizontalRule,
            selected = activeTool == EditorTool.SHAPE_LINE,
            onClick = { onSelectTool(EditorTool.SHAPE_LINE) },
            testTag = "editor_tool_shape_line",
        )
    }
}

@Composable
private fun AnnotateTabContextualBar(
    activeTool: EditorTool,
    style: EditorToolStyle,
    selectedObject: PdfEditorObject?,
    pageCommentsCount: Int,
    onOpenNotesList: () -> Unit,
    onUpdateStyle: ((EditorToolStyle) -> EditorToolStyle) -> Unit,
    onApplyStyleToSelected: ((PdfEditorObject) -> PdfEditorObject) -> Unit,
    onEditSelectedObject: () -> Unit,
    onDeleteSelected: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        when {
            activeTool in listOf(
                EditorTool.HIGHLIGHT,
                EditorTool.UNDERLINE,
                EditorTool.STRIKETHROUGH,
            ) || selectedObject is MarkupObject -> {
                val activeColor = (selectedObject as? MarkupObject)?.colorArgb ?: style.markupColorArgb
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    ColorDotsRow(
                        colors = EditorColorPalettes.markupColors,
                        selectedArgb = activeColor,
                        onSelect = { color ->
                            onUpdateStyle { it.copy(markupColorArgb = color) }
                            if (selectedObject is MarkupObject) {
                                onApplyStyleToSelected { (it as? MarkupObject)?.copy(colorArgb = color) ?: it }
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    if (selectedObject != null) {
                        SmallDeletePill(onClick = onDeleteSelected)
                    }
                }
            }

            activeTool == EditorTool.DRAW -> {
                ColorDotsRow(
                    colors = EditorColorPalettes.inkColors,
                    selectedArgb = style.penColorArgb,
                    onSelect = { color -> onUpdateStyle { it.copy(penColorArgb = color) } },
                )
                StrokeSizeRow(
                    label = stringResource(R.string.editor_label_pen_size),
                    valuePt = style.penSizePt,
                    range = 1.5f..14f,
                    onChange = { size -> onUpdateStyle { it.copy(penSizePt = size) } },
                    onDelete = null,
                )
            }

            activeTool == EditorTool.ERASER -> {
                Text(
                    text = stringResource(R.string.editor_hint_eraser),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            activeTool == EditorTool.COMMENT || selectedObject is CommentNoteObject -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.editor_hint_tap_comment),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    SmallPillAction(
                        label = stringResource(R.string.editor_notes_count_chip, pageCommentsCount),
                        onClick = onOpenNotesList,
                        testTag = "editor_view_notes_button",
                    )
                    if (selectedObject is CommentNoteObject) {
                        SmallPillAction(
                            label = stringResource(R.string.editor_action_view_note),
                            onClick = onEditSelectedObject,
                            testTag = "editor_selected_view_note_button",
                        )
                        SmallDeletePill(onClick = onDeleteSelected)
                    }
                }
            }

            selectedObject != null -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.editor_selected_annotation_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    SmallDeletePill(onClick = onDeleteSelected)
                }
            }

            else -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.editor_hint_select_annotation),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (pageCommentsCount > 0) {
                        SmallPillAction(
                            label = stringResource(R.string.editor_notes_count_chip, pageCommentsCount),
                            onClick = onOpenNotesList,
                            testTag = "editor_view_notes_button",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnnotateTabToolsRow(
    activeTool: EditorTool,
    pageCommentsCount: Int,
    onSelectTool: (EditorTool) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EditorToolChip(
            label = stringResource(R.string.editor_tool_select),
            icon = Icons.Filled.TouchApp,
            selected = activeTool == EditorTool.SELECT,
            onClick = { onSelectTool(EditorTool.SELECT) },
            testTag = "editor_annotate_select",
        )
        EditorToolChip(
            label = stringResource(R.string.editor_tool_highlight),
            icon = Icons.Filled.Highlight,
            selected = activeTool == EditorTool.HIGHLIGHT,
            onClick = { onSelectTool(EditorTool.HIGHLIGHT) },
            testTag = "editor_tool_highlight",
        )
        EditorToolChip(
            label = stringResource(R.string.editor_tool_underline),
            icon = Icons.Filled.FormatUnderlined,
            selected = activeTool == EditorTool.UNDERLINE,
            onClick = { onSelectTool(EditorTool.UNDERLINE) },
            testTag = "editor_tool_underline",
        )
        EditorToolChip(
            label = stringResource(R.string.editor_tool_strikethrough),
            icon = Icons.Filled.FormatStrikethrough,
            selected = activeTool == EditorTool.STRIKETHROUGH,
            onClick = { onSelectTool(EditorTool.STRIKETHROUGH) },
            testTag = "editor_tool_strikethrough",
        )
        EditorToolChip(
            label = stringResource(R.string.editor_tool_draw),
            icon = Icons.Filled.Brush,
            selected = activeTool == EditorTool.DRAW,
            onClick = { onSelectTool(EditorTool.DRAW) },
            testTag = "editor_tool_draw",
        )
        EditorToolChip(
            label = stringResource(R.string.editor_tool_eraser),
            icon = Icons.Filled.AutoFixNormal,
            selected = activeTool == EditorTool.ERASER,
            onClick = { onSelectTool(EditorTool.ERASER) },
            testTag = "editor_tool_eraser",
        )
        EditorToolChip(
            label = if (pageCommentsCount > 0) {
                "${stringResource(R.string.editor_tool_comment)} ($pageCommentsCount)"
            } else {
                stringResource(R.string.editor_tool_comment)
            },
            icon = Icons.Filled.Comment,
            selected = activeTool == EditorTool.COMMENT,
            onClick = { onSelectTool(EditorTool.COMMENT) },
            testTag = "editor_tool_comment",
        )
    }
}

@Composable
private fun EditorToolChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val extended = LocalSmartDocColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else extended.cardBorder,
        ),
        modifier = Modifier
            .defaultMinSize(minHeight = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun EditorBottomTabItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val tint = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 52.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun ColorDotsRow(
    colors: List<Int>,
    selectedArgb: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        colors.forEach { argb ->
            val isSelected = argb == selectedArgb
            val isTransparent = android.graphics.Color.alpha(argb) == 0
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (isTransparent) Color.White else Color(argb))
                    .border(
                        width = if (isSelected) 2.5.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        shape = CircleShape,
                    )
                    .clickable { onSelect(argb) },
                contentAlignment = Alignment.Center,
            ) {
                if (isTransparent) {
                    Icon(
                        imageVector = Icons.Filled.PanoramaFishEye,
                        contentDescription = stringResource(R.string.editor_bg_none),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp),
                    )
                } else if (isSelected) {
                    val luminance = (0.299 * android.graphics.Color.red(argb) +
                        0.587 * android.graphics.Color.green(argb) +
                        0.114 * android.graphics.Color.blue(argb))
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = if (luminance > 170) Color.Black else Color.White,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun StrokeSizeRow(
    label: String,
    valuePt: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    onDelete: (() -> Unit)?,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "$label ${valuePt.roundToInt()}pt",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Slider(
            value = valuePt.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
            ),
            modifier = Modifier
                .weight(1f)
                .height(30.dp),
        )
        if (onDelete != null) {
            SmallDeletePill(onClick = onDelete)
        }
    }
}

@Composable
private fun SmallPillAction(
    label: String,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun SmallIconPill(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, LocalSmartDocColors.current.cardBorder),
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SmallDeletePill(onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("editor_contextual_delete_button"),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Filled.DeleteOutline,
                contentDescription = stringResource(R.string.editor_action_delete_selected),
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
