package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.filled.ShortText
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.stage6.AiOutputLanguage
import com.example.stage6.AiSavedSummaryFile
import com.example.stage6.AiSummaryType
import com.example.stage6.AiSummaryUiState
import com.example.stage6.AiTextSource
import com.example.ui.MyDocumentFileItem
import com.example.ui.theme.LocalSmartDocColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiSummaryScreen(
    state: AiSummaryUiState,
    myDocuments: List<MyDocumentFileItem>,
    onBack: () -> Unit,
    onPickFromDevice: () -> Unit,
    onSelectMyDocument: (MyDocumentFileItem) -> Unit,
    onSummaryTypeChange: (AiSummaryType) -> Unit,
    onOutputLanguageChange: (AiOutputLanguage) -> Unit,
    onGenerateSummary: () -> Unit,
    onRegenerateSummary: () -> Unit = onGenerateSummary,
    onCancelGeneration: () -> Unit,
    onRunOcr: () -> Unit,
    onCancelOcr: () -> Unit,
    onDismissError: () -> Unit,
    onCopySummary: (String) -> Unit,
    onShareSummary: (String, String) -> Unit,
    onSaveTxt: () -> Unit,
    onSavePdf: (summaryHeader: String, disclaimer: String) -> Unit,
    onOpenSavedFile: (AiSavedSummaryFile) -> Unit,
    onShareSavedFile: (AiSavedSummaryFile) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extended = LocalSmartDocColors.current
    var showMyDocsSheet by remember { mutableStateOf(false) }
    var showChangePdfDialog by remember { mutableStateOf(false) }

    val disclaimerText = stringResource(R.string.ai_disclaimer_note)
    val summaryTypeTitle = summaryTypeLabel(state.summaryType)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.feature_ai_summary_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("ai_summary_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_navigate_back),
                        )
                    }
                },
                actions = {
                    if (state.document != null) {
                        IconButton(
                            onClick = { showChangePdfDialog = true },
                            modifier = Modifier.testTag("ai_summary_toolbar_change_pdf"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SwapHoriz,
                                contentDescription = stringResource(R.string.ai_change_pdf),
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            when {
                state.isLoadingDocument -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.ai_extracting_text),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                state.document == null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 600.dp)
                            .verticalScroll(rememberScrollState())
                            .navigationBarsPadding()
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (state.errorReason != null) {
                            AiErrorBannerCard(
                                reason = state.errorReason,
                                detail = state.errorDetail,
                                onRetry = null,
                                onDismiss = onDismissError,
                                modifier = Modifier.padding(horizontal = 12.dp),
                            )
                        }
                        ManageEmptyPickCard(
                            icon = Icons.Filled.AutoAwesome,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = stringResource(R.string.ai_summary_pick_title),
                            body = stringResource(R.string.ai_summary_pick_body),
                            isImporting = false,
                            onPickFromDevice = onPickFromDevice,
                            onPickFromMyDocs = { showMyDocsSheet = true },
                            testTagPrefix = "ai_summary",
                        )
                        AiDisclaimerBanner(modifier = Modifier.padding(horizontal = 20.dp))
                    }
                }

                else -> {
                    val doc = state.document
                    val displayedSummary = state.streamingSummary.ifBlank { state.summaryText }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp)
                            .verticalScroll(rememberScrollState())
                            .navigationBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AiDocumentHeaderCard(
                            document = doc,
                            inclusionNotice = state.inclusionNotice,
                            onChangePdf = { showChangePdfDialog = true },
                            dailyRemaining = state.dailyRemaining,
                            dailyLimit = state.dailyLimit,
                        )

                        if (doc.textSource == AiTextSource.SCANNED_NEEDS_OCR) {
                            AiScannedPdfPromptCard(
                                isRunningOcr = state.isRunningOcr,
                                ocrProgress = state.ocrProgress,
                                onRunOcr = onRunOcr,
                                onCancelOcr = onCancelOcr,
                            )
                        }

                        // Summary Configuration Card
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            border = BorderStroke(1.dp, extended.cardBorder),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.ai_summary_type_label),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    SummaryTypeChip(
                                        label = stringResource(R.string.ai_summary_type_short),
                                        icon = Icons.AutoMirrored.Filled.ShortText,
                                        selected = state.summaryType == AiSummaryType.SHORT,
                                        enabled = !state.isGenerating,
                                        onClick = { onSummaryTypeChange(AiSummaryType.SHORT) },
                                        testTag = "ai_summary_type_short",
                                        modifier = Modifier.weight(1f),
                                    )
                                    SummaryTypeChip(
                                        label = stringResource(R.string.ai_summary_type_detailed),
                                        icon = Icons.AutoMirrored.Filled.Notes,
                                        selected = state.summaryType == AiSummaryType.DETAILED,
                                        enabled = !state.isGenerating,
                                        onClick = { onSummaryTypeChange(AiSummaryType.DETAILED) },
                                        testTag = "ai_summary_type_detailed",
                                        modifier = Modifier.weight(1f),
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    SummaryTypeChip(
                                        label = stringResource(R.string.ai_summary_type_key_points),
                                        icon = Icons.AutoMirrored.Filled.FormatListBulleted,
                                        selected = state.summaryType == AiSummaryType.KEY_POINTS,
                                        enabled = !state.isGenerating,
                                        onClick = { onSummaryTypeChange(AiSummaryType.KEY_POINTS) },
                                        testTag = "ai_summary_type_key_points",
                                        modifier = Modifier.weight(1f),
                                    )
                                    SummaryTypeChip(
                                        label = stringResource(R.string.ai_summary_type_chapter_wise),
                                        icon = Icons.AutoMirrored.Filled.MenuBook,
                                        selected = state.summaryType == AiSummaryType.CHAPTER_WISE,
                                        enabled = !state.isGenerating,
                                        onClick = { onSummaryTypeChange(AiSummaryType.CHAPTER_WISE) },
                                        testTag = "ai_summary_type_chapter_wise",
                                        modifier = Modifier.weight(1f),
                                    )
                                }

                                Text(
                                    text = stringResource(R.string.ai_summary_language_label),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    LanguageOptionChip(
                                        label = stringResource(R.string.language_english),
                                        selected = state.outputLanguage == AiOutputLanguage.ENGLISH,
                                        enabled = !state.isGenerating,
                                        onClick = { onOutputLanguageChange(AiOutputLanguage.ENGLISH) },
                                        testTag = "ai_summary_lang_en",
                                        modifier = Modifier.weight(1f),
                                    )
                                    LanguageOptionChip(
                                        label = stringResource(R.string.language_hindi),
                                        selected = state.outputLanguage == AiOutputLanguage.HINDI,
                                        enabled = !state.isGenerating,
                                        onClick = { onOutputLanguageChange(AiOutputLanguage.HINDI) },
                                        testTag = "ai_summary_lang_hi",
                                        modifier = Modifier.weight(1f),
                                    )
                                }

                                if (state.isGenerating) {
                                    val progress = state.summaryProgress
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (progress != null && progress.totalSteps > 1) {
                                            LinearProgressIndicator(
                                                progress = {
                                                    (progress.currentStep.toFloat() / progress.totalSteps.toFloat())
                                                        .coerceIn(0f, 1f)
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                            Text(
                                                text = stringResource(
                                                    R.string.ai_summary_chunk_progress_format,
                                                    progress.currentStep,
                                                    progress.totalSteps,
                                                ),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        } else {
                                            LinearProgressIndicator(
                                                modifier = Modifier.fillMaxWidth(),
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                            Text(
                                                text = stringResource(R.string.ai_generating_summary),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }

                                        OutlinedButton(
                                            onClick = onCancelGeneration,
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("ai_cancel_summary_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Stop,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = stringResource(R.string.ai_stop_generation),
                                                color = MaterialTheme.colorScheme.error,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                } else {
                                    Button(
                                        onClick = onGenerateSummary,
                                        enabled = doc.hasUsableText && !state.isRunningOcr,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = Color.White,
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 52.dp)
                                            .testTag("ai_generate_summary_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.AutoAwesome,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = stringResource(R.string.ai_generate_summary_action),
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }

                        if (state.errorReason != null) {
                            AiErrorBannerCard(
                                reason = state.errorReason,
                                detail = state.errorDetail,
                                onRetry = onGenerateSummary,
                                onDismiss = onDismissError,
                            )
                        }

                        // Summary Result Card
                        if (displayedSummary.isNotBlank()) {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_summary_result_card"),
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.AutoAwesome,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Text(
                                                text = summaryTypeTitle,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                        ) {
                                            Text(
                                                text = if (state.outputLanguage == AiOutputLanguage.HINDI) {
                                                    stringResource(R.string.language_hindi)
                                                } else {
                                                    stringResource(R.string.language_english)
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            )
                                        }
                                    }

                                    if (state.isLoadedFromCache && !state.isGenerating) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = MaterialTheme.colorScheme.secondaryContainer,
                                                modifier = Modifier.testTag("ai_summary_cached_badge"),
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.ai_summary_cached_badge),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                )
                                            }
                                            TextButton(
                                                onClick = onRegenerateSummary,
                                                modifier = Modifier
                                                    .defaultMinSize(minHeight = 48.dp)
                                                    .testTag("ai_summary_regenerate_button"),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Refresh,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = stringResource(R.string.ai_summary_regenerate_action),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        }
                                    }

                                    SelectionContainer {
                                        Text(
                                            text = displayedSummary,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }

                                    if (!state.isGenerating && state.summaryText.isNotBlank()) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            OutlinedButton(
                                                onClick = { onCopySummary(state.summaryText) },
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .defaultMinSize(minHeight = 48.dp)
                                                    .testTag("ai_summary_copy_button"),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.ContentCopy,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = stringResource(R.string.action_copy),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    onShareSummary(
                                                        state.summaryText,
                                                        "${doc.displayName} - $summaryTypeTitle",
                                                    )
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .defaultMinSize(minHeight = 48.dp)
                                                    .testTag("ai_summary_share_button"),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Share,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = stringResource(R.string.action_share),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            OutlinedButton(
                                                onClick = onSaveTxt,
                                                enabled = !state.isSavingFile,
                                                shape = RoundedCornerShape(12.dp),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .defaultMinSize(minHeight = 48.dp)
                                                    .testTag("ai_summary_save_txt_button"),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Description,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = stringResource(R.string.ai_save_txt_action),
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                )
                                            }
                                            Button(
                                                onClick = {
                                                    val header = "${doc.displayName} — $summaryTypeTitle"
                                                    onSavePdf(header, disclaimerText)
                                                },
                                                enabled = !state.isSavingFile,
                                                shape = RoundedCornerShape(12.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = MaterialTheme.colorScheme.primary,
                                                    contentColor = Color.White,
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .defaultMinSize(minHeight = 48.dp)
                                                    .testTag("ai_summary_save_pdf_button"),
                                            ) {
                                                if (state.isSavingFile) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(16.dp),
                                                        strokeWidth = 2.dp,
                                                        color = Color.White,
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = Icons.Filled.PictureAsPdf,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = stringResource(R.string.ai_save_pdf_action),
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                    )
                                                }
                                            }
                                        }

                                        val saved = state.lastSavedFile
                                        if (saved != null) {
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                                border = BorderStroke(
                                                    1.dp,
                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("ai_summary_saved_banner"),
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.CheckCircle,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(20.dp),
                                                    )
                                                    Text(
                                                        text = saved.displayName,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    if (saved.isPdf) {
                                                        TextButton(
                                                            onClick = { onOpenSavedFile(saved) },
                                                            modifier = Modifier.defaultMinSize(minHeight = 40.dp),
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Filled.OpenInNew,
                                                                contentDescription = null,
                                                                tint = MaterialTheme.colorScheme.primary,
                                                                modifier = Modifier.size(16.dp),
                                                            )
                                                            Spacer(modifier = Modifier.width(4.dp))
                                                            Text(
                                                                text = stringResource(R.string.action_open),
                                                                color = MaterialTheme.colorScheme.primary,
                                                            )
                                                        }
                                                    }
                                                    IconButton(
                                                        onClick = { onShareSavedFile(saved) },
                                                        modifier = Modifier.testTag("ai_summary_share_saved_file"),
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Share,
                                                            contentDescription = stringResource(R.string.action_share),
                                                            tint = MaterialTheme.colorScheme.primary,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        AiDisclaimerBanner()
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
        }
    }

    if (showMyDocsSheet) {
        PickFromMyDocsPdfSheet(
            myDocuments = myDocuments,
            onlyLocked = false,
            onSelectPdf = { item ->
                showMyDocsSheet = false
                onSelectMyDocument(item)
            },
            onDismiss = { showMyDocsSheet = false },
        )
    }

    if (showChangePdfDialog) {
        AiPickPdfSourceDialog(
            onPickDevice = {
                showChangePdfDialog = false
                onPickFromDevice()
            },
            onPickMyDocs = {
                showChangePdfDialog = false
                showMyDocsSheet = true
            },
            onDismiss = { showChangePdfDialog = false },
        )
    }
}

@Composable
private fun SummaryTypeChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val extended = LocalSmartDocColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else extended.cardBorder,
        ),
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LanguageOptionChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val extended = LocalSmartDocColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else extended.cardBorder,
        ),
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun summaryTypeLabel(type: AiSummaryType): String {
    return when (type) {
        AiSummaryType.SHORT -> stringResource(R.string.ai_summary_type_short)
        AiSummaryType.DETAILED -> stringResource(R.string.ai_summary_type_detailed)
        AiSummaryType.KEY_POINTS -> stringResource(R.string.ai_summary_type_key_points)
        AiSummaryType.CHAPTER_WISE -> stringResource(R.string.ai_summary_type_chapter_wise)
    }
}
