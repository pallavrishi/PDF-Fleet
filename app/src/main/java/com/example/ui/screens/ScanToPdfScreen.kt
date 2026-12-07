package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.scanner.LiveDocumentDetection
import com.example.scanner.ScanFilter
import com.example.scanner.ScanMode
import com.example.scanner.ScanQuad
import com.example.scanner.ScanSaveFormat
import com.example.scanner.ScanStep
import com.example.scanner.ScanToPdfUiState
import com.example.scanner.ScannedPageItem
import java.io.File

@Composable
fun ScanToPdfScreen(
    uiState: ScanToPdfUiState,
    onBack: () -> Unit,
    onSyncPermission: (Boolean) -> Unit,
    onPermissionResult: (Boolean) -> Unit,
    onModeSelect: (ScanMode) -> Unit,
    onToggleTorch: () -> Unit,
    onLiveDetectionUpdated: (LiveDocumentDetection) -> Unit,
    onAutoScannerUnavailable: () -> Unit,
    onCameraUnavailable: (String?) -> Unit,
    onRetryCamera: () -> Unit,
    onPrepareCaptureFile: () -> File?,
    onCaptureStarted: () -> Unit,
    onPhotoCaptured: (File) -> Unit,
    onCaptureFailed: (Boolean) -> Unit,
    onBackToBatchFromCamera: () -> Unit,
    onRotatePendingLeft: () -> Unit,
    onRotatePendingRight: () -> Unit,
    onPendingFilterChange: (ScanFilter) -> Unit,
    onOpenCropPending: () -> Unit,
    onRetakePending: () -> Unit,
    onCancelPendingToBatch: () -> Unit,
    onAcceptPending: (scanAnother: Boolean) -> Unit,
    onAddMorePages: () -> Unit,
    onMovePage: (Int, Int) -> Unit,
    onRotatePageLeft: (String) -> Unit,
    onRotatePageRight: (String) -> Unit,
    onPageFilterChange: (String, ScanFilter) -> Unit,
    onApplyFilterToAll: (ScanFilter) -> Unit,
    onOpenCropPage: (String) -> Unit,
    onRetakePage: (String) -> Unit,
    onDeletePage: (String) -> Unit,
    onApplyCropQuad: (ScanQuad) -> Unit,
    onCloseCropDialog: () -> Unit,
    onAutoDetectQuad: suspend (ScannedPageItem) -> ScanQuad?,
    onPreviewPdfClick: () -> Unit,
    onSaveClick: () -> Unit,
    onCancelProcessing: () -> Unit,
    onClosePdfPreview: () -> Unit,
    onOpenSaveFromPreview: () -> Unit,
    onCloseSaveSheet: () -> Unit,
    onSelectSaveFormat: (ScanSaveFormat) -> Unit,
    onFileNameChange: (String) -> Unit,
    onSaveToMyDocuments: () -> Unit,
    onSaveToDeviceSaf: () -> Unit,
    onShareCurrent: () -> Unit,
    onOpenSavedInViewer: () -> Unit,
    onExtractTextFromBatch: () -> Unit,
    onExtractTextFromSaved: () -> Unit,
    onMailSaved: () -> Unit,
    onShareSaved: () -> Unit,
    onRenameSaved: (String) -> Unit,
    onDismissSavedResult: () -> Unit,
    renderProcessedBitmap: suspend (ScannedPageItem, Int) -> Bitmap?,
    renderUncroppedBitmap: suspend (ScannedPageItem, Int) -> Bitmap?,
    renderPdfPreviewPage: suspend (Int, Int) -> Bitmap?,
    modifier: Modifier = Modifier,
) {
    // Modal overlays & sheets
    uiState.activeCropPage?.let { cropPage ->
        ScanCornerCropDialog(
            page = cropPage,
            loadUncroppedBitmap = { item -> renderUncroppedBitmap(item, 1200) },
            onAutoDetectQuad = onAutoDetectQuad,
            onApply = onApplyCropQuad,
            onDismiss = onCloseCropDialog,
        )
    }

    uiState.processingProgress?.let { progress ->
        ScanProcessingDialog(
            progress = progress,
            onCancel = onCancelProcessing,
        )
    }

    val previewArtifact = uiState.previewPdfArtifact
    if (uiState.isPdfPreviewOpen && previewArtifact != null) {
        ScanPdfPreviewDialog(
            artifact = previewArtifact,
            renderPreviewPage = renderPdfPreviewPage,
            onSaveClick = onOpenSaveFromPreview,
            onShareClick = onShareCurrent,
            onDismiss = onClosePdfPreview,
        )
    }

    if (uiState.isSaveSheetOpen) {
        ScanSaveOptionsSheet(
            pageCount = uiState.pages.size,
            selectedFormat = uiState.saveFormat,
            fileName = uiState.suggestedFileName,
            onSelectFormat = onSelectSaveFormat,
            onFileNameChange = onFileNameChange,
            onSaveToMyDocuments = onSaveToMyDocuments,
            onSaveToDeviceSaf = onSaveToDeviceSaf,
            onShare = onShareCurrent,
            onDismiss = onCloseSaveSheet,
        )
    }

    uiState.savedResult?.let { saved ->
        ScanSavedResultDialog(
            result = saved,
            onOpenInViewer = onOpenSavedInViewer,
            onExtractTextOcr = onExtractTextFromSaved,
            onMail = onMailSaved,
            onShare = onShareSaved,
            onRenameSaved = onRenameSaved,
            onDismiss = onDismissSavedResult,
        )
    }

    when (uiState.step) {
        ScanStep.CAMERA -> {
            ScanCameraSection(
                uiState = uiState,
                onBack = onBack,
                onBackToBatch = onBackToBatchFromCamera,
                onSyncPermission = onSyncPermission,
                onPermissionResult = onPermissionResult,
                onModeSelect = onModeSelect,
                onToggleTorch = onToggleTorch,
                onLiveDetectionUpdated = onLiveDetectionUpdated,
                onAutoScannerUnavailable = onAutoScannerUnavailable,
                onCameraUnavailable = onCameraUnavailable,
                onRetryCamera = onRetryCamera,
                onPrepareCaptureFile = onPrepareCaptureFile,
                onCaptureStarted = onCaptureStarted,
                onPhotoCaptured = onPhotoCaptured,
                onCaptureFailed = onCaptureFailed,
                modifier = modifier,
            )
        }

        ScanStep.SINGLE_PREVIEW -> {
            val pending = uiState.pendingCapture
            if (pending != null) {
                SingleCapturePreviewScaffold(
                    item = pending,
                    isRetakeReplacement = uiState.retakeTargetPageId != null,
                    onBack = onCancelPendingToBatch,
                    onRotateLeft = onRotatePendingLeft,
                    onRotateRight = onRotatePendingRight,
                    onFilterChange = onPendingFilterChange,
                    onCropClick = onOpenCropPending,
                    onRetake = onRetakePending,
                    onAcceptAndAddMore = { onAcceptPending(true) },
                    onAcceptAndReview = { onAcceptPending(false) },
                    renderProcessedBitmap = { item -> renderProcessedBitmap(item, 1280) },
                    modifier = modifier,
                )
            }
        }

        ScanStep.BATCH_REVIEW -> {
            BatchScanReviewScaffold(
                uiState = uiState,
                onBack = onBack,
                onAddMorePages = onAddMorePages,
                onMovePage = onMovePage,
                onRotatePageLeft = onRotatePageLeft,
                onRotatePageRight = onRotatePageRight,
                onPageFilterChange = onPageFilterChange,
                onApplyFilterToAll = onApplyFilterToAll,
                onOpenCropPage = onOpenCropPage,
                onRetakePage = onRetakePage,
                onDeletePage = onDeletePage,
                onPreviewPdfClick = onPreviewPdfClick,
                onSaveClick = onSaveClick,
                onExtractTextOcr = onExtractTextFromBatch,
                renderProcessedBitmap = { item -> renderProcessedBitmap(item, 420) },
                modifier = modifier,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SingleCapturePreviewScaffold(
    item: ScannedPageItem,
    isRetakeReplacement: Boolean,
    onBack: () -> Unit,
    onRotateLeft: () -> Unit,
    onRotateRight: () -> Unit,
    onFilterChange: (ScanFilter) -> Unit,
    onCropClick: () -> Unit,
    onRetake: () -> Unit,
    onAcceptAndAddMore: () -> Unit,
    onAcceptAndReview: () -> Unit,
    renderProcessedBitmap: suspend (ScannedPageItem) -> Bitmap?,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    val previewBitmap by produceState<Bitmap?>(initialValue = null, item.signature) {
        value = renderProcessedBitmap(item)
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
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("scan_single_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.viewer_back_desc),
                            )
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = stringResource(R.string.scan_single_preview_title),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            if (item.autoDetected) {
                                Text(
                                    text = stringResource(R.string.scan_auto_cropped_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = onRotateLeft,
                            modifier = Modifier.testTag("scan_single_rotate_left"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.RotateLeft,
                                contentDescription = stringResource(R.string.gallery_rotate_left),
                            )
                        }
                        IconButton(
                            onClick = onRotateRight,
                            modifier = Modifier.testTag("scan_single_rotate_right"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.RotateRight,
                                contentDescription = stringResource(R.string.gallery_rotate_right),
                            )
                        }
                        IconButton(
                            onClick = onCropClick,
                            modifier = Modifier.testTag("scan_single_crop"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Crop,
                                contentDescription = stringResource(R.string.scan_crop_4_corners),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            }
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilterChoiceRow(
                        selected = item.filter,
                        onSelect = onFilterChange,
                        tagPrefix = "scan_single_filter",
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = onRetake,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 50.dp)
                                .testTag("scan_retake_button"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.scan_retake_action),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (!isRetakeReplacement) {
                            OutlinedButton(
                                onClick = onAcceptAndAddMore,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 50.dp)
                                    .testTag("scan_accept_next_button"),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AddAPhoto,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = stringResource(R.string.scan_accept_add_next),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Button(
                            onClick = onAcceptAndReview,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 50.dp)
                                .testTag("scan_accept_done_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = stringResource(R.string.scan_accept_page),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            val bmp = previewBitmap
            if (bmp != null && !bmp.isRecycled) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shadowElevation = 3.dp,
                ) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = item.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            } else {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BatchScanReviewScaffold(
    uiState: ScanToPdfUiState,
    onBack: () -> Unit,
    onAddMorePages: () -> Unit,
    onMovePage: (Int, Int) -> Unit,
    onRotatePageLeft: (String) -> Unit,
    onRotatePageRight: (String) -> Unit,
    onPageFilterChange: (String, ScanFilter) -> Unit,
    onApplyFilterToAll: (ScanFilter) -> Unit,
    onOpenCropPage: (String) -> Unit,
    onRetakePage: (String) -> Unit,
    onDeletePage: (String) -> Unit,
    onPreviewPdfClick: () -> Unit,
    onSaveClick: () -> Unit,
    onExtractTextOcr: () -> Unit,
    renderProcessedBitmap: suspend (ScannedPageItem) -> Bitmap?,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val haptic = LocalHapticFeedback.current
    var draggedId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val latestPages by rememberUpdatedState(uiState.pages)

    fun handleDragStep(itemId: String, deltaY: Float) {
        dragOffsetY += deltaY
        val itemInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == itemId } ?: return
        val currentIdx = latestPages.indexOfFirst { it.id == itemId }
        if (currentIdx < 0) return

        val draggedCenterY = itemInfo.offset + itemInfo.size / 2f + dragOffsetY
        if (dragOffsetY > 0f && currentIdx < latestPages.lastIndex) {
            val nextInfo = listState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.index == itemInfo.index + 1 }
            if (nextInfo != null && draggedCenterY > nextInfo.offset + nextInfo.size / 2f) {
                onMovePage(currentIdx, currentIdx + 1)
                dragOffsetY -= (nextInfo.offset - itemInfo.offset)
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        } else if (dragOffsetY < 0f && currentIdx > 0) {
            val prevInfo = listState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.index == itemInfo.index - 1 }
            if (prevInfo != null && draggedCenterY < prevInfo.offset + prevInfo.size / 2f) {
                onMovePage(currentIdx, currentIdx - 1)
                dragOffsetY += (itemInfo.offset - prevInfo.offset)
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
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
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("scan_batch_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.viewer_back_desc),
                            )
                        }
                    },
                    title = {
                        Text(
                            text = stringResource(R.string.scan_screen_title),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    },
                    actions = {
                        TextButton(
                            onClick = onAddMorePages,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("scan_add_more_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AddAPhoto,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.scan_add_pages),
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            }
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.navigationBarsPadding()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedButton(
                            onClick = onPreviewPdfClick,
                            enabled = !uiState.isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 52.dp)
                                .testTag("scan_preview_pdf_button"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Preview,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.gallery_preview_pdf),
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Button(
                            onClick = onSaveClick,
                            enabled = !uiState.isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 52.dp)
                                .testTag("scan_save_export_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SaveAlt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.scan_save_export),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .testTag("scan_batch_pages_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "batch_header_filters") {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.scan_pages_count, uiState.pages.size),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.scan_filter_all_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            FilterChoiceRow(
                                selected = uiState.defaultBatchFilter,
                                onSelect = onApplyFilterToAll,
                                tagPrefix = "scan_batch_filter",
                            )
                            Text(
                                text = stringResource(R.string.gallery_reorder_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(
                                onClick = onExtractTextOcr,
                                enabled = !uiState.isBusy && uiState.pages.isNotEmpty(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("scan_batch_ocr_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.TextSnippet,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.ocr_extract_action),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }

                itemsIndexed(
                    items = uiState.pages,
                    key = { _, item -> item.id },
                ) { index, page ->
                    val isDragging = draggedId == page.id
                    ScannedPageCard(
                        index = index,
                        page = page,
                        isDragging = isDragging,
                        dragOffsetY = if (isDragging) dragOffsetY else 0f,
                        listState = listState,
                        onStartDrag = {
                            draggedId = page.id
                            dragOffsetY = 0f
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        onDragDelta = { deltaY -> handleDragStep(page.id, deltaY) },
                        onEndDrag = {
                            draggedId = null
                            dragOffsetY = 0f
                        },
                        onRotateLeft = { onRotatePageLeft(page.id) },
                        onRotateRight = { onRotatePageRight(page.id) },
                        onCrop = { onOpenCropPage(page.id) },
                        onRetake = { onRetakePage(page.id) },
                        onDelete = { onDeletePage(page.id) },
                        onCycleFilter = {
                            val next = when (page.filter) {
                                ScanFilter.COLOUR -> ScanFilter.GRAYSCALE
                                ScanFilter.GRAYSCALE -> ScanFilter.BLACK_WHITE
                                ScanFilter.BLACK_WHITE -> ScanFilter.COLOUR
                            }
                            onPageFilterChange(page.id, next)
                        },
                        renderThumbnail = renderProcessedBitmap,
                    )
                }

                item(key = "scan_batch_spacer") {
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun ScannedPageCard(
    index: Int,
    page: ScannedPageItem,
    isDragging: Boolean,
    dragOffsetY: Float,
    listState: LazyListState,
    onStartDrag: () -> Unit,
    onDragDelta: (Float) -> Unit,
    onEndDrag: () -> Unit,
    onRotateLeft: () -> Unit,
    onRotateRight: () -> Unit,
    onCrop: () -> Unit,
    onRetake: () -> Unit,
    onDelete: () -> Unit,
    onCycleFilter: () -> Unit,
    renderThumbnail: suspend (ScannedPageItem) -> Bitmap?,
) {
    val thumb by produceState<Bitmap?>(initialValue = null, page.signature) {
        value = renderThumbnail(page)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (isDragging) 1f else 0f)
            .graphicsLayer {
                translationY = dragOffsetY
                scaleX = if (isDragging) 1.02f else 1f
                scaleY = if (isDragging) 1.02f else 1f
            }
            .pointerInput(page.id, listState) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { onStartDrag() },
                    onDragEnd = onEndDrag,
                    onDragCancel = onEndDrag,
                    onDrag = { change, dragAmount ->
                        change.consume()
                        onDragDelta(dragAmount.y)
                    },
                )
            }
            .testTag("scan_page_card_$index"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        border = BorderStroke(
            width = if (isDragging) 2.dp else 1.dp,
            color = if (isDragging) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outline
            },
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    modifier = Modifier.size(72.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        val bmp = thumb
                        if (bmp != null && !bmp.isRecycled) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = page.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                text = stringResource(R.string.gallery_page_badge, index + 1),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = onCycleFilter)
                                .testTag("scan_page_filter_pill_$index"),
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                        ) {
                            Text(
                                text = stringResource(filterLabelRes(page.filter)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                    Text(
                        text = page.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .pointerInput(page.id, listState) {
                            detectDragGestures(
                                onDragStart = { onStartDrag() },
                                onDragEnd = onEndDrag,
                                onDragCancel = onEndDrag,
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    onDragDelta(dragAmount.y)
                                },
                            )
                        }
                        .testTag("scan_drag_handle_$index"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.DragHandle,
                        contentDescription = stringResource(R.string.gallery_drag_handle_desc),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onRotateLeft,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("scan_rotate_left_$index"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.RotateLeft,
                        contentDescription = stringResource(R.string.gallery_rotate_left),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                IconButton(
                    onClick = onRotateRight,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("scan_rotate_right_$index"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.RotateRight,
                        contentDescription = stringResource(R.string.gallery_rotate_right),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                IconButton(
                    onClick = onCrop,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("scan_crop_page_$index"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Crop,
                        contentDescription = stringResource(R.string.scan_crop_4_corners),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                IconButton(
                    onClick = onRetake,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("scan_retake_page_$index"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CameraAlt,
                        contentDescription = stringResource(R.string.scan_retake_action),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("scan_delete_page_$index"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = stringResource(R.string.gallery_remove_action),
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterChoiceRow(
    selected: ScanFilter,
    onSelect: (ScanFilter) -> Unit,
    tagPrefix: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ScanFilter.entries.forEach { filter ->
            val isSelected = filter == selected
            val bg = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh
            val fg = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            val border = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelect(filter) }
                    .testTag("${tagPrefix}_${filter.name.lowercase()}"),
                shape = RoundedCornerShape(12.dp),
                color = bg,
                border = BorderStroke(1.dp, border),
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(filterLabelRes(filter)),
                        style = MaterialTheme.typography.labelMedium,
                        color = fg,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun filterLabelRes(filter: ScanFilter): Int {
    return when (filter) {
        ScanFilter.COLOUR -> R.string.scan_filter_colour
        ScanFilter.GRAYSCALE -> R.string.scan_filter_grayscale
        ScanFilter.BLACK_WHITE -> R.string.scan_filter_bw
    }
}
