package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.SafeFileShareHelper
import com.example.manage.ManageProgress
import com.example.manage.ManageSavedResult
import com.example.ui.MyDocumentFileItem
import com.example.ui.components.DocumentThumbnailBox
import com.example.ui.components.RenameFileDialog
import com.example.ui.components.SmartDocLoadingDialog
import com.example.ui.theme.LocalSmartDocColors
import java.io.File
import kotlin.math.max

@Composable
fun ManageEmptyPickCard(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    body: String,
    isImporting: Boolean,
    onPickFromDevice: () -> Unit,
    onPickFromMyDocs: (() -> Unit)?,
    testTagPrefix: String,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .padding(20.dp)
            .widthIn(max = 460.dp)
            .fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        border = BorderStroke(1.dp, LocalSmartDocColors.current.cardBorder),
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
                    .background(iconTint),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(34.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Button(
                onClick = onPickFromDevice,
                enabled = !isImporting,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
                    .testTag("${testTagPrefix}_pick_device_button"),
            ) {
                if (isImporting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = Color.White,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.UploadFile,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.manage_pick_from_device),
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            if (onPickFromMyDocs != null) {
                OutlinedButton(
                    onClick = onPickFromMyDocs,
                    enabled = !isImporting,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, LocalSmartDocColors.current.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("${testTagPrefix}_pick_files_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.FolderOpen,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.manage_pick_from_my_docs),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickFromMyDocsPdfSheet(
    myDocuments: List<MyDocumentFileItem>,
    onlyLocked: Boolean? = null,
    onSelectPdf: (MyDocumentFileItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val pdfs = remember(myDocuments, onlyLocked) {
        myDocuments.filter { doc ->
            doc.isPdf && when (onlyLocked) {
                true -> doc.isLocked
                false -> !doc.isLocked
                null -> true
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .testTag("pick_my_docs_sheet"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.manage_my_docs_sheet_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )

            if (pdfs.isEmpty()) {
                Text(
                    text = stringResource(R.string.manage_no_my_docs_pdfs),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 20.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(items = pdfs, key = { it.file.absolutePath }) { doc ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onDismiss()
                                    onSelectPdf(doc)
                                }
                                .testTag("pick_my_doc_item_${doc.displayName}"),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, LocalSmartDocColors.current.cardBorder),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                DocumentThumbnailBox(
                                    file = doc.file,
                                    isPdf = true,
                                    isLocked = doc.isLocked,
                                    modifier = Modifier.size(width = 40.dp, height = 52.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = doc.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = SafeFileShareHelper.formatFileSize(doc.sizeBytes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (doc.isLocked) {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = stringResource(R.string.locked_pdf_badge),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
fun ManageProgressDialog(
    progress: ManageProgress,
    onCancel: (() -> Unit)?,
) {
    val safeTotal = max(1, progress.totalSteps)
    SmartDocLoadingDialog(
        message = stringResource(
            R.string.manage_processing_progress,
            progress.currentStep.coerceAtLeast(1),
            safeTotal,
        ),
        onCancel = onCancel,
    )
}

@Composable
fun ManageSavedSuccessDialog(
    result: ManageSavedResult,
    onOpenInViewer: () -> Unit,
    onMailPdf: () -> Unit,
    onSharePdf: () -> Unit,
    onRenamePdf: ((File, String, (Boolean, File?) -> Unit) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    var showRename by remember { mutableStateOf(false) }
    var displayedName by remember(result.displayName) { mutableStateOf(result.displayName) }
    var currentFile by remember(result.shareFile) { mutableStateOf(result.shareFile) }

    val multiNote = if (result.createdCount > 1) {
        stringResource(R.string.split_multi_created_note, result.createdCount)
    } else {
        null
    }

    PdfCreatedSuccessScreenDialog(
        displayName = displayedName,
        file = currentFile,
        isPdf = true,
        lastModifiedMs = currentFile.lastModified(),
        isLocked = result.isLocked,
        subtitleNote = multiNote,
        canOpen = true,
        canRename = onRenamePdf != null && currentFile.exists(),
        onOpen = onOpenInViewer,
        onMail = onMailPdf,
        onShare = onSharePdf,
        onRenameClick = if (onRenamePdf != null) {
            { showRename = true }
        } else {
            null
        },
        onDismiss = onDismiss,
    )

    if (showRename && onRenamePdf != null) {
        RenameFileDialog(
            currentName = displayedName,
            onConfirm = { newBase ->
                showRename = false
                onRenamePdf(currentFile, newBase) { ok, renamed ->
                    if (ok && renamed != null) {
                        displayedName = renamed.name
                        currentFile = renamed
                    }
                }
            },
            onDismiss = { showRename = false },
        )
    }
}
