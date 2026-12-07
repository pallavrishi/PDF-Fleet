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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SwapVert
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
import com.example.manage.ManagePagesUiState
import com.example.manage.PageEditorItem
import com.example.manage.PdfPageToolMode
import com.example.ui.MyDocumentFileItem
import com.example.ui.theme.LocalSmartDocColors
import com.example.ui.theme.ToolEditBlue
import com.example.ui.theme.ToolImagePdfGreen
import com.example.ui.theme.ToolScanBlue
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManagePagesScreen(
    uiState: ManagePagesUiState,
    myDocuments: List<MyDocumentFileItem>,
    onBack: () -> Unit,
    onPickFromDevice: () -> Unit,
    onPickLocalFile: (File) -> Unit,
    onRotateLeft: (String) -> Unit,
    onRotateRight: (String) -> Unit,
    onRotateAllLeft: () -> Unit,
    onRotateAllRight: () -> Unit,
    onResetRotations: () -> Unit,
    onTogglePageSelection: (String) -> Unit,
    onSelectAllPages: () -> Unit,
    onClearSelection: () -> Unit,
    onMovePage: (Int, Int) -> Unit,
    onOutputFileNameChange: (String) -> Unit,
    onSaveClick: () -> Unit,
    onCancelSave: () -> Unit,
    onOpenSavedInViewer: () -> Unit,
    onMailSaved: () -> Unit,
    onShareSaved: () -> Unit,
    onRenameSaved: (File, String, (Boolean, File?) -> Unit) -> Unit,
    onDismissSavedResult: () -> Unit,
    renderThumbnail: suspend (Int) -> Bitmap?,
) {
    val extended = LocalSmartDocColors.current
    var showMyDocsSheet by remember { mutableStateOf(false) }

    uiState.progress?.let { progress ->
        ManageProgressDialog(progress = progress, onCancel = onCancelSave)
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

    val titleRes = when (uiState.mode) {
        PdfPageToolMode.ROTATE -> R.string.file_action_rotate_pages
        PdfPageToolMode.DELETE -> R.string.file_action_delete_pages
        PdfPageToolMode.REORDER -> R.string.file_action_reorder_pages
        PdfPageToolMode.EXTRACT -> R.string.file_action_extract_pages
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("manage_pages_screen_${uiState.mode.name.lowercase()}"),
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
                            modifier = Modifier.testTag("pages_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.viewer_back_desc),
                            )
                        }
                    },
                    title = {
                        Text(
                            text = stringResource(titleRes),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    actions = {
                        if (uiState.source != null) {
                            TextButton(
                                onClick = onPickFromDevice,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("pages_change_pdf_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SwapHoriz,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.manage_change_pdf),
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
            if (uiState.source != null && uiState.pages.isNotEmpty()) {
                val selectedCount = uiState.pages.count { it.isSelected }
                val canSave = when (uiState.mode) {
                    PdfPageToolMode.ROTATE -> true
                    PdfPageToolMode.REORDER -> true
                    PdfPageToolMode.DELETE -> selectedCount > 0 && selectedCount < uiState.pages.size
                    PdfPageToolMode.EXTRACT -> selectedCount > 0
                }
                val buttonLabel = when (uiState.mode) {
                    PdfPageToolMode.ROTATE -> stringResource(R.string.pages_save_rotated)
                    PdfPageToolMode.DELETE -> stringResource(R.string.pages_save_deleted, selectedCount)
                    PdfPageToolMode.REORDER -> stringResource(R.string.pages_save_reordered)
                    PdfPageToolMode.EXTRACT -> stringResource(R.string.pages_save_extracted, selectedCount)
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.navigationBarsPadding()) {
                        HorizontalDivider(color = extended.cardBorder)
                        Button(
                            onClick = onSaveClick,
                            enabled = canSave && !uiState.isImporting && uiState.progress == null,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (uiState.mode == PdfPageToolMode.DELETE) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                contentColor = Color.White,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .defaultMinSize(minHeight = 52.dp)
                                .testTag("pages_execute_save_button"),
                        ) {
                            Icon(
                                imageVector = if (uiState.mode == PdfPageToolMode.DELETE) {
                                    Icons.Filled.DeleteOutline
                                } else {
                                    Icons.Filled.Save
                                },
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = buttonLabel,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        if (uiState.source == null) {
            val (emptyIcon, emptyAccent, emptyBodyRes) = when (uiState.mode) {
                PdfPageToolMode.ROTATE -> Triple(Icons.AutoMirrored.Filled.RotateRight, ToolScanBlue, R.string.pages_empty_body_rotate)
                PdfPageToolMode.DELETE -> Triple(Icons.Filled.DeleteOutline, Color(0xFFDC2626), R.string.pages_empty_body_delete)
                PdfPageToolMode.REORDER -> Triple(Icons.Filled.SwapVert, ToolEditBlue, R.string.pages_empty_body_reorder)
                PdfPageToolMode.EXTRACT -> Triple(Icons.Filled.ContentCopy, ToolImagePdfGreen, R.string.pages_empty_body_extract)
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                ManageEmptyPickCard(
                    icon = emptyIcon,
                    iconTint = emptyAccent,
                    title = stringResource(titleRes),
                    body = stringResource(emptyBodyRes),
                    isImporting = uiState.isImporting,
                    onPickFromDevice = onPickFromDevice,
                    onPickFromMyDocs = { showMyDocsSheet = true },
                    testTagPrefix = "pages",
                )
            }
        } else {
            when (uiState.mode) {
                PdfPageToolMode.REORDER -> {
                    ReorderPagesList(
                        uiState = uiState,
                        onMovePage = onMovePage,
                        onOutputFileNameChange = onOutputFileNameChange,
                        renderThumbnail = renderThumbnail,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    )
                }
                else -> {
                    PageGridEditorContent(
                        uiState = uiState,
                        onRotateLeft = onRotateLeft,
                        onRotateRight = onRotateRight,
                        onRotateAllLeft = onRotateAllLeft,
                        onRotateAllRight = onRotateAllRight,
                        onResetRotations = onResetRotations,
                        onTogglePageSelection = onTogglePageSelection,
                        onSelectAllPages = onSelectAllPages,
                        onClearSelection = onClearSelection,
                        onOutputFileNameChange = onOutputFileNameChange,
                        renderThumbnail = renderThumbnail,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    )
                }
            }
        }
    }
}

@Composable
private fun PageGridEditorContent(
    uiState: ManagePagesUiState,
    onRotateLeft: (String) -> Unit,
    onRotateRight: (String) -> Unit,
    onRotateAllLeft: () -> Unit,
    onRotateAllRight: () -> Unit,
    onResetRotations: () -> Unit,
    onTogglePageSelection: (String) -> Unit,
    onSelectAllPages: () -> Unit,
    onClearSelection: () -> Unit,
    onOutputFileNameChange: (String) -> Unit,
    renderThumbnail: suspend (Int) -> Bitmap?,
    modifier: Modifier = Modifier,
) {
    val extended = LocalSmartDocColors.current
    val selectedCount = uiState.pages.count { it.isSelected }

    Box(modifier = modifier, contentAlignment = Alignment.TopCenter) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("pages_editor_grid"),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(2) }, key = "pages_grid_header") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = uiState.source?.displayName.orEmpty(),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    when (uiState.mode) {
                        PdfPageToolMode.ROTATE -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = onRotateAllLeft,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, extended.cardBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("pages_rotate_all_left"),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.RotateLeft,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.pages_rotate_all_left),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                OutlinedButton(
                                    onClick = onRotateAllRight,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, extended.cardBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("pages_rotate_all_right"),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.RotateRight,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.pages_rotate_all_right),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                OutlinedButton(
                                    onClick = onResetRotations,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, extended.cardBorder),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("pages_rotate_reset"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.RestartAlt,
                                        contentDescription = stringResource(R.string.pages_reset_action),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }

                        PdfPageToolMode.DELETE -> {
                            val remaining = (uiState.pages.size - selectedCount).coerceAtLeast(0)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = if (selectedCount > 0) {
                                        stringResource(R.string.pages_delete_selected_count, selectedCount, remaining)
                                    } else {
                                        stringResource(R.string.pages_delete_select_hint)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (remaining == 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                if (selectedCount > 0) {
                                    TextButton(
                                        onClick = onClearSelection,
                                        modifier = Modifier.testTag("pages_clear_selection"),
                                    ) {
                                        Text(stringResource(R.string.pages_clear_selection))
                                    }
                                }
                            }
                            if (selectedCount >= uiState.pages.size && uiState.pages.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.manage_error_empty_result),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }

                        PdfPageToolMode.EXTRACT -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = if (selectedCount > 0) {
                                        stringResource(R.string.pages_extract_selected_count, selectedCount, uiState.pages.size)
                                    } else {
                                        stringResource(R.string.pages_extract_select_hint)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TextButton(
                                        onClick = onSelectAllPages,
                                        modifier = Modifier.testTag("pages_select_all"),
                                    ) {
                                        Text(stringResource(R.string.pages_select_all))
                                    }
                                    if (selectedCount > 0) {
                                        TextButton(
                                            onClick = onClearSelection,
                                            modifier = Modifier.testTag("pages_clear_selection"),
                                        ) {
                                            Text(stringResource(R.string.pages_clear_selection))
                                        }
                                    }
                                }
                            }
                        }

                        PdfPageToolMode.REORDER -> Unit
                    }
                }
            }

            itemsIndexed(items = uiState.pages, key = { _, page -> page.id }) { index, item ->
                PageGridThumbnailCard(
                    mode = uiState.mode,
                    index = index,
                    item = item,
                    renderThumbnail = renderThumbnail,
                    onRotateLeft = { onRotateLeft(item.id) },
                    onRotateRight = { onRotateRight(item.id) },
                    onToggleSelection = { onTogglePageSelection(item.id) },
                )
            }

            item(span = { GridItemSpan(2) }, key = "pages_grid_output_card") {
                OutputFilenameCard(
                    outputFileName = uiState.outputFileName,
                    onOutputFileNameChange = onOutputFileNameChange,
                )
            }
        }
    }
}

@Composable
private fun PageGridThumbnailCard(
    mode: PdfPageToolMode,
    index: Int,
    item: PageEditorItem,
    renderThumbnail: suspend (Int) -> Bitmap?,
    onRotateLeft: () -> Unit,
    onRotateRight: () -> Unit,
    onToggleSelection: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = item.originalIndex) {
        value = renderThumbnail(item.originalIndex)
    }

    val isDeleteMarked = mode == PdfPageToolMode.DELETE && item.isSelected
    val isExtractMarked = mode == PdfPageToolMode.EXTRACT && item.isSelected
    val borderColor = when {
        isDeleteMarked -> MaterialTheme.colorScheme.error
        isExtractMarked -> MaterialTheme.colorScheme.primary
        else -> extended.cardBorder
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .then(
                if (mode == PdfPageToolMode.DELETE || mode == PdfPageToolMode.EXTRACT) {
                    Modifier.clickable(onClick = onToggleSelection)
                } else {
                    Modifier
                },
            )
            .testTag("page_grid_card_$index"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(
            width = if (isDeleteMarked || isExtractMarked) 2.dp else 1.dp,
            color = borderColor,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.75f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = bitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = stringResource(R.string.pages_original_page_label, item.originalIndex + 1),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                rotationZ = item.addedRotationDegrees.toFloat()
                                alpha = if (isDeleteMarked) 0.45f else 1f
                            },
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.PictureAsPdf,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp),
                    )
                }

                // Page number pill
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                ) {
                    Text(
                        text = "#${item.originalIndex + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }

                if (isDeleteMarked) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = stringResource(R.string.pages_marked_deleted_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                } else if (isExtractMarked) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            if (mode == PdfPageToolMode.ROTATE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onRotateLeft,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("page_rotate_left_$index"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.RotateLeft,
                            contentDescription = stringResource(R.string.gallery_rotate_left),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (item.addedRotationDegrees != 0) {
                        Text(
                            text = "${item.addedRotationDegrees}°",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    IconButton(
                        onClick = onRotateRight,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("page_rotate_right_$index"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.RotateRight,
                            contentDescription = stringResource(R.string.gallery_rotate_right),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReorderPagesList(
    uiState: ManagePagesUiState,
    onMovePage: (Int, Int) -> Unit,
    onOutputFileNameChange: (String) -> Unit,
    renderThumbnail: suspend (Int) -> Bitmap?,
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

    Box(modifier = modifier, contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("pages_reorder_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "reorder_header") {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = uiState.source?.displayName.orEmpty(),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.pages_reorder_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            itemsIndexed(items = uiState.pages, key = { _, page -> page.id }) { index, item ->
                val isDragging = draggedId == item.id
                ReorderPageCard(
                    index = index,
                    item = item,
                    isDragging = isDragging,
                    dragOffsetY = if (isDragging) dragOffsetY else 0f,
                    listState = listState,
                    renderThumbnail = renderThumbnail,
                    onStartDrag = {
                        draggedId = item.id
                        dragOffsetY = 0f
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onDragDelta = { deltaY -> handleDragStep(item.id, deltaY) },
                    onEndDrag = {
                        draggedId = null
                        dragOffsetY = 0f
                    },
                )
            }

            item(key = "reorder_output_card") {
                OutputFilenameCard(
                    outputFileName = uiState.outputFileName,
                    onOutputFileNameChange = onOutputFileNameChange,
                )
            }
        }
    }
}

@Composable
private fun ReorderPageCard(
    index: Int,
    item: PageEditorItem,
    isDragging: Boolean,
    dragOffsetY: Float,
    listState: LazyListState,
    renderThumbnail: suspend (Int) -> Bitmap?,
    onStartDrag: () -> Unit,
    onDragDelta: (Float) -> Unit,
    onEndDrag: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = item.originalIndex) {
        value = renderThumbnail(item.originalIndex)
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
            .testTag("reorder_page_card_$index"),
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
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(width = 52.dp, height = 68.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = bitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = stringResource(R.string.pages_original_page_label, item.originalIndex + 1),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.PictureAsPdf,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = "#${index + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.pages_original_page_label, item.originalIndex + 1),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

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
                    .testTag("reorder_drag_handle_$index"),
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

@Composable
private fun OutputFilenameCard(
    outputFileName: String,
    onOutputFileNameChange: (String) -> Unit,
) {
    val extended = LocalSmartDocColors.current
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
                fontWeight = FontWeight.SemiBold,
            )
            TextField(
                value = outputFileName,
                onValueChange = onOutputFileNameChange,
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
                    .testTag("pages_output_filename_input"),
            )
            Text(
                text = stringResource(R.string.manage_new_file_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
