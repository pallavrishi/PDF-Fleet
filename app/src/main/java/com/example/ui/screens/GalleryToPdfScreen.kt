package com.example.ui.screens

import android.graphics.Bitmap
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
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.gallery.GalleryImageItem
import com.example.gallery.GalleryPdfSettings
import com.example.gallery.GalleryToPdfUiState
import com.example.gallery.NormalizedCropRect
import com.example.gallery.PdfMarginOption
import com.example.gallery.PdfOrientationOption
import com.example.gallery.PdfPageSizeOption
import com.example.gallery.PdfQualityOption

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryToPdfScreen(
    uiState: GalleryToPdfUiState,
    onBack: () -> Unit,
    onPickPhotosClick: () -> Unit,
    onMoveImage: (fromIndex: Int, toIndex: Int) -> Unit,
    onRotateLeft: (String) -> Unit,
    onRotateRight: (String) -> Unit,
    onOpenCrop: (String) -> Unit,
    onApplyCrop: (String, NormalizedCropRect) -> Unit,
    onCloseCrop: () -> Unit,
    onRemoveImage: (String) -> Unit,
    onPageSizeChange: (PdfPageSizeOption) -> Unit,
    onOrientationChange: (PdfOrientationOption) -> Unit,
    onMarginChange: (PdfMarginOption) -> Unit,
    onQualityChange: (PdfQualityOption) -> Unit,
    onPreviewClick: () -> Unit,
    onSaveClick: () -> Unit,
    onCancelBuild: () -> Unit,
    onClosePreview: () -> Unit,
    onOpenSaveFromPreview: () -> Unit,
    onCloseSaveSheet: () -> Unit,
    onFileNameChange: (String) -> Unit,
    onSaveToDeviceSaf: () -> Unit,
    onSaveToMyDocuments: () -> Unit,
    onMailPdf: () -> Unit,
    onSharePdf: () -> Unit,
    onRenameSavedPdf: (String) -> Unit,
    onOpenSavedInViewer: () -> Unit,
    onDismissSavedResult: () -> Unit,
    renderItemThumbnail: suspend (GalleryImageItem) -> Bitmap?,
    renderCropBitmap: suspend (GalleryImageItem) -> Bitmap?,
    renderPdfPreviewPage: suspend (Int, Int) -> Bitmap?,
    modifier: Modifier = Modifier,
) {
    // Modal overlays & sheets
    val cropItem = uiState.currentCropItem
    if (cropItem != null) {
        GalleryCropDialog(
            item = cropItem,
            loadCropBitmap = renderCropBitmap,
            onApply = { rect -> onApplyCrop(cropItem.id, rect) },
            onDismiss = onCloseCrop,
        )
    }

    uiState.buildProgress?.let { progress ->
        GalleryBuildProgressDialog(
            progress = progress,
            onCancel = onCancelBuild,
        )
    }

    val previewArtifact = uiState.generatedArtifact
    if (uiState.isPreviewOpen && previewArtifact != null) {
        GalleryPdfPreviewDialog(
            artifact = previewArtifact,
            renderPreviewPage = renderPdfPreviewPage,
            onSaveClick = onOpenSaveFromPreview,
            onShareClick = onSharePdf,
            onDismiss = onClosePreview,
        )
    }

    if (uiState.isSaveSheetOpen && previewArtifact != null) {
        GallerySaveOptionsSheet(
            fileName = uiState.suggestedFileName,
            artifact = previewArtifact,
            onFileNameChange = onFileNameChange,
            onSaveToDeviceSaf = onSaveToDeviceSaf,
            onSaveToMyDocuments = onSaveToMyDocuments,
            onSharePdf = onSharePdf,
            onDismiss = onCloseSaveSheet,
        )
    }

    uiState.savedResult?.let { saved ->
        GallerySavedSuccessDialog(
            result = saved,
            onOpenInViewer = onOpenSavedInViewer,
            onMailPdf = onMailPdf,
            onSharePdf = onSharePdf,
            onRenamePdf = onRenameSavedPdf,
            onDismiss = onDismissSavedResult,
        )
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
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("gallery_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.viewer_back_desc),
                            )
                        }
                    },
                    title = {
                        Text(
                            text = stringResource(R.string.gallery_screen_title),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    },
                    actions = {
                        if (uiState.images.isNotEmpty()) {
                            TextButton(
                                onClick = onPickPhotosClick,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("gallery_add_photos_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AddPhotoAlternate,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.gallery_add_photos),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                if (uiState.isImporting) {
                    LinearProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        bottomBar = {
            if (uiState.images.isNotEmpty()) {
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
                                onClick = onPreviewClick,
                                enabled = !uiState.isImporting && uiState.buildProgress == null,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 52.dp)
                                    .testTag("gallery_preview_pdf_button"),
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
                                enabled = !uiState.isImporting && uiState.buildProgress == null,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 52.dp)
                                    .testTag("gallery_create_save_button"),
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
                                    text = stringResource(R.string.gallery_create_save),
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        if (uiState.images.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                GalleryEmptyState(
                    isImporting = uiState.isImporting,
                    onPickPhotosClick = onPickPhotosClick,
                )
            }
        } else {
            GalleryPhotoEditorList(
                images = uiState.images,
                settings = uiState.settings,
                onMoveImage = onMoveImage,
                onRotateLeft = onRotateLeft,
                onRotateRight = onRotateRight,
                onOpenCrop = onOpenCrop,
                onRemoveImage = onRemoveImage,
                onPageSizeChange = onPageSizeChange,
                onOrientationChange = onOrientationChange,
                onMarginChange = onMarginChange,
                onQualityChange = onQualityChange,
                renderItemThumbnail = renderItemThumbnail,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )
        }
    }
}

@Composable
private fun GalleryEmptyState(
    isImporting: Boolean,
    onPickPhotosClick: () -> Unit,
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
                    imageVector = Icons.Filled.PhotoLibrary,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp),
                )
            }
            Text(
                text = stringResource(R.string.gallery_empty_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.gallery_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onPickPhotosClick,
                enabled = !isImporting,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
                    .testTag("gallery_empty_pick_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                if (isImporting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.gallery_importing_photos),
                        fontWeight = FontWeight.Bold,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.AddPhotoAlternate,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.gallery_pick_photos),
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun GalleryPhotoEditorList(
    images: List<GalleryImageItem>,
    settings: GalleryPdfSettings,
    onMoveImage: (fromIndex: Int, toIndex: Int) -> Unit,
    onRotateLeft: (String) -> Unit,
    onRotateRight: (String) -> Unit,
    onOpenCrop: (String) -> Unit,
    onRemoveImage: (String) -> Unit,
    onPageSizeChange: (PdfPageSizeOption) -> Unit,
    onOrientationChange: (PdfOrientationOption) -> Unit,
    onMarginChange: (PdfMarginOption) -> Unit,
    onQualityChange: (PdfQualityOption) -> Unit,
    renderItemThumbnail: suspend (GalleryImageItem) -> Bitmap?,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val haptic = LocalHapticFeedback.current
    var draggedItemId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    val latestImages by rememberUpdatedState(images)

    fun handleDragStep(itemId: String, deltaY: Float) {
        dragOffsetY += deltaY
        val itemInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == itemId } ?: return
        val currentIdx = latestImages.indexOfFirst { it.id == itemId }
        if (currentIdx < 0) return

        val draggedCenterY = itemInfo.offset + itemInfo.size / 2f + dragOffsetY
        if (dragOffsetY > 0f && currentIdx < latestImages.lastIndex) {
            val nextInfo = listState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.index == itemInfo.index + 1 }
            if (nextInfo != null && draggedCenterY > nextInfo.offset + nextInfo.size / 2f) {
                onMoveImage(currentIdx, currentIdx + 1)
                dragOffsetY -= (nextInfo.offset - itemInfo.offset)
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        } else if (dragOffsetY < 0f && currentIdx > 0) {
            val prevInfo = listState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.index == itemInfo.index - 1 }
            if (prevInfo != null && draggedCenterY < prevInfo.offset + prevInfo.size / 2f) {
                onMoveImage(currentIdx, currentIdx - 1)
                dragOffsetY += (itemInfo.offset - prevInfo.offset)
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("gallery_photos_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header item at index 0 keeps photo item indices >= 1 so LazyColumn never shifts scroll on item 0 swap
            item(key = "header_summary") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.gallery_photos_count, images.size),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = stringResource(R.string.gallery_reorder_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            itemsIndexed(
                items = images,
                key = { _, item -> item.id },
            ) { index, item ->
                val isDragging = draggedItemId == item.id
                GalleryPhotoCard(
                    index = index,
                    item = item,
                    isDragging = isDragging,
                    dragOffsetY = if (isDragging) dragOffsetY else 0f,
                    listState = listState,
                    onStartDrag = {
                        draggedItemId = item.id
                        dragOffsetY = 0f
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onDragDelta = { deltaY -> handleDragStep(item.id, deltaY) },
                    onEndDrag = {
                        draggedItemId = null
                        dragOffsetY = 0f
                    },
                    onRotateLeft = { onRotateLeft(item.id) },
                    onRotateRight = { onRotateRight(item.id) },
                    onCrop = { onOpenCrop(item.id) },
                    onRemove = { onRemoveImage(item.id) },
                    renderItemThumbnail = renderItemThumbnail,
                )
            }

            item(key = "page_settings_card") {
                Spacer(modifier = Modifier.height(4.dp))
                GalleryPageSettingsCard(
                    settings = settings,
                    onPageSizeChange = onPageSizeChange,
                    onOrientationChange = onOrientationChange,
                    onMarginChange = onMarginChange,
                    onQualityChange = onQualityChange,
                )
            }

            item(key = "gallery_bottom_spacer") {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun GalleryPhotoCard(
    index: Int,
    item: GalleryImageItem,
    isDragging: Boolean,
    dragOffsetY: Float,
    listState: LazyListState,
    onStartDrag: () -> Unit,
    onDragDelta: (Float) -> Unit,
    onEndDrag: () -> Unit,
    onRotateLeft: () -> Unit,
    onRotateRight: () -> Unit,
    onCrop: () -> Unit,
    onRemove: () -> Unit,
    renderItemThumbnail: suspend (GalleryImageItem) -> Bitmap?,
) {
    val thumbBitmap by produceState<Bitmap?>(initialValue = null, item.id, item.version) {
        value = renderItemThumbnail(item)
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
            .pointerInput(item.id, listState) {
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
            .testTag("gallery_photo_card_$index"),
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
                // Thumbnail
                Surface(
                    modifier = Modifier.size(72.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Black,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        val bmp = thumbBitmap
                        if (bmp != null && !bmp.isRecycled) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = item.displayName,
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

                // Metadata
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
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
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                        if (!item.cropRect.isDefault) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                            ) {
                                Text(
                                    text = stringResource(R.string.gallery_cropped_tag),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = item.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${item.orientedWidth} × ${item.orientedHeight} px",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // Drag handle (immediate drag reorder)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .pointerInput(item.id, listState) {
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
                        .testTag("gallery_drag_handle_$index"),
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

            // Photo editing toolbar (Rotate Left, Rotate Right, Crop, Remove)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PhotoActionPill(
                    icon = Icons.AutoMirrored.Filled.RotateLeft,
                    label = stringResource(R.string.gallery_rotate_left),
                    onClick = onRotateLeft,
                    testTag = "gallery_rotate_left_$index",
                )
                PhotoActionPill(
                    icon = Icons.AutoMirrored.Filled.RotateRight,
                    label = stringResource(R.string.gallery_rotate_right),
                    onClick = onRotateRight,
                    testTag = "gallery_rotate_right_$index",
                )
                PhotoActionPill(
                    icon = Icons.Filled.Crop,
                    label = stringResource(R.string.gallery_crop_action),
                    onClick = onCrop,
                    testTag = "gallery_crop_$index",
                )
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("gallery_remove_$index"),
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
private fun PhotoActionPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun GalleryPageSettingsCard(
    settings: GalleryPdfSettings,
    onPageSizeChange: (PdfPageSizeOption) -> Unit,
    onOrientationChange: (PdfOrientationOption) -> Unit,
    onMarginChange: (PdfMarginOption) -> Unit,
    onQualityChange: (PdfQualityOption) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.PictureAsPdf,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = stringResource(R.string.gallery_settings_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            // Page Size
            SettingChoiceGroup(
                title = stringResource(R.string.gallery_setting_page_size),
                options = listOf(
                    Triple(PdfPageSizeOption.A4, R.string.gallery_size_a4, "setting_size_a4"),
                    Triple(PdfPageSizeOption.LETTER, R.string.gallery_size_letter, "setting_size_letter"),
                    Triple(PdfPageSizeOption.ORIGINAL, R.string.gallery_size_original, "setting_size_original"),
                ),
                selected = settings.pageSize,
                onSelect = onPageSizeChange,
            )

            // Orientation
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SettingChoiceGroup(
                    title = stringResource(R.string.gallery_setting_orientation),
                    options = listOf(
                        Triple(
                            PdfOrientationOption.PORTRAIT,
                            R.string.gallery_orientation_portrait,
                            "setting_orientation_portrait",
                        ),
                        Triple(
                            PdfOrientationOption.LANDSCAPE,
                            R.string.gallery_orientation_landscape,
                            "setting_orientation_landscape",
                        ),
                    ),
                    selected = settings.orientation,
                    enabled = settings.pageSize != PdfPageSizeOption.ORIGINAL,
                    onSelect = onOrientationChange,
                )
                if (settings.pageSize == PdfPageSizeOption.ORIGINAL) {
                    Text(
                        text = stringResource(R.string.gallery_orientation_original_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Margins
            SettingChoiceGroup(
                title = stringResource(R.string.gallery_setting_margins),
                options = listOf(
                    Triple(PdfMarginOption.NONE, R.string.gallery_margin_none, "setting_margin_none"),
                    Triple(PdfMarginOption.SMALL, R.string.gallery_margin_small, "setting_margin_small"),
                    Triple(PdfMarginOption.LARGE, R.string.gallery_margin_large, "setting_margin_large"),
                ),
                selected = settings.margin,
                onSelect = onMarginChange,
            )

            // Quality / Compression
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SettingChoiceGroup(
                    title = stringResource(R.string.gallery_setting_quality),
                    options = listOf(
                        Triple(PdfQualityOption.HIGH, R.string.gallery_quality_high, "setting_quality_high"),
                        Triple(PdfQualityOption.MEDIUM, R.string.gallery_quality_medium, "setting_quality_medium"),
                        Triple(PdfQualityOption.LOW, R.string.gallery_quality_low, "setting_quality_low"),
                    ),
                    selected = settings.quality,
                    onSelect = onQualityChange,
                )
                val qualityHintRes = when (settings.quality) {
                    PdfQualityOption.HIGH -> R.string.gallery_quality_high_hint
                    PdfQualityOption.MEDIUM -> R.string.gallery_quality_medium_hint
                    PdfQualityOption.LOW -> R.string.gallery_quality_low_hint
                }
                Text(
                    text = stringResource(qualityHintRes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun <T> SettingChoiceGroup(
    title: String,
    options: List<Triple<T, Int, String>>,
    selected: T,
    enabled: Boolean = true,
    onSelect: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { (value, labelRes, tag) ->
                val isSelected = value == selected
                val bg = when {
                    !enabled -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f)
                    isSelected -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                }
                val fg = when {
                    !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    isSelected -> MaterialTheme.colorScheme.onPrimary
                    else -> MaterialTheme.colorScheme.onSurface
                }
                val border = when {
                    !enabled -> MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                    isSelected -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.outline
                }

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = enabled) { onSelect(value) }
                        .testTag(tag),
                    shape = RoundedCornerShape(12.dp),
                    color = bg,
                    border = BorderStroke(1.dp, border),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(labelRes),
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
}
