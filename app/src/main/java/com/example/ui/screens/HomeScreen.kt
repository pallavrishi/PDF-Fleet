package com.example.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.SafeFileShareHelper
import com.example.manage.PdfPageToolMode
import com.example.tools.OfficeConversionTarget
import com.example.ui.MyDocumentFileItem
import com.example.ui.components.AddDocumentPopupDialog
import com.example.ui.components.DeleteFileConfirmDialog
import com.example.ui.components.DocumentFileListRow
import com.example.ui.components.FileActionsBottomSheet
import com.example.ui.components.RenameFileDialog
import com.example.ui.components.SmartDocBrandMark
import com.example.ui.components.ToolGridItem
import com.example.ui.theme.LocalSmartDocColors
import com.example.ui.theme.ToolCompressLime
import com.example.ui.theme.ToolEditBlue
import com.example.ui.theme.ToolIdCardEmerald
import com.example.ui.theme.ToolLockTealDark
import com.example.ui.theme.ToolMergeTeal
import com.example.ui.theme.ToolOcrAmber
import com.example.ui.theme.ToolSignOrange
import com.example.ui.theme.ToolSplitPurple
import com.example.viewer.RecentPdfItem
import java.io.File

private data class HomeToolItemSpec(
    @StringRes val labelRes: Int,
    val icon: ImageVector,
    val accent: Color,
    val testTag: String,
    val isComingSoon: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
fun HomeScreen(
    myDocuments: List<MyDocumentFileItem>,
    recentExternalDocuments: List<RecentPdfItem>,
    onOpenSettings: () -> Unit,
    onOpenAllFiles: () -> Unit,
    onOpenMoreTools: () -> Unit,
    onOpenOcr: () -> Unit,
    onOpenScanAuto: () -> Unit,
    onOpenScanManual: () -> Unit,
    onOpenGalleryToPdf: () -> Unit,
    onImportPdf: () -> Unit,
    onOpenIdCard: () -> Unit,
    onOpenCreateSign: () -> Unit,
    onOpenEditPdf: () -> Unit,
    onOpenMergePdf: () -> Unit,
    onOpenSplitPdf: () -> Unit,
    onOpenLockedPdf: () -> Unit,
    onOpenCompressPdf: () -> Unit,
    onOpenAiChat: () -> Unit,
    onOpenAiSummary: () -> Unit,
    onChatWithPdfForFile: (File) -> Unit,
    onAiSummaryForFile: (File) -> Unit,
    onEditPdfForFile: (File) -> Unit,
    onOpenMergePdfForFile: (File) -> Unit,
    onOpenSplitPdfForFile: (File) -> Unit,
    onOpenPageToolForFile: (PdfPageToolMode, File) -> Unit,
    onCompressPdfForFile: (File) -> Unit,
    onPdfToImageForFile: (File) -> Unit,
    onPdfToTxtForFile: (File) -> Unit,
    onTextToPdfForFile: (File) -> Unit,
    onWatermarkPdfForFile: (File) -> Unit,
    onPageNumbersForFile: (File) -> Unit,
    onHeaderFooterForFile: (File) -> Unit,
    onExtractImagesForFile: (File) -> Unit,
    onLongImageForFile: (File) -> Unit,
    onPrintPdfForFile: (MyDocumentFileItem) -> Unit,
    onPdfToOfficeForFile: (OfficeConversionTarget, File) -> Unit,
    onFormFillerForFile: (File) -> Unit,
    onSecureRedactForFile: (File) -> Unit,
    onBookmarksTocForFile: (File) -> Unit,
    onMetadataEditorForFile: (File) -> Unit,
    onComparePdfForFile: (File) -> Unit,
    onReadAloudForFile: (File) -> Unit,
    onBatchProcessForFile: (File) -> Unit,
    onLockPdfFile: (File) -> Unit,
    onUnlockPdfFile: (File) -> Unit,
    onOpenMyDocument: (MyDocumentFileItem) -> Unit,
    onShareMyDocument: (MyDocumentFileItem) -> Unit,
    onRenameMyDocument: (MyDocumentFileItem, String) -> Unit,
    onDeleteMyDocument: (MyDocumentFileItem) -> Unit,
    onToggleFavourite: (MyDocumentFileItem) -> Unit,
    onOpenRecentExternal: (RecentPdfItem) -> Unit,
) {
    val extended = LocalSmartDocColors.current
    var showAddPopup by remember { mutableStateOf(false) }
    var selectedActionDoc by remember { mutableStateOf<MyDocumentFileItem?>(null) }
    var renameTargetDoc by remember { mutableStateOf<MyDocumentFileItem?>(null) }
    var deleteTargetDoc by remember { mutableStateOf<MyDocumentFileItem?>(null) }

    // 8-tile Home grid (2 rows of 4):
    // Row 1: Extract Text, Edit PDF, ID Card, Create Sign
    // Row 2: Merge PDF, Split PDF, Lock PDF, Compress PDF
    val primaryRow1 = remember(onOpenOcr, onOpenEditPdf, onOpenIdCard, onOpenCreateSign) {
        listOf(
            HomeToolItemSpec(
                labelRes = R.string.home_tool_extract_text,
                icon = Icons.Filled.TextFields,
                accent = ToolOcrAmber,
                testTag = "home_tool_extract_text",
                onClick = onOpenOcr,
            ),
            HomeToolItemSpec(
                labelRes = R.string.home_tool_edit_pdf,
                icon = Icons.Filled.EditNote,
                accent = ToolEditBlue,
                testTag = "home_tool_edit_pdf",
                onClick = onOpenEditPdf,
            ),
            HomeToolItemSpec(
                labelRes = R.string.home_tool_id_card,
                icon = Icons.Filled.Badge,
                accent = ToolIdCardEmerald,
                testTag = "home_tool_id_card",
                onClick = onOpenIdCard,
            ),
            HomeToolItemSpec(
                labelRes = R.string.home_tool_create_sign,
                icon = Icons.Filled.Draw,
                accent = ToolSignOrange,
                testTag = "home_tool_create_sign",
                onClick = onOpenCreateSign,
            ),
        )
    }

    val primaryRow2 = remember(onOpenMergePdf, onOpenSplitPdf, onOpenLockedPdf, onOpenCompressPdf) {
        listOf(
            HomeToolItemSpec(
                labelRes = R.string.home_tool_merge_pdf,
                icon = Icons.AutoMirrored.Filled.MergeType,
                accent = ToolMergeTeal,
                testTag = "home_tool_merge_pdf",
                onClick = onOpenMergePdf,
            ),
            HomeToolItemSpec(
                labelRes = R.string.home_tool_split_pdf,
                icon = Icons.AutoMirrored.Filled.CallSplit,
                accent = ToolSplitPurple,
                testTag = "home_tool_split_pdf",
                onClick = onOpenSplitPdf,
            ),
            HomeToolItemSpec(
                labelRes = R.string.home_tool_lock_pdf,
                icon = Icons.Filled.Lock,
                accent = ToolLockTealDark,
                testTag = "home_tool_lock_pdf",
                onClick = onOpenLockedPdf,
            ),
            HomeToolItemSpec(
                labelRes = R.string.home_tool_compress_pdf,
                icon = Icons.Filled.Compress,
                accent = ToolCompressLime,
                testTag = "home_tool_compress_pdf",
                onClick = onOpenCompressPdf,
            ),
        )
    }

    // Deduplicate external recents against local My Documents by display name
    val myDocNames = remember(myDocuments) { myDocuments.map { it.displayName }.toSet() }
    val filteredExternalRecents = remember(recentExternalDocuments, myDocNames) {
        recentExternalDocuments.filterNot { myDocNames.contains(it.displayName) }.take(4)
    }
    val recentLocalDocs = remember(myDocuments) { myDocuments.take(6) }
    val hasAnyRecent = recentLocalDocs.isNotEmpty() || filteredExternalRecents.isNotEmpty()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("home_screen"),
    ) {
        // Full-width top light-green gradient wash
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(320.dp)
                .background(extended.headerGradientBrush),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top Header: PDF Fleet logo + title + Settings gear icon
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SmartDocBrandMark(size = 38.dp)
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.testTag("home_app_title"),
                    )
                }

                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("home_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = stringResource(R.string.home_settings_desc),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }

            // 4x2 Tool Grid (8 tiles)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ToolGridRow(specs = primaryRow1)
                ToolGridRow(specs = primaryRow2)
            }

            // Two big AI cards: Chat with PDF & AI Summary (kept exactly as they are)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HomeAiQuickCard(
                    title = stringResource(R.string.feature_chat_pdf_title),
                    icon = Icons.AutoMirrored.Filled.Chat,
                    onClick = onOpenAiChat,
                    testTag = "home_ai_chat_card",
                    modifier = Modifier.weight(1f),
                )
                HomeAiQuickCard(
                    title = stringResource(R.string.feature_ai_summary_title),
                    icon = Icons.Filled.AutoAwesome,
                    onClick = onOpenAiSummary,
                    testTag = "home_ai_summary_card",
                    modifier = Modifier.weight(1f),
                )
            }

            // "More Tools" row opening the dedicated More Tools screen
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpenMoreTools)
                    .testTag("home_more_tools_button"),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = if (extended.isDark) 0.dp else 1.5.dp),
                border = BorderStroke(1.dp, extended.cardBorder),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.GridView,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.home_more_tools),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.home_more_tools_subtitle_stage6),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // White rounded Recent container filling remaining height
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp),
                ) {
                    // Section header: clock icon + "Recent" on left, Green "All Files" on right
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 12.dp, top = 16.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AccessTime,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = stringResource(R.string.home_recent_label),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        Box(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onOpenAllFiles)
                                .padding(horizontal = 10.dp)
                                .testTag("home_all_files_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.home_all_files),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    if (!hasAnyRecent) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 32.dp)
                                .padding(bottom = 72.dp)
                                .testTag("home_recent_empty_state"),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.size(84.dp),
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.home_recent_empty_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .navigationBarsPadding()
                                .testTag("home_recent_list"),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 4.dp,
                                bottom = 96.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(
                                items = recentLocalDocs,
                                key = { it.file.absolutePath },
                            ) { doc ->
                                DocumentFileListRow(
                                    item = doc,
                                    onOpen = { onOpenMyDocument(doc) },
                                    onShare = { onShareMyDocument(doc) },
                                    onRename = { renameTargetDoc = doc },
                                    onMoreClick = { selectedActionDoc = doc },
                                    testTagPrefix = "home_recent_row",
                                )
                            }

                            items(
                                items = filteredExternalRecents,
                                key = { it.uriString },
                            ) { recent ->
                                ExternalRecentPdfRow(
                                    record = recent,
                                    onOpen = { onOpenRecentExternal(recent) },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Green #00BF63 circular Floating + button (Scan Auto/Manual, Gallery, Import)
        FloatingActionButton(
            onClick = { showAddPopup = true },
            shape = CircleShape,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = Color.White,
            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 20.dp, bottom = 20.dp)
                .size(58.dp)
                .testTag("home_fab_add"),
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = stringResource(R.string.home_fab_add_desc),
                modifier = Modifier.size(30.dp),
            )
        }
    }

    // Add Document menu: Scan (Auto/Manual), Gallery (Image to PDF), Import
    if (showAddPopup) {
        AddDocumentPopupDialog(
            onScanAutoClick = {
                showAddPopup = false
                onOpenScanAuto()
            },
            onScanManualClick = {
                showAddPopup = false
                onOpenScanManual()
            },
            onGalleryClick = {
                showAddPopup = false
                onOpenGalleryToPdf()
            },
            onImportClick = {
                showAddPopup = false
                onImportPdf()
            },
            onDismiss = { showAddPopup = false },
        )
    }

    // File actions sheet, Rename dialog, Delete confirm dialog for Recent local docs
    val actionDoc = selectedActionDoc
    if (actionDoc != null) {
        FileActionsBottomSheet(
            item = actionDoc,
            onToggleFavourite = { onToggleFavourite(actionDoc) },
            onChatWithPdf = { onChatWithPdfForFile(actionDoc.file) },
            onAiSummary = { onAiSummaryForFile(actionDoc.file) },
            onEditPdf = { onEditPdfForFile(actionDoc.file) },
            onMergePdf = { onOpenMergePdfForFile(actionDoc.file) },
            onSplitPdf = { onOpenSplitPdfForFile(actionDoc.file) },
            onRotatePages = { onOpenPageToolForFile(PdfPageToolMode.ROTATE, actionDoc.file) },
            onDeletePages = { onOpenPageToolForFile(PdfPageToolMode.DELETE, actionDoc.file) },
            onReorderPages = { onOpenPageToolForFile(PdfPageToolMode.REORDER, actionDoc.file) },
            onExtractPages = { onOpenPageToolForFile(PdfPageToolMode.EXTRACT, actionDoc.file) },
            onCompressPdf = { onCompressPdfForFile(actionDoc.file) },
            onPdfToImage = { onPdfToImageForFile(actionDoc.file) },
            onPdfToTxt = { onPdfToTxtForFile(actionDoc.file) },
            onTextToPdf = { onTextToPdfForFile(actionDoc.file) },
            onWatermarkPdf = { onWatermarkPdfForFile(actionDoc.file) },
            onPageNumbers = { onPageNumbersForFile(actionDoc.file) },
            onHeaderFooter = { onHeaderFooterForFile(actionDoc.file) },
            onExtractImages = { onExtractImagesForFile(actionDoc.file) },
            onLongImage = { onLongImageForFile(actionDoc.file) },
            onPrintPdf = { onPrintPdfForFile(actionDoc) },
            onPdfToWord = { onPdfToOfficeForFile(OfficeConversionTarget.WORD_DOCX, actionDoc.file) },
            onPdfToExcel = { onPdfToOfficeForFile(OfficeConversionTarget.EXCEL_XLSX, actionDoc.file) },
            onPdfToPpt = { onPdfToOfficeForFile(OfficeConversionTarget.PPT_PPTX, actionDoc.file) },
            onFormFiller = { onFormFillerForFile(actionDoc.file) },
            onSecureRedact = { onSecureRedactForFile(actionDoc.file) },
            onBookmarksToc = { onBookmarksTocForFile(actionDoc.file) },
            onMetadataEditor = { onMetadataEditorForFile(actionDoc.file) },
            onComparePdf = { onComparePdfForFile(actionDoc.file) },
            onReadAloud = { onReadAloudForFile(actionDoc.file) },
            onBatchProcess = { onBatchProcessForFile(actionDoc.file) },
            onLockPdf = { onLockPdfFile(actionDoc.file) },
            onUnlockPdf = { onUnlockPdfFile(actionDoc.file) },
            onDelete = { deleteTargetDoc = actionDoc },
            onShare = { onShareMyDocument(actionDoc) },
            onDismiss = { selectedActionDoc = null },
        )
    }

    val renameDoc = renameTargetDoc
    if (renameDoc != null) {
        RenameFileDialog(
            currentName = renameDoc.displayName,
            onConfirm = { newBase ->
                renameTargetDoc = null
                onRenameMyDocument(renameDoc, newBase)
            },
            onDismiss = { renameTargetDoc = null },
        )
    }

    val deleteDoc = deleteTargetDoc
    if (deleteDoc != null) {
        DeleteFileConfirmDialog(
            fileName = deleteDoc.displayName,
            onConfirm = {
                deleteTargetDoc = null
                onDeleteMyDocument(deleteDoc)
            },
            onDismiss = { deleteTargetDoc = null },
        )
    }
}

@Composable
private fun HomeAiQuickCard(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val extended = LocalSmartDocColors.current
    Card(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (extended.isDark) 0.dp else 1.5.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 52.dp)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(19.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ToolGridRow(
    specs: List<HomeToolItemSpec>,
    slotCount: Int = specs.size,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        specs.forEach { spec ->
            ToolGridItem(
                label = stringResource(spec.labelRes),
                icon = spec.icon,
                iconTint = Color.White,
                iconContainerColor = spec.accent,
                onClick = spec.onClick,
                testTag = spec.testTag,
                showComingSoonDot = spec.isComingSoon,
                modifier = Modifier.weight(1f),
            )
        }
        repeat((slotCount - specs.size).coerceAtLeast(0)) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun ExternalRecentPdfRow(
    record: RecentPdfItem,
    onOpen: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    val sizeText = remember(record.fileSizeBytes) {
        SafeFileShareHelper.formatFileSize(record.fileSizeBytes)
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onOpen)
            .testTag("home_external_recent_${record.displayName}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (extended.isDark) 0.dp else 1.dp),
        border = BorderStroke(1.dp, extended.cardBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(width = 48.dp, height = 60.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PictureAsPdf,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = record.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = sizeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (record.pageCount > 0) {
                    Text(
                        text = stringResource(R.string.viewer_thumbnails_title, record.pageCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
