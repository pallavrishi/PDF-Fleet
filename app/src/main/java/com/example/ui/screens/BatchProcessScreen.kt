package com.example.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.BrandingWatermark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.convert.CompressionLevel
import com.example.core.SafeFileShareHelper
import com.example.stage5b.BatchActionConfig
import com.example.stage5b.BatchActionType
import com.example.stage5b.BatchItemResult
import com.example.stage5b.BatchProcessUiState
import com.example.stage5b.BatchRotateAngle
import com.example.stage5b.Stage5bFailureReason
import com.example.stage5b.Stage5bSavedResult
import com.example.tools.PageNumberPosition
import com.example.ui.MyDocumentFileItem
import com.example.ui.components.RenameFileDialog
import com.example.ui.components.SmartDocLoadingDialog
import com.example.ui.theme.LocalSmartDocColors
import java.io.File

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun BatchProcessScreen(
    uiState: BatchProcessUiState,
    myDocuments: List<MyDocumentFileItem>,
    onBack: () -> Unit,
    onAddFromDevice: () -> Unit,
    onAddLocalFiles: (List<File>) -> Unit,
    onRemoveFile: (String) -> Unit,
    onClearFiles: () -> Unit,
    onUpdateConfig: ((BatchActionConfig) -> BatchActionConfig) -> Unit,
    onRunBatch: () -> Unit,
    onCancelBatch: () -> Unit,
    onOpenResultFile: (BatchItemResult) -> Unit,
    onOpenPrimarySaved: () -> Unit,
    onMailSaved: () -> Unit,
    onShareSaved: () -> Unit,
    onRenameSaved: (File, String, (Boolean, File?) -> Unit) -> Unit,
    onDismissSaved: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    var showMultiMyDocsSheet by remember { mutableStateOf(false) }

    val unlockedLocalPdfs = remember(myDocuments) {
        myDocuments.filter { it.isPdf && !it.isLocked }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .testTag("batch_process_screen"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("batch_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.viewer_back_desc),
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            Text(
                text = stringResource(R.string.batch_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 4.dp),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.batch_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Step 1: Select PDF Files
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, extended.cardBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.batch_step_files, uiState.selectedFiles.size),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        if (uiState.selectedFiles.isNotEmpty()) {
                            TextButton(
                                onClick = onClearFiles,
                                modifier = Modifier.testTag("batch_clear_files_button"),
                            ) {
                                Text(
                                    text = stringResource(R.string.batch_clear_all),
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { showMultiMyDocsSheet = true },
                            enabled = !uiState.isImporting && unlockedLocalPdfs.isNotEmpty(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = Color.White,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("batch_add_my_docs_button"),
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.batch_add_from_my_docs),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = onAddFromDevice,
                            enabled = !uiState.isImporting,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("batch_add_device_button"),
                        ) {
                            Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.batch_add_from_device),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (uiState.isImporting) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = stringResource(R.string.dialog_loading_label),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }

                    if (uiState.selectedFiles.isEmpty()) {
                        Text(
                            text = stringResource(R.string.batch_no_files_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        uiState.selectedFiles.forEach { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PictureAsPdf,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.source.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${item.source.pageCount}p • ${SafeFileShareHelper.formatFileSize(item.source.sizeBytes)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveFile(item.source.id) },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.batch_remove_file_desc),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Step 2: Choose One Action
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, extended.cardBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.batch_step_action),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val actions = listOf(
                            Triple(BatchActionType.COMPRESS, R.string.batch_action_compress, Icons.Filled.Compress),
                            Triple(BatchActionType.ROTATE, R.string.batch_action_rotate, Icons.AutoMirrored.Filled.RotateRight),
                            Triple(BatchActionType.WATERMARK, R.string.batch_action_watermark, Icons.Filled.BrandingWatermark),
                            Triple(BatchActionType.PAGE_NUMBERS, R.string.batch_action_page_numbers, Icons.Filled.FormatListNumbered),
                            Triple(BatchActionType.LOCK, R.string.batch_action_lock, Icons.Filled.Lock),
                        )
                        actions.forEach { (action, labelRes, icon) ->
                            val selected = uiState.config.action == action
                            FilterChip(
                                selected = selected,
                                onClick = { onUpdateConfig { it.copy(action = action) } },
                                leadingIcon = {
                                    Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text(stringResource(labelRes)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                                ),
                                modifier = Modifier.testTag("batch_action_${action.name.lowercase()}"),
                            )
                        }
                    }
                }
            }

            // Step 3: Action-Specific Options
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, extended.cardBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.batch_step_options),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    when (uiState.config.action) {
                        BatchActionType.COMPRESS -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(
                                    CompressionLevel.HIGH to R.string.compress_level_high,
                                    CompressionLevel.BALANCED to R.string.compress_level_balanced,
                                    CompressionLevel.LOW to R.string.compress_level_low,
                                ).forEach { (level, labelRes) ->
                                    FilterChip(
                                        selected = uiState.config.compressionLevel == level,
                                        onClick = { onUpdateConfig { it.copy(compressionLevel = level) } },
                                        label = { Text(stringResource(labelRes)) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                                        ),
                                    )
                                }
                            }
                        }

                        BatchActionType.ROTATE -> {
                            Text(
                                text = stringResource(R.string.batch_rotate_angle_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(
                                    BatchRotateAngle.CW_90 to R.string.batch_rotate_90,
                                    BatchRotateAngle.DEG_180 to R.string.batch_rotate_180,
                                    BatchRotateAngle.CCW_90 to R.string.batch_rotate_270,
                                ).forEach { (angle, labelRes) ->
                                    FilterChip(
                                        selected = uiState.config.rotateAngle == angle,
                                        onClick = { onUpdateConfig { it.copy(rotateAngle = angle) } },
                                        label = { Text(stringResource(labelRes)) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                                        ),
                                    )
                                }
                            }
                        }

                        BatchActionType.WATERMARK -> {
                            OutlinedTextField(
                                value = uiState.config.watermarkText,
                                onValueChange = { txt -> onUpdateConfig { it.copy(watermarkText = txt) } },
                                label = { Text(stringResource(R.string.batch_watermark_text_label)) },
                                placeholder = { Text(stringResource(R.string.batch_watermark_text_hint)) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("batch_watermark_text_input"),
                            )
                        }

                        BatchActionType.PAGE_NUMBERS -> {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                listOf(
                                    PageNumberPosition.BOTTOM_CENTER to R.string.page_numbers_pos_bc,
                                    PageNumberPosition.BOTTOM_RIGHT to R.string.page_numbers_pos_br,
                                    PageNumberPosition.TOP_CENTER to R.string.page_numbers_pos_tc,
                                    PageNumberPosition.TOP_RIGHT to R.string.page_numbers_pos_tr,
                                ).forEach { (pos, labelRes) ->
                                    FilterChip(
                                        selected = uiState.config.pageNumberPosition == pos,
                                        onClick = { onUpdateConfig { it.copy(pageNumberPosition = pos) } },
                                        label = { Text(stringResource(labelRes)) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                                        ),
                                    )
                                }
                            }
                        }

                        BatchActionType.LOCK -> {
                            OutlinedTextField(
                                value = uiState.config.lockPassword,
                                onValueChange = { pwd -> onUpdateConfig { it.copy(lockPassword = pwd) } },
                                label = { Text(stringResource(R.string.batch_lock_password_label)) },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("batch_lock_password_input"),
                            )
                            OutlinedTextField(
                                value = uiState.config.lockConfirmPassword,
                                onValueChange = { pwd -> onUpdateConfig { it.copy(lockConfirmPassword = pwd) } },
                                label = { Text(stringResource(R.string.batch_lock_confirm_label)) },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("batch_lock_confirm_input"),
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.stage5a_never_overwrites_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Primary Run Button
            Button(
                onClick = onRunBatch,
                enabled = uiState.selectedFiles.isNotEmpty() && !uiState.isProcessing,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
                    .testTag("batch_run_button"),
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.batch_run_action, uiState.selectedFiles.size),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }

            // Result Summary (Done / Failed per file)
            val summary = uiState.summary
            if (summary != null) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("batch_summary_card"),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.batch_summary_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = stringResource(R.string.batch_summary_counts, summary.doneCount, summary.failedCount),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        HorizontalDivider(color = extended.cardBorder)

                        summary.items.forEach { res ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = if (res.success) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (res.success) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = res.outputFile?.name ?: res.sourceName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = if (res.success) {
                                            "${stringResource(R.string.batch_status_done)} • ${SafeFileShareHelper.formatFileSize(res.outputSizeBytes)}"
                                        } else {
                                            "${stringResource(R.string.batch_status_failed)}: ${stringResource(batchFailureRes(res.failureReason))}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (res.success) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                                    )
                                }
                                if (res.success && res.outputUri != null) {
                                    TextButton(onClick = { onOpenResultFile(res) }) {
                                        Text(
                                            text = stringResource(R.string.batch_open_file_action),
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }

                        if (summary.doneCount > 0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = onShareSaved,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = Color.White,
                                    ),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.batch_share_all_done, summary.doneCount),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                OutlinedButton(
                                    onClick = onMailSaved,
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(stringResource(R.string.success_action_mail))
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
        }
    }

    // Overall Progress Dialog
    val progress = uiState.progress
    if (uiState.isProcessing && progress != null) {
        SmartDocLoadingDialog(
            message = stringResource(
                R.string.batch_progress_format,
                progress.currentStep,
                maxOf(1, progress.totalSteps),
                progress.detailLabel,
            ),
            onCancel = onCancelBatch,
        )
    }

    // Existing "File Created Successfully" screen
    val saved = uiState.savedResult
    if (saved != null) {
        Stage5bSavedSuccessDialog(
            result = saved,
            onOpen = onOpenPrimarySaved,
            onMail = onMailSaved,
            onShare = onShareSaved,
            onRenameFile = onRenameSaved,
            onDismiss = onDismissSaved,
        )
    }

    // Multi-Select My Documents Sheet
    if (showMultiMyDocsSheet) {
        BatchMyDocumentsMultiSelectSheet(
            documents = unlockedLocalPdfs,
            alreadySelectedPaths = uiState.selectedFiles.map { it.source.file.absolutePath }.toSet(),
            onConfirm = { picked ->
                showMultiMyDocsSheet = false
                onAddLocalFiles(picked)
            },
            onDismiss = { showMultiMyDocsSheet = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BatchMyDocumentsMultiSelectSheet(
    documents: List<MyDocumentFileItem>,
    alreadySelectedPaths: Set<String>,
    onConfirm: (List<File>) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var checkedPaths by remember { mutableStateOf(emptySet<String>()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.batch_pick_my_docs_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp),
                contentPadding = PaddingValues(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(documents, key = { it.file.absolutePath }) { doc ->
                    val path = doc.file.absolutePath
                    val alreadyAdded = alreadySelectedPaths.contains(path)
                    val checked = alreadyAdded || checkedPaths.contains(path)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !alreadyAdded) {
                                checkedPaths = if (checkedPaths.contains(path)) {
                                    checkedPaths - path
                                } else {
                                    checkedPaths + path
                                }
                            }
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Checkbox(
                            checked = checked,
                            enabled = !alreadyAdded,
                            onCheckedChange = { isChecked ->
                                checkedPaths = if (isChecked) checkedPaths + path else checkedPaths - path
                            },
                            colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = doc.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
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
            Button(
                onClick = {
                    val chosen = documents.filter { checkedPaths.contains(it.file.absolutePath) }.map { it.file }
                    onConfirm(chosen)
                },
                enabled = checkedPaths.isNotEmpty(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("batch_my_docs_confirm_button"),
            ) {
                Text(
                    text = stringResource(R.string.batch_pick_my_docs_confirm, checkedPaths.size),
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
fun Stage5bSavedSuccessDialog(
    result: Stage5bSavedResult,
    onOpen: () -> Unit,
    onMail: () -> Unit,
    onShare: () -> Unit,
    onRenameFile: (File, String, (Boolean, File?) -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    var showRename by remember { mutableStateOf(false) }
    var displayedName by remember(result.displayName) { mutableStateOf(result.displayName) }
    var currentFile by remember(result.primaryFile) { mutableStateOf(result.primaryFile) }

    PdfCreatedSuccessScreenDialog(
        displayName = displayedName,
        file = currentFile,
        isPdf = true,
        lastModifiedMs = currentFile?.lastModified()?.takeIf { it > 0L } ?: System.currentTimeMillis(),
        isLocked = result.isLocked,
        customTitle = result.customTitle,
        subtitleNote = result.subtitleNote,
        canOpen = true,
        canRename = result.savedFiles.size == 1 && currentFile != null,
        onOpen = onOpen,
        onMail = onMail,
        onShare = onShare,
        onRenameClick = { showRename = true },
        onDismiss = onDismiss,
    )

    val fileForRename = currentFile
    if (showRename && fileForRename != null) {
        RenameFileDialog(
            currentName = displayedName,
            onConfirm = { newBase ->
                showRename = false
                onRenameFile(fileForRename, newBase) { ok, renamed ->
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

@StringRes
private fun batchFailureRes(reason: Stage5bFailureReason?): Int = when (reason) {
    Stage5bFailureReason.PASSWORD_PROTECTED -> R.string.manage_error_password_protected
    Stage5bFailureReason.LOW_STORAGE -> R.string.manage_error_low_storage
    Stage5bFailureReason.OUT_OF_MEMORY -> R.string.convert_error_oom
    Stage5bFailureReason.CORRUPTED_FILE -> R.string.manage_error_corrupted
    Stage5bFailureReason.READ_FAILED -> R.string.convert_error_read_failed
    else -> R.string.convert_error_save_failed
}
