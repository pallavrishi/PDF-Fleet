package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.convert.ConvertProgress
import com.example.convert.ConvertSavedResult
import com.example.core.SafeFileShareHelper
import com.example.ui.MyDocumentFileItem
import com.example.ui.components.DocumentThumbnailBox
import com.example.ui.components.RenameFileDialog
import com.example.ui.components.SmartDocLoadingDialog
import com.example.ui.theme.LocalSmartDocColors
import java.io.File
import kotlin.math.max

@Composable
fun ConvertProgressDialog(
    progress: ConvertProgress,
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
fun ConvertSavedSuccessDialog(
    result: ConvertSavedResult,
    onOpen: () -> Unit,
    onMail: () -> Unit,
    onShare: () -> Unit,
    onRenameFile: ((File, String, (Boolean, File?) -> Unit) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    var showRename by remember { mutableStateOf(false) }
    var displayedName by remember(result.displayName) { mutableStateOf(result.displayName) }
    var currentFile by remember(result.primaryFile) { mutableStateOf(result.primaryFile) }

    val customTitle = when {
        result.isPdf -> stringResource(R.string.success_pdf_created_title)
        result.isTxt -> stringResource(R.string.success_txt_created_title)
        result.isImage && result.createdCount > 1 -> stringResource(R.string.success_images_created_title)
        result.isImage && result.mimeType == "image/png" -> stringResource(R.string.success_png_created_title)
        else -> stringResource(R.string.success_jpeg_created_title)
    }

    PdfCreatedSuccessScreenDialog(
        displayName = displayedName,
        file = currentFile,
        isPdf = result.isPdf,
        isTxt = result.isTxt,
        lastModifiedMs = currentFile?.lastModified() ?: System.currentTimeMillis(),
        customTitle = customTitle,
        subtitleNote = result.subtitleNote,
        canOpen = true,
        canRename = onRenameFile != null && currentFile?.exists() == true && result.createdCount == 1,
        onOpen = onOpen,
        onMail = onMail,
        onShare = onShare,
        onRenameClick = if (onRenameFile != null && result.createdCount == 1) {
            { showRename = true }
        } else {
            null
        },
        onDismiss = onDismiss,
    )

    val fileToRename = currentFile
    if (showRename && onRenameFile != null && fileToRename != null) {
        RenameFileDialog(
            currentName = displayedName,
            onConfirm = { newBase ->
                showRename = false
                onRenameFile(fileToRename, newBase) { ok, renamed ->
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickFromMyDocsTxtSheet(
    myDocuments: List<MyDocumentFileItem>,
    onSelectTxt: (MyDocumentFileItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val txtFiles = remember(myDocuments) {
        myDocuments.filter { it.isTxt }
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
                .testTag("pick_my_docs_txt_sheet"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.text_to_pdf_my_docs_txt_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )

            if (txtFiles.isEmpty()) {
                Text(
                    text = stringResource(R.string.text_to_pdf_no_my_docs_txt),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 20.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(items = txtFiles, key = { it.file.absolutePath }) { doc ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onDismiss()
                                    onSelectTxt(doc)
                                }
                                .testTag("pick_my_doc_txt_${doc.displayName}"),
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
                                    isPdf = false,
                                    isTxt = true,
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
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
