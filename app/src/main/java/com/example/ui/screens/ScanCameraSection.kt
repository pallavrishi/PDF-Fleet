package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Size
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.scanner.DocumentEdgeDetector
import com.example.scanner.LiveDocumentDetection
import com.example.scanner.ScanMode
import com.example.scanner.ScanStabilityTracker
import com.example.scanner.ScanToPdfUiState
import java.io.File
import java.util.concurrent.Executors

@Composable
fun ScanCameraSection(
    uiState: ScanToPdfUiState,
    onBack: () -> Unit,
    onBackToBatch: () -> Unit,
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
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    fun checkCameraPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
    }

    LaunchedEffect(Unit) {
        onSyncPermission(checkCameraPermission())
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onSyncPermission(checkCameraPermission())
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        onPermissionResult(granted)
    }

    if (uiState.pages.isNotEmpty()) {
        BackHandler {
            onBackToBatch()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Top Camera Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(
                onClick = {
                    if (uiState.pages.isNotEmpty()) onBackToBatch() else onBack()
                },
                modifier = Modifier.testTag("scan_camera_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.viewer_back_desc),
                    tint = Color.White,
                )
            }

            // Auto vs Manual Mode Toggle
            ScanModeSwitcher(
                selectedMode = uiState.mode,
                autoAvailable = uiState.autoScannerAvailable,
                onSelectMode = onModeSelect,
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (uiState.hasCameraPermission && uiState.cameraErrorMessage == null) {
                    IconButton(
                        onClick = onToggleTorch,
                        modifier = Modifier.testTag("scan_torch_button"),
                    ) {
                        Icon(
                            imageVector = if (uiState.isTorchEnabled) {
                                Icons.Filled.FlashOn
                            } else {
                                Icons.Filled.FlashOff
                            },
                            contentDescription = stringResource(R.string.scan_flash_toggle),
                            tint = if (uiState.isTorchEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                Color.White
                            },
                        )
                    }
                }
            }
        }

        // Fallback Notice Banner when Auto Scanner service/analyzer unavailable
        if (!uiState.autoScannerAvailable) {
            Surface(
                color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Text(
                    text = stringResource(R.string.scan_auto_fallback_banner),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }

        // Main Camera Body
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            when {
                !uiState.hasCameraPermission -> {
                    CameraPermissionCard(
                        permissionRequestedOnce = uiState.permissionRequestedOnce,
                        onRequestPermission = {
                            permissionLauncher.launch(Manifest.permission.CAMERA)
                        },
                        onOpenSettings = { openAppSettings(context) },
                    )
                }

                uiState.cameraErrorMessage != null -> {
                    CameraFailureCard(
                        errorDetails = uiState.cameraErrorMessage,
                        onRetry = onRetryCamera,
                        onBack = {
                            if (uiState.pages.isNotEmpty()) onBackToBatch() else onBack()
                        },
                    )
                }

                else -> {
                    LiveCameraViewport(
                        uiState = uiState,
                        onLiveDetectionUpdated = onLiveDetectionUpdated,
                        onAutoScannerUnavailable = onAutoScannerUnavailable,
                        onCameraUnavailable = onCameraUnavailable,
                        onPrepareCaptureFile = onPrepareCaptureFile,
                        onCaptureStarted = onCaptureStarted,
                        onPhotoCaptured = onPhotoCaptured,
                        onCaptureFailed = onCaptureFailed,
                        onOpenBatchReview = onBackToBatch,
                    )
                }
            }
        }
    }
}

@Composable
private fun ScanModeSwitcher(
    selectedMode: ScanMode,
    autoAvailable: Boolean,
    onSelectMode: (ScanMode) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color(0xFF1A1A1A),
        border = BorderStroke(1.dp, Color(0xFF333333)),
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ModePill(
                label = stringResource(R.string.scan_mode_auto),
                icon = Icons.Filled.AutoAwesome,
                selected = selectedMode == ScanMode.AUTO,
                enabled = autoAvailable,
                testTag = "scan_mode_auto_button",
                onClick = { onSelectMode(ScanMode.AUTO) },
            )
            ModePill(
                label = stringResource(R.string.scan_mode_manual),
                icon = Icons.Filled.CenterFocusStrong,
                selected = selectedMode == ScanMode.MANUAL,
                enabled = true,
                testTag = "scan_mode_manual_button",
                onClick = { onSelectMode(ScanMode.MANUAL) },
            )
        }
    }
}

@Composable
private fun ModePill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    val fg = when {
        !enabled -> Color.Gray
        selected -> Color.Black
        else -> Color.White
    }
    Surface(
        modifier = Modifier
            .defaultMinSize(minHeight = 40.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(999.dp),
        color = bg,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = fg,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun LiveCameraViewport(
    uiState: ScanToPdfUiState,
    onLiveDetectionUpdated: (LiveDocumentDetection) -> Unit,
    onAutoScannerUnavailable: () -> Unit,
    onCameraUnavailable: (String?) -> Unit,
    onPrepareCaptureFile: () -> File?,
    onCaptureStarted: () -> Unit,
    onPhotoCaptured: (File) -> Unit,
    onCaptureFailed: (Boolean) -> Unit,
    onOpenBatchReview: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val stabilityTracker = remember {
        ScanStabilityTracker(
            requiredStableFrames = 5,
            maxCornerDelta = 0.045f,
            minConfidence = 0.54f,
            maxMissesBeforeReset = 3,
            smoothingAlpha = 0.45f,
        )
    }

    val previewView = remember(context) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FIT_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
    }

    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }

    val latestState by rememberUpdatedState(uiState)
    val latestOnPrepare by rememberUpdatedState(onPrepareCaptureFile)
    val latestOnStarted by rememberUpdatedState(onCaptureStarted)
    val latestOnCaptured by rememberUpdatedState(onPhotoCaptured)
    val latestOnFailed by rememberUpdatedState(onCaptureFailed)
    val latestOnDetection by rememberUpdatedState(onLiveDetectionUpdated)
    val latestOnAutoUnavailable by rememberUpdatedState(onAutoScannerUnavailable)
    val latestOnCameraUnavailable by rememberUpdatedState(onCameraUnavailable)

    fun triggerCapture() {
        val capture = imageCapture ?: return
        if (latestState.isBusy) return
        val outputFile = latestOnPrepare() ?: return
        stabilityTracker.reset()
        latestOnStarted()
        val options = ImageCapture.OutputFileOptions.Builder(outputFile).build()
        capture.takePicture(
            options,
            mainExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    latestOnCaptured(outputFile)
                }

                override fun onError(exception: ImageCaptureException) {
                    runCatching { outputFile.delete() }
                    val cancelled = exception.imageCaptureError == ImageCapture.ERROR_CAMERA_CLOSED
                    latestOnFailed(cancelled)
                }
            },
        )
    }

    // Bind / re-bind CameraX when mode changes between Auto (with ImageAnalysis) and Manual
    DisposableEffect(lifecycleOwner, uiState.mode, uiState.autoScannerAvailable) {
        stabilityTracker.reset()
        val hasCameraFeature = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
        if (!hasCameraFeature) {
            latestOnCameraUnavailable(context.getString(R.string.scan_error_no_camera_hardware))
            return@DisposableEffect onDispose {}
        }

        val providerFuture = ProcessCameraProvider.getInstance(context)
        var activeProvider: ProcessCameraProvider? = null

        providerFuture.addListener(
            {
                try {
                    val provider = providerFuture.get()
                    activeProvider = provider
                    provider.unbindAll()

                    val aspectStrategy = AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
                    val previewResSelector = ResolutionSelector.Builder()
                        .setAspectRatioStrategy(aspectStrategy)
                        .build()

                    val preview = Preview.Builder()
                        .setResolutionSelector(previewResSelector)
                        .build()
                        .also { it.surfaceProvider = previewView.surfaceProvider }

                    val capture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                        .setResolutionSelector(previewResSelector)
                        .build()

                    val selector = CameraSelector.DEFAULT_BACK_CAMERA
                    if (!provider.hasCamera(selector)) {
                        latestOnCameraUnavailable(context.getString(R.string.scan_error_no_camera_hardware))
                        return@addListener
                    }

                    val useAutoAnalysis =
                        uiState.mode == ScanMode.AUTO && uiState.autoScannerAvailable

                    if (useAutoAnalysis) {
                        val analysisResSelector = ResolutionSelector.Builder()
                            .setAspectRatioStrategy(aspectStrategy)
                            .setResolutionStrategy(
                                ResolutionStrategy(
                                    Size(640, 480),
                                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                                ),
                            )
                            .build()

                        val analysis = ImageAnalysis.Builder()
                            .setResolutionSelector(analysisResSelector)
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()

                        var lastAnalyzedMs = 0L
                        analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                            try {
                                val now = System.currentTimeMillis()
                                if (now - lastAnalyzedMs >= 120L && !latestState.isBusy) {
                                    lastAnalyzedMs = now
                                    val plane = imageProxy.planes.firstOrNull()
                                    if (plane != null) {
                                        val buffer = plane.buffer
                                        buffer.rewind()
                                        val bytes = ByteArray(buffer.remaining())
                                        buffer.get(bytes)
                                        val rot = ((imageProxy.imageInfo.rotationDegrees % 360) + 360) % 360
                                        val uprightW = if (rot == 90 || rot == 270) imageProxy.height else imageProxy.width
                                        val uprightH = if (rot == 90 || rot == 270) imageProxy.width else imageProxy.height
                                        val frameAspect = if (uprightH > 0) {
                                            uprightW.toFloat() / uprightH.toFloat()
                                        } else {
                                            0.75f
                                        }
                                        val detected = DocumentEdgeDetector.detectDocumentQuadFromLuma(
                                            yPlane = bytes,
                                            planeWidth = imageProxy.width,
                                            planeHeight = imageProxy.height,
                                            rowStride = plane.rowStride,
                                            pixelStride = plane.pixelStride,
                                            rotationDegrees = rot,
                                        )
                                        val live = stabilityTracker.update(detected, frameAspect)
                                        mainExecutor.execute {
                                            latestOnDetection(live)
                                        }
                                    }
                                }
                            } catch (_: Exception) {
                                // Skip single-frame errors cleanly without crashing
                            } finally {
                                imageProxy.close()
                            }
                        }

                        try {
                            boundCamera = provider.bindToLifecycle(
                                lifecycleOwner,
                                selector,
                                preview,
                                capture,
                                analysis,
                            )
                            imageCapture = capture
                        } catch (_: Exception) {
                            // Auto analyzer use-case combination unsupported -> fall back cleanly to Manual
                            provider.unbindAll()
                            boundCamera = provider.bindToLifecycle(
                                lifecycleOwner,
                                selector,
                                preview,
                                capture,
                            )
                            imageCapture = capture
                            latestOnAutoUnavailable()
                        }
                    } else {
                        boundCamera = provider.bindToLifecycle(
                            lifecycleOwner,
                            selector,
                            preview,
                            capture,
                        )
                        imageCapture = capture
                    }
                } catch (e: Exception) {
                    latestOnCameraUnavailable(e.localizedMessage)
                }
            },
            mainExecutor,
        )

        onDispose {
            runCatching { activeProvider?.unbindAll() }
            boundCamera = null
            imageCapture = null
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            analysisExecutor.shutdown()
        }
    }

    // Apply torch state
    LaunchedEffect(boundCamera, uiState.isTorchEnabled) {
        val cam = boundCamera ?: return@LaunchedEffect
        if (cam.cameraInfo.hasFlashUnit()) {
            cam.cameraControl.enableTorch(uiState.isTorchEnabled)
        }
    }

    // Trigger Auto-Capture when stable
    LaunchedEffect(uiState.liveDetection.isReadyToCapture, uiState.mode, uiState.isBusy) {
        if (uiState.mode == ScanMode.AUTO &&
            uiState.liveDetection.isReadyToCapture &&
            !uiState.isBusy
        ) {
            triggerCapture()
        }
    }

    val greenColor = MaterialTheme.colorScheme.primary

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // 3:4 Portrait Viewfinder Frame matching CameraX 4:3 FOV
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .aspectRatio(3f / 4f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.Black),
            ) {
                AndroidView(
                    factory = { previewView },
                    modifier = Modifier.fillMaxSize(),
                )

                // Overlay: Live detected document quad (Auto) OR clean corner guides (Manual)
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("scan_viewfinder_overlay"),
                ) {
                    val w = size.width
                    val h = size.height
                    val quad = uiState.liveDetection.quad
                    if (uiState.mode == ScanMode.AUTO && quad != null) {
                        // Match PreviewView.ScaleType.FIT_CENTER so detected quad aligns pixel-for-pixel
                        val frameAspect = uiState.liveDetection.frameAspectRatio.coerceIn(0.35f, 2.5f)
                        val viewAspect = if (h > 0f) w / h else frameAspect
                        val (drawW, drawH) = if (frameAspect > viewAspect) {
                            w to (w / frameAspect)
                        } else {
                            (h * frameAspect) to h
                        }
                        val ox = (w - drawW) * 0.5f
                        val oy = (h - drawH) * 0.5f

                        val p0 = Offset(ox + quad.topLeft.x * drawW, oy + quad.topLeft.y * drawH)
                        val p1 = Offset(ox + quad.topRight.x * drawW, oy + quad.topRight.y * drawH)
                        val p2 = Offset(ox + quad.bottomRight.x * drawW, oy + quad.bottomRight.y * drawH)
                        val p3 = Offset(ox + quad.bottomLeft.x * drawW, oy + quad.bottomLeft.y * drawH)
                        val poly = Path().apply {
                            moveTo(p0.x, p0.y)
                            lineTo(p1.x, p1.y)
                            lineTo(p2.x, p2.y)
                            lineTo(p3.x, p3.y)
                            close()
                        }
                        drawPath(poly, color = greenColor.copy(alpha = 0.22f))
                        drawPath(
                            poly,
                            color = greenColor,
                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                        )
                        listOf(p0, p1, p2, p3).forEach { corner ->
                            drawCircle(Color.Black.copy(alpha = 0.5f), radius = 8.dp.toPx(), center = corner)
                            drawCircle(greenColor, radius = 6.dp.toPx(), center = corner)
                            drawCircle(Color.White, radius = 2.5.dp.toPx(), center = corner)
                        }
                    } else {
                        // Crisp corner brackets
                        val pad = 24.dp.toPx()
                        val bracket = 28.dp.toPx()
                        val stroke = 2.5.dp.toPx()
                        val guideColor = Color.White.copy(alpha = 0.72f)
                        // TL
                        drawLine(guideColor, Offset(pad, pad), Offset(pad + bracket, pad), stroke)
                        drawLine(guideColor, Offset(pad, pad), Offset(pad, pad + bracket), stroke)
                        // TR
                        drawLine(guideColor, Offset(w - pad, pad), Offset(w - pad - bracket, pad), stroke)
                        drawLine(guideColor, Offset(w - pad, pad), Offset(w - pad, pad + bracket), stroke)
                        // BL
                        drawLine(guideColor, Offset(pad, h - pad), Offset(pad + bracket, h - pad), stroke)
                        drawLine(guideColor, Offset(pad, h - pad), Offset(pad, h - pad - bracket), stroke)
                        // BR
                        drawLine(guideColor, Offset(w - pad, h - pad), Offset(w - pad - bracket, h - pad), stroke)
                        drawLine(guideColor, Offset(w - pad, h - pad), Offset(w - pad, h - pad - bracket), stroke)
                    }
                }

                // Live Detection Status Chip
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.7f),
                    border = BorderStroke(
                        1.dp,
                        if (uiState.liveDetection.quad != null) greenColor else Color(0xFF444444),
                    ),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    ) {
                        val statusText = when {
                            uiState.isCapturing || uiState.isProcessingCapture ->
                                stringResource(R.string.scan_status_capturing)
                            uiState.mode == ScanMode.AUTO && uiState.liveDetection.quad != null ->
                                stringResource(R.string.scan_status_hold_steady)
                            uiState.mode == ScanMode.AUTO ->
                                stringResource(R.string.scan_status_align_auto)
                            else ->
                                stringResource(R.string.scan_status_align_manual)
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                        )
                        if (uiState.mode == ScanMode.AUTO && uiState.liveDetection.stabilityProgress > 0.05f) {
                            Spacer(modifier = Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { uiState.liveDetection.stabilityProgress },
                                color = greenColor,
                                trackColor = Color(0xFF333333),
                                modifier = Modifier
                                    .width(120.dp)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                            )
                        }
                    }
                }

                // Busy Overlay during Capture / Edge Detection
                if (uiState.isBusy) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = greenColor)
                    }
                }
            }
        }

        // Bottom Shutter Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // Left: Page Count Pill if pages already scanned
            if (uiState.pages.isNotEmpty()) {
                Surface(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenBatchReview)
                        .testTag("scan_camera_pages_pill"),
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF1F1F1F),
                    border = BorderStroke(1.dp, greenColor),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PhotoLibrary,
                            contentDescription = null,
                            tint = greenColor,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.scan_pages_badge, uiState.pages.size),
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.width(64.dp))
            }

            // Center: Shutter Button (always clickable — triggers capture immediately)
            Box(
                modifier = Modifier
                    .size(74.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.22f))
                    .clickable(enabled = !uiState.isBusy) { triggerCapture() }
                    .padding(6.dp)
                    .testTag("scan_shutter_button"),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(if (uiState.mode == ScanMode.AUTO) greenColor else Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.CameraAlt,
                        contentDescription = stringResource(R.string.scan_capture_action),
                        tint = Color.Black,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.width(64.dp))
        }
    }
}

@Composable
private fun CameraPermissionCard(
    permissionRequestedOnce: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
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
                    imageVector = Icons.Filled.CameraAlt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp),
                )
            }
            Text(
                text = stringResource(
                    if (permissionRequestedOnce) {
                        R.string.scan_permission_denied_title
                    } else {
                        R.string.scan_permission_rationale_title
                    },
                ),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(
                    if (permissionRequestedOnce) {
                        R.string.scan_permission_denied_body
                    } else {
                        R.string.scan_permission_rationale_body
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onRequestPermission,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
                    .testTag("scan_grant_camera_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text(
                    text = stringResource(R.string.scan_grant_camera_action),
                    fontWeight = FontWeight.Bold,
                )
            }
            if (permissionRequestedOnce) {
                OutlinedButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("scan_open_settings_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.scan_open_settings_action),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun CameraFailureCard(
    errorDetails: String,
    onRetry: () -> Unit,
    onBack: () -> Unit,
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
                text = stringResource(R.string.scan_camera_error_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.scan_camera_error_body, errorDetails),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onRetry,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 50.dp)
                    .testTag("scan_camera_retry_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.scan_camera_retry),
                    fontWeight = FontWeight.Bold,
                )
            }
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("scan_camera_error_back_button"),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(stringResource(R.string.viewer_back_desc))
            }
        }
    }
}

private fun openAppSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null),
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}
