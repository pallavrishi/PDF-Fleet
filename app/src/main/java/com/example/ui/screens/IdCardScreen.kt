package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.idcard.IdCardSide
import com.example.idcard.IdCardUiState
import com.example.scanner.ScanFilter
import com.example.scanner.ScanQuad
import com.example.scanner.ScannedPageItem
import com.example.ui.components.FullScreenEdgeToEdgeDialog
import com.example.ui.components.RenameFileDialog
import com.example.ui.components.SmartDocLoadingDialog
import com.example.ui.theme.LocalSmartDocColors
import com.example.ui.theme.SmartGreen
import java.io.File

@Composable
fun IdCardScreen(
    uiState: IdCardUiState,
    onBack: () -> Unit,
    onOpenCamera: (IdCardSide) -> Unit,
    onCloseCamera: () -> Unit,
    onPickFromGallery: (IdCardSide) -> Unit,
    onSyncCameraPermission: (Boolean) -> Unit,
    onPermissionResult: (Boolean) -> Unit,
    onToggleTorch: () -> Unit,
    onCameraUnavailable: (String?) -> Unit,
    onPrepareCaptureFile: () -> File?,
    onCaptureStarted: () -> Unit,
    onPhotoCaptured: (File) -> Unit,
    onCaptureFailed: () -> Unit,
    onOpenCrop: (IdCardSide) -> Unit,
    onCloseCrop: () -> Unit,
    onApplyCrop: (ScanQuad) -> Unit,
    onRotateSide: (IdCardSide) -> Unit,
    onSetSideFilter: (IdCardSide, ScanFilter) -> Unit,
    onSwapSides: () -> Unit,
    onClearSide: (IdCardSide) -> Unit,
    onOutputFileNameChange: (String) -> Unit,
    onSetPreviewOpen: (Boolean) -> Unit,
    onSaveAsA4Pdf: () -> Unit,
    onCancelExport: () -> Unit,
    onOpenSavedInViewer: () -> Unit,
    onMailSaved: () -> Unit,
    onShareSaved: () -> Unit,
    onRenameSaved: (File, String, (Boolean, File?) -> Unit) -> Unit,
    onDismissSavedResult: () -> Unit,
    loadUncroppedBitmap: suspend (ScannedPageItem) -> Bitmap?,
    loadProcessedSideBitmap: suspend (ScannedPageItem) -> Bitmap?,
    detectQuad: suspend (ScannedPageItem) -> ScanQuad?,
    renderCombinedA4Preview: suspend () -> Bitmap?,
) {
    val extended = LocalSmartDocColors.current
    var showRenameDialog by remember { mutableStateOf(false) }

    BackHandler(onBack = {
        when {
            uiState.activeCropSide != null -> onCloseCrop()
            uiState.activeCameraSide != null -> onCloseCamera()
            uiState.isPreviewOpen -> onSetPreviewOpen(false)
            else -> onBack()
        }
    })

    // Camera capture overlay when scanning Front or Back
    val cameraSide = uiState.activeCameraSide
    if (cameraSide != null) {
        IdCardCameraCaptureOverlay(
            side = cameraSide,
            hasPermission = uiState.hasCameraPermission,
            permissionRequestedOnce = uiState.permissionRequestedOnce,
            isTorchEnabled = uiState.isTorchEnabled,
            isCapturing = uiState.isCapturing,
            cameraErrorMessage = uiState.cameraErrorMessage,
            onSyncPermission = onSyncCameraPermission,
            onPermissionResult = onPermissionResult,
            onToggleTorch = onToggleTorch,
            onCameraUnavailable = onCameraUnavailable,
            onPrepareCaptureFile = onPrepareCaptureFile,
            onCaptureStarted = onCaptureStarted,
            onPhotoCaptured = onPhotoCaptured,
            onCaptureFailed = onCaptureFailed,
            onPickGalleryInstead = {
                onCloseCamera()
                onPickFromGallery(cameraSide)
            },
            onClose = onCloseCamera,
        )
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("id_card_screen"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .background(extended.headerGradientBrush),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Stage3cToolTopBar(
                title = stringResource(R.string.home_tool_id_card),
                backTestTag = "id_card_back_button",
                onBack = onBack,
            )

            Column(
                modifier = Modifier
                    .widthIn(max = 580.dp)
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Short privacy note: "Stored only on this device."
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("id_card_privacy_note"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.id_card_privacy_note),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                // FRONT card
                IdCardSideSlotCard(
                    side = IdCardSide.FRONT,
                    title = stringResource(R.string.id_card_front_label),
                    item = uiState.frontItem,
                    onScanClick = { onOpenCamera(IdCardSide.FRONT) },
                    onGalleryClick = { onPickFromGallery(IdCardSide.FRONT) },
                    onCropClick = { onOpenCrop(IdCardSide.FRONT) },
                    onRotateClick = { onRotateSide(IdCardSide.FRONT) },
                    onFilterSelect = { onSetSideFilter(IdCardSide.FRONT, it) },
                    onClearClick = { onClearSide(IdCardSide.FRONT) },
                    loadProcessedBitmap = loadProcessedSideBitmap,
                )

                // Quick Swap Front/Back button if either is captured
                if (uiState.frontItem != null || uiState.backItem != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        OutlinedButton(
                            onClick = onSwapSides,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.testTag("id_card_swap_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SwapVert,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.id_card_swap_sides))
                        }
                    }
                }

                // BACK card
                IdCardSideSlotCard(
                    side = IdCardSide.BACK,
                    title = stringResource(R.string.id_card_back_label),
                    item = uiState.backItem,
                    onScanClick = { onOpenCamera(IdCardSide.BACK) },
                    onGalleryClick = { onPickFromGallery(IdCardSide.BACK) },
                    onCropClick = { onOpenCrop(IdCardSide.BACK) },
                    onRotateClick = { onRotateSide(IdCardSide.BACK) },
                    onFilterSelect = { onSetSideFilter(IdCardSide.BACK, it) },
                    onClearClick = { onClearSide(IdCardSide.BACK) },
                    loadProcessedBitmap = loadProcessedSideBitmap,
                )

                // Combined A4 Layout Preview + Output Filename
                if (uiState.frontItem != null || uiState.backItem != null) {
                    val a4Preview by produceState<Bitmap?>(initialValue = null, uiState.layoutSignature) {
                        value = renderCombinedA4Preview()
                    }
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, extended.cardBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.id_card_a4_preview_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                OutlinedButton(
                                    onClick = { onSetPreviewOpen(true) },
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Visibility,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.id_card_full_preview))
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(210.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                contentAlignment = Alignment.Center,
                            ) {
                                val bmp = a4Preview
                                if (bmp != null && !bmp.isRecycled) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = stringResource(R.string.id_card_a4_preview_title),
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(8.dp),
                                    )
                                } else {
                                    CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = uiState.outputFileName,
                                onValueChange = onOutputFileNameChange,
                                singleLine = true,
                                label = { Text(stringResource(R.string.editor_output_filename_label)) },
                                suffix = { Text(".pdf") },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("id_card_filename_input"),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
            }

            // Bottom Save as A4 PDF CTA
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Button(
                        onClick = onSaveAsA4Pdf,
                        enabled = uiState.canSavePdf,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .widthIn(max = 560.dp)
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .testTag("id_card_save_pdf_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PictureAsPdf,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.id_card_save_a4_pdf),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }

    // Reuse existing 4-corner perspective crop dialog!
    uiState.activeCropItem?.let { cropTarget ->
        ScanCornerCropDialog(
            page = cropTarget,
            loadUncroppedBitmap = loadUncroppedBitmap,
            onAutoDetectQuad = detectQuad,
            onApply = onApplyCrop,
            onDismiss = onCloseCrop,
        )
    }

    // Full-screen A4 preview dialog
    if (uiState.isPreviewOpen) {
        val fullBmp by produceState<Bitmap?>(initialValue = null, uiState.layoutSignature) {
            value = renderCombinedA4Preview()
        }
        FullScreenEdgeToEdgeDialog(
            onDismissRequest = { onSetPreviewOpen(false) },
            dismissOnClickOutside = false,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { onSetPreviewOpen(false) }) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.action_close),
                        )
                    }
                    Text(
                        text = stringResource(R.string.id_card_a4_preview_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = fullBmp
                    if (bmp != null && !bmp.isRecycled) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = stringResource(R.string.id_card_a4_preview_title),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .border(1.dp, extended.cardBorder, RoundedCornerShape(8.dp)),
                        )
                    } else {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }

    if (uiState.isProcessingCapture || uiState.isExporting) {
        SmartDocLoadingDialog(
            message = stringResource(
                if (uiState.isExporting) R.string.id_card_building_pdf else R.string.id_card_processing_image,
            ),
            onCancel = if (uiState.isExporting) onCancelExport else null,
        )
    }

    val saved = uiState.savedResult
    if (saved != null) {
        PdfCreatedSuccessScreenDialog(
            displayName = saved.displayName,
            file = saved.savedFile,
            isPdf = true,
            lastModifiedMs = saved.lastModifiedMs,
            subtitleNote = stringResource(R.string.id_card_saved_subtitle),
            canOpen = true,
            canRename = true,
            onOpen = onOpenSavedInViewer,
            onMail = onMailSaved,
            onShare = onShareSaved,
            onRenameClick = { showRenameDialog = true },
            onDismiss = {
                onDismissSavedResult()
                onBack()
            },
        )
    }

    if (showRenameDialog && saved != null) {
        RenameFileDialog(
            currentName = saved.displayName,
            onConfirm = { newBase ->
                showRenameDialog = false
                onRenameSaved(saved.savedFile, newBase) { _, _ -> }
            },
            onDismiss = { showRenameDialog = false },
        )
    }
}

@Composable
private fun IdCardSideSlotCard(
    side: IdCardSide,
    title: String,
    item: ScannedPageItem?,
    onScanClick: () -> Unit,
    onGalleryClick: () -> Unit,
    onCropClick: () -> Unit,
    onRotateClick: () -> Unit,
    onFilterSelect: (ScanFilter) -> Unit,
    onClearClick: () -> Unit,
    loadProcessedBitmap: suspend (ScannedPageItem) -> Bitmap?,
) {
    val extended = LocalSmartDocColors.current
    val tagPrefix = if (side == IdCardSide.FRONT) "id_card_front" else "id_card_back"

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(
            width = if (item != null) 1.5.dp else 1.dp,
            color = if (item != null) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else extended.cardBorder,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${tagPrefix}_card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.Badge,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                if (item != null) {
                    IconButton(
                        onClick = onClearClick,
                        modifier = Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = stringResource(R.string.action_delete),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            if (item == null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onScanClick,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("${tagPrefix}_scan_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CameraAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.id_card_scan_button),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    OutlinedButton(
                        onClick = onGalleryClick,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("${tagPrefix}_gallery_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.id_card_gallery_button))
                    }
                }
            } else {
                val processedBmp by produceState<Bitmap?>(initialValue = null, item.signature) {
                    value = loadProcessedBitmap(item)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.6f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(1.dp, extended.cardBorder, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = processedBmp
                    if (bmp != null && !bmp.isRecycled) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(6.dp),
                        )
                    } else {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }

                // Crop, Rotate, Retake, Gallery row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onCropClick,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 42.dp)
                            .testTag("${tagPrefix}_crop_button"),
                    ) {
                        Icon(Icons.Filled.Crop, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.scan_action_crop), style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = onRotateClick,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 42.dp)
                            .testTag("${tagPrefix}_rotate_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.scan_action_rotate), style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = onScanClick,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 42.dp)
                            .testTag("${tagPrefix}_retake_button"),
                    ) {
                        Icon(Icons.Filled.CameraAlt, contentDescription = stringResource(R.string.scan_action_retake), modifier = Modifier.size(16.dp))
                    }
                }

                // Filters row: Colour, Grayscale, B&W
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        ScanFilter.COLOUR to stringResource(R.string.scan_filter_colour),
                        ScanFilter.GRAYSCALE to stringResource(R.string.scan_filter_grayscale),
                        ScanFilter.BLACK_WHITE to stringResource(R.string.scan_filter_bw),
                    ).forEach { (filter, label) ->
                        val selected = item.filter == filter
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else extended.cardBorder,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onFilterSelect(filter) },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IdCardCameraCaptureOverlay(
    side: IdCardSide,
    hasPermission: Boolean,
    permissionRequestedOnce: Boolean,
    isTorchEnabled: Boolean,
    isCapturing: Boolean,
    cameraErrorMessage: String?,
    onSyncPermission: (Boolean) -> Unit,
    onPermissionResult: (Boolean) -> Unit,
    onToggleTorch: () -> Unit,
    onCameraUnavailable: (String?) -> Unit,
    onPrepareCaptureFile: () -> File?,
    onCaptureStarted: () -> Unit,
    onPhotoCaptured: (File) -> Unit,
    onCaptureFailed: () -> Unit,
    onPickGalleryInstead: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    fun checkPerm(): Boolean = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.CAMERA,
    ) == PackageManager.PERMISSION_GRANTED

    LaunchedEffect(Unit) { onSyncPermission(checkPerm()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) onSyncPermission(checkPerm())
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted -> onPermissionResult(granted) }

    val sideTitle = stringResource(
        if (side == IdCardSide.FRONT) R.string.id_card_scan_front_title else R.string.id_card_scan_back_title,
    )

    if (!hasPermission) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.CameraAlt,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.scan_permission_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.scan_permission_rationale),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
            ) {
                Text(stringResource(R.string.scan_permission_allow), fontWeight = FontWeight.Bold)
            }
            if (permissionRequestedOnce) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null),
                        )
                        runCatching { context.startActivity(intent) }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.scan_permission_open_settings))
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = onPickGalleryInstead,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.id_card_gallery_button))
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = onClose,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        }
        return
    }

    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }

    LaunchedEffect(boundCamera, isTorchEnabled) {
        boundCamera?.cameraControl?.enableTorch(isTorchEnabled)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }
                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener(
                    {
                        try {
                            val cameraProvider = cameraProviderFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.setSurfaceProvider(previewView.surfaceProvider)
                            }
                            val capture = ImageCapture.Builder()
                                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                .build()
                            cameraProvider.unbindAll()
                            val camera = cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                capture,
                            )
                            imageCapture = capture
                            boundCamera = camera
                        } catch (e: Exception) {
                            onCameraUnavailable(e.localizedMessage)
                        }
                    },
                    ContextCompat.getMainExecutor(ctx),
                )
                previewView
            },
            modifier = Modifier.fillMaxSize(),
        )

        // ID Card Aspect-Ratio Framing Guide Overlay
        Canvas(modifier = Modifier.fillMaxSize()) {
            val frameW = size.width * 0.86f
            val frameH = frameW / 1.586f
            val left = (size.width - frameW) / 2f
            val top = (size.height - frameH) / 2f
            drawRoundRect(
                color = SmartGreen,
                topLeft = Offset(left, top),
                size = Size(frameW, frameH),
                cornerRadius = CornerRadius(24f, 24f),
                style = Stroke(width = 5f),
            )
        }

        // Top controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                    tint = Color.White,
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.65f),
            ) {
                Text(
                    text = sideTitle,
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
            IconButton(
                onClick = onToggleTorch,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
            ) {
                Icon(
                    imageVector = if (isTorchEnabled) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                    contentDescription = stringResource(R.string.scan_action_torch),
                    tint = if (isTorchEnabled) SmartGreen else Color.White,
                )
            }
        }

        if (cameraErrorMessage != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.scan_camera_unavailable_title),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Button(onClick = onPickGalleryInstead) {
                        Text(stringResource(R.string.id_card_gallery_button))
                    }
                }
            }
        }

        // Bottom shutter bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
                .align(Alignment.BottomCenter),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.id_card_camera_hint),
                color = Color.White,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            )
            Surface(
                shape = CircleShape,
                color = Color.White,
                border = BorderStroke(4.dp, SmartGreen),
                modifier = Modifier
                    .size(74.dp)
                    .clip(CircleShape)
                    .clickable(enabled = !isCapturing && imageCapture != null) {
                        val capture = imageCapture ?: return@clickable
                        val outFile = onPrepareCaptureFile() ?: return@clickable
                        onCaptureStarted()
                        val opts = ImageCapture.OutputFileOptions.Builder(outFile).build()
                        capture.takePicture(
                            opts,
                            ContextCompat.getMainExecutor(context),
                            object : ImageCapture.OnImageSavedCallback {
                                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                    onPhotoCaptured(outFile)
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    outFile.delete()
                                    onCaptureFailed()
                                }
                            },
                        )
                    }
                    .testTag("id_card_shutter_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isCapturing) {
                        CircularProgressIndicator(
                            color = SmartGreen,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(28.dp),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(SmartGreen),
                        )
                    }
                }
            }
        }
    }
}
