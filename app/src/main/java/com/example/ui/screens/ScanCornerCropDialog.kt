package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.scanner.ScanPoint
import com.example.scanner.ScanQuad
import com.example.scanner.ScannedPageItem
import com.example.ui.components.FullScreenEdgeToEdgeDialog
import kotlin.math.hypot
import kotlin.math.max
import kotlinx.coroutines.launch

private enum class QuadCornerTarget {
    NONE,
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_RIGHT,
    BOTTOM_LEFT,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanCornerCropDialog(
    page: ScannedPageItem,
    loadUncroppedBitmap: suspend (ScannedPageItem) -> Bitmap?,
    onAutoDetectQuad: suspend (ScannedPageItem) -> ScanQuad?,
    onApply: (ScanQuad) -> Unit,
    onDismiss: () -> Unit,
) {
    val previewBitmap by produceState<Bitmap?>(initialValue = null, page.id, page.userRotationDegrees) {
        value = loadUncroppedBitmap(page)
    }
    var quad by remember(page.id) { mutableStateOf(page.cropQuad) }
    var isDetecting by remember { mutableStateOf(false) }
    var detectSucceeded by remember(page.id) { mutableStateOf<Boolean?>(null) }
    val scope = rememberCoroutineScope()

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
                                modifier = Modifier.testTag("scan_crop_cancel_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.action_close),
                                )
                            }
                        },
                        title = {
                            Text(
                                text = stringResource(R.string.scan_crop_title),
                                style = MaterialTheme.typography.titleLarge,
                            )
                        },
                        actions = {
                            TextButton(
                                onClick = {
                                    quad = ScanQuad.FULL
                                    detectSucceeded = null
                                },
                                modifier = Modifier.testTag("scan_crop_reset_button"),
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
                            .navigationBarsPadding(),
                    ) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                        val statusText = when (detectSucceeded) {
                            true -> stringResource(R.string.scan_crop_auto_detect_found)
                            false -> stringResource(R.string.scan_crop_auto_detect_not_found)
                            null -> stringResource(R.string.scan_crop_hint)
                        }
                        val statusColor = when (detectSucceeded) {
                            true -> MaterialTheme.colorScheme.primary
                            false -> MaterialTheme.colorScheme.error
                            null -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = statusColor,
                            modifier = Modifier.testTag("scan_crop_status_text"),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (!isDetecting) {
                                        isDetecting = true
                                        detectSucceeded = null
                                        scope.launch {
                                            val detected = onAutoDetectQuad(page)
                                            if (detected != null) {
                                                quad = detected
                                                detectSucceeded = true
                                            } else {
                                                detectSucceeded = false
                                            }
                                            isDetecting = false
                                        }
                                    }
                                },
                                enabled = !isDetecting,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 50.dp)
                                    .testTag("scan_crop_auto_detect_button"),
                                shape = RoundedCornerShape(14.dp),
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.primary,
                                ),
                            ) {
                                if (isDetecting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.scan_crop_auto_detect),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Button(
                                onClick = { onApply(quad) },
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 50.dp)
                                    .testTag("scan_crop_apply_button"),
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
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.gallery_crop_apply),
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
                    FourCornerInteractiveCanvas(
                        bitmap = bmp,
                        quad = quad,
                        onQuadChange = {
                            quad = it
                            detectSucceeded = null
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun FourCornerInteractiveCanvas(
    bitmap: Bitmap,
    quad: ScanQuad,
    onQuadChange: (ScanQuad) -> Unit,
) {
    val density = LocalDensity.current
    val hitRadiusPx = with(density) { 44.dp.toPx() }
    val greenColor = MaterialTheme.colorScheme.primary

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .testTag("scan_crop_canvas"),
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

        val latestQuad by rememberUpdatedState(quad)

        Box(modifier = Modifier.fillMaxSize()) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = stringResource(R.string.scan_crop_title),
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(drawW, drawH, offsetX, offsetY) {
                        var activeCorner = QuadCornerTarget.NONE

                        detectDragGestures(
                            onDragStart = { pos ->
                                val q = latestQuad
                                val pts = listOf(
                                    QuadCornerTarget.TOP_LEFT to Offset(
                                        offsetX + q.topLeft.x * drawW,
                                        offsetY + q.topLeft.y * drawH,
                                    ),
                                    QuadCornerTarget.TOP_RIGHT to Offset(
                                        offsetX + q.topRight.x * drawW,
                                        offsetY + q.topRight.y * drawH,
                                    ),
                                    QuadCornerTarget.BOTTOM_RIGHT to Offset(
                                        offsetX + q.bottomRight.x * drawW,
                                        offsetY + q.bottomRight.y * drawH,
                                    ),
                                    QuadCornerTarget.BOTTOM_LEFT to Offset(
                                        offsetX + q.bottomLeft.x * drawW,
                                        offsetY + q.bottomLeft.y * drawH,
                                    ),
                                )
                                val nearest = pts.minByOrNull { (_, p) ->
                                    hypot(pos.x - p.x, pos.y - p.y)
                                }
                                activeCorner = if (nearest != null &&
                                    hypot(pos.x - nearest.second.x, pos.y - nearest.second.y) <= hitRadiusPx
                                ) {
                                    nearest.first
                                } else {
                                    QuadCornerTarget.NONE
                                }
                            },
                            onDragEnd = { activeCorner = QuadCornerTarget.NONE },
                            onDragCancel = { activeCorner = QuadCornerTarget.NONE },
                            onDrag = { change, dragAmount ->
                                if (activeCorner == QuadCornerTarget.NONE) return@detectDragGestures
                                change.consume()
                                val dx = dragAmount.x / max(1f, drawW)
                                val dy = dragAmount.y / max(1f, drawH)
                                val q = latestQuad
                                val minGap = 0.08f
                                val updated = when (activeCorner) {
                                    QuadCornerTarget.TOP_LEFT -> q.copy(
                                        topLeft = ScanPoint(
                                            x = (q.topLeft.x + dx).coerceIn(0f, (q.topRight.x - minGap).coerceAtLeast(0f)),
                                            y = (q.topLeft.y + dy).coerceIn(0f, (q.bottomLeft.y - minGap).coerceAtLeast(0f)),
                                        ),
                                    )

                                    QuadCornerTarget.TOP_RIGHT -> q.copy(
                                        topRight = ScanPoint(
                                            x = (q.topRight.x + dx).coerceIn((q.topLeft.x + minGap).coerceAtMost(1f), 1f),
                                            y = (q.topRight.y + dy).coerceIn(0f, (q.bottomRight.y - minGap).coerceAtLeast(0f)),
                                        ),
                                    )

                                    QuadCornerTarget.BOTTOM_RIGHT -> q.copy(
                                        bottomRight = ScanPoint(
                                            x = (q.bottomRight.x + dx).coerceIn((q.bottomLeft.x + minGap).coerceAtMost(1f), 1f),
                                            y = (q.bottomRight.y + dy).coerceIn((q.topRight.y + minGap).coerceAtMost(1f), 1f),
                                        ),
                                    )

                                    QuadCornerTarget.BOTTOM_LEFT -> q.copy(
                                        bottomLeft = ScanPoint(
                                            x = (q.bottomLeft.x + dx).coerceIn(0f, (q.bottomRight.x - minGap).coerceAtLeast(0f)),
                                            y = (q.bottomLeft.y + dy).coerceIn((q.topLeft.y + minGap).coerceAtMost(1f), 1f),
                                        ),
                                    )

                                    QuadCornerTarget.NONE -> q
                                }
                                onQuadChange(updated)
                            },
                        )
                    },
            ) {
                val p0 = Offset(offsetX + quad.topLeft.x * drawW, offsetY + quad.topLeft.y * drawH)
                val p1 = Offset(offsetX + quad.topRight.x * drawW, offsetY + quad.topRight.y * drawH)
                val p2 = Offset(offsetX + quad.bottomRight.x * drawW, offsetY + quad.bottomRight.y * drawH)
                val p3 = Offset(offsetX + quad.bottomLeft.x * drawW, offsetY + quad.bottomLeft.y * drawH)

                val polyPath = Path().apply {
                    moveTo(p0.x, p0.y)
                    lineTo(p1.x, p1.y)
                    lineTo(p2.x, p2.y)
                    lineTo(p3.x, p3.y)
                    close()
                }

                // Subtle translucent highlight inside quad + thick green perspective lines
                drawPath(path = polyPath, color = greenColor.copy(alpha = 0.14f))
                drawPath(
                    path = polyPath,
                    color = greenColor,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                )

                // Draw midpoint edge ticks for alignment clarity
                listOf(p0 to p1, p1 to p2, p2 to p3, p3 to p0).forEach { (a, b) ->
                    val mid = Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f)
                    drawCircle(Color.White, radius = 3.5.dp.toPx(), center = mid)
                }

                // Draw 4 draggable corner handles
                listOf(p0, p1, p2, p3).forEach { corner ->
                    drawCircle(Color.Black.copy(alpha = 0.65f), radius = 14.dp.toPx(), center = corner)
                    drawCircle(greenColor, radius = 11.dp.toPx(), center = corner)
                    drawCircle(Color.White, radius = 4.5.dp.toPx(), center = corner)
                }
            }
        }
    }
}
