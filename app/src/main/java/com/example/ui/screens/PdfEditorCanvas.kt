package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Comment
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.editor.CommentNoteObject
import com.example.editor.EditorDocumentSession
import com.example.editor.EditorFontFamily
import com.example.editor.EditorHeaderFooterState
import com.example.editor.EditorMarkupType
import com.example.editor.EditorPageNumbersState
import com.example.editor.EditorShapeType
import com.example.editor.EditorTextAlign
import com.example.editor.EditorTool
import com.example.editor.EditorToolStyle
import com.example.editor.EditorWatermarkState
import com.example.editor.FreehandStrokeObject
import com.example.editor.ImageObject
import com.example.editor.MarkupObject
import com.example.editor.NormalizedPoint
import com.example.editor.PdfEditorObject
import com.example.editor.ShapeObject
import com.example.editor.StampObject
import com.example.editor.TextBoxObject
import com.example.editor.computeMarkupNormalizedBounds
import com.example.tools.HorizontalAlignmentOption
import com.example.tools.PageNumberFormat
import com.example.tools.PageNumberPosition
import com.example.tools.WatermarkPosition
import com.example.tools.WatermarkType
import com.example.ui.theme.LocalSmartDocColors
import com.example.ui.theme.NotoSansDevanagariFontFamily
import com.example.ui.theme.NotoSansFontFamily
import com.example.ui.theme.SmartGreen
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun PdfEditorPageCanvas(
    session: EditorDocumentSession,
    sessionRevision: Int = 0,
    currentPage: Int,
    zoomScale: Float,
    activeTool: EditorTool,
    style: EditorToolStyle,
    pageObjects: List<PdfEditorObject>,
    watermark: EditorWatermarkState = EditorWatermarkState(),
    pageNumbers: EditorPageNumbersState = EditorPageNumbersState(),
    headerFooter: EditorHeaderFooterState = EditorHeaderFooterState(),
    selectedObjectId: String?,
    isInteractive: Boolean = true,
    onZoomScaleChange: (Float) -> Unit,
    onSelectObject: (String?) -> Unit,
    onTapPlaceText: (Float, Float, Boolean) -> Unit,
    onTapEditExistingText: (Float, Float) -> Unit = { _, _ -> },
    onEditTextObject: (String) -> Unit,
    onTapPlaceComment: (Float, Float) -> Unit,
    onOpenComment: (String) -> Unit,
    onAddShape: (EditorShapeType, Float, Float, Float, Float) -> Unit,
    onAddMarkup: (EditorMarkupType, Float, Float, Float, Float) -> Unit,
    onAddFreehandStroke: (List<NormalizedPoint>) -> Unit,
    onStartLiveGesture: () -> Unit,
    onFinishLiveGesture: () -> Unit,
    onEraseAtLive: (Float, Float) -> Unit,
    onMoveObjectLive: (String, Float, Float) -> Unit,
    onResizeObjectLive: (String, Float, Float) -> Unit,
    onRotateImageLive: (String, Float) -> Unit,
    onDeleteObject: (String) -> Unit,
    renderPage: suspend (Int, Int) -> Bitmap?,
    loadObjectImage: suspend (String) -> Bitmap?,
    modifier: Modifier = Modifier,
) {
    val extended = LocalSmartDocColors.current
    val pageDims = session.pageDimensions.getOrNull(currentPage)
    val pageAspect = pageDims?.aspectRatio ?: 0.707f
    val pageWidthPt = pageDims?.widthPt ?: 595f

    var panOffset by remember(session.draftId, currentPage) { mutableStateOf(Offset.Zero) }
    LaunchedEffect(zoomScale) {
        if (zoomScale <= 1.01f) panOffset = Offset.Zero
    }

    val latestTool by rememberUpdatedState(activeTool)
    val latestObjects by rememberUpdatedState(pageObjects)
    val latestSelectedId by rememberUpdatedState(selectedObjectId)
    val latestZoom by rememberUpdatedState(zoomScale)
    val latestOnSelectObject by rememberUpdatedState(onSelectObject)
    val latestOnTapPlaceText by rememberUpdatedState(onTapPlaceText)
    val latestOnTapEditExistingText by rememberUpdatedState(onTapEditExistingText)
    val latestOnTapPlaceComment by rememberUpdatedState(onTapPlaceComment)
    val latestOnOpenComment by rememberUpdatedState(onOpenComment)
    val latestOnAddShape by rememberUpdatedState(onAddShape)
    val latestOnAddMarkup by rememberUpdatedState(onAddMarkup)
    val latestOnAddFreehandStroke by rememberUpdatedState(onAddFreehandStroke)
    val latestOnStartLiveGesture by rememberUpdatedState(onStartLiveGesture)
    val latestOnFinishLiveGesture by rememberUpdatedState(onFinishLiveGesture)
    val latestOnEraseAtLive by rememberUpdatedState(onEraseAtLive)
    val latestOnMoveObjectLive by rememberUpdatedState(onMoveObjectLive)

    // Transient drawing previews
    var dragStartNorm by remember { mutableStateOf<NormalizedPoint?>(null) }
    var dragCurrentNorm by remember { mutableStateOf<NormalizedPoint?>(null) }
    val activeStrokePoints = remember { mutableStateListOf<NormalizedPoint>() }
    var eraserCursorNorm by remember { mutableStateOf<NormalizedPoint?>(null) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(if (extended.isDark) Color(0xFF0A0D0B) else Color(0xFFE9EFEA))
            .clipToBounds()
            .testTag("editor_canvas_viewport"),
        contentAlignment = Alignment.Center,
    ) {
        val density = LocalDensity.current
        val availW = (maxWidth - 20.dp).coerceAtLeast(140.dp)
        val availH = (maxHeight - 20.dp).coerceAtLeast(180.dp)

        val (pageWdp, pageHdp) = remember(pageAspect, availW, availH) {
            val wFromH = availH * pageAspect
            val finalW = min(availW.value, wFromH.value).dp
            val finalH = (finalW.value / pageAspect).dp
            finalW to finalH
        }
        val pageWpx = with(density) { pageWdp.toPx() }.coerceAtLeast(1f)
        val pageHpx = with(density) { pageHdp.toPx() }.coerceAtLeast(1f)
        val ptToPxScale = pageWpx / pageWidthPt.coerceAtLeast(100f)

        val renderWidthPx = remember(pageWpx, zoomScale) {
            val mult = if (zoomScale > 1.6f) 1.75f else 1.25f
            (pageWpx * mult).roundToInt()
        }

        val pageBitmap by produceState<Bitmap?>(
            initialValue = null,
            session.draftId,
            sessionRevision,
            currentPage,
            renderWidthPx,
        ) {
            value = renderPage(currentPage, renderWidthPx)
        }

        fun clampPan(offset: Offset, scale: Float): Offset {
            if (scale <= 1.01f) return Offset.Zero
            val maxX = ((pageWpx * scale) / 2f).coerceAtLeast(0f)
            val maxY = ((pageHpx * scale) / 2f).coerceAtLeast(0f)
            return Offset(
                x = offset.x.coerceIn(-maxX, maxX),
                y = offset.y.coerceIn(-maxY, maxY),
            )
        }

        // Pinch-to-zoom & pan wrapper
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (isInteractive) {
                        Modifier.pointerInput(session.draftId, currentPage, pageWpx, pageHpx) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                var scale = latestZoom
                                var offset = panOffset
                                do {
                                    val event = awaitPointerEvent()
                                    val activePointers = event.changes.count { it.pressed }
                                    if (activePointers >= 2) {
                                        val zoomDelta = event.calculateZoom()
                                        val panDelta = event.calculatePan()
                                        if (abs(zoomDelta - 1f) > 0.002f || panDelta != Offset.Zero) {
                                            scale = (scale * zoomDelta).coerceIn(1f, 3.5f)
                                            offset = clampPan(offset + panDelta, scale)
                                            onZoomScaleChange(scale)
                                            panOffset = offset
                                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                                        }
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        }
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier
                    .width(pageWdp)
                    .height(pageHdp)
                    .graphicsLayer {
                        scaleX = zoomScale
                        scaleY = zoomScale
                        translationX = panOffset.x
                        translationY = panOffset.y
                    }
                    .testTag("editor_page_surface"),
                shape = RoundedCornerShape(4.dp),
                color = Color.White,
                shadowElevation = 4.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (isInteractive) {
                                Modifier.pointerInput(session.draftId, currentPage, pageWpx, pageHpx) {
                                    awaitEachGesture {
                                        // Only handle presses that were NOT already consumed by selection handles (X/resize/rotate/edit) or pins
                                        val down = awaitFirstDown(requireUnconsumed = true)
                                        val startPx = down.position
                                        val startNorm = NormalizedPoint(
                                            x = (startPx.x / pageWpx).coerceIn(0f, 1f),
                                            y = (startPx.y / pageHpx).coerceIn(0f, 1f),
                                        )

                                        val tool = latestTool
                                        var moved = false
                                        var multiTouch = false
                                        var consumedByChild = false
                                        var lastPx = startPx
                                        var draggingObjectId: String? = null

                                        when (tool) {
                                            EditorTool.SELECT -> {
                                                val hit = hitTestObject(
                                                    objects = latestObjects,
                                                    nx = startNorm.x,
                                                    ny = startNorm.y,
                                                )
                                                if (hit != null) {
                                                    draggingObjectId = hit.id
                                                    if (latestSelectedId != hit.id) {
                                                        latestOnSelectObject(hit.id)
                                                    }
                                                    latestOnStartLiveGesture()
                                                }
                                            }

                                            EditorTool.DRAW -> {
                                                activeStrokePoints.clear()
                                                activeStrokePoints.add(startNorm)
                                            }

                                            EditorTool.ERASER -> {
                                                latestOnStartLiveGesture()
                                                eraserCursorNorm = startNorm
                                                latestOnEraseAtLive(startNorm.x, startNorm.y)
                                            }

                                            EditorTool.SHAPE_ARROW,
                                            EditorTool.SHAPE_RECT,
                                            EditorTool.SHAPE_CIRCLE,
                                            EditorTool.SHAPE_LINE,
                                            EditorTool.HIGHLIGHT,
                                            EditorTool.UNDERLINE,
                                            EditorTool.STRIKETHROUGH,
                                            -> {
                                                dragStartNorm = startNorm
                                                dragCurrentNorm = startNorm
                                            }

                                            else -> Unit
                                        }

                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val pressedCount = event.changes.count { it.pressed }
                                            if (pressedCount >= 2) {
                                                multiTouch = true
                                                dragStartNorm = null
                                                dragCurrentNorm = null
                                                activeStrokePoints.clear()
                                                eraserCursorNorm = null
                                                break
                                            }
                                            val change = event.changes.firstOrNull { it.id == down.id }
                                                ?: event.changes.firstOrNull()
                                                ?: break
                                            if (change.isConsumed) {
                                                consumedByChild = true
                                                break
                                            }
                                            if (!change.pressed) break

                                            val curPx = change.position
                                            val deltaPx = curPx - lastPx
                                            if (hypot((curPx.x - startPx.x).toDouble(), (curPx.y - startPx.y).toDouble()) > 8.0) {
                                                moved = true
                                            }
                                            lastPx = curPx

                                            val curNorm = NormalizedPoint(
                                                x = (curPx.x / pageWpx).coerceIn(0f, 1f),
                                                y = (curPx.y / pageHpx).coerceIn(0f, 1f),
                                            )

                                            when (tool) {
                                                EditorTool.SELECT -> {
                                                    if (draggingObjectId != null) {
                                                        latestOnMoveObjectLive(
                                                            draggingObjectId,
                                                            deltaPx.x / pageWpx,
                                                            deltaPx.y / pageHpx,
                                                        )
                                                        change.consume()
                                                    } else if (latestZoom > 1.02f && moved) {
                                                        panOffset = clampPan(
                                                            panOffset + Offset(deltaPx.x * latestZoom, deltaPx.y * latestZoom),
                                                            latestZoom,
                                                        )
                                                        change.consume()
                                                    }
                                                }

                                                EditorTool.DRAW -> {
                                                    activeStrokePoints.add(curNorm)
                                                    change.consume()
                                                }

                                                EditorTool.ERASER -> {
                                                    eraserCursorNorm = curNorm
                                                    latestOnEraseAtLive(curNorm.x, curNorm.y)
                                                    change.consume()
                                                }

                                                EditorTool.SHAPE_ARROW,
                                                EditorTool.SHAPE_RECT,
                                                EditorTool.SHAPE_CIRCLE,
                                                EditorTool.SHAPE_LINE,
                                                EditorTool.HIGHLIGHT,
                                                EditorTool.UNDERLINE,
                                                EditorTool.STRIKETHROUGH,
                                                -> {
                                                    dragCurrentNorm = curNorm
                                                    change.consume()
                                                }

                                                else -> Unit
                                            }
                                        }

                                        if (!multiTouch && !consumedByChild) {
                                            when (tool) {
                                                EditorTool.SELECT -> {
                                                    latestOnFinishLiveGesture()
                                                    if (!moved) {
                                                        val hit = hitTestObject(latestObjects, startNorm.x, startNorm.y)
                                                        if (hit == null) {
                                                            latestOnSelectObject(null)
                                                        } else if (hit is CommentNoteObject) {
                                                            latestOnOpenComment(hit.id)
                                                        }
                                                    }
                                                }

                                                EditorTool.ADD_TEXT -> {
                                                    if (!moved) latestOnTapPlaceText(startNorm.x, startNorm.y, false)
                                                }

                                                EditorTool.EDIT_TEXT_OVERLAY -> {
                                                    if (!moved) latestOnTapEditExistingText(startNorm.x, startNorm.y)
                                                }

                                                EditorTool.COMMENT -> {
                                                    if (!moved) {
                                                        val hitComment = latestObjects
                                                            .filterIsInstance<CommentNoteObject>()
                                                            .lastOrNull {
                                                                hypot(
                                                                    (it.x - startNorm.x).toDouble(),
                                                                    (it.y - startNorm.y).toDouble(),
                                                                ) <= 0.055
                                                            }
                                                        if (hitComment != null) {
                                                            latestOnOpenComment(hitComment.id)
                                                        } else {
                                                            latestOnTapPlaceComment(startNorm.x, startNorm.y)
                                                        }
                                                    }
                                                }

                                                EditorTool.SHAPE_ARROW -> {
                                                    val s = dragStartNorm
                                                    val e = dragCurrentNorm ?: startNorm
                                                    if (s != null) latestOnAddShape(EditorShapeType.ARROW, s.x, s.y, e.x, e.y)
                                                }

                                                EditorTool.SHAPE_RECT -> {
                                                    val s = dragStartNorm
                                                    val e = dragCurrentNorm ?: startNorm
                                                    if (s != null) latestOnAddShape(EditorShapeType.RECTANGLE, s.x, s.y, e.x, e.y)
                                                }

                                                EditorTool.SHAPE_CIRCLE -> {
                                                    val s = dragStartNorm
                                                    val e = dragCurrentNorm ?: startNorm
                                                    if (s != null) latestOnAddShape(EditorShapeType.CIRCLE, s.x, s.y, e.x, e.y)
                                                }

                                                EditorTool.SHAPE_LINE -> {
                                                    val s = dragStartNorm
                                                    val e = dragCurrentNorm ?: startNorm
                                                    if (s != null) latestOnAddShape(EditorShapeType.LINE, s.x, s.y, e.x, e.y)
                                                }

                                                EditorTool.HIGHLIGHT,
                                                EditorTool.UNDERLINE,
                                                EditorTool.STRIKETHROUGH,
                                                -> {
                                                    val s = dragStartNorm
                                                    val e = dragCurrentNorm ?: startNorm
                                                    val mType = when (tool) {
                                                        EditorTool.UNDERLINE -> EditorMarkupType.UNDERLINE
                                                        EditorTool.STRIKETHROUGH -> EditorMarkupType.STRIKETHROUGH
                                                        else -> EditorMarkupType.HIGHLIGHT
                                                    }
                                                    if (moved && s != null) {
                                                        latestOnAddMarkup(mType, s.x, s.y, e.x, e.y)
                                                    } else {
                                                        // Single tap without dragging: select existing markup/object or clear selection
                                                        val hit = hitTestObject(latestObjects, startNorm.x, startNorm.y)
                                                        latestOnSelectObject(hit?.id)
                                                    }
                                                }

                                                EditorTool.DRAW -> {
                                                    if (activeStrokePoints.size >= 2) {
                                                        latestOnAddFreehandStroke(activeStrokePoints.toList())
                                                    }
                                                }

                                                EditorTool.ERASER -> {
                                                    latestOnFinishLiveGesture()
                                                }

                                                else -> Unit
                                            }
                                        }
                                        dragStartNorm = null
                                        dragCurrentNorm = null
                                        activeStrokePoints.clear()
                                        eraserCursorNorm = null
                                    }
                                }
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    // 1. Base rendered PDF page
                    val bmp = pageBitmap
                    if (bmp != null && !bmp.isRecycled) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = stringResource(R.string.viewer_page_number_label, currentPage + 1),
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }

                    // 2. Vector layer: Markups, Shapes, Freehand strokes, live previews
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        for (obj in pageObjects) {
                            when (obj) {
                                is MarkupObject -> drawMarkupOnCanvas(obj)
                                is ShapeObject -> drawShapeOnCanvas(obj, ptToPxScale)
                                is FreehandStrokeObject -> drawStrokeOnCanvas(obj, ptToPxScale)
                                else -> Unit
                            }
                        }

                        // Live shape/markup drag preview
                        val ds = dragStartNorm
                        val dc = dragCurrentNorm
                        if (ds != null && dc != null) {
                            when (activeTool) {
                                EditorTool.SHAPE_ARROW -> drawShapeOnCanvas(
                                    ShapeObject(
                                        pageIndex = currentPage,
                                        shapeType = EditorShapeType.ARROW,
                                        startX = ds.x,
                                        startY = ds.y,
                                        endX = dc.x,
                                        endY = dc.y,
                                        colorArgb = style.shapeColorArgb,
                                        strokeWidthPt = style.shapeStrokePt,
                                    ),
                                    ptToPxScale,
                                )

                                EditorTool.SHAPE_RECT -> drawShapeOnCanvas(
                                    ShapeObject(
                                        pageIndex = currentPage,
                                        shapeType = EditorShapeType.RECTANGLE,
                                        startX = ds.x,
                                        startY = ds.y,
                                        endX = dc.x,
                                        endY = dc.y,
                                        colorArgb = style.shapeColorArgb,
                                        strokeWidthPt = style.shapeStrokePt,
                                    ),
                                    ptToPxScale,
                                )

                                EditorTool.SHAPE_CIRCLE -> drawShapeOnCanvas(
                                    ShapeObject(
                                        pageIndex = currentPage,
                                        shapeType = EditorShapeType.CIRCLE,
                                        startX = ds.x,
                                        startY = ds.y,
                                        endX = dc.x,
                                        endY = dc.y,
                                        colorArgb = style.shapeColorArgb,
                                        strokeWidthPt = style.shapeStrokePt,
                                    ),
                                    ptToPxScale,
                                )

                                EditorTool.SHAPE_LINE -> drawShapeOnCanvas(
                                    ShapeObject(
                                        pageIndex = currentPage,
                                        shapeType = EditorShapeType.LINE,
                                        startX = ds.x,
                                        startY = ds.y,
                                        endX = dc.x,
                                        endY = dc.y,
                                        colorArgb = style.shapeColorArgb,
                                        strokeWidthPt = style.shapeStrokePt,
                                    ),
                                    ptToPxScale,
                                )

                                EditorTool.HIGHLIGHT, EditorTool.UNDERLINE, EditorTool.STRIKETHROUGH -> {
                                    if (hypot((dc.x - ds.x).toDouble(), (dc.y - ds.y).toDouble()) > 0.008) {
                                        val mType = when (activeTool) {
                                            EditorTool.UNDERLINE -> EditorMarkupType.UNDERLINE
                                            EditorTool.STRIKETHROUGH -> EditorMarkupType.STRIKETHROUGH
                                            else -> EditorMarkupType.HIGHLIGHT
                                        }
                                        val b = computeMarkupNormalizedBounds(mType, ds.x, ds.y, dc.x, dc.y)
                                        drawMarkupOnCanvas(
                                            MarkupObject(
                                                pageIndex = currentPage,
                                                markupType = mType,
                                                x = b.left,
                                                y = b.top,
                                                width = (b.right - b.left).coerceAtLeast(0.03f),
                                                height = (b.bottom - b.top).coerceAtLeast(0.02f),
                                                colorArgb = style.markupColorArgb,
                                            ),
                                        )
                                    }
                                }

                                else -> Unit
                            }
                        }

                        // Live freehand stroke preview
                        if (activeStrokePoints.size >= 2) {
                            drawStrokeOnCanvas(
                                FreehandStrokeObject(
                                    pageIndex = currentPage,
                                    points = activeStrokePoints.toList(),
                                    colorArgb = style.penColorArgb,
                                    strokeWidthPt = style.penSizePt,
                                ),
                                ptToPxScale,
                            )
                        }

                        // Live eraser indicator
                        eraserCursorNorm?.let { pt ->
                            drawCircle(
                                color = Color(0x55EF4444),
                                radius = size.width * 0.032f,
                                center = Offset(pt.x * size.width, pt.y * size.height),
                            )
                            drawCircle(
                                color = Color(0xFFEF4444),
                                radius = size.width * 0.032f,
                                center = Offset(pt.x * size.width, pt.y * size.height),
                                style = Stroke(width = 2f),
                            )
                        }
                    }

                    // 3. Added Images & Signatures layer
                    pageObjects.filterIsInstance<ImageObject>().forEach { imgObj ->
                        EditorImageObjectLayer(
                            obj = imgObj,
                            pageWpx = pageWpx,
                            pageHpx = pageHpx,
                            loadObjectImage = loadObjectImage,
                        )
                    }

                    // 3b. Added Stamps & Date/Time Stamps layer
                    pageObjects.filterIsInstance<StampObject>().forEach { stampObj ->
                        EditorStampObjectLayer(
                            obj = stampObj,
                            pageWpx = pageWpx,
                            pageHpx = pageHpx,
                        )
                    }

                    // 4. Added Text & Edit Text Overlay layer (renders English + Hindi Devanagari faithfully)
                    pageObjects.filterIsInstance<TextBoxObject>().forEach { textObj ->
                        EditorTextBoxLayer(
                            obj = textObj,
                            pageWpx = pageWpx,
                            pageHpx = pageHpx,
                            ptToPxScale = ptToPxScale,
                        )
                    }

                    // 4b. Live Watermark preview layer (baked via PdfStampEngine on export)
                    if (watermark.appliesToPage(currentPage)) {
                        EditorWatermarkPreviewOverlay(
                            watermark = watermark,
                            pageWpx = pageWpx,
                            pageHpx = pageHpx,
                            ptToPxScale = ptToPxScale,
                            loadObjectImage = loadObjectImage,
                        )
                    }

                    // 4c. Live Header & Footer preview layer
                    if (headerFooter.hasActiveContent) {
                        EditorHeaderFooterPreviewOverlay(
                            headerFooter = headerFooter,
                            ptToPxScale = ptToPxScale,
                        )
                    }

                    // 4d. Live Page Numbers preview layer
                    if (pageNumbers.enabled) {
                        EditorPageNumbersPreviewOverlay(
                            pageNumbers = pageNumbers,
                            currentPageIndex = currentPage,
                            totalPages = session.pageCount,
                            ptToPxScale = ptToPxScale,
                        )
                    }

                    // 5. Comment / Note pin badges
                    pageObjects.filterIsInstance<CommentNoteObject>().forEachIndexed { idx, comment ->
                        val pinSizePx = with(density) { 26.dp.toPx() }
                        val pxX = (comment.x * pageWpx - pinSizePx / 2f).roundToInt()
                        val pxY = (comment.y * pageHpx - pinSizePx / 2f).roundToInt()
                        Box(
                            modifier = Modifier
                                .offset { IntOffset(pxX, pxY) }
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(Color(comment.colorArgb))
                                .border(
                                    width = if (comment.id == selectedObjectId) 2.5.dp else 1.5.dp,
                                    color = if (comment.id == selectedObjectId) SmartGreen else Color.White,
                                    shape = CircleShape,
                                )
                                .then(
                                    if (isInteractive) {
                                        Modifier.clickable { onOpenComment(comment.id) }
                                    } else {
                                        Modifier
                                    },
                                )
                                .testTag("editor_comment_pin_$idx"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Comment,
                                contentDescription = stringResource(R.string.editor_tool_comment),
                                tint = Color.White,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }

                    // 6. Selection Bounding Frame + Resize / Rotate / Edit / Delete Handles
                    if (isInteractive && selectedObjectId != null) {
                        val selected = pageObjects.firstOrNull { it.id == selectedObjectId }
                        if (selected != null) {
                            SelectionHandlesOverlay(
                                obj = selected,
                                pageWpx = pageWpx,
                                pageHpx = pageHpx,
                                onStartLiveGesture = onStartLiveGesture,
                                onFinishLiveGesture = onFinishLiveGesture,
                                onResizeLive = { dw, dh -> onResizeObjectLive(selected.id, dw, dh) },
                                onRotateLive = { deg -> onRotateImageLive(selected.id, deg) },
                                onEditTap = {
                                    when (selected) {
                                        is TextBoxObject -> onEditTextObject(selected.id)
                                        is CommentNoteObject -> onOpenComment(selected.id)
                                        else -> Unit
                                    }
                                },
                                onDeleteTap = { onDeleteObject(selected.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorImageObjectLayer(
    obj: ImageObject,
    pageWpx: Float,
    pageHpx: Float,
    loadObjectImage: suspend (String) -> Bitmap?,
) {
    val density = LocalDensity.current
    val bmp by produceState<Bitmap?>(initialValue = null, obj.imageFileName) {
        value = loadObjectImage(obj.imageFileName)
    }
    val wDp = with(density) { (obj.width * pageWpx).toDp() }
    val hDp = with(density) { (obj.height * pageHpx).toDp() }
    val leftPx = (obj.x * pageWpx).roundToInt()
    val topPx = (obj.y * pageHpx).roundToInt()

    Box(
        modifier = Modifier
            .offset { IntOffset(leftPx, topPx) }
            .width(wDp)
            .height(hDp)
            .graphicsLayer { rotationZ = obj.rotationDeg },
        contentAlignment = Alignment.Center,
    ) {
        val loaded = bmp
        if (loaded != null && !loaded.isRecycled) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = stringResource(R.string.editor_tool_image),
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x2200BF63)),
            )
        }
    }
}

@Composable
private fun EditorTextBoxLayer(
    obj: TextBoxObject,
    pageWpx: Float,
    pageHpx: Float,
    ptToPxScale: Float,
) {
    val density = LocalDensity.current
    val wDp = with(density) { (obj.width * pageWpx).toDp() }
    val hDp = with(density) { (obj.height * pageHpx).toDp() }
    val leftPx = (obj.x * pageWpx).roundToInt()
    val topPx = (obj.y * pageHpx).roundToInt()
    val fontSizeSp = with(density) { (obj.fontSizePt * ptToPxScale).toSp() }

    val hasDevanagari = remember(obj.text) {
        obj.text.any { it.code in 0x0900..0x097F }
    }
    val composeFontFamily = remember(obj.fontFamily, hasDevanagari) {
        if (hasDevanagari) {
            NotoSansDevanagariFontFamily
        } else {
            when (obj.fontFamily) {
                EditorFontFamily.SANS -> NotoSansFontFamily
                EditorFontFamily.SERIF -> FontFamily.Serif
                EditorFontFamily.MONO -> FontFamily.Monospace
            }
        }
    }
    val textAlign = when (obj.alignment) {
        EditorTextAlign.LEFT -> TextAlign.Start
        EditorTextAlign.CENTER -> TextAlign.Center
        EditorTextAlign.RIGHT -> TextAlign.End
    }
    val bgColor = if (android.graphics.Color.alpha(obj.backgroundColorArgb) > 0) {
        Color(obj.backgroundColorArgb)
    } else {
        Color.Transparent
    }

    Box(
        modifier = Modifier
            .offset { IntOffset(leftPx, topPx) }
            .width(wDp)
            .height(hDp)
            .background(bgColor)
            .padding(horizontal = 3.dp, vertical = 2.dp),
    ) {
        Text(
            text = obj.text,
            color = Color(obj.textColorArgb),
            fontFamily = composeFontFamily,
            fontSize = fontSizeSp,
            lineHeight = (fontSizeSp.value * 1.2f).sp,
            fontWeight = if (obj.isBold) FontWeight.Bold else FontWeight.Normal,
            fontStyle = if (obj.isItalic) FontStyle.Italic else FontStyle.Normal,
            textAlign = textAlign,
            overflow = TextOverflow.Clip,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

private enum class ActiveSelectionHandle {
    DELETE,
    RESIZE,
    ROTATE,
    EDIT,
}

@Composable
private fun SelectionHandlesOverlay(
    obj: PdfEditorObject,
    pageWpx: Float,
    pageHpx: Float,
    onStartLiveGesture: () -> Unit,
    onFinishLiveGesture: () -> Unit,
    onResizeLive: (Float, Float) -> Unit,
    onRotateLive: (Float) -> Unit,
    onEditTap: () -> Unit,
    onDeleteTap: () -> Unit,
) {
    val density = LocalDensity.current
    val latestOnStartLiveGesture by rememberUpdatedState(onStartLiveGesture)
    val latestOnFinishLiveGesture by rememberUpdatedState(onFinishLiveGesture)
    val latestOnResizeLive by rememberUpdatedState(onResizeLive)
    val latestOnRotateLive by rememberUpdatedState(onRotateLive)
    val latestOnEditTap by rememberUpdatedState(onEditTap)
    val latestOnDeleteTap by rememberUpdatedState(onDeleteTap)

    val (leftN, topN, rightN, bottomN) = objectNormalizedRect(obj)
    val rawLeftPx = leftN * pageWpx
    val rawTopPx = topN * pageHpx
    val rawRightPx = rightN * pageWpx
    val rawBottomPx = bottomN * pageHpx

    val minFrameWpx = with(density) { 28.dp.toPx() }
    val minFrameHpx = with(density) { 24.dp.toPx() }
    val boxWpx = max(minFrameWpx, rawRightPx - rawLeftPx)
    val boxHpx = max(minFrameHpx, rawBottomPx - rawTopPx)
    val leftPx = ((rawLeftPx + rawRightPx) * 0.5f - boxWpx * 0.5f)
        .coerceIn(0f, (pageWpx - boxWpx).coerceAtLeast(0f))
    val topPx = ((rawTopPx + rawBottomPx) * 0.5f - boxHpx * 0.5f)
        .coerceIn(0f, (pageHpx - boxHpx).coerceAtLeast(0f))
    val boxWdp = with(density) { boxWpx.toDp() }
    val boxHdp = with(density) { boxHpx.toDp() }

    val visualHandleSize = 26.dp
    val touchSize = 40.dp
    val touchPx = with(density) { touchSize.toPx() }
    val touchHalfPx = touchPx / 2f
    val separationPadPx = with(density) { 10.dp.toPx() }

    val canResize = obj is TextBoxObject || obj is ImageObject || obj is StampObject || obj is ShapeObject || obj is MarkupObject
    val canRotate = obj is ImageObject || obj is StampObject
    val canEdit = obj is TextBoxObject || obj is CommentNoteObject

    val maxCenterX = (pageWpx - touchHalfPx).coerceAtLeast(touchHalfPx)
    val maxCenterY = (pageHpx - touchHalfPx).coerceAtLeast(touchHalfPx)

    // Smoothly separate Delete (Top-Right) and Resize (Bottom-Right) on thin objects
    // without a sudden step jump as boxHpx crosses touchPx during live resizing.
    val extraSepPx = ((touchPx - boxHpx) / touchPx).coerceIn(0f, 1f) * separationPadPx
    var delCenterX = (leftPx + boxWpx).coerceIn(touchHalfPx, maxCenterX)
    var delCenterY = (if (canResize) topPx - extraSepPx else topPx)
        .coerceIn(touchHalfPx, maxCenterY)

    var resCenterX = (leftPx + boxWpx).coerceIn(touchHalfPx, maxCenterX)
    var resCenterY = (topPx + boxHpx + extraSepPx)
        .coerceIn(touchHalfPx, maxCenterY)

    if (canResize && abs(resCenterX - delCenterX) < touchPx && abs(resCenterY - delCenterY) < touchPx) {
        if (delCenterY + touchPx <= maxCenterY) {
            resCenterY = delCenterY + touchPx
        } else if (resCenterY - touchPx >= touchHalfPx) {
            delCenterY = resCenterY - touchPx
        } else {
            resCenterX = (delCenterX - touchPx).coerceAtLeast(touchHalfPx)
        }
    }

    val editCenterX = leftPx.coerceIn(touchHalfPx, maxCenterX)
    val editCenterY = topPx.coerceIn(touchHalfPx, maxCenterY)

    val initialRotation = when (obj) {
        is ImageObject -> obj.rotationDeg
        is StampObject -> obj.rotationDeg
        else -> null
    }
    val rotCenterX = (leftPx + boxWpx / 2f).coerceIn(touchHalfPx, maxCenterX)
    val rotCenterY = (topPx - touchPx * 0.75f).coerceIn(touchHalfPx, maxCenterY)

    val latestDelCenter by rememberUpdatedState(Offset(delCenterX, delCenterY))
    val latestResCenter by rememberUpdatedState(Offset(resCenterX, resCenterY))
    val latestEditCenter by rememberUpdatedState(Offset(editCenterX, editCenterY))
    val latestRotCenter by rememberUpdatedState(Offset(rotCenterX, rotCenterY))
    val latestCanResize by rememberUpdatedState(canResize)
    val latestCanRotate by rememberUpdatedState(canRotate && initialRotation != null)
    val latestCanEdit by rememberUpdatedState(canEdit)
    val latestInitialRotation by rememberUpdatedState(initialRotation ?: 0f)

    val deleteDesc = stringResource(R.string.editor_action_delete_selected)
    val editDesc = stringResource(R.string.editor_action_edit_content)

    // Selection solid green frame
    Box(
        modifier = Modifier
            .offset { IntOffset(leftPx.roundToInt(), topPx.roundToInt()) }
            .width(boxWdp)
            .height(boxHdp)
            .border(1.8.dp, SmartGreen, RoundedCornerShape(3.dp))
            .testTag("editor_selection_frame"),
    )

    // Top-Left Edit visual handle (for Text & Comments)
    if (canEdit) {
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (editCenterX - touchHalfPx).roundToInt(),
                        (editCenterY - touchHalfPx).roundToInt(),
                    )
                }
                .size(touchSize)
                .semantics {
                    role = Role.Button
                    onClick(label = editDesc) {
                        latestOnEditTap()
                        true
                    }
                }
                .testTag("editor_handle_edit"),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(visualHandleSize)
                    .clip(CircleShape)
                    .background(SmartGreen)
                    .border(1.5.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = editDesc,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }

    // Top-Center Rotate visual handle (for Images, Signatures & Stamps)
    if (canRotate && initialRotation != null) {
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (rotCenterX - touchHalfPx).roundToInt(),
                        (rotCenterY - touchHalfPx).roundToInt(),
                    )
                }
                .size(touchSize)
                .testTag("editor_handle_rotate"),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(visualHandleSize)
                    .clip(CircleShape)
                    .background(Color(0xFF2563EB))
                    .border(1.5.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.RotateRight,
                    contentDescription = stringResource(R.string.editor_action_rotate),
                    tint = Color.White,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }

    // Bottom-Right Resize visual handle
    if (canResize) {
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (resCenterX - touchHalfPx).roundToInt(),
                        (resCenterY - touchHalfPx).roundToInt(),
                    )
                }
                .size(touchSize)
                .testTag("editor_handle_resize"),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(visualHandleSize)
                    .clip(CircleShape)
                    .background(SmartGreen)
                    .border(1.5.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.OpenInFull,
                    contentDescription = stringResource(R.string.editor_action_resize),
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }

    // Top-Right Delete ('X') visual handle
    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    (delCenterX - touchHalfPx).roundToInt(),
                    (delCenterY - touchHalfPx).roundToInt(),
                )
            }
            .size(touchSize)
            .semantics {
                role = Role.Button
                onClick(label = deleteDesc) {
                    latestOnDeleteTap()
                    true
                }
            }
            .testTag("editor_handle_delete"),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(visualHandleSize)
                .clip(CircleShape)
                .background(Color(0xFFDC2626))
                .border(1.5.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = deleteDesc,
                tint = Color.White,
                modifier = Modifier.size(15.dp),
            )
        }
    }

    // Fixed, non-moving full-page pointer overlay for handle interactions.
    // Tracking resize/rotate drags in fixed page coordinates prevents the coordinate feedback loop
    // (shaking/oscillation) that happens when pointerInput is attached directly to a moving handle Box.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(obj.id, pageWpx, pageHpx) {
                val hitRadius = touchHalfPx * 1.15f
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downPos = down.position

                    // Priority matches visual Z-order: Delete > Resize > Rotate > Edit
                    val hitHandle = when {
                        hypot(
                            (downPos.x - latestDelCenter.x).toDouble(),
                            (downPos.y - latestDelCenter.y).toDouble(),
                        ) <= hitRadius -> ActiveSelectionHandle.DELETE

                        latestCanResize && hypot(
                            (downPos.x - latestResCenter.x).toDouble(),
                            (downPos.y - latestResCenter.y).toDouble(),
                        ) <= hitRadius -> ActiveSelectionHandle.RESIZE

                        latestCanRotate && hypot(
                            (downPos.x - latestRotCenter.x).toDouble(),
                            (downPos.y - latestRotCenter.y).toDouble(),
                        ) <= hitRadius -> ActiveSelectionHandle.ROTATE

                        latestCanEdit && hypot(
                            (downPos.x - latestEditCenter.x).toDouble(),
                            (downPos.y - latestEditCenter.y).toDouble(),
                        ) <= hitRadius -> ActiveSelectionHandle.EDIT

                        else -> null
                    }

                    if (hitHandle == null) {
                        // Touch is outside all handles: leave unconsumed so parent page Box handles move/tap/pan.
                        return@awaitEachGesture
                    }

                    down.consume()

                    when (hitHandle) {
                        ActiveSelectionHandle.DELETE -> {
                            var cancelled = false
                            val maxDrift = max(touchPx * 0.9f, 48f)
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                change.consume()
                                if (hypot(
                                        (change.position.x - downPos.x).toDouble(),
                                        (change.position.y - downPos.y).toDouble(),
                                    ) > maxDrift
                                ) {
                                    cancelled = true
                                }
                                if (!change.pressed) {
                                    if (!cancelled) latestOnDeleteTap()
                                    break
                                }
                            }
                        }

                        ActiveSelectionHandle.EDIT -> {
                            var cancelled = false
                            val maxDrift = max(touchPx * 0.9f, 48f)
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                change.consume()
                                if (hypot(
                                        (change.position.x - downPos.x).toDouble(),
                                        (change.position.y - downPos.y).toDouble(),
                                    ) > maxDrift
                                ) {
                                    cancelled = true
                                }
                                if (!change.pressed) {
                                    if (!cancelled) latestOnEditTap()
                                    break
                                }
                            }
                        }

                        ActiveSelectionHandle.RESIZE -> {
                            var lastPos = downPos
                            latestOnStartLiveGesture()
                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (event.changes.count { it.pressed } >= 2) {
                                        break
                                    }
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        change.consume()
                                        break
                                    }
                                    val delta = change.position - lastPos
                                    lastPos = change.position
                                    if (delta != Offset.Zero) {
                                        change.consume()
                                        latestOnResizeLive(delta.x / pageWpx, delta.y / pageHpx)
                                    }
                                }
                            } finally {
                                latestOnFinishLiveGesture()
                            }
                        }

                        ActiveSelectionHandle.ROTATE -> {
                            var accumAngle = latestInitialRotation
                            var lastX = downPos.x
                            latestOnStartLiveGesture()
                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (event.changes.count { it.pressed } >= 2) {
                                        break
                                    }
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        change.consume()
                                        break
                                    }
                                    val dx = change.position.x - lastX
                                    lastX = change.position.x
                                    if (dx != 0f) {
                                        change.consume()
                                        accumAngle = (accumAngle + dx * 0.8f) % 360f
                                        latestOnRotateLive(accumAngle)
                                    }
                                }
                            } finally {
                                latestOnFinishLiveGesture()
                            }
                        }
                    }
                }
            },
    )
}

private fun DrawScope.drawMarkupOnCanvas(obj: MarkupObject) {
    val left = obj.x * size.width
    val top = obj.y * size.height
    val w = obj.width * size.width
    val h = obj.height * size.height
    val baseColor = Color(obj.colorArgb)

    when (obj.markupType) {
        EditorMarkupType.HIGHLIGHT -> {
            drawRect(
                color = baseColor.copy(alpha = 0.36f),
                topLeft = Offset(left, top),
                size = Size(w, h),
            )
        }

        EditorMarkupType.UNDERLINE -> {
            val strokeW = max(2.2f, min(6f, h * 0.14f))
            val y = top + h - strokeW * 0.5f
            drawLine(
                color = baseColor,
                start = Offset(left, y),
                end = Offset(left + w, y),
                strokeWidth = strokeW,
                cap = StrokeCap.Round,
            )
        }

        EditorMarkupType.STRIKETHROUGH -> {
            val strokeW = max(2.2f, min(6f, h * 0.14f))
            val y = top + h * 0.5f
            drawLine(
                color = baseColor,
                start = Offset(left, y),
                end = Offset(left + w, y),
                strokeWidth = strokeW,
                cap = StrokeCap.Round,
            )
        }
    }
}

private fun DrawScope.drawShapeOnCanvas(obj: ShapeObject, ptToPxScale: Float) {
    val x1 = obj.startX * size.width
    val y1 = obj.startY * size.height
    val x2 = obj.endX * size.width
    val y2 = obj.endY * size.height
    val strokePx = max(1.5f, obj.strokeWidthPt * ptToPxScale)
    val color = Color(obj.colorArgb)

    when (obj.shapeType) {
        EditorShapeType.RECTANGLE -> {
            drawRect(
                color = color,
                topLeft = Offset(min(x1, x2), min(y1, y2)),
                size = Size(max(2f, abs(x2 - x1)), max(2f, abs(y2 - y1))),
                style = Stroke(width = strokePx, join = StrokeJoin.Round),
            )
        }

        EditorShapeType.CIRCLE -> {
            drawOval(
                color = color,
                topLeft = Offset(min(x1, x2), min(y1, y2)),
                size = Size(max(2f, abs(x2 - x1)), max(2f, abs(y2 - y1))),
                style = Stroke(width = strokePx),
            )
        }

        EditorShapeType.LINE -> {
            drawLine(
                color = color,
                start = Offset(x1, y1),
                end = Offset(x2, y2),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
        }

        EditorShapeType.ARROW -> {
            drawLine(
                color = color,
                start = Offset(x1, y1),
                end = Offset(x2, y2),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
            val angle = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
            val headLen = max(12f, strokePx * 4.2f)
            val spread = PI / 6.5
            val hx1 = x2 - (headLen * cos(angle - spread)).toFloat()
            val hy1 = y2 - (headLen * sin(angle - spread)).toFloat()
            val hx2 = x2 - (headLen * cos(angle + spread)).toFloat()
            val hy2 = y2 - (headLen * sin(angle + spread)).toFloat()
            drawLine(color = color, start = Offset(x2, y2), end = Offset(hx1, hy1), strokeWidth = strokePx, cap = StrokeCap.Round)
            drawLine(color = color, start = Offset(x2, y2), end = Offset(hx2, hy2), strokeWidth = strokePx, cap = StrokeCap.Round)
        }
    }
}

private fun DrawScope.drawStrokeOnCanvas(obj: FreehandStrokeObject, ptToPxScale: Float) {
    if (obj.points.size < 2) return
    val path = Path()
    val first = obj.points.first()
    path.moveTo(first.x * size.width, first.y * size.height)
    for (i in 1 until obj.points.size) {
        val pt = obj.points[i]
        path.lineTo(pt.x * size.width, pt.y * size.height)
    }
    drawPath(
        path = path,
        color = Color(obj.colorArgb),
        style = Stroke(
            width = max(1.5f, obj.strokeWidthPt * ptToPxScale),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        ),
    )
}

private fun objectNormalizedRect(obj: PdfEditorObject): List<Float> = when (obj) {
    is TextBoxObject -> listOf(obj.x, obj.y, obj.x + obj.width, obj.y + obj.height)
    is ImageObject -> listOf(obj.x, obj.y, obj.x + obj.width, obj.y + obj.height)
    is StampObject -> listOf(obj.x, obj.y, obj.x + obj.width, obj.y + obj.height)
    is ShapeObject -> listOf(
        (obj.minX - 0.01f).coerceAtLeast(0f),
        (obj.minY - 0.01f).coerceAtLeast(0f),
        (obj.maxX + 0.01f).coerceAtMost(1f),
        (obj.maxY + 0.01f).coerceAtMost(1f),
    )

    is MarkupObject -> listOf(obj.x, obj.y, obj.x + obj.width, obj.y + obj.height)
    is FreehandStrokeObject -> {
        val b = obj.bounds()
        listOf(
            (b.left - 0.012f).coerceAtLeast(0f),
            (b.top - 0.012f).coerceAtLeast(0f),
            (b.right + 0.012f).coerceAtMost(1f),
            (b.bottom + 0.012f).coerceAtMost(1f),
        )
    }

    is CommentNoteObject -> listOf(
        (obj.x - 0.032f).coerceAtLeast(0f),
        (obj.y - 0.025f).coerceAtLeast(0f),
        (obj.x + 0.032f).coerceAtMost(1f),
        (obj.y + 0.025f).coerceAtMost(1f),
    )
}

@Composable
private fun EditorStampObjectLayer(
    obj: StampObject,
    pageWpx: Float,
    pageHpx: Float,
) {
    val density = LocalDensity.current
    val wPx = (obj.width * pageWpx).coerceAtLeast(24f)
    val hPx = (obj.height * pageHpx).coerceAtLeast(16f)
    val wDp = with(density) { wPx.toDp() }
    val hDp = with(density) { hPx.toDp() }
    val leftPx = (obj.x * pageWpx).roundToInt()
    val topPx = (obj.y * pageHpx).roundToInt()
    val accent = Color(obj.colorArgb)
    val fontSizeSp = with(density) { (hPx * 0.42f).coerceIn(9f, 34f).toSp() }
    val hasDevanagari = remember(obj.text) { obj.text.any { it.code in 0x0900..0x097F } }

    Box(
        modifier = Modifier
            .offset { IntOffset(leftPx, topPx) }
            .width(wDp)
            .height(hDp)
            .graphicsLayer { rotationZ = obj.rotationDeg }
            .then(
                if (obj.showBorder) {
                    Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(accent.copy(alpha = 0.09f))
                        .border(2.dp, accent, RoundedCornerShape(5.dp))
                        .padding(2.5.dp)
                        .border(0.8.dp, accent.copy(alpha = 0.85f), RoundedCornerShape(3.dp))
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 4.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = obj.text,
            color = accent,
            fontFamily = if (hasDevanagari) NotoSansDevanagariFontFamily else NotoSansFontFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = fontSizeSp,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun EditorWatermarkPreviewOverlay(
    watermark: EditorWatermarkState,
    pageWpx: Float,
    pageHpx: Float,
    ptToPxScale: Float,
    loadObjectImage: suspend (String) -> Bitmap?,
) {
    val density = LocalDensity.current
    val imgBmp by produceState<Bitmap?>(initialValue = null, watermark.type, watermark.imageFileName) {
        value = if (watermark.type == WatermarkType.IMAGE && watermark.imageFileName != null) {
            loadObjectImage(watermark.imageFileName)
        } else {
            null
        }
    }
    val wmColor = Color(watermark.colorPreset.argb).copy(alpha = watermark.opacity.coerceIn(0.08f, 0.9f))
    val textSizeSp = with(density) { (watermark.fontSizePt * ptToPxScale).coerceIn(10f, 64f).toSp() }
    val hasDevanagari = remember(watermark.text) { watermark.text.any { it.code in 0x0900..0x097F } }

    val alignment = when (watermark.position) {
        WatermarkPosition.TOP_LEFT -> Alignment.TopStart
        WatermarkPosition.TOP_RIGHT -> Alignment.TopEnd
        WatermarkPosition.BOTTOM_LEFT -> Alignment.BottomStart
        WatermarkPosition.BOTTOM_RIGHT -> Alignment.BottomEnd
        else -> Alignment.Center
    }
    val rotationDeg = when (watermark.position) {
        WatermarkPosition.CENTER_DIAGONAL, WatermarkPosition.TILE -> -38f
        else -> 0f
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .padding(12.dp),
        contentAlignment = alignment,
    ) {
        if (watermark.position == WatermarkPosition.TILE) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                repeat(3) {
                    WatermarkUnit(
                        watermark = watermark,
                        imgBmp = imgBmp,
                        wmColor = wmColor,
                        textSizeSp = (textSizeSp.value * 0.72f).sp,
                        hasDevanagari = hasDevanagari,
                        pageWpx = pageWpx,
                        rotationDeg = rotationDeg,
                    )
                }
            }
        } else {
            WatermarkUnit(
                watermark = watermark,
                imgBmp = imgBmp,
                wmColor = wmColor,
                textSizeSp = textSizeSp,
                hasDevanagari = hasDevanagari,
                pageWpx = pageWpx,
                rotationDeg = rotationDeg,
            )
        }
    }
}

@Composable
private fun WatermarkUnit(
    watermark: EditorWatermarkState,
    imgBmp: Bitmap?,
    wmColor: Color,
    textSizeSp: androidx.compose.ui.unit.TextUnit,
    hasDevanagari: Boolean,
    pageWpx: Float,
    rotationDeg: Float,
) {
    val density = LocalDensity.current
    if (watermark.type == WatermarkType.IMAGE) {
        val loaded = imgBmp
        if (loaded != null && !loaded.isRecycled) {
            val targetWdp = with(density) { (pageWpx * watermark.imageScale.pageWidthFraction).toDp() }
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .width(targetWdp)
                    .graphicsLayer {
                        alpha = watermark.opacity.coerceIn(0.08f, 0.9f)
                        rotationZ = rotationDeg
                    },
            )
        }
    } else if (watermark.text.isNotBlank()) {
        Text(
            text = watermark.text,
            color = wmColor,
            fontFamily = if (hasDevanagari) NotoSansDevanagariFontFamily else NotoSansFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = textSizeSp,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.graphicsLayer { rotationZ = rotationDeg },
        )
    }
}

@Composable
private fun EditorHeaderFooterPreviewOverlay(
    headerFooter: EditorHeaderFooterState,
    ptToPxScale: Float,
) {
    val density = LocalDensity.current
    val cfg = headerFooter.config
    val fontSizeSp = with(density) { (cfg.fontSize.sizePt * ptToPxScale).coerceIn(7f, 22f).toSp() }
    val color = Color(cfg.colorPreset.argb)
    val header = cfg.headerText.trim()
    val footer = cfg.footerText.trim()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        if (header.isNotEmpty()) {
            val hAlign = when (cfg.headerAlignment) {
                HorizontalAlignmentOption.LEFT -> Alignment.TopStart
                HorizontalAlignmentOption.CENTER -> Alignment.TopCenter
                HorizontalAlignmentOption.RIGHT -> Alignment.TopEnd
            }
            val hasDev = remember(header) { header.any { it.code in 0x0900..0x097F } }
            Text(
                text = header,
                color = color,
                fontSize = fontSizeSp,
                fontFamily = if (hasDev) NotoSansDevanagariFontFamily else NotoSansFontFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(hAlign),
            )
        }
        if (footer.isNotEmpty()) {
            val fAlign = when (cfg.footerAlignment) {
                HorizontalAlignmentOption.LEFT -> Alignment.BottomStart
                HorizontalAlignmentOption.CENTER -> Alignment.BottomCenter
                HorizontalAlignmentOption.RIGHT -> Alignment.BottomEnd
            }
            val hasDev = remember(footer) { footer.any { it.code in 0x0900..0x097F } }
            Text(
                text = footer,
                color = color,
                fontSize = fontSizeSp,
                fontFamily = if (hasDev) NotoSansDevanagariFontFamily else NotoSansFontFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(fAlign),
            )
        }
    }
}

@Composable
private fun EditorPageNumbersPreviewOverlay(
    pageNumbers: EditorPageNumbersState,
    currentPageIndex: Int,
    totalPages: Int,
    ptToPxScale: Float,
) {
    val density = LocalDensity.current
    val cfg = pageNumbers.config
    val pageWord = stringResource(R.string.ocr_page_header_word)
    val ofWord = stringResource(R.string.page_numbers_of_word)
    val safeStart = cfg.startNumber.coerceAtLeast(1)
    val currentNum = safeStart + currentPageIndex
    val endNum = safeStart + max(1, totalPages) - 1
    val label = when (cfg.format) {
        PageNumberFormat.NUMBER_ONLY -> "$currentNum"
        PageNumberFormat.PAGE_N -> "$pageWord $currentNum"
        PageNumberFormat.N_SLASH_TOTAL -> "$currentNum / $endNum"
        PageNumberFormat.PAGE_N_OF_TOTAL -> "$pageWord $currentNum $ofWord $endNum"
        PageNumberFormat.DASH_N_DASH -> "- $currentNum -"
    }
    val align = when (cfg.position) {
        PageNumberPosition.TOP_LEFT -> Alignment.TopStart
        PageNumberPosition.TOP_CENTER -> Alignment.TopCenter
        PageNumberPosition.TOP_RIGHT -> Alignment.TopEnd
        PageNumberPosition.BOTTOM_LEFT -> Alignment.BottomStart
        PageNumberPosition.BOTTOM_CENTER -> Alignment.BottomCenter
        PageNumberPosition.BOTTOM_RIGHT -> Alignment.BottomEnd
    }
    val fontSizeSp = with(density) { (cfg.fontSize.sizePt * ptToPxScale).coerceIn(7f, 22f).toSp() }
    val hasDev = remember(label) { label.any { it.code in 0x0900..0x097F } }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(
            text = label,
            color = Color(0xFF1F2937),
            fontSize = fontSizeSp,
            fontFamily = if (hasDev) NotoSansDevanagariFontFamily else NotoSansFontFamily,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(align),
        )
    }
}

private fun hitTestObject(
    objects: List<PdfEditorObject>,
    nx: Float,
    ny: Float,
): PdfEditorObject? {
    val pad = 0.018f
    for (i in objects.lastIndex downTo 0) {
        val obj = objects[i]
        val rect = objectNormalizedRect(obj)
        if (nx >= rect[0] - pad && nx <= rect[2] + pad && ny >= rect[1] - pad && ny <= rect[3] + pad) {
            return obj
        }
    }
    return null
}
