package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.tools.HeaderFooterConfig
import com.example.tools.HeaderFooterUiState
import com.example.tools.HorizontalAlignmentOption
import com.example.tools.PageNumberConfig
import com.example.tools.PageNumberFormat
import com.example.tools.PageNumberPosition
import com.example.tools.PageNumbersUiState
import com.example.tools.StampFontSize
import com.example.ui.MyDocumentFileItem
import com.example.ui.theme.LocalSmartDocColors
import com.example.ui.theme.ToolScanBlue
import com.example.ui.theme.ToolSplitPurple
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PageNumbersScreen(
    uiState: PageNumbersUiState,
    myDocuments: List<MyDocumentFileItem>,
    onBack: () -> Unit,
    onPickFromDevice: () -> Unit,
    onPickLocalFile: (File) -> Unit,
    onUpdateConfig: ((PageNumberConfig) -> PageNumberConfig) -> Unit,
    onOutputFileNameChange: (String) -> Unit,
    onApplyClick: () -> Unit,
    onCancelJob: () -> Unit,
    onOpenSaved: () -> Unit,
    onMailSaved: () -> Unit,
    onShareSaved: () -> Unit,
    onRenameSaved: (File, String, (Boolean, File?) -> Unit) -> Unit,
    onDismissSaved: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    var showMyDocsSheet by remember { mutableStateOf(false) }
    val config = uiState.config
    val pageWord = stringResource(R.string.office_slide_prefix)
    val ofWord = stringResource(R.string.page_numbers_of_word)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("page_numbers_screen"),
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
                title = stringResource(R.string.tool_page_numbers),
                backTestTag = "page_numbers_back_button",
                onBack = onBack,
            )

            val source = uiState.source
            if (source == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ManageEmptyPickCard(
                        icon = Icons.Filled.FormatListNumbered,
                        iconTint = ToolScanBlue,
                        title = stringResource(R.string.page_numbers_empty_title),
                        body = stringResource(R.string.page_numbers_empty_body),
                        isImporting = uiState.isImporting,
                        onPickFromDevice = onPickFromDevice,
                        onPickFromMyDocs = { showMyDocsSheet = true },
                        testTagPrefix = "page_numbers",
                    )
                }
            } else {
                val sampleTotal = source.pageCount.coerceAtLeast(1)
                val sampleLabel = formatPreviewPageNumber(
                    format = config.format,
                    num = config.startNumber,
                    total = config.startNumber + sampleTotal - 1,
                    pageWord = pageWord,
                    ofWord = ofWord,
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Stage3cSourceCard(
                        source = source,
                        accentColor = ToolScanBlue,
                        onPickFromDevice = onPickFromDevice,
                        onPickFromMyDocs = { showMyDocsSheet = true },
                        testTagPrefix = "page_numbers",
                    )

                    // Live Page Preview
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
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.watermark_preview_label),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.align(Alignment.Start),
                            )
                            Box(
                                modifier = Modifier
                                    .width(150.dp)
                                    .aspectRatio(0.75f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.White)
                                    .border(1.dp, Color(0xFFD6DCE0), RoundedCornerShape(8.dp))
                                    .padding(10.dp),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(vertical = 18.dp),
                                    verticalArrangement = Arrangement.spacedBy(7.dp),
                                ) {
                                    repeat(6) { idx ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(if (idx % 2 == 1) 0.72f else 0.94f)
                                                .height(5.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(Color(0xFFECEFF1)),
                                        )
                                    }
                                }
                                val align = when (config.position) {
                                    PageNumberPosition.TOP_LEFT -> Alignment.TopStart
                                    PageNumberPosition.TOP_CENTER -> Alignment.TopCenter
                                    PageNumberPosition.TOP_RIGHT -> Alignment.TopEnd
                                    PageNumberPosition.BOTTOM_LEFT -> Alignment.BottomStart
                                    PageNumberPosition.BOTTOM_CENTER -> Alignment.BottomCenter
                                    PageNumberPosition.BOTTOM_RIGHT -> Alignment.BottomEnd
                                }
                                Text(
                                    text = sampleLabel,
                                    fontSize = when (config.fontSize) {
                                        StampFontSize.SMALL -> 9.sp
                                        StampFontSize.NORMAL -> 11.sp
                                        StampFontSize.LARGE -> 13.sp
                                    },
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.align(align),
                                )
                            }
                        }
                    }

                    // Options Card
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
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.page_numbers_position_label),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                PageNumberPosition.entries.forEach { pos ->
                                    FilterChip(
                                        selected = config.position == pos,
                                        onClick = { onUpdateConfig { it.copy(position = pos) } },
                                        label = { Text(stringResource(pageNumberPosLabelRes(pos))) },
                                        colors = stage3cFilterChipColors(),
                                        modifier = Modifier.testTag("page_num_pos_${pos.name.lowercase()}"),
                                    )
                                }
                            }

                            // Start Number Stepper
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.page_numbers_start_label),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, extended.cardBorder),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                onUpdateConfig {
                                                    it.copy(startNumber = (it.startNumber - 1).coerceAtLeast(1))
                                                }
                                            },
                                            enabled = config.startNumber > 1,
                                            modifier = Modifier
                                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                                .testTag("page_num_start_dec"),
                                        ) {
                                            Icon(Icons.Filled.Remove, contentDescription = "Decrease")
                                        }
                                        Text(
                                            text = config.startNumber.toString(),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .widthIn(min = 36.dp)
                                                .testTag("page_num_start_value"),
                                            textAlign = TextAlign.Center,
                                        )
                                        IconButton(
                                            onClick = {
                                                onUpdateConfig {
                                                    it.copy(startNumber = (it.startNumber + 1).coerceAtMost(9999))
                                                }
                                            },
                                            modifier = Modifier
                                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                                .testTag("page_num_start_inc"),
                                        ) {
                                            Icon(Icons.Filled.Add, contentDescription = "Increase")
                                        }
                                    }
                                }
                            }

                            // Format Chips
                            Text(
                                text = stringResource(R.string.page_numbers_format_label),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                PageNumberFormat.entries.forEach { fmt ->
                                    val label = formatPreviewPageNumber(
                                        format = fmt,
                                        num = config.startNumber,
                                        total = config.startNumber + sampleTotal - 1,
                                        pageWord = pageWord,
                                        ofWord = ofWord,
                                    )
                                    FilterChip(
                                        selected = config.format == fmt,
                                        onClick = { onUpdateConfig { it.copy(format = fmt) } },
                                        label = { Text(label) },
                                        colors = stage3cFilterChipColors(),
                                        modifier = Modifier.testTag("page_num_fmt_${fmt.name.lowercase()}"),
                                    )
                                }
                            }

                            // Font Size
                            Text(
                                text = stringResource(R.string.page_numbers_font_size_label),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            StampFontSizeRow(
                                selected = config.fontSize,
                                onSelect = { sz -> onUpdateConfig { it.copy(fontSize = sz) } },
                                testTagPrefix = "page_num_size",
                            )
                        }
                    }

                    OutlinedTextField(
                        value = uiState.outputFileName,
                        onValueChange = onOutputFileNameChange,
                        label = { Text(stringResource(R.string.manage_output_filename_label)) },
                        suffix = { Text(".pdf") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("page_numbers_filename_input"),
                    )

                    Text(
                        text = stringResource(R.string.manage_new_file_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Button(
                        onClick = onApplyClick,
                        enabled = !uiState.isProcessing,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .testTag("page_numbers_apply_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FormatListNumbered,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.page_numbers_action_button),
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
fun HeaderFooterScreen(
    uiState: HeaderFooterUiState,
    myDocuments: List<MyDocumentFileItem>,
    onBack: () -> Unit,
    onPickFromDevice: () -> Unit,
    onPickLocalFile: (File) -> Unit,
    onUpdateConfig: ((HeaderFooterConfig) -> HeaderFooterConfig) -> Unit,
    onOutputFileNameChange: (String) -> Unit,
    onApplyClick: () -> Unit,
    onCancelJob: () -> Unit,
    onOpenSaved: () -> Unit,
    onMailSaved: () -> Unit,
    onShareSaved: () -> Unit,
    onRenameSaved: (File, String, (Boolean, File?) -> Unit) -> Unit,
    onDismissSaved: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    var showMyDocsSheet by remember { mutableStateOf(false) }
    val config = uiState.config

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("header_footer_screen"),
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
                title = stringResource(R.string.tool_header_footer),
                backTestTag = "header_footer_back_button",
                onBack = onBack,
            )

            val source = uiState.source
            if (source == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ManageEmptyPickCard(
                        icon = Icons.Filled.ViewAgenda,
                        iconTint = ToolSplitPurple,
                        title = stringResource(R.string.header_footer_empty_title),
                        body = stringResource(R.string.header_footer_empty_body),
                        isImporting = uiState.isImporting,
                        onPickFromDevice = onPickFromDevice,
                        onPickFromMyDocs = { showMyDocsSheet = true },
                        testTagPrefix = "header_footer",
                    )
                }
            } else {
                val canApply = !uiState.isProcessing &&
                    (config.headerText.isNotBlank() || config.footerText.isNotBlank())

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Stage3cSourceCard(
                        source = source,
                        accentColor = ToolSplitPurple,
                        onPickFromDevice = onPickFromDevice,
                        onPickFromMyDocs = { showMyDocsSheet = true },
                        testTagPrefix = "header_footer",
                    )

                    // Live Preview Card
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
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.watermark_preview_label),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.align(Alignment.Start),
                            )
                            Box(
                                modifier = Modifier
                                    .width(160.dp)
                                    .aspectRatio(0.75f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.White)
                                    .border(1.dp, Color(0xFFD6DCE0), RoundedCornerShape(8.dp))
                                    .padding(10.dp),
                            ) {
                                val textColor = Color(config.colorPreset.argb)
                                val previewSp = when (config.fontSize) {
                                    StampFontSize.SMALL -> 8.sp
                                    StampFontSize.NORMAL -> 10.sp
                                    StampFontSize.LARGE -> 12.sp
                                }
                                if (config.headerText.isNotBlank()) {
                                    Text(
                                        text = config.headerText,
                                        fontSize = previewSp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = textColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = config.headerAlignment.toComposeAlign(),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .align(Alignment.TopCenter),
                                    )
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(vertical = 22.dp),
                                    verticalArrangement = Arrangement.spacedBy(7.dp),
                                ) {
                                    repeat(5) { idx ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(if (idx % 2 == 1) 0.7f else 0.92f)
                                                .height(5.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(Color(0xFFECEFF1)),
                                        )
                                    }
                                }
                                if (config.footerText.isNotBlank()) {
                                    Text(
                                        text = config.footerText,
                                        fontSize = previewSp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = textColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = config.footerAlignment.toComposeAlign(),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .align(Alignment.BottomCenter),
                                    )
                                }
                            }
                        }
                    }

                    // Header & Footer inputs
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
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            OutlinedTextField(
                                value = config.headerText,
                                onValueChange = { v -> onUpdateConfig { it.copy(headerText = v) } },
                                label = { Text(stringResource(R.string.header_footer_header_label)) },
                                placeholder = { Text(stringResource(R.string.header_footer_header_hint)) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("header_text_input"),
                            )
                            Text(
                                text = stringResource(R.string.header_footer_header_align),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            AlignmentRow(
                                selected = config.headerAlignment,
                                onSelect = { al -> onUpdateConfig { it.copy(headerAlignment = al) } },
                                testTagPrefix = "header_align",
                            )

                            OutlinedTextField(
                                value = config.footerText,
                                onValueChange = { v -> onUpdateConfig { it.copy(footerText = v) } },
                                label = { Text(stringResource(R.string.header_footer_footer_label)) },
                                placeholder = { Text(stringResource(R.string.header_footer_footer_hint)) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("footer_text_input"),
                            )
                            Text(
                                text = stringResource(R.string.header_footer_footer_align),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            AlignmentRow(
                                selected = config.footerAlignment,
                                onSelect = { al -> onUpdateConfig { it.copy(footerAlignment = al) } },
                                testTagPrefix = "footer_align",
                            )

                            Text(
                                text = stringResource(R.string.page_numbers_font_size_label),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            StampFontSizeRow(
                                selected = config.fontSize,
                                onSelect = { sz -> onUpdateConfig { it.copy(fontSize = sz) } },
                                testTagPrefix = "header_footer_size",
                            )

                            Text(
                                text = stringResource(R.string.watermark_color_label),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            WatermarkColorSwatchRow(
                                selected = config.colorPreset,
                                onSelect = { c -> onUpdateConfig { it.copy(colorPreset = c) } },
                                testTagPrefix = "header_footer_color",
                            )
                        }
                    }

                    OutlinedTextField(
                        value = uiState.outputFileName,
                        onValueChange = onOutputFileNameChange,
                        label = { Text(stringResource(R.string.manage_output_filename_label)) },
                        suffix = { Text(".pdf") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("header_footer_filename_input"),
                    )

                    Text(
                        text = stringResource(R.string.manage_new_file_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Button(
                        onClick = onApplyClick,
                        enabled = canApply,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .testTag("header_footer_apply_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ViewAgenda,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.header_footer_action_button),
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
private fun StampFontSizeRow(
    selected: StampFontSize,
    onSelect: (StampFontSize) -> Unit,
    testTagPrefix: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        StampFontSize.entries.forEach { size ->
            val labelRes = when (size) {
                StampFontSize.SMALL -> R.string.stamp_size_small
                StampFontSize.NORMAL -> R.string.stamp_size_normal
                StampFontSize.LARGE -> R.string.stamp_size_large
            }
            FilterChip(
                selected = selected == size,
                onClick = { onSelect(size) },
                label = { Text(stringResource(labelRes)) },
                colors = stage3cFilterChipColors(),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 42.dp)
                    .testTag("${testTagPrefix}_${size.name.lowercase()}"),
            )
        }
    }
}

@Composable
private fun AlignmentRow(
    selected: HorizontalAlignmentOption,
    onSelect: (HorizontalAlignmentOption) -> Unit,
    testTagPrefix: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HorizontalAlignmentOption.entries.forEach { align ->
            val labelRes = when (align) {
                HorizontalAlignmentOption.LEFT -> R.string.align_left
                HorizontalAlignmentOption.CENTER -> R.string.align_center
                HorizontalAlignmentOption.RIGHT -> R.string.align_right
            }
            FilterChip(
                selected = selected == align,
                onClick = { onSelect(align) },
                label = { Text(stringResource(labelRes)) },
                colors = stage3cFilterChipColors(),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 42.dp)
                    .testTag("${testTagPrefix}_${align.name.lowercase()}"),
            )
        }
    }
}

private fun HorizontalAlignmentOption.toComposeAlign(): TextAlign = when (this) {
    HorizontalAlignmentOption.LEFT -> TextAlign.Start
    HorizontalAlignmentOption.CENTER -> TextAlign.Center
    HorizontalAlignmentOption.RIGHT -> TextAlign.End
}

private fun pageNumberPosLabelRes(pos: PageNumberPosition): Int = when (pos) {
    PageNumberPosition.TOP_LEFT -> R.string.page_numbers_pos_tl
    PageNumberPosition.TOP_CENTER -> R.string.page_numbers_pos_tc
    PageNumberPosition.TOP_RIGHT -> R.string.page_numbers_pos_tr
    PageNumberPosition.BOTTOM_LEFT -> R.string.page_numbers_pos_bl
    PageNumberPosition.BOTTOM_CENTER -> R.string.page_numbers_pos_bc
    PageNumberPosition.BOTTOM_RIGHT -> R.string.page_numbers_pos_br
}

private fun formatPreviewPageNumber(
    format: PageNumberFormat,
    num: Int,
    total: Int,
    pageWord: String,
    ofWord: String,
): String = when (format) {
    PageNumberFormat.NUMBER_ONLY -> "$num"
    PageNumberFormat.PAGE_N -> "$pageWord $num"
    PageNumberFormat.N_SLASH_TOTAL -> "$num / $total"
    PageNumberFormat.PAGE_N_OF_TOTAL -> "$pageWord $num $ofWord $total"
    PageNumberFormat.DASH_N_DASH -> "- $num -"
}
