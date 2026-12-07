package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import com.example.stage5a.ComparePdfUiState
import com.example.stage5a.DiffLineType
import com.example.stage5a.PageCompareResult
import com.example.ui.MyDocumentFileItem
import com.example.ui.theme.LocalSmartDocColors
import com.example.ui.theme.ToolScanBlue
import java.io.File
import kotlin.math.max

@Composable
fun ComparePdfScreen(
    uiState: ComparePdfUiState,
    myDocuments: List<MyDocumentFileItem>,
    onBack: () -> Unit,
    onPickFirstFromDevice: () -> Unit,
    onPickFirstLocal: (File) -> Unit,
    onPickSecondFromDevice: () -> Unit,
    onPickSecondLocal: (File) -> Unit,
    onSwapSources: () -> Unit,
    onRunCompare: () -> Unit,
    onToggleChangedOnly: () -> Unit,
    onRunOcrOnFile: (File, String) -> Unit,
    onOutputFileNameChange: (String) -> Unit,
    onSaveReportPdf: () -> Unit,
    onCancelJob: () -> Unit,
    onOpenSaved: () -> Unit,
    onMailSaved: () -> Unit,
    onShareSaved: () -> Unit,
    onRenameSaved: (File, String, (Boolean, File?) -> Unit) -> Unit,
    onDismissSaved: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    var pickerTargetSlot by remember { mutableStateOf<Int?>(null) } // 1 or 2

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("compare_pdf_screen"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
                .background(extended.headerGradientBrush),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Stage3cToolTopBar(
                title = stringResource(R.string.tool_compare_pdf),
                backTestTag = "compare_back_button",
                onBack = onBack,
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Honest "Text Only" disclaimer banner
                Stage5aNoticeBanner(
                    title = stringResource(R.string.compare_text_only_title),
                    body = stringResource(R.string.compare_text_only_body),
                    isWarning = false,
                    testTag = "compare_text_only_banner",
                )

                // Document A selector card
                CompareSlotCard(
                    slotLabel = stringResource(R.string.compare_doc_a_label),
                    source = uiState.firstSource,
                    isImporting = uiState.isImportingFirst,
                    onPickDevice = onPickFirstFromDevice,
                    onPickMyDocs = { pickerTargetSlot = 1 },
                    testTagPrefix = "compare_first",
                )

                if (uiState.firstSource != null || uiState.secondSource != null) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        IconButton(
                            onClick = onSwapSources,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("compare_swap_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SwapVert,
                                contentDescription = stringResource(R.string.compare_swap_desc),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                // Document B selector card
                CompareSlotCard(
                    slotLabel = stringResource(R.string.compare_doc_b_label),
                    source = uiState.secondSource,
                    isImporting = uiState.isImportingSecond,
                    onPickDevice = onPickSecondFromDevice,
                    onPickMyDocs = { pickerTargetSlot = 2 },
                    testTagPrefix = "compare_second",
                )

                // Compare Now Button
                Button(
                    onClick = onRunCompare,
                    enabled = uiState.firstSource != null &&
                        uiState.secondSource != null &&
                        !uiState.isComparing &&
                        !uiState.isImportingFirst &&
                        !uiState.isImportingSecond,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp)
                        .testTag("compare_run_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CompareArrows,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.compare_run_action),
                        fontWeight = FontWeight.Bold,
                    )
                }

                // Comparison Results
                val summary = uiState.summary
                if (summary != null) {
                    // Offer existing OCR first if either PDF appears scanned
                    if (summary.firstLikelyScanned || summary.secondLikelyScanned) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("compare_scanned_warning_card"),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.tertiary.copy(
                                    alpha = if (extended.isDark) 0.16f else 0.11f,
                                ),
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.compare_scanned_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.compare_scanned_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    val first = uiState.firstSource
                                    if (summary.firstLikelyScanned && first != null) {
                                        OutlinedButton(
                                            onClick = { onRunOcrOnFile(first.file, first.displayName) },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .defaultMinSize(minHeight = 46.dp)
                                                .testTag("compare_ocr_first_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.TextFields,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = stringResource(R.string.compare_run_ocr_doc_a),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                    val second = uiState.secondSource
                                    if (summary.secondLikelyScanned && second != null) {
                                        OutlinedButton(
                                            onClick = { onRunOcrOnFile(second.file, second.displayName) },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .defaultMinSize(minHeight = 46.dp)
                                                .testTag("compare_ocr_second_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.TextFields,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = stringResource(R.string.compare_run_ocr_doc_b),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Summary Stats Card
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("compare_summary_card"),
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
                                text = stringResource(R.string.compare_summary_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(
                                    R.string.compare_summary_pages,
                                    summary.firstPageCount,
                                    summary.secondPageCount,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                StatBadge(
                                    label = stringResource(R.string.compare_stat_added, summary.totalAddedLines),
                                    bg = MaterialTheme.colorScheme.primaryContainer,
                                    fg = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                StatBadge(
                                    label = stringResource(R.string.compare_stat_removed, summary.totalRemovedLines),
                                    bg = MaterialTheme.colorScheme.errorContainer,
                                    fg = MaterialTheme.colorScheme.onErrorContainer,
                                )
                                StatBadge(
                                    label = stringResource(R.string.compare_stat_pages_changed, summary.changedPageCount),
                                    bg = extended.inputFill,
                                    fg = MaterialTheme.colorScheme.onSurface,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilterChip(
                                    selected = !uiState.showChangedPagesOnly,
                                    onClick = { if (uiState.showChangedPagesOnly) onToggleChangedOnly() },
                                    label = { Text(stringResource(R.string.compare_filter_all_pages)) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    ),
                                )
                                FilterChip(
                                    selected = uiState.showChangedPagesOnly,
                                    onClick = { if (!uiState.showChangedPagesOnly) onToggleChangedOnly() },
                                    label = { Text(stringResource(R.string.compare_filter_changed_only)) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    ),
                                )
                            }
                        }
                    }

                    // Per-page diff cards
                    val visiblePages = if (uiState.showChangedPagesOnly) {
                        summary.pages.filter { it.hasDifferences }
                    } else {
                        summary.pages
                    }

                    if (visiblePages.isEmpty()) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            border = BorderStroke(1.dp, extended.cardBorder),
                        ) {
                            Text(
                                text = stringResource(R.string.compare_no_text_differences),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    } else {
                        visiblePages.forEach { pageRes ->
                            PageDiffCard(pageResult = pageRes)
                        }
                    }

                    // Save Comparison Report as New PDF
                    Stage5aOutputNameCard(
                        fileName = uiState.outputFileName,
                        onFileNameChange = onOutputFileNameChange,
                        testTag = "compare_output_name_input",
                    )

                    Button(
                        onClick = onSaveReportPdf,
                        enabled = !uiState.isExportingReport,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .testTag("compare_save_report_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Save,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.compare_save_report_action),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))
            }
        }
    }

    if (pickerTargetSlot != null) {
        val slot = pickerTargetSlot
        MyDocumentsPickerSheet(
            documents = myDocuments,
            onSelectFile = { file ->
                pickerTargetSlot = null
                if (slot == 1) onPickFirstLocal(file) else onPickSecondLocal(file)
            },
            onDismiss = { pickerTargetSlot = null },
        )
    }

    val progress = uiState.progress
    if ((uiState.isComparing || uiState.isExportingReport) && progress != null) {
        Stage5aProgressDialog(
            progress = progress,
            customMessage = if (uiState.isComparing) {
                stringResource(
                    R.string.compare_comparing_progress,
                    progress.currentStep.coerceIn(1, max(1, progress.totalSteps)),
                    max(1, progress.totalSteps),
                )
            } else {
                stringResource(
                    R.string.manage_processing_progress,
                    progress.currentStep.coerceIn(1, max(1, progress.totalSteps)),
                    max(1, progress.totalSteps),
                )
            },
            onCancel = onCancelJob,
        )
    }

    val saved = uiState.savedResult
    if (saved != null) {
        Stage5aSavedSuccessDialog(
            result = saved,
            onOpen = onOpenSaved,
            onMail = onMailSaved,
            onShare = onShareSaved,
            onRenameFile = onRenameSaved,
            onDismiss = onDismissSaved,
        )
    }
}

@Composable
private fun CompareSlotCard(
    slotLabel: String,
    source: ManagePdfSource?,
    isImporting: Boolean,
    onPickDevice: () -> Unit,
    onPickMyDocs: () -> Unit,
    testTagPrefix: String,
) {
    val extended = LocalSmartDocColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, extended.cardBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = slotLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )

            if (isImporting) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.viewer_loading),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else if (source != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ToolScanBlue.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PictureAsPdf,
                            contentDescription = null,
                            tint = ToolScanBlue,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = source.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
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
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.compare_slot_empty_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onPickDevice,
                    enabled = !isImporting,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, extended.cardBorder),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 46.dp)
                        .testTag("${testTagPrefix}_device_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.UploadFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.manage_pick_from_device),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                OutlinedButton(
                    onClick = onPickMyDocs,
                    enabled = !isImporting,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, extended.cardBorder),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 46.dp)
                        .testTag("${testTagPrefix}_files_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.FolderOpen,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.manage_pick_from_my_docs),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatBadge(
    label: String,
    bg: Color,
    fg: Color,
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = fg,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun PageDiffCard(
    pageResult: PageCompareResult,
) {
    val extended = LocalSmartDocColors.current
    var showUnchanged by remember(pageResult.pageNumber) { mutableStateOf(false) }

    val addedBg = if (extended.isDark) Color(0xFF0A3320) else Color(0xFFE3F9ED)
    val addedFg = if (extended.isDark) Color(0xFF6EE7B7) else Color(0xFF065F46)
    val removedBg = if (extended.isDark) Color(0xFF3F1215) else Color(0xFFFEE2E2)
    val removedFg = if (extended.isDark) Color(0xFFFCA5A5) else Color(0xFF991B1B)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("compare_page_card_${pageResult.pageNumber}"),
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.stage5a_page_badge, pageResult.pageNumber),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (!pageResult.hasDifferences) {
                    Text(
                        text = stringResource(R.string.compare_page_identical),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (pageResult.addedCount > 0) {
                            StatBadge(label = "+${pageResult.addedCount}", bg = addedBg, fg = addedFg)
                        }
                        if (pageResult.removedCount > 0) {
                            StatBadge(label = "-${pageResult.removedCount}", bg = removedBg, fg = removedFg)
                        }
                    }
                }
            }

            if (!pageResult.existsInFirst) {
                Text(
                    text = stringResource(R.string.compare_page_only_in_b),
                    style = MaterialTheme.typography.labelMedium,
                    color = addedFg,
                )
            } else if (!pageResult.existsInSecond) {
                Text(
                    text = stringResource(R.string.compare_page_only_in_a),
                    style = MaterialTheme.typography.labelMedium,
                    color = removedFg,
                )
            }

            if (pageResult.hasDifferences) {
                val displayLines = if (showUnchanged) {
                    pageResult.lines
                } else {
                    pageResult.lines.filter { it.type != DiffLineType.UNCHANGED }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    displayLines.take(80).forEach { line ->
                        when (line.type) {
                            DiffLineType.ADDED -> {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = addedBg,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "+ ${line.text}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = addedFg,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                            DiffLineType.REMOVED -> {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = removedBg,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "- ${line.text}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = removedFg,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                            DiffLineType.UNCHANGED -> {
                                Text(
                                    text = "  ${line.text}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    if (displayLines.size > 80) {
                        Text(
                            text = stringResource(R.string.compare_more_lines_truncated, displayLines.size - 80),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                val unchangedCount = pageResult.lines.count { it.type == DiffLineType.UNCHANGED }
                if (unchangedCount > 0) {
                    OutlinedButton(
                        onClick = { showUnchanged = !showUnchanged },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, extended.cardBorder),
                        modifier = Modifier.defaultMinSize(minHeight = 40.dp),
                    ) {
                        Text(
                            text = stringResource(
                                if (showUnchanged) R.string.compare_hide_unchanged else R.string.compare_show_unchanged,
                                unchangedCount,
                            ),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        }
    }
}
