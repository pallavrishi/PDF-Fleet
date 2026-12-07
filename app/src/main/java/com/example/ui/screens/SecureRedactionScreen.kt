package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.stage5a.NormalizedRect
import com.example.stage5a.RedactPdfUiState
import com.example.stage5a.RedactionBox
import com.example.stage5a.RedactionSearchMatch
import com.example.ui.MyDocumentFileItem
import com.example.ui.theme.LocalSmartDocColors
import java.io.File
import kotlin.math.max
import kotlin.math.min

private val RedactAccent = Color(0xFFDC2626)

@Composable
fun SecureRedactionScreen(
    uiState: RedactPdfUiState,
    myDocuments: List<MyDocumentFileItem>,
    onBack: () -> Unit,
    onPickFromDevice: () -> Unit,
    onPickLocalFile: (File) -> Unit,
    onSetPage: (Int) -> Unit,
    onAddBox: (Int, NormalizedRect) -> Unit,
    onRemoveBox: (String) -> Unit,
    onUndoPage: () -> Unit,
    onClearPage: () -> Unit,
    onClearAll: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchClick: () -> Unit,
    onAddSearchMatch: (RedactionSearchMatch) -> Unit,
    onAddAllSearchMatches: () -> Unit,
    onOutputFileNameChange: (String) -> Unit,
    onConfirmApplyRedaction: () -> Unit,
    onCancelJob: () -> Unit,
    onOpenSaved: () -> Unit,
    onMailSaved: () -> Unit,
    onShareSaved: () -> Unit,
    onRenameSaved: (File, String, (Boolean, File?) -> Unit) -> Unit,
    onDismissSaved: () -> Unit,
    renderPage: suspend (Int) -> Bitmap?,
) {
    val extended = LocalSmartDocColors.current
    var showMyDocsSheet by remember { mutableStateOf(false) }
    var showPermanentConfirmDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("secure_redaction_screen"),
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
                title = stringResource(R.string.tool_secure_redact),
                backTestTag = "redact_back_button",
                onBack = onBack,
            )

            val source = uiState.source
            if (source == null) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    ManageEmptyPickCard(
                        icon = Icons.Filled.PrivacyTip,
                        iconTint = RedactAccent,
                        title = stringResource(R.string.redact_empty_title),
                        body = stringResource(R.string.redact_empty_body),
                        isImporting = uiState.isImporting,
                        onPickFromDevice = onPickFromDevice,
                        onPickFromMyDocs = { showMyDocsSheet = true },
                        testTagPrefix = "redact",
                    )
                }
            } else {
                val pageBoxes = remember(uiState.boxes, uiState.currentPageIndex) {
                    uiState.boxes.filter { it.pageIndex == uiState.currentPageIndex }
                }
                val affectedPageCount = remember(uiState.boxes) {
                    uiState.boxes.map { it.pageIndex }.distinct().size
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Stage3cSourceCard(
                        source = source,
                        accentColor = RedactAccent,
                        onPickFromDevice = onPickFromDevice,
                        onPickFromMyDocs = { showMyDocsSheet = true },
                        testTagPrefix = "redact",
                    )

                    // Honest permanent warning banner
                    Stage5aNoticeBanner(
                        title = stringResource(R.string.redact_warning_title),
                        body = stringResource(R.string.redact_warning_body),
                        isWarning = true,
                        testTag = "redact_permanent_warning_banner",
                    )

                    // Search Text to Redact Card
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
                                text = stringResource(R.string.redact_search_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedTextField(
                                    value = uiState.searchQuery,
                                    onValueChange = onSearchQueryChange,
                                    singleLine = true,
                                    placeholder = { Text(stringResource(R.string.redact_search_hint)) },
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = { onSearchClick() }),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("redact_search_input"),
                                )
                                Button(
                                    onClick = onSearchClick,
                                    enabled = uiState.searchQuery.isNotBlank() && !uiState.isSearching,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = Color.White,
                                    ),
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 52.dp, minHeight = 52.dp)
                                        .testTag("redact_search_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Search,
                                        contentDescription = stringResource(R.string.redact_search_action),
                                    )
                                }
                            }

                            if (uiState.searchCompleted) {
                                when {
                                    uiState.searchHasNoTextLayer -> {
                                        Text(
                                            text = stringResource(R.string.redact_search_no_text_layer),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.tertiary,
                                        )
                                    }
                                    uiState.searchMatches.isEmpty() -> {
                                        Text(
                                            text = stringResource(R.string.redact_search_no_matches),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    else -> {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = stringResource(
                                                    R.string.redact_search_matches_found,
                                                    uiState.searchMatches.size,
                                                ),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                            TextButton(
                                                onClick = onAddAllSearchMatches,
                                                modifier = Modifier.testTag("redact_all_matches_button"),
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.redact_add_all_matches),
                                                    fontWeight = FontWeight.Bold,
                                                    color = RedactAccent,
                                                )
                                            }
                                        }

                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            uiState.searchMatches.take(15).forEachIndexed { idx, match ->
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = extended.inputFill,
                                                    modifier = Modifier.fillMaxWidth(),
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    ) {
                                                        Surface(
                                                            shape = RoundedCornerShape(999.dp),
                                                            color = MaterialTheme.colorScheme.primaryContainer,
                                                        ) {
                                                            Text(
                                                                text = stringResource(
                                                                    R.string.stage5a_page_badge,
                                                                    match.pageIndex + 1,
                                                                ),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                                modifier = Modifier.padding(
                                                                    horizontal = 7.dp,
                                                                    vertical = 2.dp,
                                                                ),
                                                            )
                                                        }
                                                        Text(
                                                            text = match.contextSnippet,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f),
                                                        )
                                                        IconButton(
                                                            onClick = { onAddSearchMatch(match) },
                                                            modifier = Modifier
                                                                .defaultMinSize(minWidth = 40.dp, minHeight = 40.dp)
                                                                .testTag("redact_add_match_$idx"),
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Filled.Add,
                                                                contentDescription = stringResource(R.string.redact_add_match_desc),
                                                                tint = RedactAccent,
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

                    // Interactive Page Canvas to Draw Redaction Areas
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
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.redact_draw_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(R.string.redact_draw_hint),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = RedactAccent.copy(alpha = 0.14f),
                                ) {
                                    Text(
                                        text = stringResource(R.string.redact_boxes_count, uiState.boxes.size),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = RedactAccent,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }

                            // Page Navigation Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                IconButton(
                                    onClick = { onSetPage(uiState.currentPageIndex - 1) },
                                    enabled = uiState.currentPageIndex > 0,
                                    modifier = Modifier.testTag("redact_prev_page_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                        contentDescription = stringResource(R.string.redact_prev_page),
                                    )
                                }
                                Text(
                                    text = stringResource(
                                        R.string.redact_page_indicator,
                                        uiState.currentPageIndex + 1,
                                        source.pageCount,
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                IconButton(
                                    onClick = { onSetPage(uiState.currentPageIndex + 1) },
                                    enabled = uiState.currentPageIndex < source.pageCount - 1,
                                    modifier = Modifier.testTag("redact_next_page_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = stringResource(R.string.redact_next_page),
                                    )
                                }
                            }

                            RedactionPageCanvas(
                                sourceId = source.id,
                                pageIndex = uiState.currentPageIndex,
                                pageBoxes = pageBoxes,
                                renderPage = renderPage,
                                onDrawComplete = { rect ->
                                    onAddBox(uiState.currentPageIndex, rect)
                                },
                            )

                            // Undo / Clear Page / Clear All toolbar
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = onUndoPage,
                                    enabled = pageBoxes.isNotEmpty(),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, extended.cardBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 44.dp)
                                        .testTag("redact_undo_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Undo,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.redact_action_undo),
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                                OutlinedButton(
                                    onClick = onClearPage,
                                    enabled = pageBoxes.isNotEmpty(),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, extended.cardBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 44.dp)
                                        .testTag("redact_clear_page_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteSweep,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.redact_action_clear_page),
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }

                            if (uiState.boxes.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.redact_page_boxes_summary,
                                            pageBoxes.size,
                                            affectedPageCount,
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    TextButton(
                                        onClick = onClearAll,
                                        modifier = Modifier.testTag("redact_clear_all_button"),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.redact_action_clear_all),
                                            color = RedactAccent,
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                    }
                                }

                                // List boxes on current page with individual delete button
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    pageBoxes.forEachIndexed { idx, box ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = extended.inputFill,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = box.sourceLabel?.let {
                                                        stringResource(R.string.redact_box_text_label, it)
                                                    } ?: stringResource(R.string.redact_box_area_label, idx + 1),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                IconButton(
                                                    onClick = { onRemoveBox(box.id) },
                                                    modifier = Modifier.size(36.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Close,
                                                        contentDescription = stringResource(R.string.redact_remove_box_desc),
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Stage5aOutputNameCard(
                        fileName = uiState.outputFileName,
                        onFileNameChange = onOutputFileNameChange,
                        testTag = "redact_output_name_input",
                    )

                    Button(
                        onClick = { showPermanentConfirmDialog = true },
                        enabled = uiState.boxes.isNotEmpty() && !uiState.isProcessing,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RedactAccent,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .testTag("redact_apply_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.redact_apply_action, uiState.boxes.size),
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))
                }
            }
        }
    }

    if (showPermanentConfirmDialog) {
        val affectedPages = uiState.boxes.map { it.pageIndex }.distinct().size
        AlertDialog(
            onDismissRequest = { showPermanentConfirmDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = {
                Text(
                    text = stringResource(R.string.redact_confirm_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = stringResource(
                        R.string.redact_confirm_body,
                        uiState.boxes.size,
                        affectedPages,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { showPermanentConfirmDialog = false },
                    modifier = Modifier.testTag("redact_confirm_cancel"),
                ) {
                    Text(stringResource(R.string.dialog_cancel))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPermanentConfirmDialog = false
                        onConfirmApplyRedaction()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RedactAccent,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier.testTag("redact_confirm_proceed"),
                ) {
                    Text(
                        text = stringResource(R.string.redact_confirm_proceed),
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
        )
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
    if ((uiState.isProcessing || uiState.isSearching) && progress != null) {
        Stage5aProgressDialog(
            progress = progress,
            customMessage = if (uiState.isSearching) {
                stringResource(
                    R.string.redact_searching_progress,
                    progress.currentStep.coerceIn(1, max(1, progress.totalSteps)),
                    max(1, progress.totalSteps),
                )
            } else {
                stringResource(
                    R.string.redact_applying_progress,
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
private fun RedactionPageCanvas(
    sourceId: String,
    pageIndex: Int,
    pageBoxes: List<RedactionBox>,
    renderPage: suspend (Int) -> Bitmap?,
    onDrawComplete: (NormalizedRect) -> Unit,
) {
    val extended = LocalSmartDocColors.current
    val bitmapState = produceState<Bitmap?>(initialValue = null, sourceId, pageIndex) {
        value = null
        value = renderPage(pageIndex)
    }
    val bmp = bitmapState.value
    val aspect = remember(bmp) {
        if (bmp != null && bmp.height > 0) {
            (bmp.width.toFloat() / bmp.height.toFloat()).coerceIn(0.45f, 1.8f)
        } else {
            0.707f
        }
    }

    var dragStart by remember(pageIndex) { mutableStateOf<Offset?>(null) }
    var dragCurrent by remember(pageIndex) { mutableStateOf<Offset?>(null) }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color.White,
        border = BorderStroke(1.5.dp, extended.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .clip(RoundedCornerShape(12.dp))
            .testTag("redact_page_canvas"),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = stringResource(R.string.redact_page_preview_desc, pageIndex + 1),
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            // Drag gesture overlay for drawing permanent redaction rectangles
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(pageIndex, sourceId) {
                        detectDragGestures(
                            onDragStart = { startOffset ->
                                dragStart = startOffset
                                dragCurrent = startOffset
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                dragCurrent = Offset(
                                    x = change.position.x.coerceIn(0f, size.width.toFloat()),
                                    y = change.position.y.coerceIn(0f, size.height.toFloat()),
                                )
                            },
                            onDragEnd = {
                                val s = dragStart
                                val e = dragCurrent
                                dragStart = null
                                dragCurrent = null
                                if (s != null && e != null && size.width > 0 && size.height > 0) {
                                    val rect = NormalizedRect(
                                        left = (min(s.x, e.x) / size.width).coerceIn(0f, 1f),
                                        top = (min(s.y, e.y) / size.height).coerceIn(0f, 1f),
                                        right = (max(s.x, e.x) / size.width).coerceIn(0f, 1f),
                                        bottom = (max(s.y, e.y) / size.height).coerceIn(0f, 1f),
                                    )
                                    if (rect.width >= 0.015f && rect.height >= 0.012f) {
                                        onDrawComplete(rect)
                                    }
                                }
                            },
                            onDragCancel = {
                                dragStart = null
                                dragCurrent = null
                            },
                        )
                    },
            ) {
                val w = size.width
                val h = size.height

                // Existing boxes on this page
                pageBoxes.forEach { box ->
                    val left = box.rect.left * w
                    val top = box.rect.top * h
                    val rectW = box.rect.width * w
                    val rectH = box.rect.height * h
                    drawRect(
                        color = Color.Black.copy(alpha = 0.85f),
                        topLeft = Offset(left, top),
                        size = Size(rectW, rectH),
                    )
                    drawRect(
                        color = RedactAccent,
                        topLeft = Offset(left, top),
                        size = Size(rectW, rectH),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }

                // Active drag preview
                val s = dragStart
                val e = dragCurrent
                if (s != null && e != null) {
                    val left = min(s.x, e.x)
                    val top = min(s.y, e.y)
                    val rectW = max(s.x, e.x) - left
                    val rectH = max(s.y, e.y) - top
                    drawRect(
                        color = RedactAccent.copy(alpha = 0.35f),
                        topLeft = Offset(left, top),
                        size = Size(rectW, rectH),
                    )
                    drawRect(
                        color = RedactAccent,
                        topLeft = Offset(left, top),
                        size = Size(rectW, rectH),
                        style = Stroke(width = 2.5.dp.toPx()),
                    )
                }
            }
        }
    }
}
