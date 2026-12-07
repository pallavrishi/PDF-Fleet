package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.FileSortOption
import com.example.ui.FilesMediaTab
import com.example.ui.MyDocumentFileItem
import com.example.ui.components.DeleteFileConfirmDialog
import com.example.ui.components.DocumentFileGridCard
import com.example.ui.components.DocumentFileListRow
import com.example.ui.components.FileActionsBottomSheet
import com.example.ui.components.RenameFileDialog
import com.example.ui.components.SortByBottomSheet
import com.example.manage.PdfPageToolMode
import com.example.tools.OfficeConversionTarget
import com.example.ui.theme.LocalSmartDocColors
import java.io.File

/**
 * Reference Screen 14: Favourites screen with PDF / JPEG tabs, search, Sort/Grid menu, and favourite documents.
 */
@Composable
fun FavouritesScreen(
    myDocuments: List<MyDocumentFileItem>,
    selectedSortOption: FileSortOption,
    isGridView: Boolean,
    onBack: () -> Unit,
    onSelectSortOption: (FileSortOption) -> Unit,
    onToggleGridView: () -> Unit,
    onOpenDocument: (MyDocumentFileItem) -> Unit,
    onShareDocument: (MyDocumentFileItem) -> Unit,
    onRenameDocument: (MyDocumentFileItem, String) -> Unit,
    onDeleteDocument: (MyDocumentFileItem) -> Unit,
    onToggleFavourite: (MyDocumentFileItem) -> Unit,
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
) {
    val extended = LocalSmartDocColors.current
    var activeTab by remember { mutableStateOf(FilesMediaTab.ALL) }
    var isSearchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var overflowMenuExpanded by remember { mutableStateOf(false) }
    var showSortSheet by remember { mutableStateOf(false) }
    var actionTargetDoc by remember { mutableStateOf<MyDocumentFileItem?>(null) }
    var renameTargetDoc by remember { mutableStateOf<MyDocumentFileItem?>(null) }
    var deleteTargetDoc by remember { mutableStateOf<MyDocumentFileItem?>(null) }

    val favouriteDocs = remember(myDocuments, activeTab, selectedSortOption, searchQuery) {
        val favs = myDocuments.filter { it.isFavourite }
        val tabFiltered = when (activeTab) {
            FilesMediaTab.ALL -> favs
            FilesMediaTab.PDF -> favs.filter { it.isPdf }
            FilesMediaTab.JPEG -> favs.filter { it.isJpeg }
            FilesMediaTab.TXT -> favs.filter { it.isTxt }
            FilesMediaTab.OFFICE -> favs.filter { it.isOffice }
        }
        val query = searchQuery.trim()
        val searched = if (query.isEmpty()) {
            tabFiltered
        } else {
            tabFiltered.filter { doc ->
                doc.displayName.contains(query, ignoreCase = true) ||
                    (doc.folderName?.contains(query, ignoreCase = true) == true) ||
                    doc.tags.any { it.contains(query, ignoreCase = true) }
            }
        }
        when (selectedSortOption) {
            FileSortOption.NAME -> searched.sortedBy { it.displayName.lowercase() }
            FileSortOption.FILE_SIZE -> searched.sortedByDescending { it.sizeBytes }
            FileSortOption.NEW_TO_OLD -> searched.sortedByDescending { it.lastModifiedMs }
            FileSortOption.OLD_TO_NEW -> searched.sortedBy { it.lastModifiedMs }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("favourites_screen"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("favourites_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.viewer_back_desc),
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }

            if (isSearchVisible) {
                TextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.files_search_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = extended.inputFill,
                        unfocusedContainerColor = extended.inputFill,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    trailingIcon = {
                        IconButton(onClick = {
                            searchQuery = ""
                            isSearchVisible = false
                        }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.action_close),
                            )
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("favourites_search_input"),
                )
            } else {
                Text(
                    text = stringResource(R.string.favourites_screen_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 4.dp),
                )
                IconButton(
                    onClick = { isSearchVisible = true },
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("favourites_search_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = stringResource(R.string.files_search_desc),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }

            Box {
                IconButton(
                    onClick = { overflowMenuExpanded = true },
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("favourites_menu_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.viewer_action_more),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                DropdownMenu(
                    expanded = overflowMenuExpanded,
                    onDismissRequest = { overflowMenuExpanded = false },
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.files_menu_sort_by)) },
                        leadingIcon = {
                            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null)
                        },
                        onClick = {
                            overflowMenuExpanded = false
                            showSortSheet = true
                        },
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(
                                    if (isGridView) R.string.files_menu_list else R.string.files_menu_grid,
                                ),
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = if (isGridView) Icons.AutoMirrored.Filled.ViewList else Icons.Filled.GridView,
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            overflowMenuExpanded = false
                            onToggleGridView()
                        },
                    )
                }
            }
        }

        FilesPdfJpegTabBar(
            activeTab = activeTab,
            onSelectTab = { activeTab = it },
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp),
        )
        HorizontalDivider(color = extended.cardBorder)

        if (favouriteDocs.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp)
                    .testTag("favourites_empty_state"),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = Icons.Filled.FavoriteBorder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.size(68.dp),
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.favourites_empty_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.favourites_empty_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        } else if (isGridView) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(items = favouriteDocs, key = { it.file.absolutePath }) { doc ->
                    DocumentFileGridCard(
                        item = doc,
                        onOpen = { onOpenDocument(doc) },
                        onMoreClick = { actionTargetDoc = doc },
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(items = favouriteDocs, key = { it.file.absolutePath }) { doc ->
                    DocumentFileListRow(
                        item = doc,
                        onOpen = { onOpenDocument(doc) },
                        onShare = { onShareDocument(doc) },
                        onRename = { renameTargetDoc = doc },
                        onMoreClick = { actionTargetDoc = doc },
                        testTagPrefix = "favourites_row",
                    )
                }
            }
        }
    }

    if (showSortSheet) {
        SortByBottomSheet(
            selectedSort = selectedSortOption,
            onSelectSort = onSelectSortOption,
            onDismiss = { showSortSheet = false },
        )
    }

    val actionDoc = actionTargetDoc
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
            onShare = { onShareDocument(actionDoc) },
            onDismiss = { actionTargetDoc = null },
        )
    }

    val renameDoc = renameTargetDoc
    if (renameDoc != null) {
        RenameFileDialog(
            currentName = renameDoc.displayName,
            onConfirm = { newBase ->
                renameTargetDoc = null
                onRenameDocument(renameDoc, newBase)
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
                onDeleteDocument(deleteDoc)
            },
            onDismiss = { deleteTargetDoc = null },
        )
    }
}
