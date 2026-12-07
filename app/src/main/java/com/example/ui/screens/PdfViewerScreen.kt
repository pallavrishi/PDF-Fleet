package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material.icons.filled.ViewDay
import androidx.compose.material.icons.filled.WidthFull
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.viewer.PdfDocumentMetadata
import com.example.viewer.PdfDocumentState
import com.example.viewer.PdfFitMode
import com.example.viewer.PdfOpenFailureReason
import com.example.viewer.PdfSearchState
import com.example.viewer.PdfViewMode
import com.example.viewer.PdfViewerUiState
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.distinctUntilChanged

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfViewerScreen(
    uiState: PdfViewerUiState,
    onBack: () -> Unit,
    onOpenPickerClick: () -> Unit,
    onSubmitPassword: (String) -> Unit,
    onCancelPassword: () -> Unit,
    onToggleViewMode: () -> Unit,
    onToggleFitMode: () -> Unit,
    onCurrentPageChanged: (Int) -> Unit,
    onJumpToPage: (Int) -> Unit,
    onZoomScaleChange: (Float) -> Unit,
    onSetThumbnailsOpen: (Boolean) -> Unit,
    onSetGoToPageOpen: (Boolean) -> Unit,
    onSetSearchVisible: (Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onRunSearch: () -> Unit,
    onNavigateSearchMatch: (Int) -> Unit,
    onShareClick: () -> Unit,
    onPrintClick: () -> Unit,
    onSaveCopyClick: () -> Unit,
    onExtractTextOcr: () -> Unit,
    onEditPdfClick: () -> Unit,
    onChatWithPdfClick: () -> Unit,
    onAiSummaryClick: () -> Unit,
    renderPage: suspend (Int, Int) -> Bitmap?,
    renderThumbnail: suspend (Int) -> Bitmap?,
    modifier: Modifier = Modifier,
) {
    var overflowExpanded by remember { mutableStateOf(false) }
    val loadedState = uiState.documentState as? PdfDocumentState.Loaded
    val isDocumentLoaded = loadedState != null

    // Dialogs & Sheets
    when (val docState = uiState.documentState) {
        is PdfDocumentState.PasswordPrompt -> {
            PdfPasswordDialog(
                displayName = docState.displayName,
                isWrongPassword = docState.isWrongPassword,
                isUnlocking = docState.isUnlocking,
                onUnlock = onSubmitPassword,
                onCancel = onCancelPassword,
            )
        }

        is PdfDocumentState.Loaded -> {
            if (uiState.isGoToPageOpen) {
                GoToPageDialog(
                    currentPage = uiState.currentPage,
                    pageCount = docState.metadata.pageCount,
                    onJumpToPage = onJumpToPage,
                    onDismiss = { onSetGoToPageOpen(false) },
                )
            }
            if (uiState.isThumbnailsOpen) {
                PageThumbnailsSheet(
                    pageCount = docState.metadata.pageCount,
                    currentPage = uiState.currentPage,
                    pageDimensions = docState.metadata.pageDimensions,
                    renderThumbnail = renderThumbnail,
                    onSelectPage = onJumpToPage,
                    onDismiss = { onSetThumbnailsOpen(false) },
                )
            }
        }

        else -> Unit
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Column(
                modifier = Modifier.background(com.example.ui.theme.LocalSmartDocColors.current.softHeaderBrush),
            ) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                        navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                        actionIconContentColor = MaterialTheme.colorScheme.onBackground,
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("viewer_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.viewer_back_desc),
                            )
                        }
                    },
                    title = {
                        Text(
                            text = loadedState?.metadata?.displayName
                                ?: stringResource(R.string.viewer_screen_title),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    actions = {
                        if (isDocumentLoaded) {
                            IconButton(
                                onClick = onEditPdfClick,
                                modifier = Modifier.testTag("viewer_edit_pdf_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.EditNote,
                                    contentDescription = stringResource(R.string.viewer_action_edit_pdf),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                            IconButton(
                                onClick = { onSetSearchVisible(!uiState.searchState.isBarVisible) },
                                modifier = Modifier.testTag("viewer_search_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = stringResource(R.string.viewer_action_search),
                                    tint = if (uiState.searchState.isBarVisible) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                )
                            }
                            IconButton(
                                onClick = { onSetThumbnailsOpen(true) },
                                modifier = Modifier.testTag("viewer_thumbnails_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.GridView,
                                    contentDescription = stringResource(R.string.viewer_action_thumbnails),
                                )
                            }
                        }

                        Box {
                            IconButton(
                                onClick = { overflowExpanded = true },
                                modifier = Modifier.testTag("viewer_more_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = stringResource(R.string.viewer_action_more),
                                )
                            }
                            val chatTitle = stringResource(R.string.viewer_action_open_chat)
                            val summaryTitle = stringResource(R.string.viewer_action_open_summary)
                            DropdownMenu(
                                expanded = overflowExpanded,
                                onDismissRequest = { overflowExpanded = false },
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.viewer_open_another)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.FolderOpen,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    },
                                    onClick = {
                                        overflowExpanded = false
                                        onOpenPickerClick()
                                    },
                                    modifier = Modifier.testTag("viewer_menu_open_another"),
                                )
                                if (isDocumentLoaded) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.viewer_action_edit_pdf)) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.EditNote,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                        },
                                        onClick = {
                                            overflowExpanded = false
                                            onEditPdfClick()
                                        },
                                        modifier = Modifier.testTag("viewer_menu_edit_pdf"),
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.viewer_action_share)) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Share,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                        },
                                        onClick = {
                                            overflowExpanded = false
                                            onShareClick()
                                        },
                                        modifier = Modifier.testTag("viewer_menu_share"),
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.viewer_action_print)) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Print,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                        },
                                        onClick = {
                                            overflowExpanded = false
                                            onPrintClick()
                                        },
                                        modifier = Modifier.testTag("viewer_menu_print"),
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.viewer_action_save_copy)) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.SaveAlt,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                        },
                                        onClick = {
                                            overflowExpanded = false
                                            onSaveCopyClick()
                                        },
                                        modifier = Modifier.testTag("viewer_menu_save_copy"),
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.ocr_extract_action)) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.TextSnippet,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                        },
                                        onClick = {
                                            overflowExpanded = false
                                            onExtractTextOcr()
                                        },
                                        modifier = Modifier.testTag("viewer_menu_ocr"),
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                                    DropdownMenuItem(
                                        text = { Text(chatTitle) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Chat,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                        },
                                        onClick = {
                                            overflowExpanded = false
                                            onChatWithPdfClick()
                                        },
                                        modifier = Modifier.testTag("viewer_menu_chat_pdf"),
                                    )
                                    DropdownMenuItem(
                                        text = { Text(summaryTitle) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.AutoAwesome,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                        },
                                        onClick = {
                                            overflowExpanded = false
                                            onAiSummaryClick()
                                        },
                                        modifier = Modifier.testTag("viewer_menu_ai_summary"),
                                    )
                                }
                            }
                        }
                    },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                // Inline Search Bar
                AnimatedVisibility(visible = isDocumentLoaded && uiState.searchState.isBarVisible) {
                    ViewerSearchBar(
                        searchState = uiState.searchState,
                        onQueryChange = onSearchQueryChange,
                        onSearch = onRunSearch,
                        onPrevMatch = { onNavigateSearchMatch(-1) },
                        onNextMatch = { onNavigateSearchMatch(1) },
                        onExtractTextOcr = onExtractTextOcr,
                        onClose = { onSetSearchVisible(false) },
                    )
                }

                // Large PDF Performance Notice
                if (loadedState != null &&
                    (loadedState.metadata.pageCount >= 100 ||
                        loadedState.metadata.fileSizeBytes >= 30L * 1024L * 1024L)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(
                                R.string.viewer_large_file_banner,
                                loadedState.metadata.pageCount,
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        },
        bottomBar = {
            if (loadedState != null) {
                ViewerBottomBar(
                    currentPage = uiState.currentPage,
                    pageCount = loadedState.metadata.pageCount,
                    viewMode = uiState.viewMode,
                    fitMode = uiState.fitMode,
                    zoomScale = uiState.zoomScale,
                    onOpenGoToPage = { onSetGoToPageOpen(true) },
                    onPrevPage = { onJumpToPage(uiState.currentPage - 1) },
                    onNextPage = { onJumpToPage(uiState.currentPage + 1) },
                    onToggleViewMode = onToggleViewMode,
                    onToggleFitMode = onToggleFitMode,
                    onZoomOut = { onZoomScaleChange((uiState.zoomScale - 0.5f).coerceAtLeast(1f)) },
                    onZoomIn = { onZoomScaleChange((uiState.zoomScale + 0.5f).coerceAtMost(4f)) },
                    onResetZoom = { onZoomScaleChange(1f) },
                    onShareClick = onShareClick,
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center,
        ) {
            when (val docState = uiState.documentState) {
                is PdfDocumentState.Empty -> {
                    ViewerEmptyState(onOpenPickerClick = onOpenPickerClick)
                }

                is PdfDocumentState.Loading, is PdfDocumentState.PasswordPrompt -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = stringResource(R.string.viewer_loading),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                is PdfDocumentState.Error -> {
                    ViewerErrorState(
                        reason = docState.reason,
                        onOpenPickerClick = onOpenPickerClick,
                    )
                }

                is PdfDocumentState.Loaded -> {
                    PdfDocumentCanvas(
                        metadata = docState.metadata,
                        viewMode = uiState.viewMode,
                        fitMode = uiState.fitMode,
                        currentPage = uiState.currentPage,
                        zoomScale = uiState.zoomScale,
                        pageJumpRequest = uiState.pageJumpRequest,
                        onCurrentPageChanged = onCurrentPageChanged,
                        onZoomScaleChange = onZoomScaleChange,
                        renderPage = renderPage,
                    )
                }
            }
        }
    }
}

@Composable
private fun ViewerSearchBar(
    searchState: PdfSearchState,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onPrevMatch: () -> Unit,
    onNextMatch: () -> Unit,
    onExtractTextOcr: () -> Unit,
    onClose: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedTextField(
                    value = searchState.query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.viewer_search_hint)) },
                    trailingIcon = {
                        if (searchState.query.isNotEmpty()) {
                            IconButton(
                                onClick = { onQueryChange("") },
                                modifier = Modifier.testTag("viewer_search_clear"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.viewer_search_clear),
                                )
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("viewer_search_input"),
                )
                IconButton(
                    onClick = onSearch,
                    modifier = Modifier.testTag("viewer_search_submit"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = stringResource(R.string.viewer_action_search),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("viewer_search_close"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.viewer_search_close),
                    )
                }
            }

            if (searchState.isSearching) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = stringResource(
                            R.string.viewer_search_progress,
                            searchState.scannedPages,
                            max(1, searchState.totalPages),
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else if (searchState.hasCompletedSearch) {
                when {
                    searchState.hasNoTextLayer -> {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.viewer_search_no_text_layer),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.testTag("viewer_search_no_text_layer"),
                                )
                                OutlinedButton(
                                    onClick = onExtractTextOcr,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("viewer_search_run_ocr_button"),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.TextSnippet,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.ocr_extract_action),
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }

                    searchState.matches.isEmpty() -> {
                        Text(
                            text = stringResource(R.string.viewer_search_no_matches, searchState.query.trim()),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("viewer_search_no_matches"),
                        )
                    }

                    else -> {
                        val active = searchState.activeMatch
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(
                                        R.string.viewer_search_results_count,
                                        searchState.activeMatchIndex + 1,
                                        searchState.matches.size,
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                if (active != null) {
                                    Text(
                                        text = "${stringResource(R.string.viewer_search_match_page, active.pageIndex + 1)}: ${active.snippet}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = onPrevMatch,
                                    modifier = Modifier.testTag("viewer_search_prev"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.KeyboardArrowUp,
                                        contentDescription = stringResource(R.string.viewer_search_prev),
                                    )
                                }
                                IconButton(
                                    onClick = onNextMatch,
                                    modifier = Modifier.testTag("viewer_search_next"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.KeyboardArrowDown,
                                        contentDescription = stringResource(R.string.viewer_search_next),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        }
    }
}

@Composable
private fun PdfDocumentCanvas(
    metadata: PdfDocumentMetadata,
    viewMode: PdfViewMode,
    fitMode: PdfFitMode,
    currentPage: Int,
    zoomScale: Float,
    pageJumpRequest: com.example.viewer.PageJumpRequest?,
    onCurrentPageChanged: (Int) -> Unit,
    onZoomScaleChange: (Float) -> Unit,
    renderPage: suspend (Int, Int) -> Bitmap?,
) {
    var panOffset by remember(metadata.sourceUri, viewMode, fitMode) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(zoomScale) {
        if (zoomScale <= 1.01f) {
            panOffset = Offset.Zero
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds(),
    ) {
        val density = LocalDensity.current
        val viewportWidthDp = maxWidth
        val viewportHeightDp = maxHeight
        val viewportWidthPx = with(density) { viewportWidthDp.toPx() }
        val viewportHeightPx = with(density) { viewportHeightDp.toPx() }

        fun clampOffset(offset: Offset, scale: Float): Offset {
            if (scale <= 1.01f) return Offset.Zero
            val maxX = ((viewportWidthPx * (scale - 1f)) / 2f).coerceAtLeast(0f)
            val maxY = ((viewportHeightPx * (scale - 1f)) / 2f).coerceAtLeast(0f)
            return Offset(
                x = offset.x.coerceIn(-maxX, maxX),
                y = offset.y.coerceIn(-maxY, maxY),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(metadata.sourceUri, viewMode, fitMode) {
                    detectTapGestures(
                        onDoubleTap = {
                            val nextScale = if (zoomScale > 1.25f) 1f else 2.2f
                            onZoomScaleChange(nextScale)
                            if (nextScale <= 1.01f) panOffset = Offset.Zero
                        },
                    )
                }
                .pointerInput(zoomScale, viewportWidthPx, viewportHeightPx) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var currentScale = zoomScale
                        var currentOffset = panOffset
                        do {
                            val event = awaitPointerEvent()
                            val activePointers = event.changes.count { it.pressed }
                            if (activePointers >= 2) {
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val centroidSize = event.calculateCentroidSize(useCurrent = false)
                                if (centroidSize > 0f && (abs(zoomChange - 1f) > 0.002f || panChange != Offset.Zero)) {
                                    currentScale = (currentScale * zoomChange).coerceIn(1f, 4f)
                                    currentOffset = clampOffset(currentOffset + panChange, currentScale)
                                    onZoomScaleChange(currentScale)
                                    panOffset = currentOffset
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            } else if (activePointers == 1 && currentScale > 1.02f) {
                                val panChange = event.calculatePan()
                                if (panChange != Offset.Zero) {
                                    val nextOffset = clampOffset(currentOffset + panChange, currentScale)
                                    if (nextOffset != currentOffset) {
                                        currentOffset = nextOffset
                                        panOffset = currentOffset
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .graphicsLayer {
                    scaleX = zoomScale
                    scaleY = zoomScale
                    translationX = panOffset.x
                    translationY = panOffset.y
                },
        ) {
            if (viewMode == PdfViewMode.CONTINUOUS) {
                val listState = rememberLazyListState(initialFirstVisibleItemIndex = currentPage)

                LaunchedEffect(pageJumpRequest?.token) {
                    pageJumpRequest?.let { req ->
                        if (req.pageIndex in 0 until metadata.pageCount) {
                            listState.scrollToItem(req.pageIndex)
                        }
                    }
                }

                LaunchedEffect(listState) {
                    snapshotFlow {
                        val layoutInfo = listState.layoutInfo
                        val viewportCenter =
                            (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                        layoutInfo.visibleItemsInfo.minByOrNull { item ->
                            abs((item.offset + item.size / 2) - viewportCenter)
                        }?.index ?: listState.firstVisibleItemIndex
                    }
                        .distinctUntilChanged()
                        .collect { visibleIdx ->
                            onCurrentPageChanged(visibleIdx)
                        }
                }

                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(vertical = 12.dp, horizontal = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    userScrollEnabled = zoomScale <= 1.02f,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("viewer_continuous_list"),
                ) {
                    items(
                        count = metadata.pageCount,
                        key = { "${metadata.sourceUri}_$it" },
                    ) { pageIndex ->
                        val aspect = metadata.pageDimensions.getOrNull(pageIndex)?.aspectRatio ?: 0.707f
                        PdfPageTile(
                            pageIndex = pageIndex,
                            aspectRatio = aspect,
                            fitMode = fitMode,
                            viewportWidthDp = (viewportWidthDp - 16.dp).coerceAtLeast(120.dp),
                            viewportHeightDp = (viewportHeightDp - 24.dp).coerceAtLeast(160.dp),
                            zoomScale = zoomScale,
                            renderPage = renderPage,
                        )
                    }
                }
            } else {
                val pagerState = rememberPagerState(
                    initialPage = currentPage.coerceIn(0, (metadata.pageCount - 1).coerceAtLeast(0)),
                    pageCount = { metadata.pageCount },
                )

                LaunchedEffect(pageJumpRequest?.token) {
                    pageJumpRequest?.let { req ->
                        if (req.pageIndex in 0 until metadata.pageCount &&
                            pagerState.currentPage != req.pageIndex
                        ) {
                            pagerState.scrollToPage(req.pageIndex)
                        }
                    }
                }

                LaunchedEffect(pagerState) {
                    snapshotFlow { pagerState.currentPage }
                        .distinctUntilChanged()
                        .collect { page -> onCurrentPageChanged(page) }
                }

                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = zoomScale <= 1.02f,
                    beyondViewportPageCount = 1,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("viewer_single_pager"),
                ) { pageIndex ->
                    val aspect = metadata.pageDimensions.getOrNull(pageIndex)?.aspectRatio ?: 0.707f
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        PdfPageTile(
                            pageIndex = pageIndex,
                            aspectRatio = aspect,
                            fitMode = fitMode,
                            viewportWidthDp = (viewportWidthDp - 16.dp).coerceAtLeast(120.dp),
                            viewportHeightDp = (viewportHeightDp - 16.dp).coerceAtLeast(160.dp),
                            zoomScale = zoomScale,
                            renderPage = renderPage,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfPageTile(
    pageIndex: Int,
    aspectRatio: Float,
    fitMode: PdfFitMode,
    viewportWidthDp: Dp,
    viewportHeightDp: Dp,
    zoomScale: Float,
    renderPage: suspend (Int, Int) -> Bitmap?,
) {
    val density = LocalDensity.current
    val (tileWidthDp, tileHeightDp) = remember(aspectRatio, fitMode, viewportWidthDp, viewportHeightDp) {
        if (fitMode == PdfFitMode.FIT_PAGE) {
            val widthFromHeight = viewportHeightDp * aspectRatio
            val finalW = min(viewportWidthDp.value, widthFromHeight.value).dp
            val finalH = (finalW.value / aspectRatio).dp
            finalW to finalH
        } else {
            val finalW = viewportWidthDp
            val finalH = (finalW.value / aspectRatio).dp
            finalW to finalH
        }
    }

    val renderBucketWidthPx by remember(tileWidthDp, zoomScale) {
        derivedStateOf {
            val basePx = with(density) { tileWidthDp.toPx() }
            val multiplier = if (zoomScale > 1.6f) 1.75f else 1.25f
            (basePx * multiplier).roundToInt()
        }
    }

    val bitmap by produceState<Bitmap?>(initialValue = null, pageIndex, renderBucketWidthPx) {
        value = renderPage(pageIndex, renderBucketWidthPx)
    }

    Surface(
        modifier = Modifier
            .width(tileWidthDp)
            .height(tileHeightDp)
            .testTag("viewer_page_$pageIndex"),
        shape = RoundedCornerShape(6.dp),
        color = Color.White,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 2.dp,
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            val bmp = bitmap
            if (bmp != null && !bmp.isRecycled) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = stringResource(R.string.viewer_page_number_label, pageIndex + 1),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.viewer_page_number_label, pageIndex + 1),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.DarkGray,
                    )
                }
            }
        }
    }
}

@Composable
private fun ViewerBottomBar(
    currentPage: Int,
    pageCount: Int,
    viewMode: PdfViewMode,
    fitMode: PdfFitMode,
    zoomScale: Float,
    onOpenGoToPage: () -> Unit,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onToggleViewMode: () -> Unit,
    onToggleFitMode: () -> Unit,
    onZoomOut: () -> Unit,
    onZoomIn: () -> Unit,
    onResetZoom: () -> Unit,
    onShareClick: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                // Page Indicator + Prev/Next in Single-Page mode
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (viewMode == PdfViewMode.SINGLE_PAGE) {
                        IconButton(
                            onClick = onPrevPage,
                            enabled = currentPage > 0,
                            modifier = Modifier.testTag("viewer_prev_page_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = stringResource(R.string.viewer_action_prev_page),
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenGoToPage)
                            .testTag("viewer_page_indicator"),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.viewer_page_indicator,
                                    currentPage + 1,
                                    pageCount,
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    if (viewMode == PdfViewMode.SINGLE_PAGE) {
                        IconButton(
                            onClick = onNextPage,
                            enabled = currentPage < pageCount - 1,
                            modifier = Modifier.testTag("viewer_next_page_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = stringResource(R.string.viewer_action_next_page),
                            )
                        }
                    }
                }

                // Mode, Fit, Zoom, and Quick Share actions
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    IconButton(
                        onClick = onToggleViewMode,
                        modifier = Modifier.testTag("viewer_toggle_mode_button"),
                    ) {
                        Icon(
                            imageVector = if (viewMode == PdfViewMode.CONTINUOUS) {
                                Icons.Filled.ViewDay
                            } else {
                                Icons.Filled.ViewCarousel
                            },
                            contentDescription = stringResource(
                                if (viewMode == PdfViewMode.CONTINUOUS) {
                                    R.string.viewer_action_single_page_mode
                                } else {
                                    R.string.viewer_action_continuous_mode
                                },
                            ),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }

                    IconButton(
                        onClick = onToggleFitMode,
                        modifier = Modifier.testTag("viewer_toggle_fit_button"),
                    ) {
                        Icon(
                            imageVector = if (fitMode == PdfFitMode.FIT_WIDTH) {
                                Icons.Filled.WidthFull
                            } else {
                                Icons.Filled.FitScreen
                            },
                            contentDescription = stringResource(
                                if (fitMode == PdfFitMode.FIT_WIDTH) {
                                    R.string.viewer_action_fit_page
                                } else {
                                    R.string.viewer_action_fit_width
                                },
                            ),
                        )
                    }

                    IconButton(
                        onClick = onZoomOut,
                        enabled = zoomScale > 1.01f,
                        modifier = Modifier.testTag("viewer_zoom_out_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ZoomOut,
                            contentDescription = stringResource(R.string.viewer_action_zoom_out),
                        )
                    }

                    if (zoomScale > 1.05f) {
                        Surface(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onResetZoom)
                                .testTag("viewer_reset_zoom_button"),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${(zoomScale * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onZoomIn,
                        enabled = zoomScale < 3.99f,
                        modifier = Modifier.testTag("viewer_zoom_in_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ZoomIn,
                            contentDescription = stringResource(R.string.viewer_action_zoom_in),
                        )
                    }

                    IconButton(
                        onClick = onShareClick,
                        modifier = Modifier.testTag("viewer_quick_share_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = stringResource(R.string.viewer_action_share),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewerEmptyState(
    onOpenPickerClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .padding(24.dp)
            .widthIn(max = 420.dp)
            .fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PictureAsPdf,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp),
                )
            }
            Text(
                text = stringResource(R.string.viewer_empty_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.viewer_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onOpenPickerClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
                    .testTag("viewer_empty_open_pdf_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Icon(
                    imageVector = Icons.Filled.FolderOpen,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.viewer_open_pdf),
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun ViewerErrorState(
    reason: PdfOpenFailureReason,
    onOpenPickerClick: () -> Unit,
) {
    val errorText = when (reason) {
        PdfOpenFailureReason.UNSUPPORTED_FILE -> stringResource(R.string.viewer_error_unsupported)
        PdfOpenFailureReason.CORRUPTED_FILE -> stringResource(R.string.viewer_error_corrupted)
        PdfOpenFailureReason.TOO_LARGE -> stringResource(R.string.viewer_error_too_large)
        PdfOpenFailureReason.READ_FAILED -> stringResource(R.string.viewer_error_read_failed)
    }

    Card(
        modifier = Modifier
            .padding(24.dp)
            .widthIn(max = 420.dp)
            .fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(44.dp),
            )
            Text(
                text = errorText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("viewer_error_message"),
            )
            Button(
                onClick = onOpenPickerClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 50.dp)
                    .testTag("viewer_error_retry_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text(
                    text = stringResource(R.string.viewer_open_another),
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
