package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Approval
import androidx.compose.material.icons.filled.BrandingWatermark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Rotate90DegreesCcw
import androidx.compose.material.icons.filled.Rotate90DegreesCw
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.editor.EditorColorPalettes
import com.example.editor.EditorStampPreset
import com.example.editor.EditorTool
import com.example.editor.EditorWatermarkState
import com.example.editor.ImageObject
import com.example.editor.PdfEditorObject
import com.example.editor.StampObject
import com.example.signature.SavedSignature
import com.example.signature.SignatureSourceType
import com.example.signature.SignatureStroke
import com.example.signature.TypedSignatureStyle
import com.example.tools.WatermarkColorPreset
import com.example.tools.WatermarkImageScale
import com.example.tools.WatermarkPosition
import com.example.tools.WatermarkType
import com.example.ui.components.SafeCardDialog
import com.example.ui.theme.LocalSmartDocColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SignTabContextualBar(
    selectedObject: PdfEditorObject?,
    watermark: EditorWatermarkState,
    onRotateSelectedBy: (Float) -> Unit,
    onDeleteSelected: () -> Unit,
    onEditWatermark: () -> Unit,
    onClearWatermark: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when {
            selectedObject is ImageObject && selectedObject.isSignature -> {
                Text(
                    text = stringResource(R.string.editor_sign_selected_signature_label),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                SignSmallIconButton(
                    icon = Icons.Filled.Rotate90DegreesCcw,
                    contentDescription = stringResource(R.string.editor_action_rotate_left),
                    onClick = { onRotateSelectedBy(-15f) },
                    testTag = "editor_sign_rotate_left",
                )
                SignSmallIconButton(
                    icon = Icons.Filled.Rotate90DegreesCw,
                    contentDescription = stringResource(R.string.editor_action_rotate_right),
                    onClick = { onRotateSelectedBy(15f) },
                    testTag = "editor_sign_rotate_right",
                )
                SignSmallDeleteButton(onClick = onDeleteSelected)
            }

            selectedObject is StampObject -> {
                Text(
                    text = selectedObject.text,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                SignSmallIconButton(
                    icon = Icons.Filled.Rotate90DegreesCcw,
                    contentDescription = stringResource(R.string.editor_action_rotate_left),
                    onClick = { onRotateSelectedBy(-15f) },
                    testTag = "editor_stamp_rotate_left",
                )
                SignSmallIconButton(
                    icon = Icons.Filled.Rotate90DegreesCw,
                    contentDescription = stringResource(R.string.editor_action_rotate_right),
                    onClick = { onRotateSelectedBy(15f) },
                    testTag = "editor_stamp_rotate_right",
                )
                SignSmallDeleteButton(onClick = onDeleteSelected)
            }

            selectedObject != null -> {
                Text(
                    text = stringResource(R.string.editor_selected_object_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                SignSmallDeleteButton(onClick = onDeleteSelected)
            }

            watermark.enabled -> {
                val wmLabel = if (watermark.type == WatermarkType.IMAGE) {
                    stringResource(R.string.editor_sign_watermark_image_active)
                } else {
                    stringResource(R.string.editor_sign_watermark_text_active, watermark.text)
                }
                Text(
                    text = wmLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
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
                        .clickable(onClick = onEditWatermark)
                        .testTag("editor_sign_edit_wm_pill"),
                ) {
                    Text(
                        text = stringResource(R.string.editor_sign_edit_watermark),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
                SignSmallDeleteButton(onClick = onClearWatermark)
            }

            else -> {
                Text(
                    text = stringResource(R.string.editor_sign_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
fun SignTabToolsRow(
    activeTool: EditorTool,
    hasWatermark: Boolean,
    onSelectTool: (EditorTool) -> Unit,
    onOpenSignaturePicker: () -> Unit,
    onOpenDateTimeDialog: () -> Unit,
    onOpenStampDialog: () -> Unit,
    onOpenWatermarkDialog: () -> Unit,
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
            label = stringResource(R.string.editor_tool_select),
            icon = Icons.Filled.TouchApp,
            selected = activeTool == EditorTool.SELECT,
            onClick = { onSelectTool(EditorTool.SELECT) },
            testTag = "editor_sign_select",
        )
        EditorActionDockChip(
            label = stringResource(R.string.editor_sign_tool_signature),
            icon = Icons.Filled.Draw,
            onClick = onOpenSignaturePicker,
            testTag = "editor_sign_tool_signature",
        )
        EditorActionDockChip(
            label = stringResource(R.string.editor_sign_tool_date_time),
            icon = Icons.Filled.Schedule,
            onClick = onOpenDateTimeDialog,
            testTag = "editor_sign_tool_datetime",
        )
        EditorActionDockChip(
            label = stringResource(R.string.editor_sign_tool_stamps),
            icon = Icons.Filled.Approval,
            onClick = onOpenStampDialog,
            testTag = "editor_sign_tool_stamps",
        )
        EditorActionDockChip(
            label = stringResource(R.string.editor_sign_tool_watermark),
            icon = Icons.Filled.BrandingWatermark,
            selected = hasWatermark,
            onClick = onOpenWatermarkDialog,
            testTag = "editor_sign_tool_watermark",
        )
    }
}

@Composable
fun EditorSignaturePickerDialog(
    savedSignatures: List<SavedSignature>,
    pickedImageUri: Uri?,
    loadSavedSignatureBitmap: suspend (String) -> Bitmap?,
    previewTypedSignature: suspend (String, TypedSignatureStyle, Int) -> Bitmap?,
    previewImageSignature: suspend (Uri, Boolean, Int) -> Bitmap?,
    onPickImageForSignature: () -> Unit,
    onClearPickedImage: () -> Unit,
    onPlaceSavedSignature: (SavedSignature) -> Unit,
    onPlaceDrawnSignature: (List<SignatureStroke>, Float, Float, Boolean, String) -> Unit,
    onPlaceTypedSignature: (String, TypedSignatureStyle, Int, Boolean, String) -> Unit,
    onPlaceImageSignature: (Uri, Boolean, Int, Boolean, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    var showCreator by remember { mutableStateOf(false) }
    var creatorTab by remember { mutableStateOf(SignatureSourceType.DRAW) }
    var saveToLibrary by remember { mutableStateOf(true) }
    var sigName by remember { mutableStateOf("") }
    var inkColor by remember { mutableIntStateOf(EditorColorPalettes.inkColors.first()) }
    var strokeWidthDp by remember { mutableFloatStateOf(4f) }
    var typedText by remember { mutableStateOf("") }
    var typedStyle by remember { mutableStateOf(TypedSignatureStyle.CLASSIC_SCRIPT) }
    var removeBg by remember { mutableStateOf(true) }
    var threshold by remember { mutableIntStateOf(210) }

    if (showCreator) {
        SignatureCreatorDialog(
            activeTab = creatorTab,
            signatureName = sigName,
            inkColorArgb = inkColor,
            drawStrokeWidthDp = strokeWidthDp,
            typedText = typedText,
            typedStyle = typedStyle,
            pickedImageUri = pickedImageUri,
            removeImageBackground = removeBg,
            backgroundThreshold = threshold,
            isSaving = false,
            primaryActionLabel = stringResource(R.string.editor_sign_place_on_page),
            showNameField = saveToLibrary,
            onSelectTab = { creatorTab = it },
            onNameChange = { sigName = it },
            onInkColorChange = { inkColor = it },
            onStrokeWidthChange = { strokeWidthDp = it },
            onTypedTextChange = { typedText = it },
            onTypedStyleChange = { typedStyle = it },
            onPickImageFromGallery = onPickImageForSignature,
            onRemoveBackgroundChange = { removeBg = it },
            onThresholdChange = { threshold = it },
            onConfirmDraw = { strokes, w, h ->
                onPlaceDrawnSignature(strokes, w, h, saveToLibrary, sigName)
                onClearPickedImage()
                onDismiss()
            },
            onConfirmType = {
                onPlaceTypedSignature(typedText, typedStyle, inkColor, saveToLibrary, sigName)
                onClearPickedImage()
                onDismiss()
            },
            onConfirmImage = {
                val uri = pickedImageUri
                if (uri != null) {
                    onPlaceImageSignature(uri, removeBg, threshold, saveToLibrary, sigName)
                    onClearPickedImage()
                    onDismiss()
                }
            },
            previewTypedSignature = previewTypedSignature,
            previewImageSignature = previewImageSignature,
            onDismiss = {
                showCreator = false
                onClearPickedImage()
            },
        )
        return
    }

    SafeCardDialog(
        onDismissRequest = onDismiss,
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, extended.cardBorder),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .testTag("editor_signature_picker_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.editor_sign_picker_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.action_close),
                        )
                    }
                }

                // Create new signature quick cards (Draw / Type / Gallery Image)
                Text(
                    text = stringResource(R.string.editor_sign_create_new_section),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SignatureMethodQuickCard(
                        label = stringResource(R.string.sign_tab_draw),
                        icon = Icons.Filled.Gesture,
                        onClick = {
                            creatorTab = SignatureSourceType.DRAW
                            showCreator = true
                        },
                        testTag = "editor_sig_create_draw",
                        modifier = Modifier.weight(1f),
                    )
                    SignatureMethodQuickCard(
                        label = stringResource(R.string.sign_tab_type),
                        icon = Icons.Filled.Keyboard,
                        onClick = {
                            creatorTab = SignatureSourceType.TYPE
                            showCreator = true
                        },
                        testTag = "editor_sig_create_type",
                        modifier = Modifier.weight(1f),
                    )
                    SignatureMethodQuickCard(
                        label = stringResource(R.string.sign_tab_image),
                        icon = Icons.Filled.Image,
                        onClick = {
                            creatorTab = SignatureSourceType.IMAGE
                            showCreator = true
                        },
                        testTag = "editor_sig_create_image",
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.editor_sign_save_for_reuse),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = saveToLibrary,
                        onCheckedChange = { saveToLibrary = it },
                    )
                }

                HorizontalDivider(color = extended.cardBorder)

                // Saved Signatures Library from Create Sign
                Text(
                    text = stringResource(R.string.editor_sign_saved_section, savedSignatures.size),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (savedSignatures.isEmpty()) {
                    Text(
                        text = stringResource(R.string.editor_sign_saved_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        savedSignatures.forEach { sig ->
                            val bmp by produceState<Bitmap?>(initialValue = null, sig.fileName) {
                                value = loadSavedSignatureBitmap(sig.fileName)
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, extended.cardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        onPlaceSavedSignature(sig)
                                        onDismiss()
                                    }
                                    .testTag("editor_saved_sig_${sig.id}"),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(120.dp)
                                            .height(54.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .border(1.dp, extended.cardBorder, RoundedCornerShape(8.dp)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CheckerboardTransparencyBackground(modifier = Modifier.fillMaxSize())
                                        val loaded = bmp
                                        if (loaded != null && !loaded.isRecycled) {
                                            Image(
                                                bitmap = loaded.asImageBitmap(),
                                                contentDescription = sig.name,
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(4.dp),
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = sig.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = stringResource(R.string.editor_sign_tap_to_place),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SignatureMethodQuickCard(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val extended = LocalSmartDocColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
        modifier = modifier
            .defaultMinSize(minHeight = 68.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun EditorDateTimeStampDialog(
    onAddDateTime: (formattedText: String, colorArgb: Int, showBorder: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    val now = remember { Date() }
    val formats = remember {
        listOf(
            "dd/MM/yyyy",
            "dd MMM yyyy",
            "dd/MM/yyyy HH:mm",
            "yyyy-MM-dd",
            "dd MMM yyyy, hh:mm a",
            "hh:mm a",
        )
    }
    var selectedPattern by remember { mutableStateOf(formats[2]) }
    var colorArgb by remember { mutableIntStateOf(EditorColorPalettes.inkColors[0]) }
    var showBorder by remember { mutableStateOf(true) }

    val formattedPreview = remember(selectedPattern) {
        SimpleDateFormat(selectedPattern, Locale.getDefault()).format(now)
    }

    SafeCardDialog(
        onDismissRequest = onDismiss,
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, extended.cardBorder),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .testTag("editor_datetime_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.editor_sign_datetime_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )

                // Live preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .border(1.dp, extended.cardBorder, RoundedCornerShape(12.dp))
                        .padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val accent = Color(colorArgb)
                    Box(
                        modifier = Modifier
                            .then(
                                if (showBorder) {
                                    Modifier
                                        .border(1.8.dp, accent, RoundedCornerShape(6.dp))
                                        .background(accent.copy(alpha = 0.08f), RoundedCornerShape(6.dp))
                                } else {
                                    Modifier
                                },
                            )
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = formattedPreview,
                            color = accent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.editor_sign_datetime_format_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    formats.forEach { pattern ->
                        val sample = remember(pattern) {
                            SimpleDateFormat(pattern, Locale.getDefault()).format(now)
                        }
                        val selected = pattern == selectedPattern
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
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { selectedPattern = pattern },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = sample,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                )
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                ColorDotsRow(
                    colors = EditorColorPalettes.inkColors.take(7),
                    selectedArgb = colorArgb,
                    onSelect = { colorArgb = it },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.editor_sign_datetime_border_toggle),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Switch(
                        checked = showBorder,
                        onCheckedChange = { showBorder = it },
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(stringResource(R.string.dialog_cancel))
                    }
                    Button(
                        onClick = {
                            onAddDateTime(formattedPreview, colorArgb, showBorder)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("editor_datetime_add_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.editor_sign_add_to_page),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EditorStampDialog(
    onAddStamp: (text: String, preset: EditorStampPreset, colorArgb: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    val approvedDefault = stringResource(R.string.editor_stamp_approved)
    val confidentialDefault = stringResource(R.string.editor_stamp_confidential)
    val draftDefault = stringResource(R.string.editor_stamp_draft)

    var selectedPreset by remember { mutableStateOf(EditorStampPreset.APPROVED) }
    var customText by remember { mutableStateOf("") }
    var colorArgb by remember { mutableIntStateOf(EditorColorPalettes.stampColors[0]) }

    val activeText = when (selectedPreset) {
        EditorStampPreset.APPROVED -> approvedDefault
        EditorStampPreset.CONFIDENTIAL -> confidentialDefault
        EditorStampPreset.DRAFT -> draftDefault
        EditorStampPreset.CUSTOM, EditorStampPreset.DATE_TIME -> customText
    }

    SafeCardDialog(
        onDismissRequest = onDismiss,
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, extended.cardBorder),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .testTag("editor_stamp_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.editor_stamp_dialog_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )

                // Live rubber-stamp preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(108.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .border(1.dp, extended.cardBorder, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    val accent = Color(colorArgb)
                    Box(
                        modifier = Modifier
                            .graphicsLayer { rotationZ = -8f }
                            .border(2.5.dp, accent, RoundedCornerShape(8.dp))
                            .background(accent.copy(alpha = 0.08f), RoundedCornerShape(8.dp))
                            .padding(3.dp)
                            .border(1.dp, accent, RoundedCornerShape(5.dp))
                            .padding(horizontal = 18.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = activeText.ifBlank { stringResource(R.string.editor_stamp_custom_hint) }.uppercase(),
                            color = accent,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp,
                            letterSpacing = 1.2.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // Preset buttons: Approved, Confidential, Draft, Custom
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StampPresetChip(
                        label = approvedDefault,
                        accent = Color(EditorColorPalettes.stampColors[0]),
                        selected = selectedPreset == EditorStampPreset.APPROVED,
                        onClick = {
                            selectedPreset = EditorStampPreset.APPROVED
                            colorArgb = EditorColorPalettes.stampColors[0]
                        },
                        modifier = Modifier.weight(1f),
                    )
                    StampPresetChip(
                        label = confidentialDefault,
                        accent = Color(EditorColorPalettes.stampColors[1]),
                        selected = selectedPreset == EditorStampPreset.CONFIDENTIAL,
                        onClick = {
                            selectedPreset = EditorStampPreset.CONFIDENTIAL
                            colorArgb = EditorColorPalettes.stampColors[1]
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StampPresetChip(
                        label = draftDefault,
                        accent = Color(EditorColorPalettes.stampColors[2]),
                        selected = selectedPreset == EditorStampPreset.DRAFT,
                        onClick = {
                            selectedPreset = EditorStampPreset.DRAFT
                            colorArgb = EditorColorPalettes.stampColors[2]
                        },
                        modifier = Modifier.weight(1f),
                    )
                    StampPresetChip(
                        label = stringResource(R.string.editor_stamp_custom),
                        accent = Color(EditorColorPalettes.stampColors[3]),
                        selected = selectedPreset == EditorStampPreset.CUSTOM,
                        onClick = {
                            selectedPreset = EditorStampPreset.CUSTOM
                        },
                        modifier = Modifier.weight(1f),
                    )
                }

                if (selectedPreset == EditorStampPreset.CUSTOM) {
                    OutlinedTextField(
                        value = customText,
                        onValueChange = { customText = it.take(36) },
                        singleLine = true,
                        label = { Text(stringResource(R.string.editor_stamp_custom_label)) },
                        placeholder = { Text(stringResource(R.string.editor_stamp_custom_hint)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_stamp_custom_input"),
                    )
                }

                ColorDotsRow(
                    colors = EditorColorPalettes.stampColors,
                    selectedArgb = colorArgb,
                    onSelect = { colorArgb = it },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(stringResource(R.string.dialog_cancel))
                    }
                    Button(
                        onClick = {
                            onAddStamp(activeText, selectedPreset, colorArgb)
                            onDismiss()
                        },
                        enabled = activeText.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("editor_stamp_add_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.editor_sign_add_to_page),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StampPresetChip(
    label: String,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extended = LocalSmartDocColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(if (selected) 1.8.dp else 1.dp, if (selected) accent else extended.cardBorder),
        modifier = modifier
            .defaultMinSize(minHeight = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun EditorWatermarkDialog(
    watermark: EditorWatermarkState,
    currentPage: Int,
    loadObjectImage: suspend (String) -> Bitmap?,
    onPickWatermarkImage: () -> Unit,
    onApplyWatermark: (EditorWatermarkState) -> Unit,
    onRemoveWatermark: () -> Unit,
    onDismiss: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    var type by remember(watermark) { mutableStateOf(watermark.type) }
    var text by remember(watermark) { mutableStateOf(watermark.text) }
    var fontSizePt by remember(watermark) { mutableFloatStateOf(watermark.fontSizePt) }
    var colorPreset by remember(watermark) { mutableStateOf(watermark.colorPreset) }
    var opacity by remember(watermark) { mutableFloatStateOf(watermark.opacity) }
    var position by remember(watermark) { mutableStateOf(watermark.position) }
    var imageScale by remember(watermark) { mutableStateOf(watermark.imageScale) }
    var applyToAllPages by remember(watermark) { mutableStateOf(watermark.applyToAllPages) }

    val wmImageBmp by produceState<Bitmap?>(initialValue = null, watermark.imageFileName) {
        value = watermark.imageFileName?.let { loadObjectImage(it) }
    }

    SafeCardDialog(
        onDismissRequest = onDismiss,
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, extended.cardBorder),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .testTag("editor_watermark_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.editor_sign_tool_watermark),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (watermark.enabled) {
                        TextButton(
                            onClick = {
                                onRemoveWatermark()
                                onDismiss()
                            },
                        ) {
                            Text(
                                text = stringResource(R.string.editor_sign_remove_watermark),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }

                // Text / Image Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        WatermarkType.TEXT to R.string.watermark_tab_text,
                        WatermarkType.IMAGE to R.string.watermark_tab_image,
                    ).forEach { (wmType, labelRes) ->
                        val selected = type == wmType
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else extended.cardBorder,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { type = wmType },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = stringResource(labelRes),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }

                if (type == WatermarkType.TEXT) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.watermark_text_label)) },
                        placeholder = { Text(stringResource(R.string.watermark_text_hint)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_watermark_text_input"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "${stringResource(R.string.watermark_size_label)}: ${fontSizePt.roundToInt()}pt",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Slider(
                            value = fontSizePt,
                            onValueChange = { fontSizePt = it },
                            valueRange = 18f..72f,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Text(
                        text = stringResource(R.string.watermark_color_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        WatermarkColorPreset.entries.forEach { preset ->
                            val isSel = preset == colorPreset
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(preset.argb))
                                    .border(
                                        width = if (isSel) 2.5.dp else 1.dp,
                                        color = if (isSel) MaterialTheme.colorScheme.primary else extended.cardBorder,
                                        shape = CircleShape,
                                    )
                                    .clickable { colorPreset = preset },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isSel) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = onPickWatermarkImage,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("editor_watermark_pick_image"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AddPhotoAlternate,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(
                                if (watermark.imageFileName != null) {
                                    R.string.watermark_change_image
                                } else {
                                    R.string.watermark_pick_image
                                },
                            ),
                        )
                    }
                    val loaded = wmImageBmp
                    if (loaded != null && !loaded.isRecycled) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(88.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, extended.cardBorder, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            CheckerboardTransparencyBackground(modifier = Modifier.fillMaxSize())
                            Image(
                                bitmap = loaded.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(6.dp),
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.watermark_image_scale_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            WatermarkImageScale.SMALL to R.string.watermark_scale_small,
                            WatermarkImageScale.MEDIUM to R.string.watermark_scale_medium,
                            WatermarkImageScale.LARGE to R.string.watermark_scale_large,
                        ).forEach { (sc, labelRes) ->
                            val sel = imageScale == sc
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (sel) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                border = BorderStroke(
                                    if (sel) 1.5.dp else 1.dp,
                                    if (sel) MaterialTheme.colorScheme.primary else extended.cardBorder,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { imageScale = sc },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = stringResource(labelRes),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                }

                // Position chips
                Text(
                    text = stringResource(R.string.watermark_position_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        WatermarkPosition.CENTER_DIAGONAL to R.string.watermark_pos_diagonal,
                        WatermarkPosition.CENTER_HORIZONTAL to R.string.watermark_pos_center,
                        WatermarkPosition.TILE to R.string.watermark_pos_tile,
                        WatermarkPosition.TOP_LEFT to R.string.watermark_pos_top_left,
                        WatermarkPosition.TOP_RIGHT to R.string.watermark_pos_top_right,
                        WatermarkPosition.BOTTOM_LEFT to R.string.watermark_pos_bottom_left,
                        WatermarkPosition.BOTTOM_RIGHT to R.string.watermark_pos_bottom_right,
                    ).forEach { (pos, labelRes) ->
                        val sel = position == pos
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (sel) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            border = BorderStroke(
                                if (sel) 1.5.dp else 1.dp,
                                if (sel) MaterialTheme.colorScheme.primary else extended.cardBorder,
                            ),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { position = pos },
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(labelRes),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                )
                            }
                        }
                    }
                }

                // Opacity slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "${stringResource(R.string.watermark_opacity_label)}: ${(opacity * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Slider(
                        value = opacity,
                        onValueChange = { opacity = it },
                        valueRange = 0.08f..0.85f,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                }

                // Scope toggle: All pages vs Current page
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.editor_page_apply_all_pages),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = applyToAllPages,
                        onCheckedChange = { applyToAllPages = it },
                    )
                }

                val canApply = if (type == WatermarkType.TEXT) text.isNotBlank() else watermark.imageFileName != null

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(stringResource(R.string.dialog_cancel))
                    }
                    Button(
                        onClick = {
                            onApplyWatermark(
                                watermark.copy(
                                    enabled = true,
                                    type = type,
                                    text = text.trim(),
                                    fontSizePt = fontSizePt,
                                    colorPreset = colorPreset,
                                    opacity = opacity,
                                    position = position,
                                    imageScale = imageScale,
                                    applyToAllPages = applyToAllPages,
                                    targetPageIndex = if (applyToAllPages) null else currentPage,
                                ),
                            )
                            onDismiss()
                        },
                        enabled = canApply,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("editor_watermark_apply_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.editor_action_apply),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SignSmallIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, LocalSmartDocColors.current.cardBorder),
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SignSmallDeleteButton(onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("editor_sign_contextual_delete"),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Filled.DeleteOutline,
                contentDescription = stringResource(R.string.editor_action_delete_selected),
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
