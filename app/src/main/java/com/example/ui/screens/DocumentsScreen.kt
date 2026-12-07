package com.example.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.DocumentFolder
import com.example.core.DuplicateFileGroup
import com.example.core.StorageUsageInfo
import com.example.core.TrashedDocumentItem
import com.example.manage.PdfPageToolMode
import com.example.tools.OfficeConversionTarget
import com.example.ui.FileCategoryFilter
import com.example.ui.FileSortOption
import com.example.ui.FilesMediaTab
import com.example.ui.MyDocumentFileItem
import com.example.ui.components.DeleteFileConfirmDialog
import com.example.ui.components.DocumentFileGridCard
import com.example.ui.components.DocumentFileListRow
import com.example.ui.components.FileActionsBottomSheet
import com.example.ui.components.FilterFilesBottomSheet
import com.example.ui.components.RenameFileDialog
import com.example.ui.components.SortByBottomSheet
import com.example.ui.theme.LocalSmartDocColors
import java.io.File

private enum class DocumentsSection {
    ALL_FILES,
    FOLDERS,
    FAVOURITES,
    TRASH,
}

/**
 * My Documents (Files) screen with:
 * - Section switcher: All Files, Folders (create/rename/delete/move), Favourites, Trash (restore/permanent delete)
 * - Media tabs: All / PDF / JPEG / TXT / Office
 * - Storage usage summary bar & duplicate file detector
 * - Search (name, folder, tags), Tags filter chips, Category filter, Sort, List / 2-Column Grid
 */
@Composable
fun DocumentsScreen(
    myDocuments: List<MyDocumentFileItem>,
    folders: List<DocumentFolder>,
    allTags: List<String>,
    trashedDocuments: List<TrashedDocumentItem>,
    duplicateGroups: List<DuplicateFileGroup>,
    storageUsage: StorageUsageInfo,
    selectedCategoryFilter: FileCategoryFilter,
    selectedSortOption: FileSortOption,
    isGridView: Boolean,
    onBack: () -> Unit,
    onSelectCategoryFilter: (FileCategoryFilter) -> Unit,
    onSelectSortOption: (FileSortOption) -> Unit,
    onToggleGridView: () -> Unit,
    onOpenDocument: (MyDocumentFileItem) -> Unit,
    onShareDocument: (MyDocumentFileItem) -> Unit,
    onRenameDocument: (MyDocumentFileItem, String) -> Unit,
    onDeleteDocument: (MyDocumentFileItem) -> Unit,
    onToggleFavourite: (MyDocumentFileItem) -> Unit,
    onCreateFolder: (String) -> Unit,
    onRenameFolder: (folderId: String, newName: String) -> Unit,
    onDeleteFolder: (folderId: String) -> Unit,
    onMoveDocumentToFolder: (MyDocumentFileItem, folderId: String?) -> Unit,
    onSaveDocumentTags: (MyDocumentFileItem, List<String>) -> Unit,
    onRestoreTrashedDocument: (TrashedDocumentItem) -> Unit,
    onDeleteTrashedDocumentPermanently: (TrashedDocumentItem) -> Unit,
    onEmptyTrash: () -> Unit,
    onScanDuplicates: () -> Unit,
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
    onOpenSmartSearch: () -> Unit,
    onLockPdfFile: (File) -> Unit,
    onUnlockPdfFile: (File) -> Unit,
) {
    val extended = LocalSmartDocColors.current
    var activeSection by remember { mutableStateOf(DocumentsSection.ALL_FILES) }
    var activeTab by remember { mutableStateOf(FilesMediaTab.ALL) }
    var selectedFolderId by remember { mutableStateOf<String?>(null) }
    var selectedTagFilter by remember { mutableStateOf<String?>(null) }
    var isSearchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var overflowMenuExpanded by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var showSortSheet by remember { mutableStateOf(false) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var renameTargetFolder by remember { mutableStateOf<DocumentFolder?>(null) }
    var deleteTargetFolder by remember { mutableStateOf<DocumentFolder?>(null) }
    var showDuplicatesSheet by remember { mutableStateOf(false) }
    var showEmptyTrashConfirm by remember { mutableStateOf(false) }
    var permanentDeleteTarget by remember { mutableStateOf<TrashedDocumentItem?>(null) }

    var actionTargetDoc by remember { mutableStateOf<MyDocumentFileItem?>(null) }
    var renameTargetDoc by remember { mutableStateOf<MyDocumentFileItem?>(null) }
    var deleteTargetDoc by remember { mutableStateOf<MyDocumentFileItem?>(null) }
    var moveFolderTargetDoc by remember { mutableStateOf<MyDocumentFileItem?>(null) }
    var manageTagsTargetDoc by remember { mutableStateOf<MyDocumentFileItem?>(null) }

    val selectedFolder = remember(folders, selectedFolderId) {
        folders.firstOrNull { it.id == selectedFolderId }
    }
    val favouriteCount = remember(myDocuments) { myDocuments.count { it.isFavourite } }
    val folderFileCounts = remember(myDocuments) {
        myDocuments.mapNotNull { it.folderId }.groupingBy { it }.eachCount()
    }

    val filteredDocuments = remember(
        myDocuments,
        activeSection,
        selectedFolderId,
        activeTab,
        selectedCategoryFilter,
        selectedTagFilter,
        selectedSortOption,
        searchQuery,
    ) {
        val sectionFiltered = when (activeSection) {
            DocumentsSection.ALL_FILES -> myDocuments
            DocumentsSection.FAVOURITES -> myDocuments.filter { it.isFavourite }
            DocumentsSection.FOLDERS -> {
                if (selectedFolderId != null) {
                    myDocuments.filter { it.folderId == selectedFolderId }
                } else {
                    emptyList()
                }
            }
            DocumentsSection.TRASH -> emptyList()
        }
        val tabFiltered = when (activeTab) {
            FilesMediaTab.ALL -> sectionFiltered
            FilesMediaTab.PDF -> sectionFiltered.filter {
                it.isPdf || (selectedCategoryFilter == FileCategoryFilter.EXTRACTED_TEXT && it.isTxt)
            }
            FilesMediaTab.JPEG -> sectionFiltered.filter { it.isJpeg }
            FilesMediaTab.TXT -> sectionFiltered.filter { it.isTxt }
            FilesMediaTab.OFFICE -> sectionFiltered.filter { it.isOffice }
        }
        val categoryFiltered = if (selectedCategoryFilter == FileCategoryFilter.ALL) {
            tabFiltered
        } else {
            tabFiltered.filter { it.matchesCategory.contains(selectedCategoryFilter) }
        }
        val tagFiltered = if (selectedTagFilter == null) {
            categoryFiltered
        } else {
            categoryFiltered.filter { doc ->
                doc.tags.any { it.equals(selectedTagFilter, ignoreCase = true) }
            }
        }
        val queryTrimmed = searchQuery.trim()
        val searched = if (queryTrimmed.isEmpty()) {
            tagFiltered
        } else {
            tagFiltered.filter { doc ->
                doc.displayName.contains(queryTrimmed, ignoreCase = true) ||
                    (doc.folderName?.contains(queryTrimmed, ignoreCase = true) == true) ||
                    doc.tags.any { it.contains(queryTrimmed, ignoreCase = true) }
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
            .testTag("files_screen"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = {
                    if (activeSection == DocumentsSection.FOLDERS && selectedFolderId != null) {
                        selectedFolderId = null
                    } else {
                        onBack()
                    }
                },
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("files_back_button"),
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
                    placeholder = {
                        Text(
                            text = stringResource(R.string.files_search_hint),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = extended.inputFill,
                        unfocusedContainerColor = extended.inputFill,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                searchQuery = ""
                                isSearchVisible = false
                            },
                            modifier = Modifier.testTag("files_search_close_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.action_close),
                            )
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("files_search_input"),
                )
            } else {
                Text(
                    text = if (activeSection == DocumentsSection.FOLDERS && selectedFolder != null) {
                        selectedFolder.name
                    } else {
                        stringResource(R.string.files_screen_title)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 4.dp),
                )
                IconButton(
                    onClick = { isSearchVisible = true },
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("files_search_button"),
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
                        .testTag("files_menu_button"),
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
                        text = { Text(stringResource(R.string.files_folder_create)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.CreateNewFolder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        },
                        onClick = {
                            overflowMenuExpanded = false
                            showCreateFolderDialog = true
                        },
                        modifier = Modifier.testTag("files_menu_new_folder_item"),
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.files_menu_find_duplicates)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        },
                        onClick = {
                            overflowMenuExpanded = false
                            onScanDuplicates()
                            showDuplicatesSheet = true
                        },
                        modifier = Modifier.testTag("files_menu_duplicates_item"),
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.files_menu_smart_search)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.FindInPage,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        },
                        onClick = {
                            overflowMenuExpanded = false
                            onOpenSmartSearch()
                        },
                        modifier = Modifier.testTag("files_menu_smart_search_item"),
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.files_menu_filter)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.FilterList,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        },
                        onClick = {
                            overflowMenuExpanded = false
                            showFilterSheet = true
                        },
                        modifier = Modifier.testTag("files_menu_filter_item"),
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.files_menu_sort_by)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        },
                        onClick = {
                            overflowMenuExpanded = false
                            showSortSheet = true
                        },
                        modifier = Modifier.testTag("files_menu_sort_item"),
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
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        },
                        onClick = {
                            overflowMenuExpanded = false
                            onToggleGridView()
                        },
                        modifier = Modifier.testTag("files_menu_grid_toggle_item"),
                    )
                }
            }
        }

        // Section Switcher: All Files | Folders | Favourites | Trash
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionChip(
                label = stringResource(R.string.files_section_all, myDocuments.size),
                selected = activeSection == DocumentsSection.ALL_FILES,
                onClick = {
                    activeSection = DocumentsSection.ALL_FILES
                    selectedFolderId = null
                },
                testTag = "files_section_all",
            )
            SectionChip(
                label = stringResource(R.string.files_section_folders, folders.size),
                selected = activeSection == DocumentsSection.FOLDERS,
                onClick = {
                    activeSection = DocumentsSection.FOLDERS
                    selectedFolderId = null
                },
                icon = Icons.Filled.Folder,
                testTag = "files_section_folders",
            )
            SectionChip(
                label = stringResource(R.string.files_section_favourites, favouriteCount),
                selected = activeSection == DocumentsSection.FAVOURITES,
                onClick = {
                    activeSection = DocumentsSection.FAVOURITES
                    selectedFolderId = null
                },
                icon = Icons.Filled.Favorite,
                testTag = "files_section_favourites",
            )
            SectionChip(
                label = stringResource(R.string.files_section_trash, trashedDocuments.size),
                selected = activeSection == DocumentsSection.TRASH,
                onClick = {
                    activeSection = DocumentsSection.TRASH
                    selectedFolderId = null
                },
                icon = Icons.Filled.DeleteOutline,
                testTag = "files_section_trash",
            )
        }

        // Storage usage summary bar (shown on All Files and Folders root)
        if (activeSection == DocumentsSection.ALL_FILES ||
            (activeSection == DocumentsSection.FOLDERS && selectedFolderId == null)
        ) {
            FilesStorageSummaryBar(
                storageUsage = storageUsage,
                duplicateGroupsCount = duplicateGroups.size,
                onOpenDuplicates = {
                    onScanDuplicates()
                    showDuplicatesSheet = true
                },
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }

        // Media tabs bar for file listings (All / PDF / JPEG / TXT / Office)
        val isShowingFileList = activeSection == DocumentsSection.ALL_FILES ||
            activeSection == DocumentsSection.FAVOURITES ||
            (activeSection == DocumentsSection.FOLDERS && selectedFolderId != null)

        if (isShowingFileList) {
            FilesPdfJpegTabBar(
                activeTab = activeTab,
                onSelectTab = { activeTab = it },
                showAllTab = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
            )
            HorizontalDivider(color = extended.cardBorder)

            // Tag filter chips when user has tags
            if (allTags.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    allTags.forEach { tag ->
                        val isSelected = selectedTagFilter.equals(tag, ignoreCase = true)
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedTagFilter = if (isSelected) null else tag
                            },
                            label = { Text("#$tag") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Label,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier.testTag("files_tag_filter_$tag"),
                        )
                    }
                }
            }

            // Active category filter chip banner
            if (selectedCategoryFilter != FileCategoryFilter.ALL) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = stringResource(filterLabelRes(selectedCategoryFilter)),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.files_filter_clear),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { onSelectCategoryFilter(FileCategoryFilter.ALL) }
                                    .testTag("files_active_filter_clear"),
                            )
                        }
                    }
                }
            }
        }

        // Main Section Content
        when {
            activeSection == DocumentsSection.TRASH -> {
                TrashSectionContent(
                    trashedDocuments = trashedDocuments,
                    onRestore = onRestoreTrashedDocument,
                    onRequestPermanentDelete = { permanentDeleteTarget = it },
                    onRequestEmptyTrash = { showEmptyTrashConfirm = true },
                )
            }

            activeSection == DocumentsSection.FOLDERS && selectedFolderId == null -> {
                FoldersSectionContent(
                    folders = folders,
                    folderFileCounts = folderFileCounts,
                    onCreateFolderClick = { showCreateFolderDialog = true },
                    onOpenFolder = { selectedFolderId = it.id },
                    onRenameFolderClick = { renameTargetFolder = it },
                    onDeleteFolderClick = { deleteTargetFolder = it },
                )
            }

            filteredDocuments.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp)
                        .testTag("files_empty_state"),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Description,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.size(72.dp),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.files_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.files_empty_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            isGridView -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                        .testTag("files_grid_view"),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(
                        items = filteredDocuments,
                        key = { it.file.absolutePath },
                    ) { doc ->
                        DocumentFileGridCard(
                            item = doc,
                            onOpen = { onOpenDocument(doc) },
                            onMoreClick = { actionTargetDoc = doc },
                        )
                    }
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                        .testTag("files_list_view"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(
                        items = filteredDocuments,
                        key = { it.file.absolutePath },
                    ) { doc ->
                        DocumentFileListRow(
                            item = doc,
                            onOpen = { onOpenDocument(doc) },
                            onShare = { onShareDocument(doc) },
                            onRename = { renameTargetDoc = doc },
                            onMoreClick = { actionTargetDoc = doc },
                            testTagPrefix = "files_row",
                        )
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        FilterFilesBottomSheet(
            selectedFilter = selectedCategoryFilter,
            onSelectFilter = onSelectCategoryFilter,
            onDismiss = { showFilterSheet = false },
        )
    }

    if (showSortSheet) {
        SortByBottomSheet(
            selectedSort = selectedSortOption,
            onSelectSort = onSelectSortOption,
            onDismiss = { showSortSheet = false },
        )
    }

    if (showCreateFolderDialog) {
        FolderNameDialog(
            titleRes = R.string.files_folder_create,
            confirmLabelRes = R.string.files_folder_create_confirm,
            onConfirm = { name ->
                showCreateFolderDialog = false
                onCreateFolder(name)
            },
            onDismiss = { showCreateFolderDialog = false },
        )
    }

    val folderToRename = renameTargetFolder
    if (folderToRename != null) {
        FolderNameDialog(
            titleRes = R.string.files_folder_rename,
            initialName = folderToRename.name,
            confirmLabelRes = R.string.dialog_save,
            onConfirm = { newName ->
                renameTargetFolder = null
                onRenameFolder(folderToRename.id, newName)
            },
            onDismiss = { renameTargetFolder = null },
        )
    }

    val folderToDelete = deleteTargetFolder
    if (folderToDelete != null) {
        DeleteFolderConfirmDialog(
            folderName = folderToDelete.name,
            fileCount = folderFileCounts[folderToDelete.id] ?: 0,
            onConfirm = {
                deleteTargetFolder = null
                if (selectedFolderId == folderToDelete.id) selectedFolderId = null
                onDeleteFolder(folderToDelete.id)
            },
            onDismiss = { deleteTargetFolder = null },
        )
    }

    if (showDuplicatesSheet) {
        DuplicatesBottomSheet(
            duplicateGroups = duplicateGroups,
            myDocuments = myDocuments,
            onMoveDuplicateToTrash = { doc -> onDeleteDocument(doc) },
            onDismiss = { showDuplicatesSheet = false },
        )
    }

    if (showEmptyTrashConfirm) {
        PermanentDeleteConfirmDialog(
            title = stringResource(R.string.files_trash_empty_confirm_title),
            body = stringResource(R.string.files_trash_empty_confirm_body, trashedDocuments.size),
            confirmLabel = stringResource(R.string.files_trash_empty_action),
            onConfirm = {
                showEmptyTrashConfirm = false
                onEmptyTrash()
            },
            onDismiss = { showEmptyTrashConfirm = false },
        )
    }

    val permDeleteItem = permanentDeleteTarget
    if (permDeleteItem != null) {
        PermanentDeleteConfirmDialog(
            title = stringResource(R.string.files_trash_delete_forever_title),
            body = stringResource(R.string.files_trash_delete_forever_body, permDeleteItem.originalDisplayName),
            confirmLabel = stringResource(R.string.files_trash_delete_forever),
            onConfirm = {
                permanentDeleteTarget = null
                onDeleteTrashedDocumentPermanently(permDeleteItem)
            },
            onDismiss = { permanentDeleteTarget = null },
        )
    }

    val moveDoc = moveFolderTargetDoc
    if (moveDoc != null) {
        MoveToFolderBottomSheet(
            document = moveDoc,
            folders = folders,
            onMoveToFolder = { folderId -> onMoveDocumentToFolder(moveDoc, folderId) },
            onCreateNewFolderClick = { showCreateFolderDialog = true },
            onDismiss = { moveFolderTargetDoc = null },
        )
    }

    val tagsDoc = manageTagsTargetDoc
    if (tagsDoc != null) {
        ManageTagsBottomSheet(
            document = tagsDoc,
            existingAllTags = allTags,
            onSaveTags = { tags -> onSaveDocumentTags(tagsDoc, tags) },
            onDismiss = { manageTagsTargetDoc = null },
        )
    }

    val actionDoc = actionTargetDoc
    if (actionDoc != null) {
        FileActionsBottomSheet(
            item = actionDoc,
            onToggleFavourite = { onToggleFavourite(actionDoc) },
            onMoveToFolder = { moveFolderTargetDoc = actionDoc },
            onManageTags = { manageTagsTargetDoc = actionDoc },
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

@Composable
private fun SectionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            )
        },
        leadingIcon = icon?.let { vector ->
            {
                Icon(
                    imageVector = vector,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
            selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
        ),
        modifier = Modifier
            .defaultMinSize(minHeight = 40.dp)
            .testTag(testTag),
    )
}

@Composable
private fun FoldersSectionContent(
    folders: List<DocumentFolder>,
    folderFileCounts: Map<String, Int>,
    onCreateFolderClick: () -> Unit,
    onOpenFolder: (DocumentFolder) -> Unit,
    onRenameFolderClick: (DocumentFolder) -> Unit,
    onDeleteFolderClick: (DocumentFolder) -> Unit,
) {
    val extended = LocalSmartDocColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .testTag("files_folders_section"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            Button(
                onClick = onCreateFolderClick,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                ),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("files_create_folder_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.CreateNewFolder,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.files_folder_create),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        if (folders.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = Icons.Outlined.FolderOpen,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.size(68.dp),
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.files_folders_empty_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.files_folders_empty_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(items = folders, key = { it.id }) { folder ->
                    val count = folderFileCounts[folder.id] ?: 0
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onOpenFolder(folder) }
                            .testTag("folder_card_${folder.name}"),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                        border = BorderStroke(1.dp, extended.cardBorder),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = folder.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = stringResource(R.string.files_folder_item_count, count),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = { onRenameFolderClick(folder) },
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                    .testTag("folder_rename_${folder.name}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = stringResource(R.string.files_folder_rename),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = { onDeleteFolderClick(folder) },
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                    .testTag("folder_delete_${folder.name}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = stringResource(R.string.files_folder_delete_title),
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrashSectionContent(
    trashedDocuments: List<TrashedDocumentItem>,
    onRestore: (TrashedDocumentItem) -> Unit,
    onRequestPermanentDelete: (TrashedDocumentItem) -> Unit,
    onRequestEmptyTrash: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .testTag("files_trash_section"),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, LocalSmartDocColors.current.cardBorder),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.files_trash_info_banner),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (trashedDocuments.isNotEmpty()) {
                    OutlinedButton(
                        onClick = onRequestEmptyTrash,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 42.dp)
                            .testTag("files_empty_trash_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteSweep,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.files_trash_empty_action),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        if (trashedDocuments.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp)
                    .testTag("files_trash_empty_state"),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.size(68.dp),
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.files_trash_empty_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.files_trash_empty_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(items = trashedDocuments, key = { it.trashId }) { item ->
                    TrashDocumentCard(
                        item = item,
                        onRestore = { onRestore(item) },
                        onDeleteForever = { onRequestPermanentDelete(item) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun FilesPdfJpegTabBar(
    activeTab: FilesMediaTab,
    onSelectTab: (FilesMediaTab) -> Unit,
    modifier: Modifier = Modifier,
    showAllTab: Boolean = true,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showAllTab) {
            FilesTabCell(
                label = stringResource(R.string.files_tab_all),
                selected = activeTab == FilesMediaTab.ALL,
                onClick = { onSelectTab(FilesMediaTab.ALL) },
                testTag = "files_tab_all",
                modifier = Modifier.weight(1f),
            )
        }
        FilesTabCell(
            label = stringResource(R.string.files_tab_pdf),
            selected = activeTab == FilesMediaTab.PDF,
            onClick = { onSelectTab(FilesMediaTab.PDF) },
            testTag = "files_tab_pdf",
            modifier = Modifier.weight(1f),
        )
        FilesTabCell(
            label = stringResource(R.string.files_tab_jpeg),
            selected = activeTab == FilesMediaTab.JPEG,
            onClick = { onSelectTab(FilesMediaTab.JPEG) },
            testTag = "files_tab_jpeg",
            modifier = Modifier.weight(1f),
        )
        FilesTabCell(
            label = stringResource(R.string.files_tab_txt),
            selected = activeTab == FilesMediaTab.TXT,
            onClick = { onSelectTab(FilesMediaTab.TXT) },
            testTag = "files_tab_txt",
            modifier = Modifier.weight(1f),
        )
        FilesTabCell(
            label = stringResource(R.string.files_tab_office),
            selected = activeTab == FilesMediaTab.OFFICE,
            onClick = { onSelectTab(FilesMediaTab.OFFICE) },
            testTag = "files_tab_office",
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun FilesTabCell(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clickable(onClick = onClick)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom,
    ) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.55f)
                .height(3.dp)
                .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent),
        )
    }
}

@StringRes
private fun filterLabelRes(filter: FileCategoryFilter): Int = when (filter) {
    FileCategoryFilter.ALL -> R.string.filter_all
    FileCategoryFilter.EXTRACTED_TEXT -> R.string.filter_extracted_text
    FileCategoryFilter.SCANNED_DOCUMENTS -> R.string.filter_scanned_documents
    FileCategoryFilter.IMAGE_TO_PDF -> R.string.filter_image_to_pdf
    FileCategoryFilter.ID_CARDS -> R.string.filter_id_cards
    FileCategoryFilter.MERGED_PDF -> R.string.filter_merged_pdf
    FileCategoryFilter.SPLIT_PDF -> R.string.filter_split_pdf
    FileCategoryFilter.EDITED_PDF -> R.string.filter_edited_pdf
    FileCategoryFilter.AI_SUMMARIES -> R.string.filter_ai_summaries
    FileCategoryFilter.SIGNATURES -> R.string.filter_signatures
    FileCategoryFilter.LOCK_PDF -> R.string.filter_lock_pdf
}
