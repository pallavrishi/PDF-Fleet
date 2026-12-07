package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.gallery.GalleryImageItem
import com.example.gallery.NormalizedCropRect
import com.example.ui.components.FullScreenEdgeToEdgeDialog
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

private enum class CropAspectPreset(val labelRes: Int, val ratio: Float?) {
    FREE(R.string.gallery_crop_ratio_free, null),
    ORIGINAL(R.string.gallery_crop_ratio_original, -1f),
    SQUARE(R.string.gallery_crop_ratio_square, 1f),
    FOUR_THREE(R.string.gallery_crop_ratio_4_3, 4f / 3f),
    A4(R.string.gallery_crop_ratio_a4, 595f / 842f),
}

private enum class CropDragTarget {
    NONE,
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
    MOVE_BOX,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryCropDialog(
    item: GalleryImageItem,
    loadCropBitmap: suspend (GalleryImageItem) -> Bitmap?,
    onApply: (NormalizedCropRect) -> Unit,
    onDismiss: () -> Unit,
) {
    val previewBitmap by produceState<Bitmap?>(initialValue = null, item.id, item.version) {
        value = loadCropBitmap(item)
    }
    var cropRect by remember(item.id) { mutableStateOf(item.cropRect) }
    var selectedPreset by remember(item.id) { mutableStateOf(CropAspectPreset.FREE) }

    FullScreenEdgeToEdgeDialog(
        onDismissRequest = onDismiss,
        dismissOnClickOutside = false,
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .statusBarsPadding(),
                ) {
                    TopAppBar(
                        windowInsets = WindowInsets(0, 0, 0, 0),
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            titleContentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        navigationIcon = {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("crop_cancel_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.action_close),
                                )
                            }
                        },
                        title = {
                            Text(
                                text = stringResource(R.string.gallery_crop_title),
                                style = MaterialTheme.typography.titleLarge,
                            )
                        },
                        actions = {
                            TextButton(
                                onClick = {
                                    selectedPreset = CropAspectPreset.FREE
                                    cropRect = NormalizedCropRect()
                                },
                                modifier = Modifier.testTag("crop_reset_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.gallery_crop_reset),
                                    color = MaterialTheme.colorScheme.primary,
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
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        val bmp = previewBitmap
                        val imgAspect = if (bmp != null && bmp.height > 0) {
                            bmp.width.toFloat() / bmp.height.toFloat()
                        } else {
                            item.orientedWidth.toFloat() / max(1, item.orientedHeight).toFloat()
                        }

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(horizontal = 2.dp),
                        ) {
                            items(CropAspectPreset.entries) { preset ->
                                val isSelected = preset == selectedPreset
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        selectedPreset = preset
                                        val targetAspect = when (preset) {
                                            CropAspectPreset.FREE -> null
                                            CropAspectPreset.ORIGINAL -> imgAspect
                                            else -> preset.ratio
                                        }
                                        if (targetAspect != null) {
                                            cropRect = fitCenteredAspectCrop(
                                                imageAspect = imgAspect,
                                                targetAspect = targetAspect,
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("crop_preset_${preset.name.lowercase()}"),
                                    label = {
                                        Text(
                                            text = stringResource(preset.labelRes),
                                            style = MaterialTheme.typography.labelLarge,
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                        labelColor = MaterialTheme.colorScheme.onSurface,
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSelected,
                                        borderColor = MaterialTheme.colorScheme.outline,
                                        selectedBorderColor = MaterialTheme.colorScheme.primary,
                                    ),
                                )
                            }
                        }

                        Button(
                            onClick = { onApply(cropRect) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 52.dp)
                                .testTag("crop_apply_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.gallery_crop_apply),
                                fontWeight = FontWeight.Bold,
                            )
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
                if (bmp == null || bmp.isRecycled) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                } else {
                    CropInteractiveCanvas(
                        bitmap = bmp,
                        cropRect = cropRect,
                        lockedAspectRatio = when (selectedPreset) {
                            CropAspectPreset.FREE -> null
                            CropAspectPreset.ORIGINAL -> bmp.width.toFloat() / max(1, bmp.height).toFloat()
                            else -> selectedPreset.ratio
                        },
                        onCropRectChange = { cropRect = it },
                    )
                }
            }
        }
    }
}

@Composable
private fun CropInteractiveCanvas(
    bitmap: Bitmap,
    cropRect: NormalizedCropRect,
    lockedAspectRatio: Float?,
    onCropRectChange: (NormalizedCropRect) -> Unit,
) {
    val density = LocalDensity.current
    val hitRadiusPx = with(density) { 36.dp.toPx() }
    val greenColor = MaterialTheme.colorScheme.primary

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .testTag("crop_canvas_container"),
        contentAlignment = Alignment.Center,
    ) {
        val containerW = with(density) { maxWidth.toPx() }
        val containerH = with(density) { maxHeight.toPx() }
        val bmpW = max(1, bitmap.width).toFloat()
        val bmpH = max(1, bitmap.height).toFloat()
        val imgAspect = bmpW / bmpH
        val containerAspect = if (containerH > 0f) containerW / containerH else 1f

        val (drawW, drawH) = if (imgAspect > containerAspect) {
            containerW to (containerW / imgAspect)
        } else {
            (containerH * imgAspect) to containerH
        }
        val offsetX = (containerW - drawW) / 2f
        val offsetY = (containerH - drawH) / 2f

        val latestCrop by rememberUpdatedState(cropRect)
        val latestAspect by rememberUpdatedState(lockedAspectRatio)

        Box(modifier = Modifier.fillMaxSize()) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = stringResource(R.string.gallery_crop_title),
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(drawW, drawH, offsetX, offsetY) {
                        var activeTarget = CropDragTarget.NONE

                        detectDragGestures(
                            onDragStart = { pos ->
                                val r = latestCrop
                                val leftPx = offsetX + r.left * drawW
                                val topPx = offsetY + r.top * drawH
                                val rightPx = offsetX + r.right * drawW
                                val bottomPx = offsetY + r.bottom * drawH

                                val corners = listOf(
                                    CropDragTarget.TOP_LEFT to Offset(leftPx, topPx),
                                    CropDragTarget.TOP_RIGHT to Offset(rightPx, topPx),
                                    CropDragTarget.BOTTOM_LEFT to Offset(leftPx, bottomPx),
                                    CropDragTarget.BOTTOM_RIGHT to Offset(rightPx, bottomPx),
                                )
                                val nearestCorner = corners.minByOrNull { (_, pt) ->
                                    hypot(pos.x - pt.x, pos.y - pt.y)
                                }
                                activeTarget = if (nearestCorner != null &&
                                    hypot(
                                        pos.x - nearestCorner.second.x,
                                        pos.y - nearestCorner.second.y,
                                    ) <= hitRadiusPx
                                ) {
                                    nearestCorner.first
                                } else if (pos.x in leftPx..rightPx && pos.y in topPx..bottomPx) {
                                    CropDragTarget.MOVE_BOX
                                } else {
                                    CropDragTarget.NONE
                                }
                            },
                            onDragEnd = { activeTarget = CropDragTarget.NONE },
                            onDragCancel = { activeTarget = CropDragTarget.NONE },
                            onDrag = { change, dragAmount ->
                                if (activeTarget == CropDragTarget.NONE) return@detectDragGestures
                                change.consume()

                                val dx = dragAmount.x / max(1f, drawW)
                                val dy = dragAmount.y / max(1f, drawH)
                                val r = latestCrop
                                val minSpan = 0.12f

                                val updated = when (activeTarget) {
                                    CropDragTarget.MOVE_BOX -> {
                                        val w = (r.right - r.left).coerceIn(0f, 1f)
                                        val h = (r.bottom - r.top).coerceIn(0f, 1f)
                                        val newLeft = (r.left + dx).coerceIn(0f, (1f - w).coerceAtLeast(0f))
                                        val newTop = (r.top + dy).coerceIn(0f, (1f - h).coerceAtLeast(0f))
                                        NormalizedCropRect(
                                            left = newLeft,
                                            top = newTop,
                                            right = newLeft + w,
                                            bottom = newTop + h,
                                        )
                                    }

                                    CropDragTarget.TOP_LEFT -> resizeCorner(
                                        anchorX = r.right,
                                        anchorY = r.bottom,
                                        movingX = (r.left + dx).coerceIn(0f, (r.right - minSpan).coerceAtLeast(0f)),
                                        movingY = (r.top + dy).coerceIn(0f, (r.bottom - minSpan).coerceAtLeast(0f)),
                                        isLeftMoving = true,
                                        isTopMoving = true,
                                        minSpan = minSpan,
                                        imageAspect = imgAspect,
                                        targetAspect = latestAspect,
                                    )

                                    CropDragTarget.TOP_RIGHT -> resizeCorner(
                                        anchorX = r.left,
                                        anchorY = r.bottom,
                                        movingX = (r.right + dx).coerceIn((r.left + minSpan).coerceAtMost(1f), 1f),
                                        movingY = (r.top + dy).coerceIn(0f, (r.bottom - minSpan).coerceAtLeast(0f)),
                                        isLeftMoving = false,
                                        isTopMoving = true,
                                        minSpan = minSpan,
                                        imageAspect = imgAspect,
                                        targetAspect = latestAspect,
                                    )

                                    CropDragTarget.BOTTOM_LEFT -> resizeCorner(
                                        anchorX = r.right,
                                        anchorY = r.top,
                                        movingX = (r.left + dx).coerceIn(0f, (r.right - minSpan).coerceAtLeast(0f)),
                                        movingY = (r.bottom + dy).coerceIn((r.top + minSpan).coerceAtMost(1f), 1f),
                                        isLeftMoving = true,
                                        isTopMoving = false,
                                        minSpan = minSpan,
                                        imageAspect = imgAspect,
                                        targetAspect = latestAspect,
                                    )

                                    CropDragTarget.BOTTOM_RIGHT -> resizeCorner(
                                        anchorX = r.left,
                                        anchorY = r.top,
                                        movingX = (r.right + dx).coerceIn((r.left + minSpan).coerceAtMost(1f), 1f),
                                        movingY = (r.bottom + dy).coerceIn((r.top + minSpan).coerceAtMost(1f), 1f),
                                        isLeftMoving = false,
                                        isTopMoving = false,
                                        minSpan = minSpan,
                                        imageAspect = imgAspect,
                                        targetAspect = latestAspect,
                                    )

                                    CropDragTarget.NONE -> r
                                }
                                onCropRectChange(updated)
                            },
                        )
                    },
            ) {
                val left = offsetX + cropRect.left * drawW
                val top = offsetY + cropRect.top * drawH
                val right = offsetX + cropRect.right * drawW
                val bottom = offsetY + cropRect.bottom * drawH
                val boxW = max(1f, right - left)
                val boxH = max(1f, bottom - top)

                // Darken outside crop region
                val fullImagePath = Path().apply {
                    addRect(Rect(offsetX, offsetY, offsetX + drawW, offsetY + drawH))
                }
                val cropHolePath = Path().apply {
                    addRect(Rect(left, top, right, bottom))
                }
                val dimmedPath = Path.combine(PathOperation.Difference, fullImagePath, cropHolePath)
                drawPath(path = dimmedPath, color = Color.Black.copy(alpha = 0.62f))

                // Rule-of-thirds grid
                val gridColor = Color.White.copy(alpha = 0.35f)
                for (i in 1..2) {
                    val x = left + (boxW * i / 3f)
                    drawLine(gridColor, Offset(x, top), Offset(x, bottom), strokeWidth = 1.dp.toPx())
                    val y = top + (boxH * i / 3f)
                    drawLine(gridColor, Offset(left, y), Offset(right, y), strokeWidth = 1.dp.toPx())
                }

                // Crop border
                drawRect(
                    color = Color.White.copy(alpha = 0.9f),
                    topLeft = Offset(left, top),
                    size = Size(boxW, boxH),
                    style = Stroke(width = 1.5.dp.toPx()),
                )

                // Bold Green corner brackets & handles
                val bracketLen = min(24.dp.toPx(), min(boxW, boxH) * 0.35f)
                val bracketStroke = 3.5.dp.toPx()
                val handleRadius = 7.dp.toPx()

                // Top-left
                drawLine(greenColor, Offset(left, top), Offset(left + bracketLen, top), bracketStroke)
                drawLine(greenColor, Offset(left, top), Offset(left, top + bracketLen), bracketStroke)
                drawCircle(greenColor, handleRadius, Offset(left, top))

                // Top-right
                drawLine(greenColor, Offset(right, top), Offset(right - bracketLen, top), bracketStroke)
                drawLine(greenColor, Offset(right, top), Offset(right, top + bracketLen), bracketStroke)
                drawCircle(greenColor, handleRadius, Offset(right, top))

                // Bottom-left
                drawLine(greenColor, Offset(left, bottom), Offset(left + bracketLen, bottom), bracketStroke)
                drawLine(greenColor, Offset(left, bottom), Offset(left, bottom - bracketLen), bracketStroke)
                drawCircle(greenColor, handleRadius, Offset(left, bottom))

                // Bottom-right
                drawLine(greenColor, Offset(right, bottom), Offset(right - bracketLen, bottom), bracketStroke)
                drawLine(greenColor, Offset(right, bottom), Offset(right, bottom - bracketLen), bracketStroke)
                drawCircle(greenColor, handleRadius, Offset(right, bottom))
            }
        }
    }
}

private fun fitCenteredAspectCrop(
    imageAspect: Float,
    targetAspect: Float,
): NormalizedCropRect {
    val normRatio = (targetAspect / max(0.05f, imageAspect)).coerceIn(0.15f, 6f)
    val widthFrac: Float
    val heightFrac: Float
    if (normRatio >= 1f) {
        widthFrac = 0.9f
        heightFrac = (widthFrac / normRatio).coerceIn(0.15f, 0.9f)
    } else {
        heightFrac = 0.9f
        widthFrac = (heightFrac * normRatio).coerceIn(0.15f, 0.9f)
    }
    val left = (1f - widthFrac) / 2f
    val top = (1f - heightFrac) / 2f
    return NormalizedCropRect(
        left = left,
        top = top,
        right = left + widthFrac,
        bottom = top + heightFrac,
    )
}

private fun resizeCorner(
    anchorX: Float,
    anchorY: Float,
    movingX: Float,
    movingY: Float,
    isLeftMoving: Boolean,
    isTopMoving: Boolean,
    minSpan: Float,
    imageAspect: Float,
    targetAspect: Float?,
): NormalizedCropRect {
    var spanW = if (isLeftMoving) anchorX - movingX else movingX - anchorX
    var spanH = if (isTopMoving) anchorY - movingY else movingY - anchorY
    spanW = spanW.coerceAtLeast(minSpan)
    spanH = spanH.coerceAtLeast(minSpan)

    if (targetAspect != null) {
        val normRatio = (targetAspect / max(0.05f, imageAspect)).coerceIn(0.15f, 6f)
        val maxAvailW = if (isLeftMoving) anchorX else (1f - anchorX)
        val maxAvailH = if (isTopMoving) anchorY else (1f - anchorY)

        spanH = spanW / normRatio
        if (spanH > maxAvailH) {
            spanH = maxAvailH
            spanW = spanH * normRatio
        }
        if (spanW > maxAvailW) {
            spanW = maxAvailW
            spanH = spanW / normRatio
        }
    }

    val left = if (isLeftMoving) (anchorX - spanW).coerceIn(0f, (anchorX - minSpan).coerceAtLeast(0f)) else anchorX
    val right = if (isLeftMoving) anchorX else (anchorX + spanW).coerceIn((anchorX + minSpan).coerceAtMost(1f), 1f)
    val top = if (isTopMoving) (anchorY - spanH).coerceIn(0f, (anchorY - minSpan).coerceAtLeast(0f)) else anchorY
    val bottom = if (isTopMoving) anchorY else (anchorY + spanH).coerceIn((anchorY + minSpan).coerceAtMost(1f), 1f)

    return NormalizedCropRect(
        left = left,
        top = top,
        right = right,
        bottom = bottom,
    )
}
