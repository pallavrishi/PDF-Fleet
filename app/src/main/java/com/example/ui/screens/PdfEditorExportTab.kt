package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.convert.CompressionLevel
import com.example.editor.EditorExportOptions
import com.example.ui.components.SafeCardDialog
import com.example.ui.theme.LocalSmartDocColors

@Composable
fun ExportTabContextualBar(
    exportOptions: EditorExportOptions,
    onOpenExportOptions: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val activeBadges = buildList {
            if (exportOptions.compressEnabled) add(stringResource(R.string.editor_export_badge_compress))
            if (exportOptions.passwordProtectEnabled) add(stringResource(R.string.editor_export_badge_password))
            if (exportOptions.flattenAnnotations) add(stringResource(R.string.editor_export_badge_flatten))
        }
        Text(
            text = if (activeBadges.isEmpty()) {
                stringResource(R.string.editor_export_never_overwrites_note)
            } else {
                activeBadges.joinToString(" • ")
            },
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (activeBadges.isNotEmpty()) FontWeight.SemiBold else FontWeight.Normal,
            color = if (activeBadges.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .clickable(onClick = onOpenExportOptions)
                .testTag("editor_export_open_options_pill"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = stringResource(R.string.editor_export_options_button),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

@Composable
fun ExportTabToolsRow(
    exportOptions: EditorExportOptions,
    onSaveAsNewPdf: () -> Unit,
    onPreview: () -> Unit,
    onOpenExportOptions: () -> Unit,
    onShare: () -> Unit,
    onPrint: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EditorActionDockChip(
            label = stringResource(R.string.editor_action_save_as_new_pdf),
            icon = Icons.Filled.Save,
            selected = true,
            onClick = onSaveAsNewPdf,
            testTag = "editor_export_save_new_chip",
        )
        EditorActionDockChip(
            label = stringResource(R.string.editor_export_action_preview),
            icon = Icons.Filled.Visibility,
            onClick = onPreview,
            testTag = "editor_export_preview_chip",
        )
        EditorActionDockChip(
            label = stringResource(R.string.editor_export_action_compress),
            icon = Icons.Filled.Compress,
            selected = exportOptions.compressEnabled,
            onClick = onOpenExportOptions,
            testTag = "editor_export_compress_chip",
        )
        EditorActionDockChip(
            label = stringResource(R.string.editor_export_action_password),
            icon = Icons.Filled.Lock,
            selected = exportOptions.passwordProtectEnabled,
            onClick = onOpenExportOptions,
            testTag = "editor_export_password_chip",
        )
        EditorActionDockChip(
            label = stringResource(R.string.editor_export_action_flatten),
            icon = Icons.Filled.Layers,
            selected = exportOptions.flattenAnnotations,
            onClick = onOpenExportOptions,
            testTag = "editor_export_flatten_chip",
        )
        EditorActionDockChip(
            label = stringResource(R.string.file_action_share),
            icon = Icons.Filled.Share,
            onClick = onShare,
            testTag = "editor_export_share_chip",
        )
        EditorActionDockChip(
            label = stringResource(R.string.viewer_action_print),
            icon = Icons.Filled.Print,
            onClick = onPrint,
            testTag = "editor_export_print_chip",
        )
    }
}

@Composable
fun EditorExportSheetDialog(
    outputFileName: String,
    exportOptions: EditorExportOptions,
    onOutputFileNameChange: (String) -> Unit,
    onUpdateOptions: ((EditorExportOptions) -> EditorExportOptions) -> Unit,
    onPreview: () -> Unit,
    onSaveAsNewPdf: () -> Unit,
    onShare: () -> Unit,
    onPrint: () -> Unit,
    onDismiss: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    var confirmPassword by remember(exportOptions.passwordProtectEnabled) {
        mutableStateOf(exportOptions.password)
    }
    var showPassword by remember { mutableStateOf(false) }
    val passwordMismatch = exportOptions.passwordProtectEnabled &&
        confirmPassword.isNotEmpty() &&
        confirmPassword != exportOptions.password
    val passwordInvalid = exportOptions.passwordProtectEnabled &&
        (exportOptions.password.isBlank() || confirmPassword != exportOptions.password)

    SafeCardDialog(
        onDismissRequest = onDismiss,
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, extended.cardBorder),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .testTag("editor_export_options_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.editor_export_sheet_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.editor_export_never_overwrites_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                OutlinedTextField(
                    value = outputFileName,
                    onValueChange = onOutputFileNameChange,
                    singleLine = true,
                    label = { Text(stringResource(R.string.editor_output_filename_label)) },
                    suffix = { Text(".pdf") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_export_filename_input"),
                )

                HorizontalDivider(color = extended.cardBorder)

                // 1. Compress toggle & level chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.editor_export_compress_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.editor_export_compress_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = exportOptions.compressEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateOptions { it.copy(compressEnabled = enabled) }
                        },
                        modifier = Modifier.testTag("editor_export_compress_switch"),
                    )
                }

                if (exportOptions.compressEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            CompressionLevel.LOW to R.string.compress_level_low,
                            CompressionLevel.BALANCED to R.string.compress_level_balanced,
                            CompressionLevel.HIGH to R.string.compress_level_high,
                        ).forEach { (level, labelRes) ->
                            val selected = exportOptions.compressionLevel == level
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else extended.cardBorder,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 42.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onUpdateOptions { it.copy(compressionLevel = level) }
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(labelRes),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = extended.cardBorder)

                // 2. Password Protect toggle & fields
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.editor_export_password_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.editor_export_password_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = exportOptions.passwordProtectEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateOptions {
                                it.copy(
                                    passwordProtectEnabled = enabled,
                                    password = if (enabled) it.password else "",
                                )
                            }
                            if (!enabled) confirmPassword = ""
                        },
                        modifier = Modifier.testTag("editor_export_password_switch"),
                    )
                }

                if (exportOptions.passwordProtectEnabled) {
                    OutlinedTextField(
                        value = exportOptions.password,
                        onValueChange = { pwd ->
                            onUpdateOptions { it.copy(password = pwd) }
                        },
                        singleLine = true,
                        label = { Text(stringResource(R.string.dialog_set_password)) },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = null,
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_export_password_input"),
                    )
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.dialog_confirm_password)) },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        isError = passwordMismatch,
                        supportingText = if (passwordMismatch) {
                            { Text(stringResource(R.string.dialog_password_mismatch)) }
                        } else {
                            null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_export_confirm_password_input"),
                    )
                }

                HorizontalDivider(color = extended.cardBorder)

                // 3. Flatten Annotations toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.editor_export_flatten_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.editor_export_flatten_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = exportOptions.flattenAnnotations,
                        onCheckedChange = { enabled ->
                            onUpdateOptions { it.copy(flattenAnnotations = enabled) }
                        },
                        modifier = Modifier.testTag("editor_export_flatten_switch"),
                    )
                }

                HorizontalDivider(color = extended.cardBorder)

                // Quick actions: Preview, Share, Print
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onPreview()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 46.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.editor_export_action_preview),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onShare()
                        },
                        enabled = !passwordInvalid,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 46.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.file_action_share),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onPrint()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 46.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Print,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.viewer_action_print),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // Primary Save as New PDF button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(0.7f)
                            .defaultMinSize(minHeight = 50.dp),
                    ) {
                        Text(stringResource(R.string.action_close))
                    }
                    Button(
                        onClick = {
                            onDismiss()
                            onSaveAsNewPdf()
                        },
                        enabled = !passwordInvalid,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .weight(1.3f)
                            .defaultMinSize(minHeight = 50.dp)
                            .testTag("editor_export_dialog_save_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Save,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.editor_action_save_as_new_pdf),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
