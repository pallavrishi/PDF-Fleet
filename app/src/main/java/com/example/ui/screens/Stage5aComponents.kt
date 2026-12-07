package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.stage5a.Stage5aProgress
import com.example.stage5a.Stage5aSavedResult
import com.example.ui.MyDocumentFileItem
import com.example.ui.components.RenameFileDialog
import com.example.ui.components.SmartDocLoadingDialog
import com.example.ui.theme.LocalSmartDocColors
import java.io.File
import kotlin.math.max

@Composable
fun Stage5aProgressDialog(
    progress: Stage5aProgress,
    customMessage: String? = null,
    onCancel: (() -> Unit)?,
) {
    val safeTotal = max(1, progress.totalSteps)
    val safeCurrent = progress.currentStep.coerceIn(1, safeTotal)
    val msg = customMessage ?: stringResource(R.string.manage_processing_progress, safeCurrent, safeTotal)
    SmartDocLoadingDialog(
        message = msg,
        onCancel = onCancel,
    )
}

@Composable
fun Stage5aSavedSuccessDialog(
    result: Stage5aSavedResult,
    onOpen: () -> Unit,
    onMail: () -> Unit,
    onShare: () -> Unit,
    onRenameFile: (File, String, (Boolean, File?) -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    var showRename by remember { mutableStateOf(false) }
    var displayedName by remember(result.displayName) { mutableStateOf(result.displayName) }
    var currentFile by remember(result.savedFile) { mutableStateOf(result.savedFile) }

    PdfCreatedSuccessScreenDialog(
        displayName = displayedName,
        file = currentFile,
        isPdf = true,
        lastModifiedMs = currentFile.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis(),
        subtitleNote = result.subtitleNote,
        canOpen = true,
        canRename = true,
        onOpen = onOpen,
        onMail = onMail,
        onShare = onShare,
        onRenameClick = { showRename = true },
        onDismiss = onDismiss,
    )

    if (showRename) {
        RenameFileDialog(
            currentName = displayedName,
            onConfirm = { newBase ->
                showRename = false
                onRenameFile(currentFile, newBase) { ok, renamed ->
                    if (ok && renamed != null) {
                        currentFile = renamed
                        displayedName = renamed.name
                    }
                }
            },
            onDismiss = { showRename = false },
        )
    }
}

@Composable
fun Stage5aOutputNameCard(
    fileName: String,
    onFileNameChange: (String) -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val extended = LocalSmartDocColors.current
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, extended.cardBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.stage5a_output_name_label),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            OutlinedTextField(
                value = fileName,
                onValueChange = onFileNameChange,
                singleLine = true,
                suffix = {
                    Text(
                        text = ".pdf",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(testTag),
            )
            Text(
                text = stringResource(R.string.stage5a_never_overwrites_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun Stage5aNoticeBanner(
    title: String,
    body: String,
    isWarning: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val extended = LocalSmartDocColors.current
    val warningColor = MaterialTheme.colorScheme.tertiary
    val accentColor: Color = if (isWarning) warningColor else MaterialTheme.colorScheme.primary
    val bgColor: Color = if (isWarning) {
        warningColor.copy(alpha = if (extended.isDark) 0.16f else 0.11f)
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = if (isWarning) Icons.Filled.Warning else Icons.Filled.Info,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun MyDocumentsPickerSheet(
    documents: List<MyDocumentFileItem>,
    onSelectFile: (File) -> Unit,
    onDismiss: () -> Unit,
) {
    PickFromMyDocsPdfSheet(
        myDocuments = documents,
        onlyLocked = false,
        onSelectPdf = { doc -> onSelectFile(doc.file) },
        onDismiss = onDismiss,
    )
}
