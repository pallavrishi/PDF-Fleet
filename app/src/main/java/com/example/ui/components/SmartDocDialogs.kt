package com.example.ui.components

import androidx.annotation.StringRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.BrandingWatermark
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PhotoSizeSelectLarge
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.core.SafeFileShareHelper
import com.example.ui.FileCategoryFilter
import com.example.ui.FileSortOption
import com.example.ui.MyDocumentFileItem
import com.example.ui.theme.LocalSmartDocColors
import com.example.ui.theme.ToolEditBlue
import com.example.ui.theme.ToolIdCardEmerald
import com.example.ui.theme.ToolImagePdfGreen
import com.example.ui.theme.ToolLockTealDark
import com.example.ui.theme.ToolMergeTeal
import com.example.ui.theme.ToolOcrAmber
import com.example.ui.theme.ToolScanBlue
import com.example.ui.theme.ToolSignOrange
import com.example.ui.theme.ToolSplitPurple
import com.example.ui.theme.ToolSummaryCyan
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Popup opened from the green floating + button on Home.
 * Clearly offers Scan (Auto / Manual), Gallery (Image to PDF), and Import.
 */
@Composable
fun AddDocumentPopupDialog(
    onScanAutoClick: () -> Unit,
    onScanManualClick: () -> Unit,
    onGalleryClick: () -> Unit,
    onImportClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 4.dp,
            shadowElevation = 8.dp,
            border = BorderStroke(1.dp, extended.cardBorder),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .testTag("home_add_popup_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.home_popup_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                // Scan (Auto / Manual)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PopupSourceOption(
                        icon = Icons.Filled.DocumentScanner,
                        label = stringResource(R.string.home_popup_scan_auto),
                        subtitle = stringResource(R.string.home_popup_scan_auto_desc),
                        onClick = onScanAutoClick,
                        testTag = "home_popup_scan_auto_button",
                        modifier = Modifier.weight(1f),
                    )
                    PopupSourceOption(
                        icon = Icons.Filled.CameraAlt,
                        label = stringResource(R.string.home_popup_scan_manual),
                        subtitle = stringResource(R.string.home_popup_scan_manual_desc),
                        onClick = onScanManualClick,
                        testTag = "home_popup_scan_manual_button",
                        modifier = Modifier.weight(1f),
                    )
                }

                // Gallery (Image to PDF) & Import
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PopupSourceOption(
                        icon = Icons.Filled.PhotoLibrary,
                        label = stringResource(R.string.home_popup_gallery),
                        subtitle = stringResource(R.string.home_popup_gallery_desc),
                        onClick = onGalleryClick,
                        testTag = "home_popup_gallery_button",
                        modifier = Modifier.weight(1f),
                    )
                    PopupSourceOption(
                        icon = Icons.Filled.DriveFileMove,
                        label = stringResource(R.string.home_popup_import),
                        subtitle = stringResource(R.string.home_popup_import_desc),
                        onClick = onImportClick,
                        testTag = "home_popup_import_button",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun PopupSourceOption(
    icon: ImageVector,
    label: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val extended = LocalSmartDocColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = modifier
            .defaultMinSize(minHeight = 96.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Reference Screen 7: Filter bottom sheet with all 8 document categories.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterFilesBottomSheet(
    selectedFilter: FileCategoryFilter,
    onSelectFilter: (FileCategoryFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val options = remember {
        listOf(
            FilterRowSpec(FileCategoryFilter.EXTRACTED_TEXT, R.string.filter_extracted_text, Icons.Filled.Description, ToolOcrAmber),
            FilterRowSpec(FileCategoryFilter.SCANNED_DOCUMENTS, R.string.filter_scanned_documents, Icons.Filled.DocumentScanner, ToolScanBlue),
            FilterRowSpec(FileCategoryFilter.IMAGE_TO_PDF, R.string.filter_image_to_pdf, Icons.Filled.PictureAsPdf, ToolImagePdfGreen),
            FilterRowSpec(FileCategoryFilter.ID_CARDS, R.string.filter_id_cards, Icons.Filled.Badge, ToolIdCardEmerald),
            FilterRowSpec(FileCategoryFilter.MERGED_PDF, R.string.filter_merged_pdf, Icons.AutoMirrored.Filled.MergeType, ToolMergeTeal),
            FilterRowSpec(FileCategoryFilter.SPLIT_PDF, R.string.filter_split_pdf, Icons.AutoMirrored.Filled.CallSplit, ToolSplitPurple),
            FilterRowSpec(FileCategoryFilter.EDITED_PDF, R.string.filter_edited_pdf, Icons.Filled.EditNote, ToolEditBlue),
            FilterRowSpec(FileCategoryFilter.AI_SUMMARIES, R.string.filter_ai_summaries, Icons.Filled.AutoAwesome, ToolSummaryCyan),
            FilterRowSpec(FileCategoryFilter.SIGNATURES, R.string.filter_signatures, Icons.Filled.Draw, ToolSignOrange),
            FilterRowSpec(FileCategoryFilter.LOCK_PDF, R.string.filter_lock_pdf, Icons.Filled.Lock, ToolLockTealDark),
        )
    }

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
                .testTag("files_filter_sheet"),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.filter_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (selectedFilter != FileCategoryFilter.ALL) {
                    TextButton(
                        onClick = {
                            onSelectFilter(FileCategoryFilter.ALL)
                            onDismiss()
                        },
                        modifier = Modifier.testTag("files_filter_clear_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.files_filter_clear),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            options.forEach { spec ->
                val isSelected = selectedFilter == spec.filter
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            onSelectFilter(spec.filter)
                            onDismiss()
                        }
                        .padding(horizontal = 4.dp, vertical = 10.dp)
                        .testTag("filter_option_${spec.filter.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(
                        imageVector = spec.icon,
                        contentDescription = null,
                        tint = spec.tint,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = stringResource(spec.labelRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.weight(1f),
                    )
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

private data class FilterRowSpec(
    val filter: FileCategoryFilter,
    @StringRes val labelRes: Int,
    val icon: ImageVector,
    val tint: Color,
)

/**
 * Reference Screen 9: Sort by bottom sheet (Name, File Size, From new to old, From old to new).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SortByBottomSheet(
    selectedSort: FileSortOption,
    onSelectSort: (FileSortOption) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val items = listOf(
        FileSortOption.NAME to R.string.sort_name,
        FileSortOption.FILE_SIZE to R.string.sort_file_size,
        FileSortOption.NEW_TO_OLD to R.string.sort_new_to_old,
        FileSortOption.OLD_TO_NEW to R.string.sort_old_to_new,
    )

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
                .testTag("files_sort_sheet"),
        ) {
            Text(
                text = stringResource(R.string.sort_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            items.forEach { (option, labelRes) ->
                val isSelected = option == selectedSort
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            onSelectSort(option)
                            onDismiss()
                        }
                        .padding(horizontal = 4.dp, vertical = 12.dp)
                        .testTag("sort_option_${option.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

/**
 * Reference Screen 10: File actions bottom sheet (Add to Favourite, Merge PDF, Split PDF, Lock PDF, Delete, Share).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileActionsBottomSheet(
    item: MyDocumentFileItem,
    onToggleFavourite: () -> Unit,
    onMoveToFolder: (() -> Unit)? = null,
    onManageTags: (() -> Unit)? = null,
    onChatWithPdf: () -> Unit = {},
    onAiSummary: () -> Unit = {},
    onEditPdf: () -> Unit = {},
    onMergePdf: () -> Unit,
    onSplitPdf: () -> Unit,
    onRotatePages: () -> Unit = {},
    onDeletePages: () -> Unit = {},
    onReorderPages: () -> Unit = {},
    onExtractPages: () -> Unit = {},
    onCompressPdf: () -> Unit = {},
    onPdfToImage: () -> Unit = {},
    onPdfToTxt: () -> Unit = {},
    onTextToPdf: () -> Unit = {},
    onWatermarkPdf: () -> Unit = {},
    onPageNumbers: () -> Unit = {},
    onHeaderFooter: () -> Unit = {},
    onExtractImages: () -> Unit = {},
    onLongImage: () -> Unit = {},
    onPrintPdf: () -> Unit = {},
    onPdfToWord: () -> Unit = {},
    onPdfToExcel: () -> Unit = {},
    onPdfToPpt: () -> Unit = {},
    onFormFiller: () -> Unit = {},
    onSecureRedact: () -> Unit = {},
    onBookmarksToc: () -> Unit = {},
    onMetadataEditor: () -> Unit = {},
    onComparePdf: () -> Unit = {},
    onReadAloud: () -> Unit = {},
    onBatchProcess: () -> Unit = {},
    onLockPdf: () -> Unit,
    onUnlockPdf: () -> Unit = {},
    onDelete: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val (dateStr, timeStr) = remember(item.lastModifiedMs) {
        SafeFileShareHelper.formatDateTime(item.lastModifiedMs, Locale.getDefault())
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 4.dp)
                .testTag("file_actions_sheet"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DocumentThumbnailBox(
                    file = item.file,
                    isPdf = item.isPdf,
                    isTxt = item.isTxt,
                    isLocked = item.isLocked,
                    modifier = Modifier.size(width = 44.dp, height = 56.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "$dateStr   $timeStr",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider(color = LocalSmartDocColors.current.cardBorder)
            Spacer(modifier = Modifier.height(6.dp))

            SheetActionItem(
                icon = if (item.isFavourite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                iconTint = if (item.isFavourite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                label = stringResource(
                    if (item.isFavourite) R.string.file_action_remove_favourite else R.string.file_action_add_favourite,
                ),
                onClick = {
                    onDismiss()
                    onToggleFavourite()
                },
                testTag = "file_action_favourite",
            )
            if (onMoveToFolder != null) {
                SheetActionItem(
                    icon = Icons.Filled.DriveFileMove,
                    iconTint = MaterialTheme.colorScheme.primary,
                    label = stringResource(R.string.files_action_move_to_folder),
                    onClick = {
                        onDismiss()
                        onMoveToFolder()
                    },
                    testTag = "file_action_move_folder",
                )
            }
            if (onManageTags != null) {
                SheetActionItem(
                    icon = Icons.Filled.Label,
                    iconTint = MaterialTheme.colorScheme.primary,
                    label = stringResource(R.string.files_action_manage_tags),
                    onClick = {
                        onDismiss()
                        onManageTags()
                    },
                    testTag = "file_action_manage_tags",
                )
            }

            if (item.isPdf) {
                if (!item.isLocked) {
                    SheetActionItem(
                        icon = Icons.AutoMirrored.Filled.Chat,
                        iconTint = MaterialTheme.colorScheme.primary,
                        label = stringResource(R.string.feature_chat_pdf_title),
                        onClick = {
                            onDismiss()
                            onChatWithPdf()
                        },
                        testTag = "file_action_chat_pdf",
                    )
                    SheetActionItem(
                        icon = Icons.Filled.AutoAwesome,
                        iconTint = MaterialTheme.colorScheme.primary,
                        label = stringResource(R.string.feature_ai_summary_title),
                        onClick = {
                            onDismiss()
                            onAiSummary()
                        },
                        testTag = "file_action_ai_summary",
                    )
                    SheetActionItem(
                        icon = Icons.Filled.EditNote,
                        iconTint = MaterialTheme.colorScheme.primary,
                        label = stringResource(R.string.file_action_edit_pdf),
                        onClick = {
                            onDismiss()
                            onEditPdf()
                        },
                        testTag = "file_action_edit_pdf",
                    )
                    SheetActionItem(
                        icon = Icons.Filled.Assignment,
                        iconTint = MaterialTheme.colorScheme.primary,
                        label = stringResource(R.string.file_action_form_filler),
                        onClick = {
                            onDismiss()
                            onFormFiller()
                        },
                        testTag = "file_action_form_filler",
                    )
                    SheetActionItem(
                        icon = Icons.Filled.PrivacyTip,
                        iconTint = MaterialTheme.colorScheme.error,
                        label = stringResource(R.string.file_action_secure_redact),
                        onClick = {
                            onDismiss()
                            onSecureRedact()
                        },
                        testTag = "file_action_secure_redact",
                    )
                    SheetActionItem(
                        icon = Icons.Filled.Bookmarks,
                        label = stringResource(R.string.file_action_bookmarks_toc),
                        onClick = {
                            onDismiss()
                            onBookmarksToc()
                        },
                        testTag = "file_action_bookmarks_toc",
                    )
                    SheetActionItem(
                        icon = Icons.Filled.Info,
                        label = stringResource(R.string.file_action_metadata_editor),
                        onClick = {
                            onDismiss()
                            onMetadataEditor()
                        },
                        testTag = "file_action_metadata_editor",
                    )
                    SheetActionItem(
                        icon = Icons.Filled.CompareArrows,
                        label = stringResource(R.string.file_action_compare_pdf),
                        onClick = {
                            onDismiss()
                            onComparePdf()
                        },
                        testTag = "file_action_compare_pdf",
                    )
                    SheetActionItem(
                        icon = Icons.AutoMirrored.Filled.VolumeUp,
                        iconTint = MaterialTheme.colorScheme.primary,
                        label = stringResource(R.string.file_action_read_aloud),
                        onClick = {
                            onDismiss()
                            onReadAloud()
                        },
                        testTag = "file_action_read_aloud",
                    )
                    SheetActionItem(
                        icon = Icons.Filled.Layers,
                        label = stringResource(R.string.file_action_batch_process),
                        onClick = {
                            onDismiss()
                            onBatchProcess()
                        },
                        testTag = "file_action_batch_process",
                    )
                    SheetActionItem(
                        icon = Icons.AutoMirrored.Filled.MergeType,
                        label = stringResource(R.string.file_action_merge_pdf),
                        onClick = {
                            onDismiss()
                            onMergePdf()
                        },
                        testTag = "file_action_merge",
                    )
                    SheetActionItem(
                        icon = Icons.AutoMirrored.Filled.CallSplit,
                        label = stringResource(R.string.file_action_split_pdf),
                        onClick = {
                            onDismiss()
                            onSplitPdf()
                        },
                        testTag = "file_action_split",
                    )
                    SheetActionItem(
                        icon = Icons.AutoMirrored.Filled.RotateRight,
                        label = stringResource(R.string.file_action_rotate_pages),
                        onClick = {
                            onDismiss()
                            onRotatePages()
                        },
                        testTag = "file_action_rotate",
                    )
                    SheetActionItem(
                        icon = Icons.Filled.DeleteSweep,
                        label = stringResource(R.string.file_action_delete_pages),
                        onClick = {
                            onDismiss()
                            onDeletePages()
                        },
                        testTag = "file_action_delete_pages",
                    )
                    SheetActionItem(
                        icon = Icons.Filled.SwapVert,
                        label = stringResource(R.string.file_action_reorder_pages),
                        onClick = {
                            onDismiss()
                            onReorderPages()
                        },
                        testTag = "file_action_reorder",
                    )
                    SheetActionItem(
                        icon = Icons.Filled.ContentCopy,
                        label = stringResource(R.string.file_action_extract_pages),
                        onClick = {
                            onDismiss()
                            onExtractPages()
                        },
                        testTag = "file_action_extract",
                    )
                    SheetActionItem(
                        icon = Icons.Filled.Compress,
                        label = stringResource(R.string.file_action_compress_pdf),
                        onClick = {
                            onDismiss()
                            onCompressPdf()
                        },
                        testTag = "file_action_compress",
                    )
                    SheetActionItem(
                        icon = Icons.Filled.Image,
                        label = stringResource(R.string.file_action_pdf_to_image),
                        onClick = {
                            onDismiss()
                            onPdfToImage()
                        },
                        testTag = "file_action_pdf_to_image",
                    )
                    SheetActionItem(
                        icon = Icons.Filled.TextFields,
                        label = stringResource(R.string.file_action_pdf_to_txt),
                        onClick = {
                            onDismiss()
                            onPdfToTxt()
                        },
                        testTag = "file_action_pdf_to_txt",
                    )
                    SheetActionItem(
                        icon = Icons.Filled.BrandingWatermark,
                        label = stringResource(R.string.file_action_watermark),
                        onClick = {
                            onDismiss()
                            onWatermarkPdf()
                        },
                        testTag = "file_action_watermark",
                    )
                    SheetActionItem(
                        icon = Icons.Filled.FormatListNumbered,
                        label = stringResource(R.string.file_action_page_numbers),
                        onClick = {
                            onDismiss()
                            onPageNumbers()
                        },
                        testTag = "file_action_page_numbers",
                    )
                    SheetActionItem(
                        icon = Icons.Filled.ViewAgenda,
                        label = stringResource(R.string.file_action_header_footer),
                        onClick = {
                            onDismiss()
                            onHeaderFooter()
                        },
                        testTag = "file_action_header_footer",
                    )
                    SheetActionItem(
                        icon = Icons.Filled.Collections,
                        label = stringResource(R.string.file_action_extract_images),
                        onClick = {
                            onDismiss()
                            onExtractImages()
                        },
                        testTag = "file_action_extract_images",
                    )
                    SheetActionItem(
                        icon = Icons.Filled.PhotoSizeSelectLarge,
                        label = stringResource(R.string.file_action_long_image),
                        onClick = {
                            onDismiss()
                            onLongImage()
                        },
                        testTag = "file_action_long_image",
                    )
                    SheetActionItem(
                        icon = Icons.Filled.Print,
                        label = stringResource(R.string.file_action_print_pdf),
                        onClick = {
                            onDismiss()
                            onPrintPdf()
                        },
                        testTag = "file_action_print_pdf",
                    )
                    SheetActionItem(
                        icon = Icons.Filled.Description,
                        label = stringResource(R.string.file_action_pdf_to_word),
                        onClick = {
                            onDismiss()
                            onPdfToWord()
                        },
                        testTag = "file_action_pdf_to_word",
                    )
                    SheetActionItem(
                        icon = Icons.Filled.TableChart,
                        label = stringResource(R.string.file_action_pdf_to_excel),
                        onClick = {
                            onDismiss()
                            onPdfToExcel()
                        },
                        testTag = "file_action_pdf_to_excel",
                    )
                    SheetActionItem(
                        icon = Icons.Filled.Slideshow,
                        label = stringResource(R.string.file_action_pdf_to_ppt),
                        onClick = {
                            onDismiss()
                            onPdfToPpt()
                        },
                        testTag = "file_action_pdf_to_ppt",
                    )
                    SheetActionItem(
                        icon = Icons.Filled.Lock,
                        label = stringResource(R.string.file_action_lock_pdf),
                        onClick = {
                            onDismiss()
                            onLockPdf()
                        },
                        testTag = "file_action_lock",
                    )
                } else {
                    SheetActionItem(
                        icon = Icons.Filled.LockOpen,
                        iconTint = MaterialTheme.colorScheme.primary,
                        label = stringResource(R.string.file_action_unlock_pdf),
                        onClick = {
                            onDismiss()
                            onUnlockPdf()
                        },
                        testTag = "file_action_unlock",
                    )
                }
            } else if (item.isTxt) {
                SheetActionItem(
                    icon = Icons.AutoMirrored.Filled.VolumeUp,
                    iconTint = MaterialTheme.colorScheme.primary,
                    label = stringResource(R.string.file_action_read_aloud),
                    onClick = {
                        onDismiss()
                        onReadAloud()
                    },
                    testTag = "file_action_read_aloud",
                )
                SheetActionItem(
                    icon = Icons.Filled.PictureAsPdf,
                    iconTint = MaterialTheme.colorScheme.primary,
                    label = stringResource(R.string.file_action_text_to_pdf),
                    onClick = {
                        onDismiss()
                        onTextToPdf()
                    },
                    testTag = "file_action_text_to_pdf",
                )
            }

            SheetActionItem(
                icon = Icons.Filled.DeleteOutline,
                iconTint = MaterialTheme.colorScheme.error,
                label = stringResource(R.string.file_action_delete),
                onClick = {
                    onDismiss()
                    onDelete()
                },
                testTag = "file_action_delete",
            )
            SheetActionItem(
                icon = Icons.Filled.Share,
                label = stringResource(R.string.file_action_share),
                onClick = {
                    onDismiss()
                    onShare()
                },
                testTag = "file_action_share",
            )
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun SheetActionItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String,
    iconTint: Color = MaterialTheme.colorScheme.onSurface,
    showComingSoon: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 11.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(21.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (showComingSoon) {
            ComingSoonBadge()
        }
    }
}

/**
 * Reference Screen 11: Rename dialog with gray filled field, Green #00BF63 Save & Cancel buttons.
 */
@Composable
fun RenameFileDialog(
    currentName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val initialBase = remember(currentName) {
        currentName.substringBeforeLast('.', currentName)
    }
    var value by remember(currentName) { mutableStateOf(initialBase) }
    val extended = LocalSmartDocColors.current

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, extended.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("rename_file_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = stringResource(R.string.dialog_rename_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                TextField(
                    value = value,
                    onValueChange = { value = it },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = extended.inputFill,
                        unfocusedContainerColor = extended.inputFill,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        if (value.isNotBlank()) onConfirm(value.trim())
                    }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rename_file_input"),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                ) {
                    Button(
                        onClick = { if (value.isNotBlank()) onConfirm(value.trim()) },
                        enabled = value.isNotBlank(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("rename_save_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.dialog_save),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, extended.cardBorder),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("rename_cancel_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.dialog_cancel),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DeleteFileConfirmDialog(
    fileName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Text(
                text = stringResource(R.string.dialog_move_to_trash_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Text(
                text = stringResource(R.string.dialog_move_to_trash_body, fileName),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("delete_cancel_button"),
            ) {
                Text(
                    text = stringResource(R.string.dialog_cancel),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = Color.White,
                ),
                modifier = Modifier.testTag("delete_confirm_button"),
            ) {
                Text(stringResource(R.string.dialog_move_to_trash_confirm))
            }
        },
    )
}

/**
 * Reference Screen 12: "Save As" dialog with filename field, PDF / JPG radio choice, Save & Cancel,
 * plus optional SAF device-copy action so no working export capability is lost.
 */
@Composable
fun SaveAsDialog(
    fileName: String,
    isPdfSelected: Boolean,
    allowJpgChoice: Boolean = true,
    onFileNameChange: (String) -> Unit,
    onSelectPdf: () -> Unit,
    onSelectJpg: () -> Unit,
    onSave: () -> Unit,
    onSaveToDeviceSaf: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val extended = LocalSmartDocColors.current

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, extended.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("save_as_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = stringResource(R.string.dialog_save_as_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                TextField(
                    value = fileName,
                    onValueChange = onFileNameChange,
                    singleLine = true,
                    suffix = {
                        Text(
                            text = if (isPdfSelected) ".pdf" else ".jpg",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = extended.inputFill,
                        unfocusedContainerColor = extended.inputFill,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_as_filename_input"),
                )

                Text(
                    text = stringResource(R.string.dialog_file_type),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onSelectPdf)
                            .padding(end = 8.dp)
                            .testTag("save_as_radio_pdf"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = isPdfSelected,
                            onClick = onSelectPdf,
                            colors = RadioButtonDefaults.colors(
                                selectedColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                        Text(
                            text = stringResource(R.string.dialog_type_pdf),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    if (allowJpgChoice) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onSelectJpg)
                                .padding(end = 8.dp)
                                .testTag("save_as_radio_jpg"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = !isPdfSelected,
                                onClick = onSelectJpg,
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = MaterialTheme.colorScheme.primary,
                                ),
                            )
                            Text(
                                text = stringResource(R.string.dialog_type_jpg),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Button(
                        onClick = onSave,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("save_as_confirm_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.dialog_save),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, extended.cardBorder),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("save_as_cancel_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.dialog_cancel),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (onSaveToDeviceSaf != null) {
                    TextButton(
                        onClick = onSaveToDeviceSaf,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 44.dp)
                            .testTag("save_as_device_saf_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SaveAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.dialog_save_to_device_also),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Reference Screen 16: Enter Password dialog (used by PDF Viewer for real encrypted PDFs and previewable in Locked PDF).
 */
@Composable
fun EnterPasswordDialog(
    subtitle: String? = null,
    errorMessage: String? = null,
    isBusy: Boolean = false,
    isComingSoonPreview: Boolean = false,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    val extended = LocalSmartDocColors.current

    Dialog(onDismissRequest = { if (!isBusy) onDismiss() }) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, extended.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("enter_password_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.dialog_enter_password),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (isComingSoonPreview) {
                        ComingSoonBadge()
                    }
                }

                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                TextField(
                    value = password,
                    onValueChange = { password = it },
                    enabled = !isBusy,
                    singleLine = true,
                    visualTransformation = if (showPassword) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = stringResource(R.string.viewer_password_toggle_visibility),
                            )
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = extended.inputFill,
                        unfocusedContainerColor = extended.inputFill,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = {
                        if (!isComingSoonPreview && password.isNotEmpty()) onConfirm(password)
                    }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("viewer_password_input"),
                )

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("viewer_password_error_text"),
                    )
                }

                if (isComingSoonPreview) {
                    Text(
                        text = stringResource(R.string.locked_pdf_dialog_coming_soon_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Button(
                        onClick = {
                            if (isComingSoonPreview) onDismiss() else onConfirm(password)
                        },
                        enabled = !isBusy && (isComingSoonPreview || password.isNotEmpty()),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("viewer_password_unlock_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.dialog_okay),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, extended.cardBorder),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("viewer_password_cancel_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.dialog_cancel),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Set Password / Confirm Password dialog used to password-protect a PDF as a new locked file.
 */
@Composable
fun SetPasswordDialog(
    subtitle: String? = null,
    isBusy: Boolean = false,
    isComingSoonPreview: Boolean = false,
    onConfirm: (String) -> Unit = {},
    onDismiss: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var showConfirmPassword by remember { mutableStateOf(false) }
    var showEmptyError by remember { mutableStateOf(false) }
    var showMismatch by remember { mutableStateOf(false) }
    val extended = LocalSmartDocColors.current

    fun trySubmit() {
        if (isComingSoonPreview) {
            onDismiss()
            return
        }
        when {
            password.isEmpty() -> {
                showEmptyError = true
                showMismatch = false
            }
            password != confirmPassword -> {
                showEmptyError = false
                showMismatch = true
            }
            else -> {
                onConfirm(password)
            }
        }
    }

    Dialog(onDismissRequest = { if (!isBusy) onDismiss() }) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, extended.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("set_password_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.dialog_set_password),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (isComingSoonPreview) {
                        ComingSoonBadge()
                    }
                }

                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                TextField(
                    value = password,
                    onValueChange = {
                        password = it
                        showEmptyError = false
                        showMismatch = false
                    },
                    enabled = !isBusy,
                    singleLine = true,
                    visualTransformation = if (showPassword) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = stringResource(R.string.viewer_password_toggle_visibility),
                            )
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = extended.inputFill,
                        unfocusedContainerColor = extended.inputFill,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("set_password_input"),
                )

                Text(
                    text = stringResource(R.string.dialog_confirm_password),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                TextField(
                    value = confirmPassword,
                    onValueChange = {
                        confirmPassword = it
                        showEmptyError = false
                        showMismatch = false
                    },
                    enabled = !isBusy,
                    singleLine = true,
                    visualTransformation = if (showConfirmPassword) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { showConfirmPassword = !showConfirmPassword }) {
                            Icon(
                                imageVector = if (showConfirmPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = stringResource(R.string.viewer_password_toggle_visibility),
                            )
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = extended.inputFill,
                        unfocusedContainerColor = extended.inputFill,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { trySubmit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("confirm_password_input"),
                )

                if (showEmptyError) {
                    Text(
                        text = stringResource(R.string.dialog_password_empty_error),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                } else if (showMismatch) {
                    Text(
                        text = stringResource(R.string.dialog_password_mismatch),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                if (isComingSoonPreview) {
                    Text(
                        text = stringResource(R.string.locked_pdf_dialog_coming_soon_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Button(
                        onClick = { trySubmit() },
                        enabled = !isBusy && !isComingSoonPreview && password.isNotEmpty() && confirmPassword.isNotEmpty(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("set_password_save_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.dialog_save),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, extended.cardBorder),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("set_password_cancel_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.dialog_cancel),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Reference Screen 18: Clean circular green #00BF63 dotted loading indicator with "Loading" label.
 */
@Composable
fun SmartDocLoadingDialog(
    message: String? = null,
    onCancel: (() -> Unit)? = null,
) {
    val primary = MaterialTheme.colorScheme.primary
    val transition = rememberInfiniteTransition(label = "smart_doc_loading")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "dot_phase",
    )

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, LocalSmartDocColors.current.cardBorder),
            modifier = Modifier.testTag("smart_doc_loading_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 36.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Canvas(modifier = Modifier.size(54.dp)) {
                    val count = 12
                    val ringRadius = size.minDimension * 0.36f
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val activeIndex = phase.toInt() % count
                    for (i in 0 until count) {
                        val angleRad = (i * (360.0 / count) - 90.0) * PI / 180.0
                        val dist = ((activeIndex - i) + count) % count
                        val alpha = (1f - (dist.toFloat() / count.toFloat())).coerceIn(0.18f, 1f)
                        val dotRadius = if (dist == 0) 4.4.dp.toPx() else (2.4f + (1f - dist / 12f) * 1.6f).dp.toPx()
                        val x = center.x + (ringRadius * cos(angleRad)).toFloat()
                        val y = center.y + (ringRadius * sin(angleRad)).toFloat()
                        drawCircle(
                            color = primary.copy(alpha = alpha),
                            radius = dotRadius,
                            center = Offset(x, y),
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.dialog_loading_label),
                    style = MaterialTheme.typography.titleMedium,
                    color = primary,
                    fontWeight = FontWeight.SemiBold,
                )
                if (!message.isNullOrBlank()) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                if (onCancel != null) {
                    TextButton(
                        onClick = onCancel,
                        modifier = Modifier.testTag("loading_cancel_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.dialog_cancel),
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}
