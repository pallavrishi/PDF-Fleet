package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import com.example.ocr.OcrLanguage
import com.example.tools.OfficeConversionTarget
import com.example.tools.PdfToOfficeUiState
import com.example.ui.MyDocumentFileItem
import com.example.ui.theme.LocalSmartDocColors
import com.example.ui.theme.SmartWarningLight
import com.example.ui.theme.ToolConvertCoral
import com.example.ui.theme.ToolEditBlue
import com.example.ui.theme.ToolImagePdfGreen
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PdfToOfficeScreen(
    uiState: PdfToOfficeUiState,
    myDocuments: List<MyDocumentFileItem>,
    onBack: () -> Unit,
    onPickFromDevice: () -> Unit,
    onPickLocalFile: (File) -> Unit,
    onUseOcrChange: (Boolean) -> Unit,
    onOcrLanguageChange: (OcrLanguage) -> Unit,
    onOutputFileNameChange: (String) -> Unit,
    onConvertClick: () -> Unit,
    onCancelJob: () -> Unit,
    onOpenSaved: () -> Unit,
    onMailSaved: () -> Unit,
    onShareSaved: () -> Unit,
    onRenameSaved: (File, String, (Boolean, File?) -> Unit) -> Unit,
    onDismissSaved: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    var showMyDocsSheet by remember { mutableStateOf(false) }

    val target = uiState.target
    val titleRes = when (target) {
        OfficeConversionTarget.WORD_DOCX -> R.string.tool_pdf_to_word
        OfficeConversionTarget.EXCEL_XLSX -> R.string.tool_pdf_to_excel
        OfficeConversionTarget.PPT_PPTX -> R.string.tool_pdf_to_ppt
    }
    val emptyTitleRes = when (target) {
        OfficeConversionTarget.WORD_DOCX -> R.string.office_word_empty_title
        OfficeConversionTarget.EXCEL_XLSX -> R.string.office_excel_empty_title
        OfficeConversionTarget.PPT_PPTX -> R.string.office_ppt_empty_title
    }
    val emptyBodyRes = when (target) {
        OfficeConversionTarget.WORD_DOCX -> R.string.office_word_empty_body
        OfficeConversionTarget.EXCEL_XLSX -> R.string.office_excel_empty_body
        OfficeConversionTarget.PPT_PPTX -> R.string.office_ppt_empty_body
    }
    val actionRes = when (target) {
        OfficeConversionTarget.WORD_DOCX -> R.string.office_action_word
        OfficeConversionTarget.EXCEL_XLSX -> R.string.office_action_excel
        OfficeConversionTarget.PPT_PPTX -> R.string.office_action_ppt
    }
    val targetIcon = when (target) {
        OfficeConversionTarget.WORD_DOCX -> Icons.Filled.Description
        OfficeConversionTarget.EXCEL_XLSX -> Icons.Filled.TableChart
        OfficeConversionTarget.PPT_PPTX -> Icons.Filled.Slideshow
    }
    val targetTint = when (target) {
        OfficeConversionTarget.WORD_DOCX -> ToolEditBlue
        OfficeConversionTarget.EXCEL_XLSX -> ToolImagePdfGreen
        OfficeConversionTarget.PPT_PPTX -> ToolConvertCoral
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("pdf_to_office_screen_${target.extension}"),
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
                .navigationBarsPadding()
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Stage3cToolTopBar(
                title = stringResource(titleRes),
                backTestTag = "pdf_to_office_back_button",
                onBack = onBack,
            )

            val source = uiState.source
            if (source == null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 520.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    BasicConversionWarningBanner()
                    ManageEmptyPickCard(
                        icon = targetIcon,
                        iconTint = targetTint,
                        title = stringResource(emptyTitleRes),
                        body = stringResource(emptyBodyRes),
                        isImporting = uiState.isImporting,
                        onPickFromDevice = onPickFromDevice,
                        onPickFromMyDocs = { showMyDocsSheet = true },
                        testTagPrefix = "office_${target.extension}",
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    BasicConversionWarningBanner()

                    Stage3cSourceCard(
                        source = source,
                        accentColor = targetTint,
                        onPickFromDevice = onPickFromDevice,
                        onPickFromMyDocs = { showMyDocsSheet = true },
                        testTagPrefix = "office_${target.extension}",
                    )

                    // OCR Fallback Card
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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.office_ocr_fallback_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(R.string.office_ocr_fallback_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = uiState.useOcrIfScanned,
                                    onCheckedChange = onUseOcrChange,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                                    ),
                                    modifier = Modifier.testTag("office_ocr_fallback_switch"),
                                )
                            }

                            if (uiState.useOcrIfScanned) {
                                Text(
                                    text = stringResource(R.string.office_ocr_language_label),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    OcrLanguage.entries.forEach { lang ->
                                        val langLabelRes = when (lang) {
                                            OcrLanguage.AUTO_BOTH -> R.string.ocr_lang_auto_both
                                            OcrLanguage.ENGLISH -> R.string.ocr_lang_english
                                            OcrLanguage.HINDI -> R.string.ocr_lang_hindi
                                        }
                                        FilterChip(
                                            selected = uiState.ocrLanguage == lang,
                                            onClick = { onOcrLanguageChange(lang) },
                                            label = { Text(stringResource(langLabelRes)) },
                                            colors = stage3cFilterChipColors(),
                                            modifier = Modifier.testTag("office_ocr_lang_${lang.name.lowercase()}"),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = uiState.outputFileName,
                        onValueChange = onOutputFileNameChange,
                        label = { Text(stringResource(R.string.manage_output_filename_label)) },
                        suffix = { Text(".${target.extension}") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("office_filename_input"),
                    )

                    Text(
                        text = stringResource(R.string.manage_new_file_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Button(
                        onClick = onConvertClick,
                        enabled = !uiState.isProcessing,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .testTag("office_convert_button"),
                    ) {
                        Icon(
                            imageVector = targetIcon,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(actionRes),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

    if (showMyDocsSheet) {
        PickFromMyDocsPdfSheet(
            myDocuments = myDocuments,
            onlyLocked = false,
            onSelectPdf = { doc -> onPickLocalFile(doc.file) },
            onDismiss = { showMyDocsSheet = false },
        )
    }

    uiState.progress?.let { Stage3cProgressDialog(progress = it, onCancel = onCancelJob) }
    uiState.savedResult?.let { saved ->
        Stage3cSavedSuccessDialog(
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
private fun BasicConversionWarningBanner() {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("office_basic_warning_banner"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = SmartWarningLight.copy(alpha = 0.14f),
        ),
        border = BorderStroke(1.dp, SmartWarningLight.copy(alpha = 0.55f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Filled.WarningAmber,
                contentDescription = null,
                tint = SmartWarningLight,
                modifier = Modifier.size(22.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.office_basic_warning_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.office_basic_warning_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
