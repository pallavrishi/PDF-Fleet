package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrandingWatermark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.R
import com.example.tools.WatermarkColorPreset
import com.example.tools.WatermarkConfig
import com.example.tools.WatermarkImageScale
import com.example.tools.WatermarkPosition
import com.example.tools.WatermarkType
import com.example.tools.WatermarkUiState
import com.example.ui.MyDocumentFileItem
import com.example.ui.theme.LocalSmartDocColors
import com.example.ui.theme.ToolMergeTeal
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WatermarkPdfScreen(
    uiState: WatermarkUiState,
    myDocuments: List<MyDocumentFileItem>,
    onBack: () -> Unit,
    onPickFromDevice: () -> Unit,
    onPickLocalFile: (File) -> Unit,
    onPickWatermarkImage: () -> Unit,
    onUpdateConfig: ((WatermarkConfig) -> WatermarkConfig) -> Unit,
    onTogglePage: (Int) -> Unit,
    onSelectAllPages: () -> Unit,
    onClearPages: () -> Unit,
    onOutputFileNameChange: (String) -> Unit,
    onApplyClick: () -> Unit,
    onCancelJob: () -> Unit,
    onOpenSaved: () -> Unit,
    onMailSaved: () -> Unit,
    onShareSaved: () -> Unit,
    onRenameSaved: (File, String, (Boolean, File?) -> Unit) -> Unit,
    onDismissSaved: () -> Unit,
    renderThumbnail: suspend (Int) -> Bitmap?,
) {
    val extended = LocalSmartDocColors.current
    var showMyDocsSheet by remember { mutableStateOf(false) }
    val config = uiState.config

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("watermark_pdf_screen"),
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
                title = stringResource(R.string.tool_watermark_pdf),
                backTestTag = "watermark_back_button",
                onBack = onBack,
            )

            val source = uiState.source
            if (source == null) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    ManageEmptyPickCard(
                        icon = Icons.Filled.BrandingWatermark,
                        iconTint = ToolMergeTeal,
                        title = stringResource(R.string.watermark_empty_title),
                        body = stringResource(R.string.watermark_empty_body),
                        isImporting = uiState.isImporting,
                        onPickFromDevice = onPickFromDevice,
                        onPickFromMyDocs = { showMyDocsSheet = true },
                        testTagPrefix = "watermark",
                    )
                }
            } else {
                val canApply = !uiState.isProcessing &&
                    (config.applyToAllPages || config.selectedPageIndices.isNotEmpty()) &&
                    when (config.type) {
                        WatermarkType.TEXT -> config.text.isNotBlank()
                        WatermarkType.IMAGE -> config.imageUri != null
                    }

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
                        accentColor = ToolMergeTeal,
                        onPickFromDevice = onPickFromDevice,
                        onPickFromMyDocs = { showMyDocsSheet = true },
                        testTagPrefix = "watermark",
                    )

                    // Live Preview Card
                    WatermarkPreviewCard(config = config)

                    // Text vs Image Type Chips
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                        border = BorderStroke(1.dp, extended.cardBorder),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                FilterChip(
                                    selected = config.type == WatermarkType.TEXT,
                                    onClick = { onUpdateConfig { it.copy(type = WatermarkType.TEXT) } },
                                    label = { Text(stringResource(R.string.watermark_tab_text)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.TextFields,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                    colors = stage3cFilterChipColors(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 44.dp)
                                        .testTag("watermark_type_text"),
                                )
                                FilterChip(
                                    selected = config.type == WatermarkType.IMAGE,
                                    onClick = { onUpdateConfig { it.copy(type = WatermarkType.IMAGE) } },
                                    label = { Text(stringResource(R.string.watermark_tab_image)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Image,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                    colors = stage3cFilterChipColors(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 44.dp)
                                        .testTag("watermark_type_image"),
                                )
                            }

                            if (config.type == WatermarkType.TEXT) {
                                OutlinedTextField(
                                    value = config.text,
                                    onValueChange = { v -> onUpdateConfig { it.copy(text = v) } },
                                    label = { Text(stringResource(R.string.watermark_text_label)) },
                                    placeholder = { Text(stringResource(R.string.watermark_text_hint)) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("watermark_text_input"),
                                )

                                // Text Size Slider
                                Column {
                                    Text(
                                        text = stringResource(R.string.watermark_size_label, config.fontSizePt.roundToInt()),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Slider(
                                        value = config.fontSizePt,
                                        onValueChange = { v -> onUpdateConfig { it.copy(fontSizePt = v) } },
                                        valueRange = 16f..72f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = MaterialTheme.colorScheme.primary,
                                            activeTrackColor = MaterialTheme.colorScheme.primary,
                                        ),
                                        modifier = Modifier.testTag("watermark_size_slider"),
                                    )
                                }

                                // Color Swatches
                                Text(
                                    text = stringResource(R.string.watermark_color_label),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                WatermarkColorSwatchRow(
                                    selected = config.colorPreset,
                                    onSelect = { preset -> onUpdateConfig { it.copy(colorPreset = preset) } },
                                    testTagPrefix = "watermark_color",
                                )
                            } else {
                                OutlinedButton(
                                    onClick = onPickWatermarkImage,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("watermark_pick_image_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Image,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (config.imageUri == null) {
                                            stringResource(R.string.watermark_pick_image)
                                        } else {
                                            stringResource(R.string.watermark_change_image)
                                        },
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                if (config.imageUri != null) {
                                    Text(
                                        text = stringResource(R.string.watermark_image_selected),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }

                                Text(
                                    text = stringResource(R.string.watermark_image_scale_label),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    WatermarkImageScale.entries.forEach { scale ->
                                        val labelRes = when (scale) {
                                            WatermarkImageScale.SMALL -> R.string.watermark_scale_small
                                            WatermarkImageScale.MEDIUM -> R.string.watermark_scale_medium
                                            WatermarkImageScale.LARGE -> R.string.watermark_scale_large
                                        }
                                        FilterChip(
                                            selected = config.imageScale == scale,
                                            onClick = { onUpdateConfig { it.copy(imageScale = scale) } },
                                            label = { Text(stringResource(labelRes)) },
                                            colors = stage3cFilterChipColors(),
                                            modifier = Modifier
                                                .weight(1f)
                                                .defaultMinSize(minHeight = 42.dp)
                                                .testTag("watermark_scale_${scale.name.lowercase()}"),
                                        )
                                    }
                                }
                            }

                            // Opacity Slider
                            Column {
                                Text(
                                    text = stringResource(R.string.watermark_opacity_label, (config.opacity * 100f).roundToInt()),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Slider(
                                    value = config.opacity,
                                    onValueChange = { v -> onUpdateConfig { it.copy(opacity = v) } },
                                    valueRange = 0.10f..1.0f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = MaterialTheme.colorScheme.primary,
                                        activeTrackColor = MaterialTheme.colorScheme.primary,
                                    ),
                                    modifier = Modifier.testTag("watermark_opacity_slider"),
                                )
                            }

                            // Position Chips
                            Text(
                                text = stringResource(R.string.watermark_position_label),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                WatermarkPosition.entries.forEach { pos ->
                                    FilterChip(
                                        selected = config.position == pos,
                                        onClick = { onUpdateConfig { it.copy(position = pos) } },
                                        label = { Text(stringResource(watermarkPositionLabelRes(pos))) },
                                        colors = stage3cFilterChipColors(),
                                        modifier = Modifier.testTag("watermark_pos_${pos.name.lowercase()}"),
                                    )
                                }
                            }
                        }
                    }

                    // Pages Selector Card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                        border = BorderStroke(1.dp, extended.cardBorder),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.watermark_pages_label),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilterChip(
                                    selected = config.applyToAllPages,
                                    onClick = { onUpdateConfig { it.copy(applyToAllPages = true) } },
                                    label = { Text(stringResource(R.string.watermark_pages_all, source.pageCount)) },
                                    colors = stage3cFilterChipColors(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 44.dp)
                                        .testTag("watermark_pages_all_chip"),
                                )
                                FilterChip(
                                    selected = !config.applyToAllPages,
                                    onClick = { onUpdateConfig { it.copy(applyToAllPages = false) } },
                                    label = { Text(stringResource(R.string.watermark_pages_selected)) },
                                    colors = stage3cFilterChipColors(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 44.dp)
                                        .testTag("watermark_pages_selected_chip"),
                                )
                            }

                            if (!config.applyToAllPages) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.watermark_pages_selected_hint,
                                            config.selectedPageIndices.size,
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = onSelectAllPages) {
                                        Text(stringResource(R.string.pages_select_all))
                                    }
                                    TextButton(onClick = onClearPages) {
                                        Text(stringResource(R.string.pages_clear_selection))
                                    }
                                }
                                val pageIndices = remember(source.pageCount) { (0 until source.pageCount).toList() }
                                val rows = remember(pageIndices) { pageIndices.chunked(3) }
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    rows.forEach { rowPages ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            rowPages.forEach { pageIdx ->
                                                WatermarkPageSelectTile(
                                                    pageIndex = pageIdx,
                                                    selected = config.selectedPageIndices.contains(pageIdx),
                                                    renderThumbnail = renderThumbnail,
                                                    onClick = { onTogglePage(pageIdx) },
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                            repeat(3 - rowPages.size) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Output file name
                    OutlinedTextField(
                        value = uiState.outputFileName,
                        onValueChange = onOutputFileNameChange,
                        label = { Text(stringResource(R.string.manage_output_filename_label)) },
                        suffix = { Text(".pdf") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("watermark_filename_input"),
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
                            .testTag("watermark_apply_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.BrandingWatermark,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.watermark_action_button),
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

    uiState.progress?.let { progress ->
        Stage3cProgressDialog(progress = progress, onCancel = onCancelJob)
    }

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
private fun WatermarkPreviewCard(config: WatermarkConfig) {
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
            // Mini white page preview
            Box(
                modifier = Modifier
                    .width(160.dp)
                    .aspectRatio(0.75f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White)
                    .border(1.dp, Color(0xFFD6DCE0), RoundedCornerShape(8.dp))
                    .padding(10.dp),
            ) {
                // Subtle placeholder document lines
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    repeat(7) { idx ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(if (idx % 3 == 2) 0.65f else 0.92f)
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color(0xFFECEFF1)),
                        )
                    }
                }

                val align = when (config.position) {
                    WatermarkPosition.CENTER_DIAGONAL,
                    WatermarkPosition.CENTER_HORIZONTAL,
                    WatermarkPosition.TILE,
                    -> Alignment.Center
                    WatermarkPosition.TOP_LEFT -> Alignment.TopStart
                    WatermarkPosition.TOP_RIGHT -> Alignment.TopEnd
                    WatermarkPosition.BOTTOM_LEFT -> Alignment.BottomStart
                    WatermarkPosition.BOTTOM_RIGHT -> Alignment.BottomEnd
                }

                val rotation = when (config.position) {
                    WatermarkPosition.CENTER_DIAGONAL, WatermarkPosition.TILE -> -35f
                    else -> 0f
                }

                if (config.type == WatermarkType.TEXT) {
                    val previewText = config.text.ifBlank { "WATERMARK" }
                    val scaledSp = (config.fontSizePt * 0.34f).coerceIn(8f, 22f).sp
                    val tint = Color(config.colorPreset.argb)
                    if (config.position == WatermarkPosition.TILE) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceEvenly,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            repeat(3) {
                                Text(
                                    text = previewText,
                                    fontSize = (scaledSp.value * 0.72f).sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .alpha(config.opacity)
                                        .rotate(-30f),
                                )
                            }
                        }
                    } else {
                        Text(
                            text = previewText,
                            fontSize = scaledSp,
                            fontWeight = FontWeight.Bold,
                            color = tint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .align(align)
                                .alpha(config.opacity)
                                .rotate(rotation),
                        )
                    }
                } else {
                    val imgSize = when (config.imageScale) {
                        WatermarkImageScale.SMALL -> 36.dp
                        WatermarkImageScale.MEDIUM -> 54.dp
                        WatermarkImageScale.LARGE -> 76.dp
                    }
                    val context = LocalContext.current
                    val previewBmp by produceState<Bitmap?>(initialValue = null, key1 = config.imageUri) {
                        val uri = config.imageUri
                        value = if (uri == null) {
                            null
                        } else {
                            withContext(Dispatchers.IO) {
                                com.example.core.SafeImageDecoder.decodeDownscaledUri(
                                    context = context,
                                    uri = uri,
                                    maxDimPx = 256,
                                )
                            }
                        }
                    }
                    if (previewBmp != null) {
                        Image(
                            bitmap = previewBmp!!.asImageBitmap(),
                            contentDescription = stringResource(R.string.watermark_image_selected),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .align(align)
                                .size(imgSize)
                                .alpha(config.opacity)
                                .rotate(rotation),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Image,
                            contentDescription = null,
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier
                                .align(align)
                                .size(36.dp)
                                .alpha(config.opacity),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WatermarkPageSelectTile(
    pageIndex: Int,
    selected: Boolean,
    renderThumbnail: suspend (Int) -> Bitmap?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bmp by produceState<Bitmap?>(initialValue = null, key1 = pageIndex) {
        value = renderThumbnail(pageIndex)
    }
    Surface(
        modifier = modifier
            .aspectRatio(0.76f)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("watermark_page_tile_${pageIndex + 1}"),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else LocalSmartDocColors.current.cardBorder,
        ),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (bmp != null) {
                Image(
                    bitmap = bmp!!.asImageBitmap(),
                    contentDescription = "Page ${pageIndex + 1}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "${pageIndex + 1}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                )
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun WatermarkColorSwatchRow(
    selected: WatermarkColorPreset,
    onSelect: (WatermarkColorPreset) -> Unit,
    testTagPrefix: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WatermarkColorPreset.entries.forEach { preset ->
            val isSelected = preset == selected
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(preset.argb))
                    .border(
                        width = if (isSelected) 3.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.5f),
                        shape = CircleShape,
                    )
                    .clickable { onSelect(preset) }
                    .testTag("${testTagPrefix}_${preset.name.lowercase()}"),
                contentAlignment = Alignment.Center,
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = preset.name,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun stage3cFilterChipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
    selectedLabelColor = MaterialTheme.colorScheme.primary,
    selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
)

private fun watermarkPositionLabelRes(pos: WatermarkPosition): Int = when (pos) {
    WatermarkPosition.CENTER_DIAGONAL -> R.string.watermark_pos_diagonal
    WatermarkPosition.CENTER_HORIZONTAL -> R.string.watermark_pos_center
    WatermarkPosition.TOP_LEFT -> R.string.watermark_pos_top_left
    WatermarkPosition.TOP_RIGHT -> R.string.watermark_pos_top_right
    WatermarkPosition.BOTTOM_LEFT -> R.string.watermark_pos_bottom_left
    WatermarkPosition.BOTTOM_RIGHT -> R.string.watermark_pos_bottom_right
    WatermarkPosition.TILE -> R.string.watermark_pos_tile
}
