package com.example.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.ocr.OcrFailureReason
import com.example.ocr.OcrLanguage
import com.example.ocr.OcrPageResult
import com.example.ocr.OcrProgress
import com.example.ocr.OcrSourceType
import com.example.ocr.OcrTranslationMode
import com.example.ocr.OcrUiState
import com.example.stage6.AiErrorReason
import com.example.stage6.getLocalAppCheckDebugToken
import kotlin.math.max
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OcrScreen(
    uiState: OcrUiState,
    onBack: () -> Unit,
    onPickGalleryImages: () -> Unit,
    onSelectLanguage: (OcrLanguage) -> Unit,
    onSelectTranslationMode: (OcrTranslationMode) -> Unit,
    onRetryTranslation: () -> Unit,
    onCancelTranslation: () -> Unit,
    onRerunOcr: () -> Unit,
    onCancelOcr: () -> Unit,
    onUpdatePageText: (pageNumber: Int, newText: String) -> Unit,
    onCopyPage: (pageNumber: Int) -> Unit,
    onSharePage: (pageNumber: Int) -> Unit,
    onCopyAll: () -> Unit,
    onShareAll: () -> Unit,
    onOpenSaveSheet: () -> Unit,
    onCloseSaveSheet: () -> Unit,
    onFileNameChange: (String) -> Unit,
    onSaveWithDocument: () -> Unit,
    onSaveTxtToMyDocuments: () -> Unit,
    onSaveTxtToDeviceSaf: () -> Unit,
    onShareTxtFile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    if (uiState.isSaveSheetOpen) {
        OcrSaveOptionsSheet(
            fileName = uiState.suggestedTxtFileName,
            documentName = uiState.documentName,
            onFileNameChange = onFileNameChange,
            onSaveWithDocument = onSaveWithDocument,
            onSaveTxtToMyDocuments = onSaveTxtToMyDocuments,
            onSaveTxtToDeviceSaf = onSaveTxtToDeviceSaf,
            onShareTxtFile = onShareTxtFile,
            onDismiss = onCloseSaveSheet,
        )
    }

    if (uiState.isProcessing) {
        val progress = uiState.progress ?: OcrProgress(1, 1, uiState.selectedLanguage)
        val safeTotal = max(1, progress.totalPages)
        com.example.ui.components.SmartDocLoadingDialog(
            message = stringResource(
                R.string.ocr_processing_progress,
                progress.currentPage.coerceAtLeast(1),
                safeTotal,
            ),
            onCancel = onCancelOcr,
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Column(
                modifier = Modifier.background(com.example.ui.theme.LocalSmartDocColors.current.softHeaderBrush),
            ) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = androidx.compose.ui.graphics.Color.Transparent,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                        navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                        actionIconContentColor = MaterialTheme.colorScheme.onBackground,
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("ocr_back_button"),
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
                                text = stringResource(R.string.ocr_reference_title),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (uiState.documentName.isNotBlank()) {
                                Text(
                                    text = uiState.documentName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    },
                    actions = {
                        if (!uiState.isProcessing) {
                            IconButton(
                                onClick = onPickGalleryImages,
                                modifier = Modifier.testTag("ocr_top_pick_images_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PhotoLibrary,
                                    contentDescription = stringResource(R.string.ocr_pick_gallery_images),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                            if (uiState.canRerunSource) {
                                IconButton(
                                    onClick = onRerunOcr,
                                    modifier = Modifier.testTag("ocr_rerun_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = stringResource(R.string.ocr_rerun_action),
                                    )
                                }
                            }
                        }
                    },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            }
        },
        bottomBar = {
            if (!uiState.isProcessing && uiState.pages.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.navigationBarsPadding()) {
                        HorizontalDivider(color = com.example.ui.theme.LocalSmartDocColors.current.cardBorder)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OcrBottomIconAction(
                                icon = Icons.Filled.ContentCopy,
                                label = stringResource(R.string.ocr_action_copy_short),
                                enabled = uiState.hasAnyExtractedText,
                                onClick = onCopyAll,
                                testTag = "ocr_copy_all_button",
                            )
                            OcrBottomIconAction(
                                icon = Icons.Filled.Share,
                                label = stringResource(R.string.ocr_action_share_short),
                                enabled = uiState.hasAnyExtractedText,
                                onClick = onShareAll,
                                testTag = "ocr_share_all_button",
                            )
                            OcrBottomIconAction(
                                icon = Icons.Filled.SaveAlt,
                                label = stringResource(R.string.ocr_action_save_short),
                                enabled = uiState.hasAnyExtractedText,
                                highlightPrimary = true,
                                onClick = onOpenSaveSheet,
                                testTag = "ocr_save_export_button",
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .testTag("ocr_screen_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Language Selector Card (English, Hindi, Auto/Both)
                item(key = "ocr_language_selector") {
                    OcrLanguageSelectorCard(
                        selected = uiState.selectedLanguage,
                        enabled = !uiState.isProcessing && !uiState.isTranslating,
                        onSelect = onSelectLanguage,
                    )
                }

                // AI Translate Card (Original / Hindi / English) once text is extracted
                if (!uiState.isProcessing && uiState.hasAnyExtractedText) {
                    item(key = "ocr_translation_selector") {
                        OcrTranslationCard(
                            selectedMode = uiState.translationMode,
                            isTranslating = uiState.isTranslating,
                            isDownloadingModel = uiState.isDownloadingTranslationModel,
                            translatingPageNumber = uiState.translatingPageNumber,
                            errorReason = uiState.translationErrorReason,
                            errorDetail = uiState.translationErrorDetail,
                            showHindiHint = uiState.showHindiTranslationHint,
                            aiDailyRemaining = uiState.aiDailyRemaining,
                            aiDailyLimit = uiState.aiDailyLimit,
                            onSelectMode = onSelectTranslationMode,
                            onRetry = onRetryTranslation,
                            onCancel = onCancelTranslation,
                        )
                    }
                }

                // Transparent Honest Storage Notice (Not embedded searchable PDF)
                item(key = "ocr_storage_honesty_notice") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.ocr_separate_storage_notice),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ocr_separate_storage_notice"),
                            )
                        }
                    }
                }

                // Multi-page Background Processing Progress
                if (uiState.isProcessing) {
                    item(key = "ocr_progress_card") {
                        OcrProcessingCard(
                            progress = uiState.progress ?: OcrProgress(1, 1, uiState.selectedLanguage),
                            onCancel = onCancelOcr,
                        )
                    }
                }

                // Saved with Document Indicator Pill
                if (!uiState.isProcessing && uiState.isSavedWithDocument && uiState.pages.isNotEmpty()) {
                    item(key = "ocr_saved_badge") {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth(),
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
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = stringResource(R.string.ocr_saved_with_doc_badge),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }

                // Error / Warning Banner
                val errorReason = uiState.errorReason
                if (!uiState.isProcessing && errorReason != null) {
                    item(key = "ocr_error_banner") {
                        OcrErrorCard(
                            reason = errorReason,
                            canRerun = uiState.canRerunSource,
                            onRerun = onRerunOcr,
                            onPickGallery = onPickGalleryImages,
                        )
                    }
                }

                // Blurry Image Advisory when text was extracted despite low sharpness
                if (!uiState.isProcessing && uiState.hasBlurryPages && uiState.hasAnyExtractedText) {
                    item(key = "ocr_blurry_advisory") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.WarningAmber,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = stringResource(R.string.ocr_warning_blurry_partial),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }

                // Empty State (Pick Gallery Images)
                if (!uiState.isProcessing && uiState.sourceType == OcrSourceType.NONE) {
                    item(key = "ocr_empty_state") {
                        OcrEmptyLandingCard(onPickGalleryImages = onPickGalleryImages)
                    }
                }

                // Multi-page Quick Page Jump Strip
                if (!uiState.isProcessing && uiState.pages.size > 1) {
                    item(key = "ocr_page_jump_row") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(uiState.pages, key = { "jump_${it.pageNumber}" }) { page ->
                                Surface(
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 40.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable {
                                            val targetIdx = listState.layoutInfo.totalItemsCount -
                                                uiState.pages.size - 1 + (page.pageNumber - 1)
                                            scope.launch {
                                                listState.animateScrollToItem(targetIdx.coerceAtLeast(0))
                                            }
                                        },
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                ) {
                                    Text(
                                        text = stringResource(R.string.gallery_page_badge, page.pageNumber),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Page-by-page Extracted Text Cards
                val visiblePages = uiState.displayedPages
                if (!uiState.isProcessing && visiblePages.isNotEmpty()) {
                    items(
                        items = visiblePages,
                        key = { "ocr_page_${it.pageNumber}" },
                    ) { page ->
                        OcrPageResultCard(
                            page = page,
                            totalPages = visiblePages.size,
                            translationMode = uiState.translationMode,
                            isPageTranslated = uiState.translationMode != OcrTranslationMode.ORIGINAL &&
                                uiState.translatedPages.containsKey(page.pageNumber),
                            onUpdateText = { updated -> onUpdatePageText(page.pageNumber, updated) },
                            onCopyPage = { onCopyPage(page.pageNumber) },
                            onSharePage = { onSharePage(page.pageNumber) },
                        )
                    }
                }

                item(key = "ocr_bottom_spacer") {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun OcrBottomIconAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String,
    highlightPrimary: Boolean = false,
) {
    val tint = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        highlightPrimary -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    Column(
        modifier = Modifier
            .defaultMinSize(minWidth = 64.dp, minHeight = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = tint,
            fontWeight = if (highlightPrimary && enabled) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

@Composable
private fun OcrLanguageSelectorCard(
    selected: OcrLanguage,
    enabled: Boolean,
    onSelect: (OcrLanguage) -> Unit,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.ocr_language_section_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.ocr_language_section_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LanguageOptionPill(
                    labelRes = R.string.ocr_lang_auto_both,
                    selected = selected == OcrLanguage.AUTO_BOTH,
                    enabled = enabled,
                    testTag = "ocr_lang_auto_both",
                    onClick = { onSelect(OcrLanguage.AUTO_BOTH) },
                    modifier = Modifier.weight(1.25f),
                )
                LanguageOptionPill(
                    labelRes = R.string.ocr_lang_english,
                    selected = selected == OcrLanguage.ENGLISH,
                    enabled = enabled,
                    testTag = "ocr_lang_english",
                    onClick = { onSelect(OcrLanguage.ENGLISH) },
                    modifier = Modifier.weight(1f),
                )
                LanguageOptionPill(
                    labelRes = R.string.ocr_lang_hindi,
                    selected = selected == OcrLanguage.HINDI,
                    enabled = enabled,
                    testTag = "ocr_lang_hindi",
                    onClick = { onSelect(OcrLanguage.HINDI) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun OcrTranslationCard(
    selectedMode: OcrTranslationMode,
    isTranslating: Boolean,
    isDownloadingModel: Boolean,
    translatingPageNumber: Int?,
    errorReason: AiErrorReason?,
    errorDetail: String?,
    showHindiHint: Boolean,
    aiDailyRemaining: Int,
    aiDailyLimit: Int,
    onSelectMode: (OcrTranslationMode) -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (selectedMode != OcrTranslationMode.ORIGINAL || showHindiHint) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
            } else {
                MaterialTheme.colorScheme.outline
            },
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Translate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.ocr_translate_section_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (aiDailyLimit > 0) {
                    AiDailyQuotaChip(
                        remaining = aiDailyRemaining,
                        limit = aiDailyLimit,
                        testTag = "ocr_ai_quota_chip",
                    )
                }
            }

            if (showHindiHint) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.ocr_hindi_translate_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Button(
                            onClick = { onSelectMode(OcrTranslationMode.HINDI) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("ocr_hint_translate_hindi_button"),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Translate,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.ocr_translate_to_hindi_cta),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LanguageOptionPill(
                    labelRes = R.string.ocr_translate_mode_original,
                    selected = selectedMode == OcrTranslationMode.ORIGINAL,
                    enabled = true,
                    testTag = "ocr_translate_original",
                    onClick = { onSelectMode(OcrTranslationMode.ORIGINAL) },
                    modifier = Modifier.weight(1f),
                )
                LanguageOptionPill(
                    labelRes = R.string.ocr_translate_mode_hindi,
                    selected = selectedMode == OcrTranslationMode.HINDI,
                    enabled = !isTranslating || selectedMode != OcrTranslationMode.HINDI,
                    testTag = "ocr_translate_hindi",
                    onClick = { onSelectMode(OcrTranslationMode.HINDI) },
                    modifier = Modifier.weight(1f),
                )
                LanguageOptionPill(
                    labelRes = R.string.ocr_translate_mode_english,
                    selected = selectedMode == OcrTranslationMode.ENGLISH,
                    enabled = !isTranslating || selectedMode != OcrTranslationMode.ENGLISH,
                    testTag = "ocr_translate_english",
                    onClick = { onSelectMode(OcrTranslationMode.ENGLISH) },
                    modifier = Modifier.weight(1f),
                )
            }

            if (isTranslating) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(999.dp)),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val pageNum = (translatingPageNumber ?: 1).coerceAtLeast(1)
                        val statusText = when {
                            isDownloadingModel -> stringResource(R.string.ocr_translating_downloading_pack)
                            selectedMode == OcrTranslationMode.HINDI ->
                                stringResource(R.string.ocr_translating_page_hindi, pageNum)
                            else ->
                                stringResource(R.string.ocr_translating_page_english, pageNum)
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = onCancel,
                            modifier = Modifier.testTag("ocr_translate_cancel"),
                        ) {
                            Text(
                                text = stringResource(R.string.gallery_building_cancel),
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            } else if (errorReason != null) {
                val primaryMsg = when (errorReason) {
                    AiErrorReason.NO_INTERNET -> stringResource(R.string.ocr_translate_error_no_internet)
                    AiErrorReason.TIMEOUT -> stringResource(R.string.ocr_translate_error_timeout)
                    AiErrorReason.RATE_LIMIT_QUOTA -> stringResource(R.string.ocr_translate_error_quota)
                    AiErrorReason.DAILY_LIMIT_REACHED -> {
                        val limit = errorDetail?.toIntOrNull()
                            ?: com.example.stage6.AiFreeTierGuard.DEFAULT_DAILY_LIMIT
                        stringResource(R.string.ai_error_daily_limit, limit)
                    }
                    AiErrorReason.COOLDOWN_ACTIVE -> {
                        val secs = errorDetail?.toIntOrNull()
                        if (secs != null && secs > 0) {
                            stringResource(R.string.ai_error_cooldown_seconds, secs)
                        } else {
                            stringResource(R.string.ai_error_cooldown)
                        }
                    }
                    AiErrorReason.APP_CHECK_OR_CONFIG -> stringResource(R.string.ai_error_config)
                    else -> stringResource(R.string.ocr_translate_error_generic)
                }
                val showDetailCaption = !errorDetail.isNullOrBlank() &&
                    (errorReason == AiErrorReason.APP_CHECK_OR_CONFIG || errorReason == AiErrorReason.SERVER_ERROR)
                val context = LocalContext.current
                val debugToken = remember(context, errorReason, errorDetail) {
                    if (BuildConfig.DEBUG && errorReason == AiErrorReason.APP_CHECK_OR_CONFIG) {
                        getLocalAppCheckDebugToken(context)
                    } else {
                        null
                    }
                }
                var debugTokenCopied by remember(debugToken) { mutableStateOf(false) }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp),
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = primaryMsg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.testTag("ocr_translate_error_message"),
                                )
                                if (showDetailCaption) {
                                    Text(
                                        text = errorDetail!!.take(280),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (errorReason != AiErrorReason.DAILY_LIMIT_REACHED) {
                                TextButton(
                                    onClick = onRetry,
                                    modifier = Modifier.testTag("ocr_translate_retry"),
                                ) {
                                    Text(
                                        text = stringResource(R.string.ocr_translate_retry),
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                        if (BuildConfig.DEBUG && !debugToken.isNullOrBlank()) {
                            AiDebugTokenHelperBox(
                                debugToken = debugToken,
                                copied = debugTokenCopied,
                                onCopied = { debugTokenCopied = true },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LanguageOptionPill(
    @StringRes labelRes: Int,
    selected: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    val border = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline

    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.labelMedium,
                color = fg,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun OcrProcessingCard(
    progress: OcrProgress,
    onCancel: () -> Unit,
) {
    val safeTotal = max(1, progress.totalPages)
    val fraction = (progress.currentPage.toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f)

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.ocr_processing_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            LinearProgressIndicator(
                progress = { fraction },
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp)),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(
                        R.string.ocr_processing_progress,
                        progress.currentPage.coerceAtLeast(1),
                        safeTotal,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("ocr_cancel_button"),
                ) {
                    Text(
                        text = stringResource(R.string.gallery_building_cancel),
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun OcrEmptyLandingCard(
    onPickGalleryImages: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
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
                    imageVector = Icons.Filled.TextSnippet,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp),
                )
            }
            Text(
                text = stringResource(R.string.ocr_empty_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.ocr_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onPickGalleryImages,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
                    .testTag("ocr_empty_pick_images_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Icon(
                    imageVector = Icons.Filled.PhotoLibrary,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.ocr_pick_gallery_images),
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun OcrErrorCard(
    reason: OcrFailureReason,
    canRerun: Boolean,
    onRerun: () -> Unit,
    onPickGallery: () -> Unit,
) {
    val messageRes = when (reason) {
        OcrFailureReason.NO_TEXT_FOUND -> R.string.ocr_error_no_text_found
        OcrFailureReason.BLURRY_NO_TEXT -> R.string.ocr_error_blurry_image
        OcrFailureReason.MODEL_UNAVAILABLE -> R.string.ocr_error_model_unavailable
        OcrFailureReason.CANCELLED -> R.string.ocr_error_cancelled
        OcrFailureReason.LOW_MEMORY -> R.string.ocr_error_low_memory
        OcrFailureReason.UNREADABLE_INPUT -> R.string.ocr_error_unreadable
        OcrFailureReason.PERMISSION_LOST -> R.string.ocr_error_permission_lost
        OcrFailureReason.IMAGE_TOO_LARGE -> R.string.ocr_error_image_too_large
        OcrFailureReason.UNSUPPORTED_FORMAT -> R.string.ocr_error_unsupported_format
        OcrFailureReason.FILE_NOT_FOUND -> R.string.ocr_error_file_not_found
        OcrFailureReason.CORRUPTED_FILE -> R.string.ocr_error_corrupted_file
        OcrFailureReason.PDF_PASSWORD_PROTECTED -> R.string.ocr_error_pdf_password_protected
        OcrFailureReason.SAVE_FAILED -> R.string.ocr_error_save_failed
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.65f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = stringResource(messageRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ocr_error_message"),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (canRerun) {
                    OutlinedButton(
                        onClick = onRerun,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("ocr_error_retry_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.ocr_rerun_action),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                OutlinedButton(
                    onClick = onPickGallery,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("ocr_error_pick_button"),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.DocumentScanner,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.ocr_pick_another_image),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun OcrPageResultCard(
    page: OcrPageResult,
    totalPages: Int,
    translationMode: OcrTranslationMode,
    isPageTranslated: Boolean,
    onUpdateText: (String) -> Unit,
    onCopyPage: () -> Unit,
    onSharePage: () -> Unit,
) {
    var isEditing by remember(page.pageNumber) { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ocr_page_card_${page.pageNumber}"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Card Header: Page badge, Translated / Blur badge, Edit / Copy / Share
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            text = stringResource(
                                R.string.viewer_page_indicator,
                                page.pageNumber,
                                totalPages,
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }

                    if (isPageTranslated) {
                        val badgeRes = if (translationMode == OcrTranslationMode.HINDI) {
                            R.string.ocr_translated_badge_hindi
                        } else {
                            R.string.ocr_translated_badge_english
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                text = stringResource(badgeRes),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }

                    if (page.isBlurryWarning) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary),
                        ) {
                            Text(
                                text = stringResource(R.string.ocr_badge_blurry),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { isEditing = !isEditing },
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("ocr_page_edit_${page.pageNumber}"),
                    ) {
                        Icon(
                            imageVector = if (isEditing) Icons.Filled.Check else Icons.Filled.Edit,
                            contentDescription = stringResource(
                                if (isEditing) R.string.ocr_done_editing else R.string.ocr_edit_text,
                            ),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    IconButton(
                        onClick = onCopyPage,
                        enabled = page.hasText,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("ocr_page_copy_${page.pageNumber}"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = stringResource(R.string.ocr_copy_page),
                            tint = if (page.hasText) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            },
                        )
                    }
                    IconButton(
                        onClick = onSharePage,
                        enabled = page.hasText,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("ocr_page_share_${page.pageNumber}"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = stringResource(R.string.ocr_share_page),
                            tint = if (page.hasText) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            },
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (isEditing) {
                OutlinedTextField(
                    value = page.text,
                    onValueChange = onUpdateText,
                    minLines = 4,
                    maxLines = 18,
                    placeholder = { Text(stringResource(R.string.ocr_edit_placeholder)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ocr_page_textfield_${page.pageNumber}"),
                )
            } else if (page.hasText) {
                SelectionContainer {
                    Text(
                        text = page.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .testTag("ocr_page_text_${page.pageNumber}"),
                    )
                }
            } else {
                Text(
                    text = stringResource(
                        if (page.isBlurryWarning) {
                            R.string.ocr_page_no_text_blurry
                        } else {
                            R.string.ocr_page_no_text
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            }
        }
    }
}
