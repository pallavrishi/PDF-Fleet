package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.core.SafeFileShareHelper
import com.example.scanner.GeneratedScanPdfArtifact
import com.example.scanner.ScanProgress
import com.example.scanner.ScanSaveFormat
import com.example.scanner.ScanSaveResult
import com.example.ui.components.FullScreenEdgeToEdgeDialog
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun ScanProcessingDialog(
    progress: ScanProgress,
    onCancel: () -> Unit,
) {
    val safeTotal = max(1, progress.totalPages)
    com.example.ui.components.SmartDocLoadingDialog(
        message = stringResource(
            R.string.gallery_building_progress,
            progress.currentPage.coerceAtLeast(1),
            safeTotal,
        ),
        onCancel = onCancel,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanPdfPreviewDialog(
    artifact: GeneratedScanPdfArtifact,
    renderPreviewPage: suspend (Int, Int) -> Bitmap?,
    onSaveClick: () -> Unit,
    onShareClick: () -> Unit,
    onDismiss: () -> Unit,
) {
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
                                modifier = Modifier.testTag("scan_preview_back_button"),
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
                                    text = stringResource(R.string.gallery_preview_title),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = stringResource(
                                        R.string.gallery_preview_meta,
                                        artifact.pageCount,
                                        SafeFileShareHelper.formatFileSize(artifact.fileSizeBytes),
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = onShareClick,
                                modifier = Modifier.testTag("scan_preview_share_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = stringResource(R.string.gallery_share_pdf),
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
                    Column(modifier = Modifier.navigationBarsPadding()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            OutlinedButton(
                                onClick = onShareClick,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 50.dp)
                                    .testTag("scan_preview_bottom_share"),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.gallery_share_pdf),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Button(
                                onClick = onSaveClick,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 50.dp)
                                    .testTag("scan_preview_bottom_save"),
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
                                )
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter,
            ) {
                val density = LocalDensity.current
                val targetWidthPx = with(density) {
                    minOf(maxWidth, 640.dp).toPx().roundToInt().coerceIn(480, 1400)
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 680.dp)
                        .testTag("scan_preview_pages_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    items(count = artifact.pageCount, key = { it }) { pageIndex ->
                        val bitmap by produceState<Bitmap?>(
                            initialValue = null,
                            artifact.signature,
                            pageIndex,
                        ) {
                            value = renderPreviewPage(pageIndex, targetWidthPx)
                        }
                        val aspect = bitmap?.let {
                            if (it.height > 0) it.width.toFloat() / it.height.toFloat() else 0.707f
                        } ?: 0.707f

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(aspect.coerceIn(0.45f, 1.8f)),
                                shape = RoundedCornerShape(8.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                shadowElevation = 2.dp,
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    val bmp = bitmap
                                    if (bmp != null && !bmp.isRecycled) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = stringResource(
                                                R.string.viewer_page_number_label,
                                                pageIndex + 1,
                                            ),
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        CircularProgressIndicator(
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(28.dp),
                                        )
                                    }
                                }
                            }
                            Text(
                                text = stringResource(
                                    R.string.viewer_page_indicator,
                                    pageIndex + 1,
                                    artifact.pageCount,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ScanSaveOptionsSheet(
    pageCount: Int,
    selectedFormat: ScanSaveFormat,
    fileName: String,
    onSelectFormat: (ScanSaveFormat) -> Unit,
    onFileNameChange: (String) -> Unit,
    onSaveToMyDocuments: () -> Unit,
    onSaveToDeviceSaf: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
) {
    val allowSaf = selectedFormat == ScanSaveFormat.PDF || pageCount == 1
    com.example.ui.components.SaveAsDialog(
        fileName = fileName,
        isPdfSelected = selectedFormat == ScanSaveFormat.PDF,
        allowJpgChoice = true,
        onFileNameChange = onFileNameChange,
        onSelectPdf = { onSelectFormat(ScanSaveFormat.PDF) },
        onSelectJpg = { onSelectFormat(ScanSaveFormat.JPEG) },
        onSave = onSaveToMyDocuments,
        onSaveToDeviceSaf = if (allowSaf) onSaveToDeviceSaf else null,
        onDismiss = onDismiss,
    )
}

@Composable
fun ScanSavedResultDialog(
    result: ScanSaveResult,
    onOpenInViewer: () -> Unit,
    onExtractTextOcr: () -> Unit,
    onMail: () -> Unit,
    onShare: () -> Unit,
    onRenameSaved: ((String) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    var showRename by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var displayedName by androidx.compose.runtime.remember(result.displayName) {
        androidx.compose.runtime.mutableStateOf(result.displayName)
    }
    val primaryFile = result.shareFiles.firstOrNull()
    val isPdf = result.format == ScanSaveFormat.PDF

    PdfCreatedSuccessScreenDialog(
        displayName = displayedName,
        file = primaryFile,
        isPdf = isPdf,
        canOpen = isPdf && result.viewerUri != null,
        canRename = onRenameSaved != null && primaryFile != null && primaryFile.exists() && result.fileCount == 1,
        onOpen = onOpenInViewer,
        onMail = onMail,
        onShare = onShare,
        onRenameClick = if (onRenameSaved != null && primaryFile != null && result.fileCount == 1) {
            { showRename = true }
        } else {
            null
        },
        onExtractTextOcr = onExtractTextOcr,
        onDismiss = onDismiss,
    )

    if (showRename && onRenameSaved != null) {
        com.example.ui.components.RenameFileDialog(
            currentName = displayedName,
            onConfirm = { newBase ->
                showRename = false
                val ext = if (isPdf) ".pdf" else ".jpg"
                displayedName = if (newBase.endsWith(ext, ignoreCase = true)) newBase else "$newBase$ext"
                onRenameSaved(newBase)
            },
            onDismiss = { showRename = false },
        )
    }
}
