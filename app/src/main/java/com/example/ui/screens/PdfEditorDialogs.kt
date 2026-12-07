package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Comment
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.core.SafeFileShareHelper
import com.example.editor.CommentNoteObject
import com.example.editor.EditorColorPalettes
import com.example.editor.EditorDocumentSession
import com.example.editor.EditorDraftSummary
import com.example.editor.EditorFontFamily
import com.example.editor.EditorHeaderFooterState
import com.example.editor.EditorPageNumbersState
import com.example.editor.EditorTextAlign
import com.example.editor.EditorTool
import com.example.editor.EditorToolStyle
import com.example.editor.EditorWatermarkState
import com.example.editor.PdfEditorObject
import com.example.editor.PendingCommentDialogRequest
import com.example.editor.PendingTextDialogRequest
import com.example.ui.components.FullScreenEdgeToEdgeDialog
import com.example.ui.components.SafeCardDialog
import com.example.ui.theme.LocalSmartDocColors
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun EditorTextObjectDialog(
    request: PendingTextDialogRequest,
    onConfirm: (
        text: String,
        fontFamily: EditorFontFamily,
        fontSizePt: Float,
        textColorArgb: Int,
        backgroundColorArgb: Int,
        isBold: Boolean,
        isItalic: Boolean,
        alignment: EditorTextAlign,
    ) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    var text by remember(request) { mutableStateOf(request.initialText) }
    var fontFamily by remember(request) { mutableStateOf(request.fontFamily) }
    var fontSizePt by remember(request) { mutableFloatStateOf(request.fontSizePt) }
    var textColor by remember(request) { mutableIntStateOf(request.textColorArgb) }
    var bgColor by remember(request) { mutableIntStateOf(request.backgroundColorArgb) }
    var isBold by remember(request) { mutableStateOf(request.isBold) }
    var isItalic by remember(request) { mutableStateOf(request.isItalic) }
    var alignment by remember(request) { mutableStateOf(request.alignment) }

    SafeCardDialog(
        onDismissRequest = onDismiss,
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, extended.cardBorder),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .testTag("editor_text_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(
                            if (request.isOverlayCover) {
                                R.string.editor_dialog_edit_text_title
                            } else if (request.existingObjectId != null) {
                                R.string.editor_dialog_update_text_title
                            } else {
                                R.string.editor_dialog_add_text_title
                            },
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (onDelete != null) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("editor_text_dialog_delete"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = stringResource(R.string.editor_action_delete_selected),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }

                if (request.isOverlayCover) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.editor_edit_text_overlay_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text(stringResource(R.string.editor_text_input_hint)) },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_text_dialog_input"),
                )

                // Font family row
                Text(
                    text = stringResource(R.string.editor_label_font_family),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FontChoiceChip(
                        label = stringResource(R.string.editor_font_sans),
                        selected = fontFamily == EditorFontFamily.SANS,
                        onClick = { fontFamily = EditorFontFamily.SANS },
                        modifier = Modifier.weight(1f),
                    )
                    FontChoiceChip(
                        label = stringResource(R.string.editor_font_serif),
                        selected = fontFamily == EditorFontFamily.SERIF,
                        onClick = { fontFamily = EditorFontFamily.SERIF },
                        modifier = Modifier.weight(1f),
                    )
                    FontChoiceChip(
                        label = stringResource(R.string.editor_font_mono),
                        selected = fontFamily == EditorFontFamily.MONO,
                        onClick = { fontFamily = EditorFontFamily.MONO },
                        modifier = Modifier.weight(1f),
                    )
                }

                // Font size slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "${stringResource(R.string.editor_label_font_size)} ${fontSizePt.roundToInt()}pt",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Slider(
                        value = fontSizePt,
                        onValueChange = { fontSizePt = it },
                        valueRange = 8f..48f,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                }

                // Bold, Italic, Alignment row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StyleToggleIconChip(
                        icon = Icons.Filled.FormatBold,
                        contentDescription = stringResource(R.string.editor_style_bold),
                        selected = isBold,
                        onClick = { isBold = !isBold },
                    )
                    StyleToggleIconChip(
                        icon = Icons.Filled.FormatItalic,
                        contentDescription = stringResource(R.string.editor_style_italic),
                        selected = isItalic,
                        onClick = { isItalic = !isItalic },
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    StyleToggleIconChip(
                        icon = Icons.AutoMirrored.Filled.FormatAlignLeft,
                        contentDescription = stringResource(R.string.align_left),
                        selected = alignment == EditorTextAlign.LEFT,
                        onClick = { alignment = EditorTextAlign.LEFT },
                    )
                    StyleToggleIconChip(
                        icon = Icons.Filled.FormatAlignCenter,
                        contentDescription = stringResource(R.string.align_center),
                        selected = alignment == EditorTextAlign.CENTER,
                        onClick = { alignment = EditorTextAlign.CENTER },
                    )
                    StyleToggleIconChip(
                        icon = Icons.AutoMirrored.Filled.FormatAlignRight,
                        contentDescription = stringResource(R.string.align_right),
                        selected = alignment == EditorTextAlign.RIGHT,
                        onClick = { alignment = EditorTextAlign.RIGHT },
                    )
                }

                val inkPalette = remember(request.textColorArgb) {
                    if (request.textColorArgb in EditorColorPalettes.inkColors) {
                        EditorColorPalettes.inkColors
                    } else {
                        listOf(request.textColorArgb) + EditorColorPalettes.inkColors
                    }
                }
                val baseBgPalette = if (request.isOverlayCover) {
                    EditorColorPalettes.overlayCoverColors
                } else {
                    EditorColorPalettes.textBackgroundColors
                }
                val bgPalette = remember(request.backgroundColorArgb, request.isOverlayCover) {
                    if (request.backgroundColorArgb in baseBgPalette) {
                        baseBgPalette
                    } else {
                        listOf(request.backgroundColorArgb) + baseBgPalette
                    }
                }

                // Text colour
                Text(
                    text = stringResource(R.string.editor_label_text_color),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ColorDotsRow(
                    colors = inkPalette,
                    selectedArgb = textColor,
                    onSelect = { textColor = it },
                )

                // Background / Cover colour
                Text(
                    text = stringResource(
                        if (request.isOverlayCover) R.string.editor_label_cover_color else R.string.editor_label_text_bg,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ColorDotsRow(
                    colors = bgPalette,
                    selectedArgb = bgColor,
                    onSelect = { bgColor = it },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, extended.cardBorder),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("editor_text_dialog_cancel"),
                    ) {
                        Text(
                            text = stringResource(R.string.dialog_cancel),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Button(
                        onClick = {
                            onConfirm(
                                text,
                                fontFamily,
                                fontSizePt,
                                textColor,
                                bgColor,
                                isBold,
                                isItalic,
                                alignment,
                            )
                        },
                        enabled = text.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("editor_text_dialog_apply"),
                    ) {
                        Text(
                            text = stringResource(R.string.editor_action_apply),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EditorNoTextFoundDialog(
    onAddTextInstead: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("editor_no_text_found_dialog"),
        title = {
            Text(
                text = stringResource(R.string.editor_no_text_at_tap_title),
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Text(
                text = stringResource(R.string.editor_no_text_at_tap_body),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("editor_no_text_cancel_button"),
            ) {
                Text(stringResource(R.string.dialog_cancel))
            }
        },
        confirmButton = {
            Button(
                onClick = onAddTextInstead,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                ),
                modifier = Modifier.testTag("editor_no_text_add_button"),
            ) {
                Text(
                    text = stringResource(R.string.editor_tool_add_text),
                    fontWeight = FontWeight.Bold,
                )
            }
        },
    )
}

@Composable
fun EditorCommentDialog(
    request: PendingCommentDialogRequest,
    onConfirm: (text: String, colorArgb: Int) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    var text by remember(request) { mutableStateOf(request.initialText) }
    var colorArgb by remember(request) { mutableIntStateOf(request.colorArgb) }
    val (dateStr, timeStr) = remember(request.createdAtMs) {
        SafeFileShareHelper.formatDateTime(request.createdAtMs, Locale.getDefault())
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, extended.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("editor_comment_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(
                                if (request.existingCommentId != null) {
                                    R.string.editor_comment_view_title
                                } else {
                                    R.string.editor_comment_add_title
                                },
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (request.existingCommentId != null) {
                            Text(
                                text = "$dateStr  $timeStr",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (onDelete != null) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("editor_comment_dialog_delete"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = stringResource(R.string.editor_action_delete_selected),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text(stringResource(R.string.editor_comment_input_hint)) },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_comment_dialog_input"),
                )

                Text(
                    text = stringResource(R.string.editor_comment_pin_color),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ColorDotsRow(
                    colors = EditorColorPalettes.markupColors,
                    selectedArgb = colorArgb,
                    onSelect = { colorArgb = it },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, extended.cardBorder),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.dialog_cancel),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Button(
                        onClick = { onConfirm(text, colorArgb) },
                        enabled = text.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("editor_comment_dialog_save"),
                    ) {
                        Text(
                            text = stringResource(R.string.dialog_save),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorNotesListSheet(
    allComments: List<CommentNoteObject>,
    onSelectComment: (CommentNoteObject) -> Unit,
    onDeleteComment: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extended = LocalSmartDocColors.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .testTag("editor_notes_list_sheet"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.editor_notes_sheet_title, allComments.size),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )

            if (allComments.isEmpty()) {
                Text(
                    text = stringResource(R.string.editor_notes_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 20.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(items = allComments, key = { it.id }) { comment ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, extended.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onDismiss()
                                    onSelectComment(comment)
                                },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(Color(comment.colorArgb)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Comment,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.viewer_page_number_label, comment.pageIndex + 1),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = comment.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteComment(comment.id) },
                                    modifier = Modifier.testTag("editor_notes_delete_${comment.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = stringResource(R.string.editor_action_delete_selected),
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
fun EditorPreviewAndSaveDialog(
    session: EditorDocumentSession,
    sessionRevision: Int = 0,
    initialPage: Int,
    allObjects: List<PdfEditorObject>,
    watermark: EditorWatermarkState = EditorWatermarkState(),
    pageNumbers: EditorPageNumbersState = EditorPageNumbersState(),
    headerFooter: EditorHeaderFooterState = EditorHeaderFooterState(),
    outputFileName: String,
    onOutputFileNameChange: (String) -> Unit,
    onSaveNewPdf: () -> Unit,
    onDismiss: () -> Unit,
    renderPage: suspend (Int, Int) -> Bitmap?,
    loadObjectImage: suspend (String) -> Bitmap?,
) {
    val extended = LocalSmartDocColors.current
    var previewPage by remember(session.draftId, initialPage) {
        mutableIntStateOf(initialPage.coerceIn(0, (session.pageCount - 1).coerceAtLeast(0)))
    }
    val previewPageObjects = remember(allObjects, previewPage) {
        allObjects.filter { it.pageIndex == previewPage }
    }

    FullScreenEdgeToEdgeDialog(
        onDismissRequest = onDismiss,
        dismissOnClickOutside = false,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .testTag("editor_preview_save_dialog"),
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(extended.softHeaderBrush)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("editor_preview_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Text(
                    text = stringResource(R.string.editor_preview_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                // Page switcher inside preview
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { if (previewPage > 0) previewPage-- },
                        enabled = previewPage > 0,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = stringResource(R.string.viewer_action_prev_page),
                        )
                    }
                    Text(
                        text = stringResource(R.string.viewer_page_indicator, previewPage + 1, session.pageCount),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    IconButton(
                        onClick = { if (previewPage < session.pageCount - 1) previewPage++ },
                        enabled = previewPage < session.pageCount - 1,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.viewer_action_next_page),
                        )
                    }
                }
            }
            HorizontalDivider(color = extended.cardBorder)

            // Non-interactive preview canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                PdfEditorPageCanvas(
                    session = session,
                    sessionRevision = sessionRevision,
                    currentPage = previewPage,
                    zoomScale = 1f,
                    activeTool = EditorTool.SELECT,
                    style = EditorToolStyle(),
                    pageObjects = previewPageObjects,
                    watermark = watermark,
                    pageNumbers = pageNumbers,
                    headerFooter = headerFooter,
                    selectedObjectId = null,
                    isInteractive = false,
                    onZoomScaleChange = {},
                    onSelectObject = {},
                    onTapPlaceText = { _, _, _ -> },
                    onEditTextObject = {},
                    onTapPlaceComment = { _, _ -> },
                    onOpenComment = {},
                    onAddShape = { _, _, _, _, _ -> },
                    onAddMarkup = { _, _, _, _, _ -> },
                    onAddFreehandStroke = {},
                    onStartLiveGesture = {},
                    onFinishLiveGesture = {},
                    onEraseAtLive = { _, _ -> },
                    onMoveObjectLive = { _, _, _ -> },
                    onResizeObjectLive = { _, _, _ -> },
                    onRotateImageLive = { _, _ -> },
                    onDeleteObject = {},
                    renderPage = renderPage,
                    loadObjectImage = loadObjectImage,
                )
            }

            // Honest export note + filename + Save as new PDF CTA
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_export_honesty_notice"),
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.editor_export_baking_honest_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }

                    OutlinedTextField(
                        value = outputFileName,
                        onValueChange = onOutputFileNameChange,
                        singleLine = true,
                        label = { Text(stringResource(R.string.editor_output_filename_label)) },
                        suffix = { Text(".pdf") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_output_filename_input"),
                    )

                    Button(
                        onClick = onSaveNewPdf,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .testTag("editor_save_as_new_pdf_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Save,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.editor_action_save_as_new_pdf),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EditorRecoverDraftDialog(
    draft: EditorDraftSummary,
    onResume: () -> Unit,
    onDiscard: () -> Unit,
) {
    val (dateStr, timeStr) = remember(draft.updatedAtMs) {
        SafeFileShareHelper.formatDateTime(draft.updatedAtMs, Locale.getDefault())
    }
    AlertDialog(
        onDismissRequest = {},
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        icon = {
            Icon(
                imageVector = Icons.Filled.History,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = {
            Text(
                text = stringResource(R.string.editor_recover_draft_title),
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Text(
                text = stringResource(
                    R.string.editor_recover_draft_body,
                    draft.displayName,
                    draft.objectCount,
                    "$dateStr $timeStr",
                ),
            )
        },
        dismissButton = {
            TextButton(
                onClick = onDiscard,
                modifier = Modifier.testTag("editor_recover_discard_button"),
            ) {
                Text(
                    text = stringResource(R.string.editor_recover_discard),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onResume,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                ),
                modifier = Modifier.testTag("editor_recover_resume_button"),
            ) {
                Text(
                    text = stringResource(R.string.editor_recover_resume),
                    fontWeight = FontWeight.Bold,
                )
            }
        },
    )
}

@Composable
fun EditorExitConfirmDialog(
    onKeepDraftAndExit: () -> Unit,
    onDiscardAndExit: () -> Unit,
    onStay: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onStay,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = {
            Text(
                text = stringResource(R.string.editor_exit_title),
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Text(text = stringResource(R.string.editor_exit_body))
        },
        dismissButton = {
            TextButton(
                onClick = onDiscardAndExit,
                modifier = Modifier.testTag("editor_exit_discard_button"),
            ) {
                Text(
                    text = stringResource(R.string.editor_exit_discard),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onKeepDraftAndExit,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                ),
                modifier = Modifier.testTag("editor_exit_keep_draft_button"),
            ) {
                Text(
                    text = stringResource(R.string.editor_exit_keep_draft),
                    fontWeight = FontWeight.Bold,
                )
            }
        },
    )
}

@Composable
private fun FontChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extended = LocalSmartDocColors.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else extended.cardBorder,
        ),
        modifier = modifier
            .defaultMinSize(minHeight = 42.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun StyleToggleIconChip(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else extended.cardBorder),
        modifier = Modifier
            .size(42.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
