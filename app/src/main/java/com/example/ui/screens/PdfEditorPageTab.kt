package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.FileCopy
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Padding
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Rotate90DegreesCcw
import androidx.compose.material.icons.filled.Rotate90DegreesCw
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.example.R
import com.example.editor.EditorColorPalettes
import com.example.editor.EditorDocumentSession
import com.example.editor.EditorHeaderFooterState
import com.example.editor.EditorPageCropRect
import com.example.editor.EditorPageMarginPreset
import com.example.editor.EditorPageNumbersState
import com.example.editor.EditorPageOrientation
import com.example.editor.EditorPageSizePreset
import com.example.editor.EditorWatermarkState
import com.example.tools.HeaderFooterConfig
import com.example.tools.HorizontalAlignmentOption
import com.example.tools.PageNumberConfig
import com.example.tools.PageNumberFormat
import com.example.tools.PageNumberPosition
import com.example.tools.StampFontSize
import com.example.tools.WatermarkColorPreset
import com.example.ui.components.FullScreenEdgeToEdgeDialog
import com.example.ui.components.SafeCardDialog
import com.example.ui.theme.LocalSmartDocColors
import com.example.ui.theme.SmartGreen
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun PageTabContextualBar(
    session: EditorDocumentSession,
    currentPage: Int,
    watermark: EditorWatermarkState = EditorWatermarkState(),
    pageNumbers: EditorPageNumbersState = EditorPageNumbersState(),
    headerFooter: EditorHeaderFooterState = EditorHeaderFooterState(),
    onRotateLeft: () -> Unit,
    onRotateRight: () -> Unit,
) {
    val dims = session.pageDimensions.getOrNull(currentPage)
    val widthMm = ((dims?.widthPt ?: 595f) * 25.4f / 72f).roundToInt()
    val heightMm = ((dims?.heightPt ?: 842f) * 25.4f / 72f).roundToInt()
    val isLandscape = (dims?.widthPt ?: 595f) > (dims?.heightPt ?: 842f)
    val activeDecorations = buildList {
        if (watermark.enabled) add(stringResource(R.string.editor_page_tool_watermark))
        if (pageNumbers.enabled) add(stringResource(R.string.editor_page_tool_page_numbers))
        if (headerFooter.hasActiveContent) add(stringResource(R.string.editor_page_tool_header_footer))
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.editor_page_summary_title, currentPage + 1, session.pageCount),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = if (activeDecorations.isNotEmpty()) {
                    stringResource(R.string.editor_page_active_decorations, activeDecorations.joinToString(" • "))
                } else {
                    stringResource(
                        R.string.editor_page_dimensions_fmt,
                        widthMm,
                        heightMm,
                        stringResource(
                            if (isLandscape) R.string.editor_page_orientation_landscape
                            else R.string.editor_page_orientation_portrait,
                        ),
                    )
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (activeDecorations.isNotEmpty()) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, LocalSmartDocColors.current.cardBorder),
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onRotateLeft)
                .testTag("editor_page_quick_rotate_left"),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.Rotate90DegreesCcw,
                    contentDescription = stringResource(R.string.editor_action_rotate_left),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, LocalSmartDocColors.current.cardBorder),
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onRotateRight)
                .testTag("editor_page_quick_rotate_right"),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.Rotate90DegreesCw,
                    contentDescription = stringResource(R.string.editor_action_rotate_right),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
fun PageTabToolsRow(
    canDeletePage: Boolean,
    hasWatermark: Boolean = false,
    hasPageNumbers: Boolean = false,
    hasHeaderFooter: Boolean = false,
    onCropClick: () -> Unit,
    onRotateLeftClick: () -> Unit,
    onRotateRightClick: () -> Unit,
    onResizeClick: () -> Unit,
    onMarginsClick: () -> Unit,
    onBackgroundClick: () -> Unit,
    onAddBlankClick: () -> Unit,
    onAddFromGalleryClick: () -> Unit,
    onDuplicateClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onReorderClick: () -> Unit,
    onExtractClick: () -> Unit,
    onWatermarkClick: () -> Unit,
    onPageNumbersClick: () -> Unit,
    onHeaderFooterClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EditorActionDockChip(
            label = stringResource(R.string.editor_page_tool_rotate_left),
            icon = Icons.Filled.Rotate90DegreesCcw,
            onClick = onRotateLeftClick,
            testTag = "editor_page_tool_rotate_left",
        )
        EditorActionDockChip(
            label = stringResource(R.string.editor_page_tool_rotate_right),
            icon = Icons.Filled.Rotate90DegreesCw,
            onClick = onRotateRightClick,
            testTag = "editor_page_tool_rotate_right",
        )
        EditorActionDockChip(
            label = stringResource(R.string.editor_page_tool_delete),
            icon = Icons.Filled.DeleteOutline,
            isDestructive = true,
            enabled = canDeletePage,
            onClick = onDeleteClick,
            testTag = "editor_page_tool_delete",
        )
        EditorActionDockChip(
            label = stringResource(R.string.editor_page_tool_reorder),
            icon = Icons.Filled.SwapVert,
            onClick = onReorderClick,
            testTag = "editor_page_tool_reorder",
        )
        EditorActionDockChip(
            label = stringResource(R.string.editor_page_tool_extract),
            icon = Icons.Filled.FileCopy,
            onClick = onExtractClick,
            testTag = "editor_page_tool_extract",
        )
        EditorActionDockChip(
            label = stringResource(R.string.editor_page_tool_crop),
            icon = Icons.Filled.Crop,
            onClick = onCropClick,
            testTag = "editor_page_tool_crop",
        )
        EditorActionDockChip(
            label = stringResource(R.string.editor_page_tool_resize),
            icon = Icons.Filled.AspectRatio,
            onClick = onResizeClick,
            testTag = "editor_page_tool_resize",
        )
        EditorActionDockChip(
            label = stringResource(R.string.editor_page_tool_add_blank),
            icon = Icons.Filled.NoteAdd,
            onClick = onAddBlankClick,
            testTag = "editor_page_tool_add_blank",
        )
        EditorActionDockChip(
            label = stringResource(R.string.editor_page_tool_margins),
            icon = Icons.Filled.Padding,
            onClick = onMarginsClick,
            testTag = "editor_page_tool_margins",
        )
        EditorActionDockChip(
            label = stringResource(R.string.editor_page_tool_background),
            icon = Icons.Filled.Palette,
            onClick = onBackgroundClick,
            testTag = "editor_page_tool_background",
        )
        EditorActionDockChip(
            label = stringResource(R.string.editor_page_tool_watermark),
            icon = Icons.Filled.WaterDrop,
            selected = hasWatermark,
            onClick = onWatermarkClick,
            testTag = "editor_page_tool_watermark",
        )
        EditorActionDockChip(
            label = stringResource(R.string.editor_page_tool_page_numbers),
            icon = Icons.Filled.FormatListNumbered,
            selected = hasPageNumbers,
            onClick = onPageNumbersClick,
            testTag = "editor_page_tool_page_numbers",
        )
        EditorActionDockChip(
            label = stringResource(R.string.editor_page_tool_header_footer),
            icon = Icons.Filled.ViewAgenda,
            selected = hasHeaderFooter,
            onClick = onHeaderFooterClick,
            testTag = "editor_page_tool_header_footer",
        )
        EditorActionDockChip(
            label = stringResource(R.string.editor_page_tool_add_gallery),
            icon = Icons.Filled.AddPhotoAlternate,
            onClick = onAddFromGalleryClick,
            testTag = "editor_page_tool_add_gallery",
        )
        EditorActionDockChip(
            label = stringResource(R.string.editor_page_tool_duplicate),
            icon = Icons.Filled.ContentCopy,
            onClick = onDuplicateClick,
            testTag = "editor_page_tool_duplicate",
        )
    }
}

@Composable
internal fun EditorActionDockChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean = false,
    isDestructive: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
    testTag: String,
) {
    val extended = LocalSmartDocColors.current
    val bgColor = when {
        !enabled -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f)
        selected -> MaterialTheme.colorScheme.primary
        isDestructive -> MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val borderColor = when {
        !enabled -> extended.cardBorder.copy(alpha = 0.5f)
        selected -> MaterialTheme.colorScheme.primary
        isDestructive -> MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
        else -> extended.cardBorder
    }
    val contentColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        selected -> Color.White
        isDestructive -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .defaultMinSize(minHeight = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun EditorPageCropDialog(
    session: EditorDocumentSession,
    pageIndex: Int,
    sessionRevision: Int,
    renderPage: suspend (Int, Int) -> Bitmap?,
    onApplyCrop: (EditorPageCropRect) -> Unit,
    onDismiss: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    val pageAspect = session.pageDimensions.getOrNull(pageIndex)?.aspectRatio ?: 0.707f
    var left by remember { mutableFloatStateOf(0.06f) }
    var top by remember { mutableFloatStateOf(0.06f) }
    var right by remember { mutableFloatStateOf(0.94f) }
    var bottom by remember { mutableFloatStateOf(0.94f) }

    val pageBmp by produceState<Bitmap?>(initialValue = null, session.draftId, pageIndex, sessionRevision) {
        value = renderPage(pageIndex, 900)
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
                .testTag("editor_page_crop_dialog"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(extended.softHeaderBrush)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_close),
                    )
                }
                Text(
                    text = stringResource(R.string.editor_page_crop_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = {
                        left = 0f
                        top = 0f
                        right = 1f
                        bottom = 1f
                    },
                ) {
                    Text(stringResource(R.string.editor_page_crop_reset))
                }
            }
            HorizontalDivider(color = extended.cardBorder)

            Text(
                text = stringResource(R.string.editor_page_crop_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                val density = LocalDensity.current
                val boxW = min(maxWidth.value, (maxHeight.value * pageAspect)).dp
                val boxH = (boxW.value / pageAspect).dp
                val boxWpx = with(density) { boxW.toPx() }.coerceAtLeast(1f)
                val boxHpx = with(density) { boxH.toPx() }.coerceAtLeast(1f)

                var activeHandle by remember { mutableIntStateOf(-1) }
                // 0=TL, 1=TR, 2=BL, 3=BR, 4=MOVE

                Box(
                    modifier = Modifier
                        .width(boxW)
                        .height(boxH)
                        .border(1.dp, extended.cardBorder)
                        .background(Color.White)
                        .pointerInput(boxWpx, boxHpx) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    val nx = start.x / boxWpx
                                    val ny = start.y / boxHpx
                                    val corners = listOf(
                                        Offset(left, top),
                                        Offset(right, top),
                                        Offset(left, bottom),
                                        Offset(right, bottom),
                                    )
                                    val dists = corners.map { c ->
                                        kotlin.math.hypot((c.x - nx).toDouble(), (c.y - ny).toDouble())
                                    }
                                    val minIdx = dists.indices.minByOrNull { dists[it] } ?: 0
                                    activeHandle = if (dists[minIdx] < 0.14) {
                                        minIdx
                                    } else if (nx in left..right && ny in top..bottom) {
                                        4
                                    } else {
                                        minIdx
                                    }
                                },
                                onDragEnd = { activeHandle = -1 },
                                onDragCancel = { activeHandle = -1 },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val dx = dragAmount.x / boxWpx
                                    val dy = dragAmount.y / boxHpx
                                    val minGap = 0.15f
                                    when (activeHandle) {
                                        0 -> {
                                            left = (left + dx).coerceIn(0f, (right - minGap).coerceAtLeast(0f))
                                            top = (top + dy).coerceIn(0f, (bottom - minGap).coerceAtLeast(0f))
                                        }
                                        1 -> {
                                            right = (right + dx).coerceIn((left + minGap).coerceAtMost(1f), 1f)
                                            top = (top + dy).coerceIn(0f, (bottom - minGap).coerceAtLeast(0f))
                                        }
                                        2 -> {
                                            left = (left + dx).coerceIn(0f, (right - minGap).coerceAtLeast(0f))
                                            bottom = (bottom + dy).coerceIn((top + minGap).coerceAtMost(1f), 1f)
                                        }
                                        3 -> {
                                            right = (right + dx).coerceIn((left + minGap).coerceAtMost(1f), 1f)
                                            bottom = (bottom + dy).coerceIn((top + minGap).coerceAtMost(1f), 1f)
                                        }
                                        4 -> {
                                            val w = (right - left).coerceIn(0f, 1f)
                                            val h = (bottom - top).coerceIn(0f, 1f)
                                            val nl = (left + dx).coerceIn(0f, (1f - w).coerceAtLeast(0f))
                                            val nt = (top + dy).coerceIn(0f, (1f - h).coerceAtLeast(0f))
                                            left = nl
                                            right = nl + w
                                            top = nt
                                            bottom = nt + h
                                        }
                                    }
                                },
                            )
                        },
                ) {
                    val bmp = pageBmp
                    if (bmp != null && !bmp.isRecycled) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    }

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val l = left * size.width
                        val t = top * size.height
                        val r = right * size.width
                        val b = bottom * size.height
                        val scrim = Color.Black.copy(alpha = 0.45f)
                        drawRect(scrim, Offset.Zero, Size(size.width, t))
                        drawRect(scrim, Offset(0f, b), Size(size.width, size.height - b))
                        drawRect(scrim, Offset(0f, t), Size(l, b - t))
                        drawRect(scrim, Offset(r, t), Size(size.width - r, b - t))

                        // Green crop frame
                        drawRect(
                            color = SmartGreen,
                            topLeft = Offset(l, t),
                            size = Size(r - l, b - t),
                            style = Stroke(width = 4f),
                        )
                        // Rule-of-thirds grid
                        val thirdW = (r - l) / 3f
                        val thirdH = (b - t) / 3f
                        for (i in 1..2) {
                            drawLine(
                                Color.White.copy(alpha = 0.65f),
                                Offset(l + thirdW * i, t),
                                Offset(l + thirdW * i, b),
                                strokeWidth = 1.5f,
                            )
                            drawLine(
                                Color.White.copy(alpha = 0.65f),
                                Offset(l, t + thirdH * i),
                                Offset(r, t + thirdH * i),
                                strokeWidth = 1.5f,
                            )
                        }
                        // Corner circles
                        listOf(
                            Offset(l, t),
                            Offset(r, t),
                            Offset(l, b),
                            Offset(r, b),
                        ).forEach { center ->
                            drawCircle(Color.White, radius = 16f, center = center)
                            drawCircle(SmartGreen, radius = 12f, center = center)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(stringResource(R.string.dialog_cancel))
                }
                Button(
                    onClick = {
                        onApplyCrop(EditorPageCropRect(left, top, right, bottom))
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("editor_page_crop_apply"),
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

@Composable
fun EditorPageResizeDialog(
    initialOrientation: EditorPageOrientation,
    onApply: (
        sizePreset: EditorPageSizePreset,
        customWidthMm: Float,
        customHeightMm: Float,
        orientation: EditorPageOrientation,
        applyToAllPages: Boolean,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    var sizePreset by remember { mutableStateOf(EditorPageSizePreset.A4) }
    var customWidthText by remember { mutableStateOf("210") }
    var customHeightText by remember { mutableStateOf("297") }
    var orientation by remember { mutableStateOf(initialOrientation) }
    var applyToAll by remember { mutableStateOf(false) }

    SafeCardDialog(
        onDismissRequest = onDismiss,
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, extended.cardBorder),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .testTag("editor_page_resize_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.editor_page_resize_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )

                Text(
                    text = stringResource(R.string.editor_page_size_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        EditorPageSizePreset.A4 to R.string.editor_page_size_a4,
                        EditorPageSizePreset.LETTER to R.string.editor_page_size_letter,
                        EditorPageSizePreset.CUSTOM to R.string.editor_page_size_custom,
                    ).forEach { (preset, labelRes) ->
                        PageSelectChip(
                            label = stringResource(labelRes),
                            selected = sizePreset == preset,
                            onClick = { sizePreset = preset },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                if (sizePreset == EditorPageSizePreset.CUSTOM) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = customWidthText,
                            onValueChange = { customWidthText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            singleLine = true,
                            label = { Text(stringResource(R.string.editor_page_custom_width_mm)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = customHeightText,
                            onValueChange = { customHeightText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            singleLine = true,
                            label = { Text(stringResource(R.string.editor_page_custom_height_mm)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.editor_page_orientation_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PageSelectChip(
                        label = stringResource(R.string.editor_page_orientation_portrait),
                        selected = orientation == EditorPageOrientation.PORTRAIT,
                        onClick = { orientation = EditorPageOrientation.PORTRAIT },
                        modifier = Modifier.weight(1f),
                    )
                    PageSelectChip(
                        label = stringResource(R.string.editor_page_orientation_landscape),
                        selected = orientation == EditorPageOrientation.LANDSCAPE,
                        onClick = { orientation = EditorPageOrientation.LANDSCAPE },
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.editor_page_apply_all_pages),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = applyToAll,
                        onCheckedChange = { applyToAll = it },
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(stringResource(R.string.dialog_cancel))
                    }
                    Button(
                        onClick = {
                            val w = customWidthText.toFloatOrNull()?.coerceIn(40f, 1000f) ?: 210f
                            val h = customHeightText.toFloatOrNull()?.coerceIn(40f, 1000f) ?: 297f
                            onApply(sizePreset, w, h, orientation, applyToAll)
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("editor_page_resize_apply"),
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
fun EditorPageMarginsBgDialog(
    initialOrientation: EditorPageOrientation,
    onApply: (
        marginPreset: EditorPageMarginPreset,
        backgroundColorArgb: Int,
        orientation: EditorPageOrientation,
        applyToAllPages: Boolean,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    var marginPreset by remember { mutableStateOf(EditorPageMarginPreset.SMALL) }
    var bgColor by remember { mutableIntStateOf(EditorColorPalettes.pageBackgroundColors.first()) }
    var applyToAll by remember { mutableStateOf(false) }

    SafeCardDialog(
        onDismissRequest = onDismiss,
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, extended.cardBorder),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .testTag("editor_page_margins_bg_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.editor_page_margins_bg_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )

                Text(
                    text = stringResource(R.string.editor_page_margin_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        EditorPageMarginPreset.NONE to R.string.editor_page_margin_none,
                        EditorPageMarginPreset.SMALL to R.string.editor_page_margin_small,
                        EditorPageMarginPreset.MEDIUM to R.string.editor_page_margin_medium,
                        EditorPageMarginPreset.LARGE to R.string.editor_page_margin_large,
                    ).forEach { (preset, labelRes) ->
                        PageSelectChip(
                            label = stringResource(labelRes),
                            selected = marginPreset == preset,
                            onClick = { marginPreset = preset },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.editor_page_bg_color_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ColorDotsRow(
                    colors = EditorColorPalettes.pageBackgroundColors,
                    selectedArgb = bgColor,
                    onSelect = { bgColor = it },
                )

                // Visual miniature preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val padDp = when (marginPreset) {
                        EditorPageMarginPreset.NONE -> 2.dp
                        EditorPageMarginPreset.SMALL -> 8.dp
                        EditorPageMarginPreset.MEDIUM -> 14.dp
                        EditorPageMarginPreset.LARGE -> 20.dp
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(bgColor),
                        border = BorderStroke(1.dp, extended.cardBorder),
                        modifier = Modifier
                            .width(78.dp)
                            .height(100.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(padDp)
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                    RoundedCornerShape(2.dp),
                                ),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.editor_page_apply_all_pages),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = applyToAll,
                        onCheckedChange = { applyToAll = it },
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(stringResource(R.string.dialog_cancel))
                    }
                    Button(
                        onClick = { onApply(marginPreset, bgColor, initialOrientation, applyToAll) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("editor_page_margins_bg_apply"),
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
fun EditorPageReorderDialog(
    session: EditorDocumentSession,
    sessionRevision: Int,
    renderPage: suspend (Int, Int) -> Bitmap?,
    onApplyReorder: (List<Int>) -> Unit,
    onDuplicatePage: (Int) -> Unit,
    onDeletePage: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    val order = remember(session.draftId, session.pageCount, sessionRevision) {
        mutableStateListOf<Int>().apply {
            addAll(0 until session.pageCount)
        }
    }
    var draggingIndex by remember { mutableIntStateOf(-1) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val itemHeightPx = with(LocalDensity.current) { 86.dp.toPx() }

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
                .testTag("editor_page_reorder_dialog"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(extended.softHeaderBrush)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_close),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.editor_page_reorder_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(R.string.editor_page_reorder_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider(color = extended.cardBorder)

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(order, key = { _, originalIdx -> originalIdx }) { listIdx, originalPageIdx ->
                    val isDragging = draggingIndex == listIdx
                    val thumb by produceState<Bitmap?>(
                        initialValue = null,
                        session.draftId,
                        originalPageIdx,
                        sessionRevision,
                    ) {
                        value = renderPage(originalPageIdx, 180)
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isDragging) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        border = BorderStroke(
                            width = if (isDragging) 2.dp else 1.dp,
                            color = if (isDragging) MaterialTheme.colorScheme.primary else extended.cardBorder,
                        ),
                        shadowElevation = if (isDragging) 8.dp else 1.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isDragging) 2f else 0f)
                            .graphicsLayer {
                                if (isDragging) translationY = dragOffsetY
                            }
                            .testTag("editor_reorder_row_$listIdx"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            // Drag handle supporting drag-and-drop reorder
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .pointerInput(originalPageIdx, order.size) {
                                        detectDragGestures(
                                            onDragStart = {
                                                val currentPos = order.indexOf(originalPageIdx)
                                                draggingIndex = currentPos
                                                dragOffsetY = 0f
                                            },
                                            onDragEnd = {
                                                draggingIndex = -1
                                                dragOffsetY = 0f
                                            },
                                            onDragCancel = {
                                                draggingIndex = -1
                                                dragOffsetY = 0f
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                if (order.isEmpty() || draggingIndex !in order.indices) return@detectDragGestures
                                                dragOffsetY += dragAmount.y
                                                if (abs(dragOffsetY) >= itemHeightPx * 0.65f) {
                                                    val step = if (dragOffsetY > 0f) 1 else -1
                                                    val target = (draggingIndex + step).coerceIn(0, order.lastIndex)
                                                    if (target != draggingIndex) {
                                                        val moved = order.removeAt(draggingIndex)
                                                        order.add(target, moved)
                                                        draggingIndex = target
                                                        dragOffsetY = 0f
                                                    }
                                                }
                                            },
                                        )
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DragHandle,
                                    contentDescription = stringResource(R.string.editor_page_tool_reorder),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .width(46.dp)
                                    .height(62.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.White)
                                    .border(1.dp, extended.cardBorder, RoundedCornerShape(6.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                val bmp = thumb
                                if (bmp != null && !bmp.isRecycled) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.viewer_page_number_label, originalPageIdx + 1),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = stringResource(R.string.editor_page_position_label, listIdx + 1),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            IconButton(
                                onClick = {
                                    if (listIdx > 0) {
                                        val item = order.removeAt(listIdx)
                                        order.add(listIdx - 1, item)
                                    }
                                },
                                enabled = listIdx > 0,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ArrowUpward,
                                    contentDescription = stringResource(R.string.editor_page_move_up),
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (listIdx < order.lastIndex) {
                                        val item = order.removeAt(listIdx)
                                        order.add(listIdx + 1, item)
                                    }
                                },
                                enabled = listIdx < order.lastIndex,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ArrowDownward,
                                    contentDescription = stringResource(R.string.editor_page_move_down),
                                )
                            }
                            IconButton(
                                onClick = {
                                    onDismiss()
                                    onDuplicatePage(originalPageIdx)
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = stringResource(R.string.editor_page_tool_duplicate),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                            if (session.pageCount > 1) {
                                IconButton(
                                    onClick = {
                                        onDismiss()
                                        onDeletePage(originalPageIdx)
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = stringResource(R.string.editor_page_tool_delete),
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(stringResource(R.string.dialog_cancel))
                }
                Button(
                    onClick = { onApplyReorder(order.toList()) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("editor_page_reorder_apply"),
                ) {
                    Text(
                        text = stringResource(R.string.editor_page_apply_order),
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
fun EditorExtractPagesDialog(
    session: EditorDocumentSession,
    currentPage: Int,
    sessionRevision: Int,
    defaultBaseName: String,
    renderPage: suspend (Int, Int) -> Bitmap?,
    onExtract: (List<Int>, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    var selectedPages by remember(session.draftId, currentPage) {
        mutableStateOf(setOf(currentPage))
    }
    var fileName by remember(defaultBaseName) { mutableStateOf("${defaultBaseName}_extracted") }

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
                .testTag("editor_page_extract_dialog"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(extended.softHeaderBrush)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_close),
                    )
                }
                Text(
                    text = stringResource(R.string.editor_page_extract_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = {
                        selectedPages = if (selectedPages.size == session.pageCount) {
                            setOf(currentPage)
                        } else {
                            (0 until session.pageCount).toSet()
                        }
                    },
                ) {
                    Text(
                        text = stringResource(
                            if (selectedPages.size == session.pageCount) {
                                R.string.editor_page_extract_current_only
                            } else {
                                R.string.editor_page_extract_select_all
                            },
                        ),
                    )
                }
            }
            HorizontalDivider(color = extended.cardBorder)

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 104.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                items((0 until session.pageCount).toList(), key = { it }) { pageIdx ->
                    val isSelected = pageIdx in selectedPages
                    val thumb by produceState<Bitmap?>(
                        initialValue = null,
                        session.draftId,
                        pageIdx,
                        sessionRevision,
                    ) {
                        value = renderPage(pageIdx, 220)
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else extended.cardBorder,
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                selectedPages = if (isSelected) {
                                    selectedPages - pageIdx
                                } else {
                                    selectedPages + pageIdx
                                }
                            }
                            .testTag("editor_extract_page_$pageIdx"),
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.74f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.White),
                                contentAlignment = Alignment.Center,
                            ) {
                                val bmp = thumb
                                if (bmp != null && !bmp.isRecycled) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(20.dp)
                                            .background(Color.White, CircleShape),
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.viewer_page_number_label, pageIdx + 1),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = fileName,
                        onValueChange = { fileName = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.editor_output_filename_label)) },
                        suffix = { Text(".pdf") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = { onExtract(selectedPages.sorted(), fileName) },
                        enabled = selectedPages.isNotEmpty(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 50.dp)
                            .testTag("editor_page_extract_confirm"),
                    ) {
                        Text(
                            text = stringResource(R.string.editor_page_extract_button, selectedPages.size),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EditorDeletePageConfirmDialog(
    pageNumberOneBased: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = {
            Text(
                text = stringResource(R.string.editor_page_delete_confirm_title),
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Text(stringResource(R.string.editor_page_delete_confirm_body, pageNumberOneBased))
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.dialog_cancel))
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = Color.White,
                ),
                modifier = Modifier.testTag("editor_page_delete_confirm_button"),
            ) {
                Text(
                    text = stringResource(R.string.editor_page_tool_delete),
                    fontWeight = FontWeight.Bold,
                )
            }
        },
    )
}

@Composable
private fun PageSelectChip(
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
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun EditorPageNumbersDialog(
    state: EditorPageNumbersState,
    onApply: (PageNumberConfig) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    var position by remember(state) { mutableStateOf(state.config.position) }
    var format by remember(state) { mutableStateOf(state.config.format) }
    var fontSize by remember(state) { mutableStateOf(state.config.fontSize) }
    var startNumberText by remember(state) { mutableStateOf(state.config.startNumber.toString()) }

    SafeCardDialog(
        onDismissRequest = onDismiss,
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, extended.cardBorder),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .testTag("editor_page_numbers_dialog"),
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
                        text = stringResource(R.string.editor_page_tool_page_numbers),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (state.enabled) {
                        TextButton(
                            onClick = {
                                onRemove()
                                onDismiss()
                            },
                            modifier = Modifier.testTag("editor_page_numbers_remove_btn"),
                        ) {
                            Text(
                                text = stringResource(R.string.editor_page_remove_overlay),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.page_numbers_position_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(
                            PageNumberPosition.TOP_LEFT to R.string.page_numbers_pos_tl,
                            PageNumberPosition.TOP_CENTER to R.string.page_numbers_pos_tc,
                            PageNumberPosition.TOP_RIGHT to R.string.page_numbers_pos_tr,
                        ).forEach { (pos, labelRes) ->
                            PageSelectChip(
                                label = stringResource(labelRes),
                                selected = position == pos,
                                onClick = { position = pos },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(
                            PageNumberPosition.BOTTOM_LEFT to R.string.page_numbers_pos_bl,
                            PageNumberPosition.BOTTOM_CENTER to R.string.page_numbers_pos_bc,
                            PageNumberPosition.BOTTOM_RIGHT to R.string.page_numbers_pos_br,
                        ).forEach { (pos, labelRes) ->
                            PageSelectChip(
                                label = stringResource(labelRes),
                                selected = position == pos,
                                onClick = { position = pos },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.page_numbers_format_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PageSelectChip(
                            label = "1",
                            selected = format == PageNumberFormat.NUMBER_ONLY,
                            onClick = { format = PageNumberFormat.NUMBER_ONLY },
                            modifier = Modifier.weight(1f),
                        )
                        PageSelectChip(
                            label = "Page 1",
                            selected = format == PageNumberFormat.PAGE_N,
                            onClick = { format = PageNumberFormat.PAGE_N },
                            modifier = Modifier.weight(1f),
                        )
                        PageSelectChip(
                            label = "1 / 10",
                            selected = format == PageNumberFormat.N_SLASH_TOTAL,
                            onClick = { format = PageNumberFormat.N_SLASH_TOTAL },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PageSelectChip(
                            label = "Page 1 of 10",
                            selected = format == PageNumberFormat.PAGE_N_OF_TOTAL,
                            onClick = { format = PageNumberFormat.PAGE_N_OF_TOTAL },
                            modifier = Modifier.weight(1f),
                        )
                        PageSelectChip(
                            label = "- 1 -",
                            selected = format == PageNumberFormat.DASH_N_DASH,
                            onClick = { format = PageNumberFormat.DASH_N_DASH },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.page_numbers_font_size_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        StampFontSize.SMALL to R.string.stamp_size_small,
                        StampFontSize.NORMAL to R.string.stamp_size_normal,
                        StampFontSize.LARGE to R.string.stamp_size_large,
                    ).forEach { (sz, labelRes) ->
                        PageSelectChip(
                            label = stringResource(labelRes),
                            selected = fontSize == sz,
                            onClick = { fontSize = sz },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                OutlinedTextField(
                    value = startNumberText,
                    onValueChange = { startNumberText = it.filter(Char::isDigit).take(4) },
                    label = { Text(stringResource(R.string.page_numbers_start_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(stringResource(R.string.dialog_cancel))
                    }
                    Button(
                        onClick = {
                            val startNum = startNumberText.toIntOrNull()?.coerceAtLeast(1) ?: 1
                            onApply(
                                PageNumberConfig(
                                    position = position,
                                    startNumber = startNum,
                                    format = format,
                                    fontSize = fontSize,
                                ),
                            )
                            onDismiss()
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("editor_page_numbers_apply_btn"),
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
fun EditorHeaderFooterDialog(
    state: EditorHeaderFooterState,
    onApply: (HeaderFooterConfig) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    var headerText by remember(state) { mutableStateOf(state.config.headerText) }
    var footerText by remember(state) { mutableStateOf(state.config.footerText) }
    var headerAlign by remember(state) { mutableStateOf(state.config.headerAlignment) }
    var footerAlign by remember(state) { mutableStateOf(state.config.footerAlignment) }
    var fontSize by remember(state) { mutableStateOf(state.config.fontSize) }
    var colorPreset by remember(state) { mutableStateOf(state.config.colorPreset) }

    SafeCardDialog(
        onDismissRequest = onDismiss,
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, extended.cardBorder),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .testTag("editor_header_footer_dialog"),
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
                        text = stringResource(R.string.editor_page_tool_header_footer),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (state.hasActiveContent) {
                        TextButton(
                            onClick = {
                                onRemove()
                                onDismiss()
                            },
                            modifier = Modifier.testTag("editor_header_footer_remove_btn"),
                        ) {
                            Text(
                                text = stringResource(R.string.editor_page_remove_overlay),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = headerText,
                    onValueChange = { headerText = it },
                    label = { Text(stringResource(R.string.header_footer_header_label)) },
                    placeholder = { Text(stringResource(R.string.header_footer_header_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.header_footer_header_align),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        HorizontalAlignmentOption.LEFT to R.string.align_left,
                        HorizontalAlignmentOption.CENTER to R.string.align_center,
                        HorizontalAlignmentOption.RIGHT to R.string.align_right,
                    ).forEach { (alignOpt, labelRes) ->
                        PageSelectChip(
                            label = stringResource(labelRes),
                            selected = headerAlign == alignOpt,
                            onClick = { headerAlign = alignOpt },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                OutlinedTextField(
                    value = footerText,
                    onValueChange = { footerText = it },
                    label = { Text(stringResource(R.string.header_footer_footer_label)) },
                    placeholder = { Text(stringResource(R.string.header_footer_footer_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.header_footer_footer_align),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        HorizontalAlignmentOption.LEFT to R.string.align_left,
                        HorizontalAlignmentOption.CENTER to R.string.align_center,
                        HorizontalAlignmentOption.RIGHT to R.string.align_right,
                    ).forEach { (alignOpt, labelRes) ->
                        PageSelectChip(
                            label = stringResource(labelRes),
                            selected = footerAlign == alignOpt,
                            onClick = { footerAlign = alignOpt },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.page_numbers_font_size_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        StampFontSize.SMALL to R.string.stamp_size_small,
                        StampFontSize.NORMAL to R.string.stamp_size_normal,
                        StampFontSize.LARGE to R.string.stamp_size_large,
                    ).forEach { (sz, labelRes) ->
                        PageSelectChip(
                            label = stringResource(labelRes),
                            selected = fontSize == sz,
                            onClick = { fontSize = sz },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.watermark_color_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ColorDotsRow(
                    colors = WatermarkColorPreset.entries.map { it.argb },
                    selectedArgb = colorPreset.argb,
                    onSelect = { argb ->
                        colorPreset = WatermarkColorPreset.entries.firstOrNull { it.argb == argb }
                            ?: WatermarkColorPreset.GRAY
                    },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(stringResource(R.string.dialog_cancel))
                    }
                    Button(
                        onClick = {
                            onApply(
                                HeaderFooterConfig(
                                    headerText = headerText.trim(),
                                    footerText = footerText.trim(),
                                    headerAlignment = headerAlign,
                                    footerAlignment = footerAlign,
                                    fontSize = fontSize,
                                    colorPreset = colorPreset,
                                ),
                            )
                            onDismiss()
                        },
                        enabled = headerText.isNotBlank() || footerText.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("editor_header_footer_apply_btn"),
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
