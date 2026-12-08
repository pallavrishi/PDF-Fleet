package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.core.SafeFileShareHelper
import com.example.signature.CreateSignUiState
import com.example.signature.SavedSignature
import com.example.signature.SignatureInkPalette
import com.example.signature.SignaturePoint
import com.example.signature.SignatureSourceType
import com.example.ui.components.SafeCardDialog
import com.example.signature.SignatureStroke
import com.example.signature.TypedSignatureStyle
import com.example.ui.theme.LocalSmartDocColors
import com.example.ui.theme.ToolSignOrange
import java.util.Locale
import kotlin.math.ceil

@Composable
fun CreateSignScreen(
    uiState: CreateSignUiState,
    onBack: () -> Unit,
    onOpenCreator: (SignatureSourceType) -> Unit,
    onCloseCreator: () -> Unit,
    onSelectTab: (SignatureSourceType) -> Unit,
    onNameChange: (String) -> Unit,
    onInkColorChange: (Int) -> Unit,
    onStrokeWidthChange: (Float) -> Unit,
    onTypedTextChange: (String) -> Unit,
    onTypedStyleChange: (TypedSignatureStyle) -> Unit,
    onPickImageFromGallery: () -> Unit,
    onRemoveBackgroundChange: (Boolean) -> Unit,
    onThresholdChange: (Int) -> Unit,
    onSaveDrawn: (List<SignatureStroke>, Float, Float) -> Unit,
    onSaveTyped: () -> Unit,
    onSaveImage: () -> Unit,
    onDeleteSignature: (String) -> Unit,
    onRenameSignature: (String, String) -> Unit,
    loadSignatureBitmap: suspend (String) -> Bitmap?,
    previewTypedSignature: suspend (String, TypedSignatureStyle, Int) -> Bitmap?,
    previewImageSignature: suspend (Uri, Boolean, Int) -> Bitmap?,
) {
    val extended = LocalSmartDocColors.current
    var renameTarget by remember { mutableStateOf<SavedSignature?>(null) }
    var deleteTarget by remember { mutableStateOf<SavedSignature?>(null) }

    BackHandler(onBack = {
        if (uiState.isCreatorSheetOpen) onCloseCreator() else onBack()
    })

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("create_sign_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = { onOpenCreator(SignatureSourceType.DRAW) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = Color.White,
                shape = CircleShape,
                modifier = Modifier
                    .navigationBarsPadding()
                    .testTag("create_sign_fab"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.sign_create_new),
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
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
                    title = stringResource(R.string.home_tool_create_sign),
                    backTestTag = "create_sign_back_button",
                    onBack = onBack,
                )

                // Local-only privacy pill
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, extended.cardBorder),
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .widthIn(max = 560.dp)
                        .fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.sign_local_only_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Quick creation mode buttons (Draw / Type / Gallery)
                Row(
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .widthIn(max = 560.dp)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SignatureModeQuickCard(
                        icon = Icons.Filled.Draw,
                        label = stringResource(R.string.sign_tab_draw),
                        onClick = { onOpenCreator(SignatureSourceType.DRAW) },
                        testTag = "create_sign_quick_draw",
                        modifier = Modifier.weight(1f),
                    )
                    SignatureModeQuickCard(
                        icon = Icons.Filled.Keyboard,
                        label = stringResource(R.string.sign_tab_type),
                        onClick = { onOpenCreator(SignatureSourceType.TYPE) },
                        testTag = "create_sign_quick_type",
                        modifier = Modifier.weight(1f),
                    )
                    SignatureModeQuickCard(
                        icon = Icons.Filled.Image,
                        label = stringResource(R.string.sign_tab_image),
                        onClick = { onOpenCreator(SignatureSourceType.IMAGE) },
                        testTag = "create_sign_quick_image",
                        modifier = Modifier.weight(1f),
                    )
                }

                if (uiState.isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                } else if (uiState.savedSignatures.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            ),
                            border = BorderStroke(1.dp, extended.cardBorder),
                            modifier = Modifier
                                .widthIn(max = 420.dp)
                                .fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = ToolSignOrange.copy(alpha = 0.14f),
                                    modifier = Modifier.size(64.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.Draw,
                                            contentDescription = null,
                                            tint = ToolSignOrange,
                                            modifier = Modifier.size(32.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.sign_empty_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.sign_empty_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Button(
                                    onClick = { onOpenCreator(SignatureSourceType.DRAW) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = Color.White,
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("create_sign_empty_cta"),
                                ) {
                                    Text(
                                        text = stringResource(R.string.sign_create_new),
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .widthIn(max = 560.dp)
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item {
                            Text(
                                text = stringResource(R.string.sign_saved_count, uiState.savedSignatures.size),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        items(uiState.savedSignatures, key = { it.id }) { sig ->
                            SavedSignatureCard(
                                signature = sig,
                                loadBitmap = loadSignatureBitmap,
                                onRenameClick = { renameTarget = sig },
                                onDeleteClick = { deleteTarget = sig },
                            )
                        }
                    }
                }
            }
        }
    }

    if (uiState.isCreatorSheetOpen) {
        SignatureCreatorDialog(
            activeTab = uiState.activeTab,
            signatureName = uiState.signatureName,
            inkColorArgb = uiState.inkColorArgb,
            drawStrokeWidthDp = uiState.drawStrokeWidthDp,
            typedText = uiState.typedText,
            typedStyle = uiState.typedStyle,
            pickedImageUri = uiState.pickedImageUri,
            removeImageBackground = uiState.removeImageBackground,
            backgroundThreshold = uiState.backgroundThreshold,
            isSaving = uiState.isSaving,
            primaryActionLabel = stringResource(R.string.sign_save_signature),
            showNameField = true,
            onSelectTab = onSelectTab,
            onNameChange = onNameChange,
            onInkColorChange = onInkColorChange,
            onStrokeWidthChange = onStrokeWidthChange,
            onTypedTextChange = onTypedTextChange,
            onTypedStyleChange = onTypedStyleChange,
            onPickImageFromGallery = onPickImageFromGallery,
            onRemoveBackgroundChange = onRemoveBackgroundChange,
            onThresholdChange = onThresholdChange,
            onConfirmDraw = onSaveDrawn,
            onConfirmType = onSaveTyped,
            onConfirmImage = onSaveImage,
            previewTypedSignature = previewTypedSignature,
            previewImageSignature = previewImageSignature,
            onDismiss = onCloseCreator,
        )
    }

    renameTarget?.let { target ->
        var text by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text(stringResource(R.string.sign_rename_title), fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.sign_name_label)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameSignature(target.id, text)
                        renameTarget = null
                    },
                    enabled = text.isNotBlank(),
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text(stringResource(R.string.sign_delete_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.sign_delete_body, target.name)) },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteSignature(target.id)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = Color.White,
                    ),
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
        )
    }
}

@Composable
private fun SignatureModeQuickCard(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val extended = LocalSmartDocColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = modifier
            .defaultMinSize(minHeight = 68.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SavedSignatureCard(
    signature: SavedSignature,
    loadBitmap: suspend (String) -> Bitmap?,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    val bmp by produceState<Bitmap?>(initialValue = null, signature.fileName) {
        value = loadBitmap(signature.fileName)
    }
    val (dateStr, _) = remember(signature.createdAtMs) {
        SafeFileShareHelper.formatDateTime(signature.createdAtMs, Locale.getDefault())
    }
    val typeLabel = when (signature.sourceType) {
        SignatureSourceType.DRAW -> stringResource(R.string.sign_tab_draw)
        SignatureSourceType.TYPE -> stringResource(R.string.sign_tab_type)
        SignatureSourceType.IMAGE -> stringResource(R.string.sign_tab_image)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("saved_signature_card_${signature.id}"),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, extended.cardBorder, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                CheckerboardTransparencyBackground(modifier = Modifier.fillMaxSize())
                val loaded = bmp
                if (loaded != null && !loaded.isRecycled) {
                    Image(
                        bitmap = loaded.asImageBitmap(),
                        contentDescription = signature.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(10.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = signature.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "$typeLabel • $dateStr",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onRenameClick,
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = stringResource(R.string.action_rename),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onDeleteClick,
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = stringResource(R.string.action_delete),
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
fun CheckerboardTransparencyBackground(
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val tile = 16f
        val cols = ceil(size.width / tile).toInt()
        val rows = ceil(size.height / tile).toInt()
        val light = Color(0xFFF8FAFC)
        val dark = Color(0xFFE2E8F0)
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                drawRect(
                    color = if ((r + c) % 2 == 0) light else dark,
                    topLeft = Offset(c * tile, r * tile),
                    size = Size(tile, tile),
                )
            }
        }
    }
}

/**
 * Reusable full-featured Signature Creator Dialog used by both Create Sign screen and PDF Editor Sign tab.
 */
@Composable
fun SignatureCreatorDialog(
    activeTab: SignatureSourceType,
    signatureName: String,
    inkColorArgb: Int,
    drawStrokeWidthDp: Float,
    typedText: String,
    typedStyle: TypedSignatureStyle,
    pickedImageUri: Uri?,
    removeImageBackground: Boolean,
    backgroundThreshold: Int,
    isSaving: Boolean,
    primaryActionLabel: String,
    showNameField: Boolean,
    extraFooterContent: (@Composable () -> Unit)? = null,
    onSelectTab: (SignatureSourceType) -> Unit,
    onNameChange: (String) -> Unit,
    onInkColorChange: (Int) -> Unit,
    onStrokeWidthChange: (Float) -> Unit,
    onTypedTextChange: (String) -> Unit,
    onTypedStyleChange: (TypedSignatureStyle) -> Unit,
    onPickImageFromGallery: () -> Unit,
    onRemoveBackgroundChange: (Boolean) -> Unit,
    onThresholdChange: (Int) -> Unit,
    onConfirmDraw: (List<SignatureStroke>, Float, Float) -> Unit,
    onConfirmType: () -> Unit,
    onConfirmImage: () -> Unit,
    previewTypedSignature: suspend (String, TypedSignatureStyle, Int) -> Bitmap?,
    previewImageSignature: suspend (Uri, Boolean, Int) -> Bitmap?,
    onDismiss: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    val density = LocalDensity.current
    val strokes = remember { mutableStateListOf<SignatureStroke>() }
    val activePoints = remember { mutableStateListOf<SignaturePoint>() }
    var padWidthPx by remember { mutableFloatStateOf(900f) }
    var padHeightPx by remember { mutableFloatStateOf(360f) }

    // Synchronous local TextFieldValue states prevent async StateFlow round-trips
    // from resetting the IME cursor back to index 0 after the first typed character.
    var typedTextFieldValue by remember {
        mutableStateOf(TextFieldValue(text = typedText, selection = TextRange(typedText.length)))
    }
    val recentLocalTypedTexts = remember { ArrayDeque<String>() }
    LaunchedEffect(typedText) {
        if (typedText == typedTextFieldValue.text) {
            recentLocalTypedTexts.clear()
        } else {
            val echoIdx = recentLocalTypedTexts.indexOf(typedText)
            if (echoIdx >= 0) {
                repeat(echoIdx + 1) { recentLocalTypedTexts.removeFirst() }
            } else {
                recentLocalTypedTexts.clear()
                typedTextFieldValue = TextFieldValue(
                    text = typedText,
                    selection = TextRange(typedText.length),
                )
            }
        }
    }

    var signatureNameFieldValue by remember {
        mutableStateOf(TextFieldValue(text = signatureName, selection = TextRange(signatureName.length)))
    }
    val recentLocalSignatureNames = remember { ArrayDeque<String>() }
    LaunchedEffect(signatureName) {
        if (signatureName == signatureNameFieldValue.text) {
            recentLocalSignatureNames.clear()
        } else {
            val echoIdx = recentLocalSignatureNames.indexOf(signatureName)
            if (echoIdx >= 0) {
                repeat(echoIdx + 1) { recentLocalSignatureNames.removeFirst() }
            } else {
                recentLocalSignatureNames.clear()
                signatureNameFieldValue = TextFieldValue(
                    text = signatureName,
                    selection = TextRange(signatureName.length),
                )
            }
        }
    }

    SafeCardDialog(
        onDismissRequest = onDismiss,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp)
                .widthIn(max = 560.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 4.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.sign_create_new),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.action_close),
                        )
                    }
                }

                // 3-way tab selector: Draw / Type / Image
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SignatureTabChip(
                        label = stringResource(R.string.sign_tab_draw),
                        selected = activeTab == SignatureSourceType.DRAW,
                        onClick = { onSelectTab(SignatureSourceType.DRAW) },
                        testTag = "sign_creator_tab_draw",
                        modifier = Modifier.weight(1f),
                    )
                    SignatureTabChip(
                        label = stringResource(R.string.sign_tab_type),
                        selected = activeTab == SignatureSourceType.TYPE,
                        onClick = { onSelectTab(SignatureSourceType.TYPE) },
                        testTag = "sign_creator_tab_type",
                        modifier = Modifier.weight(1f),
                    )
                    SignatureTabChip(
                        label = stringResource(R.string.sign_tab_image),
                        selected = activeTab == SignatureSourceType.IMAGE,
                        onClick = { onSelectTab(SignatureSourceType.IMAGE) },
                        testTag = "sign_creator_tab_image",
                        modifier = Modifier.weight(1f),
                    )
                }

                when (activeTab) {
                    SignatureSourceType.DRAW -> {
                        val strokePx = with(density) { drawStrokeWidthDp.dp.toPx() }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(210.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                                .onSizeChanged { size ->
                                    if (size.width > 0 && size.height > 0) {
                                        padWidthPx = size.width.toFloat()
                                        padHeightPx = size.height.toFloat()
                                    }
                                }
                                .pointerInput(inkColorArgb, strokePx) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown()
                                        activePoints.clear()
                                        val w = size.width.toFloat().coerceAtLeast(1f)
                                        val h = size.height.toFloat().coerceAtLeast(1f)
                                        activePoints.add(
                                            SignaturePoint(
                                                (down.position.x / w).coerceIn(0f, 1f),
                                                (down.position.y / h).coerceIn(0f, 1f),
                                            ),
                                        )
                                        down.consume()
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull() ?: break
                                            if (!change.pressed) break
                                            activePoints.add(
                                                SignaturePoint(
                                                    (change.position.x / w).coerceIn(0f, 1f),
                                                    (change.position.y / h).coerceIn(0f, 1f),
                                                ),
                                            )
                                            change.consume()
                                        }
                                        if (activePoints.isNotEmpty()) {
                                            strokes.add(
                                                SignatureStroke(
                                                    points = activePoints.toList(),
                                                    colorArgb = inkColorArgb,
                                                    strokeWidthPx = strokePx,
                                                ),
                                            )
                                            activePoints.clear()
                                        }
                                    }
                                }
                                .testTag("sign_draw_pad"),
                        ) {
                            CheckerboardTransparencyBackground(modifier = Modifier.fillMaxSize())
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                fun drawOne(stroke: SignatureStroke) {
                                    if (stroke.points.isEmpty()) return
                                    if (stroke.points.size == 1) {
                                        val pt = stroke.points.first()
                                        drawCircle(
                                            color = Color(stroke.colorArgb),
                                            radius = stroke.strokeWidthPx / 2f,
                                            center = Offset(pt.x * size.width, pt.y * size.height),
                                        )
                                        return
                                    }
                                    val path = Path().apply {
                                        val first = stroke.points.first()
                                        moveTo(first.x * size.width, first.y * size.height)
                                        for (i in 1 until stroke.points.size) {
                                            val p = stroke.points[i]
                                            lineTo(p.x * size.width, p.y * size.height)
                                        }
                                    }
                                    drawPath(
                                        path = path,
                                        color = Color(stroke.colorArgb),
                                        style = Stroke(
                                            width = stroke.strokeWidthPx,
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round,
                                        ),
                                    )
                                }
                                strokes.forEach { drawOne(it) }
                                if (activePoints.isNotEmpty()) {
                                    drawOne(
                                        SignatureStroke(
                                            points = activePoints.toList(),
                                            colorArgb = inkColorArgb,
                                            strokeWidthPx = strokePx,
                                        ),
                                    )
                                }
                            }
                            if (strokes.isEmpty() && activePoints.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.sign_draw_hint),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFF64748B),
                                    modifier = Modifier.align(Alignment.Center),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            ColorDotsRow(
                                colors = SignatureInkPalette.colors,
                                selectedArgb = inkColorArgb,
                                onSelect = onInkColorChange,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                IconButton(
                                    onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) },
                                    enabled = strokes.isNotEmpty(),
                                    modifier = Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 44.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Undo,
                                        contentDescription = stringResource(R.string.editor_action_undo),
                                    )
                                }
                                IconButton(
                                    onClick = { strokes.clear() },
                                    enabled = strokes.isNotEmpty(),
                                    modifier = Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 44.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = stringResource(R.string.sign_clear_pad),
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.editor_label_pen_size),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Slider(
                                value = drawStrokeWidthDp,
                                onValueChange = onStrokeWidthChange,
                                valueRange = 1.5f..8.5f,
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    SignatureSourceType.TYPE -> {
                        val currentTypedText = typedTextFieldValue.text
                        val typedPreview by produceState<Bitmap?>(
                            initialValue = null,
                            currentTypedText,
                            typedStyle,
                            inkColorArgb,
                        ) {
                            value = if (currentTypedText.isNotBlank()) {
                                previewTypedSignature(currentTypedText, typedStyle, inkColorArgb)
                            } else {
                                null
                            }
                        }

                        OutlinedTextField(
                            value = typedTextFieldValue,
                            onValueChange = { newValue ->
                                val prevText = typedTextFieldValue.text
                                typedTextFieldValue = newValue
                                if (newValue.text != prevText) {
                                    recentLocalTypedTexts.addLast(newValue.text)
                                    if (recentLocalTypedTexts.size > 12) {
                                        recentLocalTypedTexts.removeFirst()
                                    }
                                    onTypedTextChange(newValue.text)
                                }
                            },
                            singleLine = true,
                            label = { Text(stringResource(R.string.sign_type_input_label)) },
                            placeholder = { Text(stringResource(R.string.sign_type_input_hint)) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sign_type_input"),
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(110.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, extended.cardBorder, RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            CheckerboardTransparencyBackground(modifier = Modifier.fillMaxSize())
                            val preview = typedPreview
                            if (preview != null && !preview.isRecycled) {
                                Image(
                                    bitmap = preview.asImageBitmap(),
                                    contentDescription = currentTypedText,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(12.dp),
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.sign_type_preview_placeholder),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF64748B),
                                )
                            }
                        }

                        // 4 Style options
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                SignatureTabChip(
                                    label = stringResource(R.string.sign_style_classic_script),
                                    selected = typedStyle == TypedSignatureStyle.CLASSIC_SCRIPT,
                                    onClick = { onTypedStyleChange(TypedSignatureStyle.CLASSIC_SCRIPT) },
                                    testTag = "sign_style_classic",
                                    modifier = Modifier.weight(1f),
                                )
                                SignatureTabChip(
                                    label = stringResource(R.string.sign_style_elegant_cursive),
                                    selected = typedStyle == TypedSignatureStyle.ELEGANT_CURSIVE,
                                    onClick = { onTypedStyleChange(TypedSignatureStyle.ELEGANT_CURSIVE) },
                                    testTag = "sign_style_cursive",
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                SignatureTabChip(
                                    label = stringResource(R.string.sign_style_formal_serif),
                                    selected = typedStyle == TypedSignatureStyle.FORMAL_SERIF,
                                    onClick = { onTypedStyleChange(TypedSignatureStyle.FORMAL_SERIF) },
                                    testTag = "sign_style_serif",
                                    modifier = Modifier.weight(1f),
                                )
                                SignatureTabChip(
                                    label = stringResource(R.string.sign_style_modern_clean),
                                    selected = typedStyle == TypedSignatureStyle.MODERN_CLEAN,
                                    onClick = { onTypedStyleChange(TypedSignatureStyle.MODERN_CLEAN) },
                                    testTag = "sign_style_modern",
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                        ColorDotsRow(
                            colors = SignatureInkPalette.colors,
                            selectedArgb = inkColorArgb,
                            onSelect = onInkColorChange,
                        )
                    }

                    SignatureSourceType.IMAGE -> {
                        val imgPreview by produceState<Bitmap?>(
                            initialValue = null,
                            pickedImageUri,
                            removeImageBackground,
                            backgroundThreshold,
                        ) {
                            value = pickedImageUri?.let {
                                previewImageSignature(it, removeImageBackground, backgroundThreshold)
                            }
                        }

                        OutlinedButton(
                            onClick = onPickImageFromGallery,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("sign_pick_gallery_button"),
                        ) {
                            Icon(imageVector = Icons.Filled.Image, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.sign_pick_image_button))
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, extended.cardBorder, RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            CheckerboardTransparencyBackground(modifier = Modifier.fillMaxSize())
                            val bmp = imgPreview
                            if (bmp != null && !bmp.isRecycled) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = stringResource(R.string.sign_tab_image),
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(10.dp),
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.sign_image_placeholder),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF64748B),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.sign_remove_bg_toggle),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = stringResource(R.string.sign_remove_bg_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = removeImageBackground,
                                onCheckedChange = onRemoveBackgroundChange,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                                ),
                            )
                        }

                        if (removeImageBackground && pickedImageUri != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.sign_bg_sensitivity),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Slider(
                                    value = backgroundThreshold.toFloat(),
                                    onValueChange = { onThresholdChange(it.toInt()) },
                                    valueRange = 140f..240f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = MaterialTheme.colorScheme.primary,
                                        activeTrackColor = MaterialTheme.colorScheme.primary,
                                    ),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                if (showNameField) {
                    OutlinedTextField(
                        value = signatureNameFieldValue,
                        onValueChange = { newValue ->
                            val prevText = signatureNameFieldValue.text
                            signatureNameFieldValue = newValue
                            if (newValue.text != prevText) {
                                recentLocalSignatureNames.addLast(newValue.text)
                                if (recentLocalSignatureNames.size > 12) {
                                    recentLocalSignatureNames.removeFirst()
                                }
                                onNameChange(newValue.text)
                            }
                        },
                        singleLine = true,
                        label = { Text(stringResource(R.string.sign_name_optional_label)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                extraFooterContent?.invoke()

                val canConfirm = when (activeTab) {
                    SignatureSourceType.DRAW -> strokes.isNotEmpty()
                    SignatureSourceType.TYPE -> typedTextFieldValue.text.isNotBlank()
                    SignatureSourceType.IMAGE -> pickedImageUri != null
                } && !isSaving

                Button(
                    onClick = {
                        when (activeTab) {
                            SignatureSourceType.DRAW -> onConfirmDraw(strokes.toList(), padWidthPx, padHeightPx)
                            SignatureSourceType.TYPE -> onConfirmType()
                            SignatureSourceType.IMAGE -> onConfirmImage()
                        }
                    },
                    enabled = canConfirm,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 50.dp)
                        .testTag("sign_creator_confirm_button"),
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp),
                        )
                    } else {
                        Icon(imageVector = Icons.Filled.Check, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = primaryActionLabel, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SignatureTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val extended = LocalSmartDocColors.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else extended.cardBorder,
        ),
        modifier = modifier
            .defaultMinSize(minHeight = 42.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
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
