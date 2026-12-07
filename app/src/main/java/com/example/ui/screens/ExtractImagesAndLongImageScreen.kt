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
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PhotoSizeSelectLarge
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.WarningAmber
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.convert.PdfImageFormat
import com.example.tools.ExtractImagesUiState
import com.example.tools.LONG_IMAGE_MAX_PAGES
import com.example.tools.LongImageUiState
import com.example.tools.PrintPdfUiState
import com.example.ui.MyDocumentFileItem
import com.example.ui.theme.LocalSmartDocColors
import com.example.ui.theme.SmartWarningLight
import com.example.ui.theme.ToolConvertCoral
import com.example.ui.theme.ToolLockTealDark
import com.example.ui.theme.ToolOcrAmber
import java.io.File

@Composable
fun ExtractImagesScreen(
    uiState: ExtractImagesUiState,
    myDocuments: List<MyDocumentFileItem>,
    onBack: () -> Unit,
    onPickFromDevice: () -> Unit,
    onPickLocalFile: (File) -> Unit,
    onOutputBaseNameChange: (String) -> Unit,
    onExtractClick: () -> Unit,
    onCancelJob: () -> Unit,
    onOpenSaved: () -> Unit,
    onMailSaved: () -> Unit,
    onShareSaved: () -> Unit,
    onRenameSaved: (File, String, (Boolean, File?) -> Unit) -> Unit,
    onDismissSaved: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    var showMyDocsSheet by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("extract_images_screen"),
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
                title = stringResource(R.string.tool_extract_images),
                backTestTag = "extract_images_back_button",
                onBack = onBack,
            )

            val source = uiState.source
            if (source == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ManageEmptyPickCard(
                        icon = Icons.Filled.Collections,
                        iconTint = ToolOcrAmber,
                        title = stringResource(R.string.extract_images_empty_title),
                        body = stringResource(R.string.extract_images_empty_body),
                        isImporting = uiState.isImporting,
                        onPickFromDevice = onPickFromDevice,
                        onPickFromMyDocs = { showMyDocsSheet = true },
                        testTagPrefix = "extract_images",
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
                    Stage3cSourceCard(
                        source = source,
                        accentColor = ToolOcrAmber,
                        onPickFromDevice = onPickFromDevice,
                        onPickFromMyDocs = { showMyDocsSheet = true },
                        testTagPrefix = "extract_images",
                    )

                    // Info note card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, extended.cardBorder),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = stringResource(R.string.extract_images_info_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (uiState.noImagesFoundNotice) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("extract_images_none_card"),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = SmartWarningLight.copy(alpha = 0.12f),
                            ),
                            border = BorderStroke(1.dp, SmartWarningLight.copy(alpha = 0.45f)),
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
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = stringResource(R.string.extract_images_none_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(R.string.extract_images_none_body),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = uiState.outputBaseName,
                        onValueChange = onOutputBaseNameChange,
                        label = { Text(stringResource(R.string.manage_output_filename_label)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("extract_images_filename_input"),
                    )

                    Button(
                        onClick = onExtractClick,
                        enabled = !uiState.isProcessing,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .testTag("extract_images_action_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Collections,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.extract_images_action_button),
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
fun LongImageScreen(
    uiState: LongImageUiState,
    myDocuments: List<MyDocumentFileItem>,
    onBack: () -> Unit,
    onPickFromDevice: () -> Unit,
    onPickLocalFile: (File) -> Unit,
    onRangeChange: (Int, Int) -> Unit,
    onFormatChange: (PdfImageFormat) -> Unit,
    onOutputFileNameChange: (String) -> Unit,
    onCreateClick: () -> Unit,
    onCancelJob: () -> Unit,
    onOpenSaved: () -> Unit,
    onMailSaved: () -> Unit,
    onShareSaved: () -> Unit,
    onRenameSaved: (File, String, (Boolean, File?) -> Unit) -> Unit,
    onDismissSaved: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    var showMyDocsSheet by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("long_image_screen"),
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
                title = stringResource(R.string.tool_long_image),
                backTestTag = "long_image_back_button",
                onBack = onBack,
            )

            val source = uiState.source
            if (source == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ManageEmptyPickCard(
                        icon = Icons.Filled.PhotoSizeSelectLarge,
                        iconTint = ToolConvertCoral,
                        title = stringResource(R.string.long_image_empty_title),
                        body = stringResource(R.string.long_image_empty_body),
                        isImporting = uiState.isImporting,
                        onPickFromDevice = onPickFromDevice,
                        onPickFromMyDocs = { showMyDocsSheet = true },
                        testTagPrefix = "long_image",
                    )
                }
            } else {
                val canCreate = !uiState.isProcessing &&
                    uiState.selectedPageCount > 0 &&
                    !uiState.exceedsSafeLimit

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
                        accentColor = ToolConvertCoral,
                        onPickFromDevice = onPickFromDevice,
                        onPickFromMyDocs = { showMyDocsSheet = true },
                        testTagPrefix = "long_image",
                    )

                    if (uiState.sourceExceedsSafeLimit) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("long_image_limit_warning_card"),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = SmartWarningLight.copy(alpha = 0.14f),
                            ),
                            border = BorderStroke(1.dp, SmartWarningLight.copy(alpha = 0.5f)),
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
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = stringResource(
                                            R.string.long_image_limit_warning_title,
                                            LONG_IMAGE_MAX_PAGES,
                                        ),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.long_image_limit_warning_body,
                                            source.pageCount,
                                            LONG_IMAGE_MAX_PAGES,
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    // Page Range & Format Card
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
                                text = stringResource(
                                    R.string.long_image_range_label,
                                    uiState.selectedPageCount,
                                    LONG_IMAGE_MAX_PAGES,
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                PageStepperBox(
                                    label = stringResource(R.string.long_image_from_page),
                                    value = uiState.startPage,
                                    minValue = 1,
                                    maxValue = source.pageCount,
                                    onValueChange = { newStart ->
                                        onRangeChange(newStart, maxOf(newStart, uiState.endPage))
                                    },
                                    testTagPrefix = "long_img_start",
                                    modifier = Modifier.weight(1f),
                                )
                                PageStepperBox(
                                    label = stringResource(R.string.long_image_to_page),
                                    value = uiState.endPage,
                                    minValue = uiState.startPage,
                                    maxValue = source.pageCount,
                                    onValueChange = { newEnd ->
                                        onRangeChange(uiState.startPage, newEnd)
                                    },
                                    testTagPrefix = "long_img_end",
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            if (uiState.exceedsSafeLimit) {
                                Text(
                                    text = stringResource(
                                        R.string.long_image_range_exceeded,
                                        uiState.selectedPageCount,
                                        LONG_IMAGE_MAX_PAGES,
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.testTag("long_image_exceeded_error"),
                                )
                            }

                            Text(
                                text = stringResource(R.string.pdf_to_img_format_label),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                FilterChip(
                                    selected = uiState.format == PdfImageFormat.JPG,
                                    onClick = { onFormatChange(PdfImageFormat.JPG) },
                                    label = { Text(stringResource(R.string.pdf_to_img_format_jpg)) },
                                    colors = stage3cFilterChipColors(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 44.dp)
                                        .testTag("long_img_fmt_jpg"),
                                )
                                FilterChip(
                                    selected = uiState.format == PdfImageFormat.PNG,
                                    onClick = { onFormatChange(PdfImageFormat.PNG) },
                                    label = { Text(stringResource(R.string.pdf_to_img_format_png)) },
                                    colors = stage3cFilterChipColors(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 44.dp)
                                        .testTag("long_img_fmt_png"),
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = uiState.outputFileName,
                        onValueChange = onOutputFileNameChange,
                        label = { Text(stringResource(R.string.manage_output_filename_label)) },
                        suffix = { Text(".${uiState.format.extension}") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("long_image_filename_input"),
                    )

                    Button(
                        onClick = onCreateClick,
                        enabled = canCreate,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .testTag("long_image_create_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PhotoSizeSelectLarge,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(
                                R.string.long_image_action_button,
                                uiState.selectedPageCount,
                            ),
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
            isLongImage = true,
            onOpen = onOpenSaved,
            onMail = onMailSaved,
            onShare = onShareSaved,
            onRenameFile = onRenameSaved,
            onDismiss = onDismissSaved,
        )
    }
}

@Composable
fun PrintPdfToolScreen(
    uiState: PrintPdfUiState,
    myDocuments: List<MyDocumentFileItem>,
    onBack: () -> Unit,
    onPickFromDevice: () -> Unit,
    onPickLocalFile: (File) -> Unit,
    onPrintNow: (File, String, Int) -> Unit,
) {
    val extended = LocalSmartDocColors.current
    var showMyDocsSheet by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("print_pdf_tool_screen"),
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
                title = stringResource(R.string.tool_print_pdf),
                backTestTag = "print_pdf_back_button",
                onBack = onBack,
            )

            val source = uiState.source
            if (source == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ManageEmptyPickCard(
                        icon = Icons.Filled.Print,
                        iconTint = ToolLockTealDark,
                        title = stringResource(R.string.print_pdf_empty_title),
                        body = stringResource(R.string.print_pdf_empty_body),
                        isImporting = uiState.isImporting,
                        onPickFromDevice = onPickFromDevice,
                        onPickFromMyDocs = { showMyDocsSheet = true },
                        testTagPrefix = "print_pdf",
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
                    Stage3cSourceCard(
                        source = source,
                        accentColor = ToolLockTealDark,
                        onPickFromDevice = onPickFromDevice,
                        onPickFromMyDocs = { showMyDocsSheet = true },
                        testTagPrefix = "print_pdf",
                    )

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, extended.cardBorder),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = stringResource(R.string.print_pdf_ready_note),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Button(
                        onClick = { onPrintNow(source.file, source.displayName, source.pageCount) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .testTag("print_pdf_now_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Print,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.print_pdf_action_button),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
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
}

@Composable
private fun PageStepperBox(
    label: String,
    value: Int,
    minValue: Int,
    maxValue: Int,
    onValueChange: (Int) -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier,
) {
    val extended = LocalSmartDocColors.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, extended.cardBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = { onValueChange((value - 1).coerceAtLeast(minValue)) },
                    enabled = value > minValue,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("${testTagPrefix}_dec"),
                ) {
                    Icon(Icons.Filled.Remove, contentDescription = "Decrease")
                }
                Text(
                    text = value.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("${testTagPrefix}_val"),
                )
                IconButton(
                    onClick = { onValueChange((value + 1).coerceAtMost(maxValue)) },
                    enabled = value < maxValue,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("${testTagPrefix}_inc"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Increase")
                }
            }
        }
    }
}
