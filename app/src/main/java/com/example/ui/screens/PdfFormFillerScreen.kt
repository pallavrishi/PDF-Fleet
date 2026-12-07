package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.stage5a.FormFieldType
import com.example.stage5a.FormFillerUiState
import com.example.stage5a.PdfFormFieldItem
import com.example.ui.MyDocumentFileItem
import com.example.ui.theme.LocalSmartDocColors
import com.example.ui.theme.ToolIdCardEmerald
import java.io.File

@Composable
fun PdfFormFillerScreen(
    uiState: FormFillerUiState,
    myDocuments: List<MyDocumentFileItem>,
    onBack: () -> Unit,
    onPickFromDevice: () -> Unit,
    onPickLocalFile: (File) -> Unit,
    onUpdateTextField: (String, String) -> Unit,
    onUpdateCheckbox: (String, Boolean) -> Unit,
    onUpdateSelection: (String, String) -> Unit,
    onFlattenChange: (Boolean) -> Unit,
    onOutputFileNameChange: (String) -> Unit,
    onOpenInEditorInstead: (File, String) -> Unit,
    onSaveClick: () -> Unit,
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
            .testTag("form_filler_screen"),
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
                title = stringResource(R.string.tool_form_filler),
                backTestTag = "form_filler_back_button",
                onBack = onBack,
            )

            val source = uiState.source
            if (source == null) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    ManageEmptyPickCard(
                        icon = Icons.Filled.Assignment,
                        iconTint = ToolIdCardEmerald,
                        title = stringResource(R.string.form_filler_empty_title),
                        body = stringResource(R.string.form_filler_empty_body),
                        isImporting = uiState.isImporting,
                        onPickFromDevice = onPickFromDevice,
                        onPickFromMyDocs = { showMyDocsSheet = true },
                        testTagPrefix = "form_filler",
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
                        accentColor = ToolIdCardEmerald,
                        onPickFromDevice = onPickFromDevice,
                        onPickFromMyDocs = { showMyDocsSheet = true },
                        testTagPrefix = "form_filler",
                    )

                    if (uiState.hasInspected && uiState.fields.isEmpty()) {
                        // Honest empty state + offer to open in PDF Editor to add text instead
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("form_filler_no_fields_card"),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            ),
                            border = BorderStroke(1.dp, extended.cardBorder),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Assignment,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(44.dp),
                                )
                                Text(
                                    text = stringResource(R.string.form_filler_no_fields_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = stringResource(R.string.form_filler_no_fields_body),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                                Button(
                                    onClick = { onOpenInEditorInstead(source.file, source.displayName) },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = Color.White,
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 50.dp)
                                        .testTag("form_filler_open_editor_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.EditNote,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.form_filler_open_in_editor),
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    } else if (uiState.fields.isNotEmpty()) {
                        Stage5aNoticeBanner(
                            title = stringResource(R.string.form_filler_detected_count, uiState.fields.size),
                            body = stringResource(R.string.form_filler_detected_hint),
                            isWarning = false,
                            testTag = "form_filler_detected_banner",
                        )

                        uiState.fields.forEachIndexed { index, field ->
                            FormFieldEditorCard(
                                field = field,
                                index = index,
                                onTextChange = { onUpdateTextField(field.fullyQualifiedName, it) },
                                onCheckedChange = { onUpdateCheckbox(field.fullyQualifiedName, it) },
                                onSelectOption = { onUpdateSelection(field.fullyQualifiedName, it) },
                            )
                        }

                        // Optional flatten toggle
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            ),
                            border = BorderStroke(1.dp, extended.cardBorder),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.form_filler_flatten_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(R.string.form_filler_flatten_desc),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = uiState.flattenOnSave,
                                    onCheckedChange = onFlattenChange,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                                    ),
                                    modifier = Modifier.testTag("form_filler_flatten_switch"),
                                )
                            }
                        }

                        Stage5aOutputNameCard(
                            fileName = uiState.outputFileName,
                            onFileNameChange = onOutputFileNameChange,
                            testTag = "form_filler_output_name_input",
                        )

                        Button(
                            onClick = onSaveClick,
                            enabled = !uiState.isProcessing,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = Color.White,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 52.dp)
                                .testTag("form_filler_save_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Save,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.form_filler_save_action),
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        OutlinedButton(
                            onClick = { onOpenInEditorInstead(source.file, source.displayName) },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, extended.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("form_filler_secondary_editor_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.EditNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.form_filler_open_in_editor),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))
                }
            }
        }
    }

    if (showMyDocsSheet) {
        MyDocumentsPickerSheet(
            documents = myDocuments,
            onSelectFile = { file ->
                showMyDocsSheet = false
                onPickLocalFile(file)
            },
            onDismiss = { showMyDocsSheet = false },
        )
    }

    val progress = uiState.progress
    if (uiState.isProcessing && progress != null) {
        Stage5aProgressDialog(
            progress = progress,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FormFieldEditorCard(
    field: PdfFormFieldItem,
    index: Int,
    onTextChange: (String) -> Unit,
    onCheckedChange: (Boolean) -> Unit,
    onSelectOption: (String) -> Unit,
) {
    val extended = LocalSmartDocColors.current
    val typeBadgeRes = when (field.type) {
        FormFieldType.TEXT -> R.string.form_field_type_text
        FormFieldType.CHECKBOX -> R.string.form_field_type_checkbox
        FormFieldType.RADIO -> R.string.form_field_type_radio
        FormFieldType.DROPDOWN -> R.string.form_field_type_dropdown
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("form_field_card_$index"),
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
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = field.displayLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (field.pageIndex >= 0) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                text = stringResource(R.string.stage5a_page_badge, field.pageIndex + 1),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = extended.inputFill,
                    ) {
                        Text(
                            text = stringResource(typeBadgeRes),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            if (field.isReadOnly) {
                Text(
                    text = stringResource(R.string.form_field_readonly_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            when (field.type) {
                FormFieldType.TEXT -> {
                    OutlinedTextField(
                        value = field.textValue,
                        onValueChange = onTextChange,
                        enabled = !field.isReadOnly,
                        singleLine = !field.isMultiline,
                        minLines = if (field.isMultiline) 3 else 1,
                        maxLines = if (field.isMultiline) 6 else 1,
                        placeholder = { Text(stringResource(R.string.form_field_text_placeholder)) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("form_field_text_$index"),
                    )
                }

                FormFieldType.CHECKBOX -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !field.isReadOnly) {
                                onCheckedChange(!field.isChecked)
                            }
                            .padding(horizontal = 4.dp)
                            .testTag("form_field_checkbox_$index"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = field.isChecked,
                            onCheckedChange = if (field.isReadOnly) null else onCheckedChange,
                            colors = CheckboxDefaults.colors(
                                checkedColor = MaterialTheme.colorScheme.primary,
                                checkmarkColor = Color.White,
                            ),
                        )
                        Text(
                            text = stringResource(
                                if (field.isChecked) R.string.form_field_checked else R.string.form_field_unchecked,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                FormFieldType.RADIO -> {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        field.options.forEachIndexed { optIdx, option ->
                            val isSelected = field.selectedOption == option.exportValue
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(enabled = !field.isReadOnly) {
                                        onSelectOption(option.exportValue)
                                    }
                                    .padding(horizontal = 4.dp)
                                    .testTag("form_field_radio_${index}_$optIdx"),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = if (field.isReadOnly) null else {
                                        { onSelectOption(option.exportValue) }
                                    },
                                    colors = RadioButtonDefaults.colors(
                                        selectedColor = MaterialTheme.colorScheme.primary,
                                    ),
                                )
                                Text(
                                    text = option.displayLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }

                FormFieldType.DROPDOWN -> {
                    var expanded by remember { mutableStateOf(false) }
                    val selectedDisplay = field.options.firstOrNull {
                        it.exportValue == field.selectedOption || it.displayLabel == field.selectedOption
                    }?.displayLabel ?: field.selectedOption

                    ExposedDropdownMenuBox(
                        expanded = expanded && !field.isReadOnly,
                        onExpandedChange = {
                            if (!field.isReadOnly) expanded = !expanded
                        },
                    ) {
                        OutlinedTextField(
                            value = selectedDisplay,
                            onValueChange = {},
                            readOnly = true,
                            enabled = !field.isReadOnly,
                            placeholder = { Text(stringResource(R.string.form_field_dropdown_placeholder)) },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                                .testTag("form_field_dropdown_$index"),
                        )
                        ExposedDropdownMenu(
                            expanded = expanded && !field.isReadOnly,
                            onDismissRequest = { expanded = false },
                        ) {
                            field.options.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.displayLabel) },
                                    onClick = {
                                        onSelectOption(option.exportValue)
                                        expanded = false
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
