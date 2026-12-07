package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.SafeFileShareHelper
import com.example.manage.ManagePdfSource
import com.example.tools.OfficeConversionTarget
import com.example.tools.Stage3cProgress
import com.example.tools.Stage3cSavedResult
import com.example.ui.components.RenameFileDialog
import com.example.ui.components.SmartDocLoadingDialog
import com.example.ui.theme.LocalSmartDocColors
import java.io.File
import kotlin.math.max

@Composable
fun Stage3cToolTopBar(
    title: String,
    backTestTag: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 720.dp)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .testTag(backTestTag),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.viewer_back_desc),
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp, end = 12.dp),
        )
    }
}

@Composable
fun Stage3cSourceCard(
    source: ManagePdfSource,
    accentColor: Color,
    onPickFromDevice: () -> Unit,
    onPickFromMyDocs: () -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier,
) {
    val extended = LocalSmartDocColors.current
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        border = BorderStroke(1.dp, extended.cardBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.PictureAsPdf,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = source.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(
                            R.string.manage_pages_count_format,
                            source.pageCount,
                            SafeFileShareHelper.formatFileSize(source.sizeBytes),
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onPickFromDevice,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, extended.cardBorder),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 44.dp)
                        .testTag("${testTagPrefix}_change_device_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.UploadFile,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.manage_change_pdf),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    onClick = onPickFromMyDocs,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, extended.cardBorder),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 44.dp)
                        .testTag("${testTagPrefix}_change_files_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.manage_pick_from_my_docs),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun Stage3cProgressDialog(
    progress: Stage3cProgress,
    onCancel: (() -> Unit)?,
) {
    val safeTotal = max(1, progress.totalSteps)
    val safeCurrent = progress.currentStep.coerceIn(1, safeTotal)
    val msg = if (progress.isOcrPhase) {
        stringResource(R.string.stage3c_ocr_progress, safeCurrent, safeTotal)
    } else {
        stringResource(R.string.manage_processing_progress, safeCurrent, safeTotal)
    }
    SmartDocLoadingDialog(
        message = msg,
        onCancel = onCancel,
    )
}

@Composable
fun Stage3cSavedSuccessDialog(
    result: Stage3cSavedResult,
    isLongImage: Boolean = false,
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
        result.isOffice && result.officeTarget == OfficeConversionTarget.WORD_DOCX ->
            stringResource(R.string.success_docx_created_title)
        result.isOffice && result.officeTarget == OfficeConversionTarget.EXCEL_XLSX ->
            stringResource(R.string.success_xlsx_created_title)
        result.isOffice && result.officeTarget == OfficeConversionTarget.PPT_PPTX ->
            stringResource(R.string.success_pptx_created_title)
        result.isPdf -> stringResource(R.string.success_pdf_created_title)
        isLongImage -> stringResource(R.string.success_long_image_created_title)
        result.isImage && result.createdCount > 1 ->
            stringResource(R.string.success_images_created_title)
        result.isImage && result.mimeType == "image/png" ->
            stringResource(R.string.success_png_created_title)
        else -> stringResource(R.string.success_jpeg_created_title)
    }

    PdfCreatedSuccessScreenDialog(
        displayName = displayedName,
        file = currentFile,
        isPdf = result.isPdf,
        isTxt = false,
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
