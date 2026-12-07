package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.core.SafeFileShareHelper
import com.example.manage.ManagePdfSource
import com.example.manage.MergePdfUiState
import com.example.ui.MyDocumentFileItem
import com.example.ui.components.DocumentThumbnailBox
import com.example.ui.theme.LocalSmartDocColors
import com.example.ui.theme.ToolMergeTeal
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MergePdfScreen(
    uiState: MergePdfUiState,
    myDocuments: List<MyDocumentFileItem>,
    onBack: () -> Unit,
    onPickFromDevice: () -> Unit,
    onPickLocalFile: (File) -> Unit,
    onMoveSource: (Int, Int) -> Unit,
    onRemoveSource: (String) -> Unit,
    onOutputNameChange: (String) -> Unit,
    onMergeClick: () -> Unit,
    onCancelMerge: () -> Unit,
    onOpenSavedInViewer: () -> Unit,
    onMailSaved: () -> Unit,
    onShareSaved: () -> Unit,
    onRenameSaved: (File, String, (Boolean, File?) -> Unit) -> Unit,
    onDismissSavedResult: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    var showMyDocsSheet by remember { mutableStateOf(false) }

    uiState.progress?.let { progress ->
        ManageProgressDialog(progress = progress, onCancel = onCancelMerge)
    }

    uiState.savedResult?.let { saved ->
        ManageSavedSuccessDialog(
            result = saved,
            onOpenInViewer = onOpenSavedInViewer,
            onMailPdf = onMailSaved,
            onSharePdf = onShareSaved,
            onRenamePdf = onRenameSaved,
            onDismiss = onDismissSavedResult,
        )
    }

    if (showMyDocsSheet) {
        PickFromMyDocsPdfSheet(
            myDocuments = myDocuments,
            onlyLocked = false,
            onSelectPdf = { onPickLocalFile(it.file) },
            onDismiss = { showMyDocsSheet = false },
        )
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("merge_pdf_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Column(modifier = Modifier.background(extended.softHeaderBrush)) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                        navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("merge_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.viewer_back_desc),
                            )
                        }
                    },
                    title = {
                        Text(
                            text = stringResource(R.string.home_tool_merge_pdf),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    actions = {
                        if (uiState.sources.isNotEmpty()) {
                            TextButton(
                                onClick = onPickFromDevice,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("merge_add_device_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.merge_add_pdfs),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    },
                )
                HorizontalDivider(color = extended.cardBorder)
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
            if (uiState.sources.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.navigationBarsPadding()) {
                        HorizontalDivider(color = extended.cardBorder)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (uiState.sources.size < 2) {
                                Text(
                                    text = stringResource(R.string.merge_need_two_hint, uiState.sources.size),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { showMyDocsSheet = true },
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, extended.cardBorder),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 52.dp)
                                        .testTag("merge_add_files_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.FolderOpen,
                                        contentDescription = stringResource(R.string.manage_pick_from_my_docs),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                                Button(
                                    onClick = onMergeClick,
                                    enabled = uiState.sources.size >= 2 && !uiState.isImporting && uiState.progress == null,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = Color.White,
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 52.dp)
                                        .testTag("merge_execute_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.MergeType,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.merge_action_button, uiState.sources.size),
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        if (uiState.sources.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                ManageEmptyPickCard(
                    icon = Icons.AutoMirrored.Filled.MergeType,
                    iconTint = ToolMergeTeal,
                    title = stringResource(R.string.merge_empty_title),
                    body = stringResource(R.string.merge_empty_body),
                    isImporting = uiState.isImporting,
                    onPickFromDevice = onPickFromDevice,
                    onPickFromMyDocs = { showMyDocsSheet = true },
                    testTagPrefix = "merge",
                )
            }
        } else {
            MergeSourcesList(
                sources = uiState.sources,
                totalPages = uiState.totalPages,
                outputFileName = uiState.outputFileName,
                onOutputNameChange = onOutputNameChange,
                onMoveSource = onMoveSource,
                onRemoveSource = onRemoveSource,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )
        }
    }
}

@Composable
private fun MergeSourcesList(
    sources: List<ManagePdfSource>,
    totalPages: Int,
    outputFileName: String,
    onOutputNameChange: (String) -> Unit,
    onMoveSource: (Int, Int) -> Unit,
    onRemoveSource: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extended = LocalSmartDocColors.current
    val listState = rememberLazyListState()
    val haptic = LocalHapticFeedback.current
    var draggedId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val latestSources by rememberUpdatedState(sources)

    fun handleDragStep(itemId: String, deltaY: Float) {
        dragOffsetY += deltaY
        val itemInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == itemId } ?: return
        val currentIdx = latestSources.indexOfFirst { it.id == itemId }
        if (currentIdx < 0) return

        val draggedCenterY = itemInfo.offset + itemInfo.size / 2f + dragOffsetY
        if (dragOffsetY > 0f && currentIdx < latestSources.lastIndex) {
            val nextInfo = listState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.index == itemInfo.index + 1 }
            if (nextInfo != null && draggedCenterY > nextInfo.offset + nextInfo.size / 2f) {
                onMoveSource(currentIdx, currentIdx + 1)
                dragOffsetY -= (nextInfo.offset - itemInfo.offset)
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        } else if (dragOffsetY < 0f && currentIdx > 0) {
            val prevInfo = listState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.index == itemInfo.index - 1 }
            if (prevInfo != null && draggedCenterY < prevInfo.offset + prevInfo.size / 2f) {
                onMoveSource(currentIdx, currentIdx - 1)
                dragOffsetY += (itemInfo.offset - prevInfo.offset)
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("merge_sources_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "merge_header") {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.merge_total_pages, totalPages),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = stringResource(R.string.merge_reorder_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            itemsIndexed(items = sources, key = { _, src -> src.id }) { index, source ->
                val isDragging = draggedId == source.id
                MergeSourceCard(
                    index = index,
                    source = source,
                    isDragging = isDragging,
                    dragOffsetY = if (isDragging) dragOffsetY else 0f,
                    listState = listState,
                    onStartDrag = {
                        draggedId = source.id
                        dragOffsetY = 0f
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onDragDelta = { deltaY -> handleDragStep(source.id, deltaY) },
                    onEndDrag = {
                        draggedId = null
                        dragOffsetY = 0f
                    },
                    onRemove = { onRemoveSource(source.id) },
                )
            }

            item(key = "merge_output_name_card") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, extended.cardBorder),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.manage_output_filename_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                        )
                        TextField(
                            value = outputFileName,
                            onValueChange = onOutputNameChange,
                            singleLine = true,
                            suffix = { Text(".pdf") },
                            shape = RoundedCornerShape(10.dp),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = extended.inputFill,
                                unfocusedContainerColor = extended.inputFill,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("merge_output_filename_input"),
                        )
                        Text(
                            text = stringResource(R.string.manage_new_file_note),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MergeSourceCard(
    index: Int,
    source: ManagePdfSource,
    isDragging: Boolean,
    dragOffsetY: Float,
    listState: LazyListState,
    onStartDrag: () -> Unit,
    onDragDelta: (Float) -> Unit,
    onEndDrag: () -> Unit,
    onRemove: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (isDragging) 1f else 0f)
            .graphicsLayer {
                translationY = dragOffsetY
                scaleX = if (isDragging) 1.02f else 1f
                scaleY = if (isDragging) 1.02f else 1f
            }
            .pointerInput(source.id, listState) {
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
            .testTag("merge_source_card_$index"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(
            width = if (isDragging) 2.dp else 1.dp,
            color = if (isDragging) MaterialTheme.colorScheme.primary else extended.cardBorder,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DocumentThumbnailBox(
                file = source.file,
                isPdf = true,
                modifier = Modifier.size(width = 48.dp, height = 62.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = "#${index + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
                Text(
                    text = source.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(
                        R.string.manage_pages_count_format,
                        source.pageCount,
                        SafeFileShareHelper.formatFileSize(source.sizeBytes),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("merge_remove_$index"),
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = stringResource(R.string.gallery_remove_action),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .pointerInput(source.id, listState) {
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
                    .testTag("merge_drag_handle_$index"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.DragHandle,
                    contentDescription = stringResource(R.string.gallery_drag_handle_desc),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
