package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.example.R
import com.example.core.SafeFileShareHelper
import com.example.manage.LockedPdfUiState
import com.example.ui.MyDocumentFileItem
import com.example.ui.components.DeleteFileConfirmDialog
import com.example.ui.components.DocumentThumbnailBox
import com.example.ui.components.EnterPasswordDialog
import com.example.ui.components.SetPasswordDialog
import com.example.ui.components.SmartDocLoadingDialog
import com.example.ui.theme.LocalSmartDocColors
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LockedPdfScreen(
    uiState: LockedPdfUiState,
    myDocuments: List<MyDocumentFileItem>,
    onBack: () -> Unit,
    onPickToLockFromDevice: () -> Unit,
    onStartLockLocalFile: (File) -> Unit,
    onConfirmLock: (String) -> Unit,
    onDismissLockPrompt: () -> Unit,
    onPickToUnlockFromDevice: () -> Unit,
    onStartUnlockLocalFile: (File) -> Unit,
    onConfirmUnlock: (String) -> Unit,
    onDismissUnlockPrompt: () -> Unit,
    onOpenDocument: (MyDocumentFileItem) -> Unit,
    onShareDocument: (MyDocumentFileItem) -> Unit,
    onDeleteDocument: (MyDocumentFileItem) -> Unit,
    onOpenSavedInViewer: () -> Unit,
    onMailSaved: () -> Unit,
    onShareSaved: () -> Unit,
    onRenameSaved: (File, String, (Boolean, File?) -> Unit) -> Unit,
    onDismissSavedResult: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    var showPickLockSourceSheet by remember { mutableStateOf(false) }
    var showPickUnlockSourceSheet by remember { mutableStateOf(false) }
    var showPickUnlockableLocalSheet by remember { mutableStateOf(false) }
    var showPickLockedLocalSheet by remember { mutableStateOf(false) }
    var deleteTargetDoc by remember { mutableStateOf<MyDocumentFileItem?>(null) }

    val lockedDocs = remember(myDocuments) {
        myDocuments.filter { it.isPdf && it.isLocked }
    }

    if (uiState.isBusy) {
        SmartDocLoadingDialog()
    }

    uiState.savedResult?.let { saved ->
        ManageSavedSuccessDialog(
            result = saved,
            onOpenInViewer = onOpenSavedInViewer,
            onMailPdf = onMailSaved,
            onSharePdf = onShareSaved,
            onRenamePdf = onRenameSaved,
            onDismiss = onDismissSavedResult,
        )
    }

    val pendingLockName = uiState.pendingLockDisplayName
    if (uiState.pendingLockSourceFile != null && pendingLockName != null) {
        SetPasswordDialog(
            subtitle = stringResource(R.string.locked_pdf_set_subtitle, pendingLockName),
            isBusy = uiState.isBusy,
            isComingSoonPreview = false,
            onConfirm = onConfirmLock,
            onDismiss = onDismissLockPrompt,
        )
    }

    val pendingUnlockName = uiState.pendingUnlockDisplayName
    if (uiState.pendingUnlockFile != null && pendingUnlockName != null) {
        EnterPasswordDialog(
            subtitle = stringResource(R.string.locked_pdf_unlock_subtitle, pendingUnlockName),
            errorMessage = if (uiState.unlockWrongPassword) {
                stringResource(R.string.viewer_password_wrong)
            } else {
                null
            },
            isBusy = uiState.isBusy,
            isComingSoonPreview = false,
            onConfirm = onConfirmUnlock,
            onDismiss = onDismissUnlockPrompt,
        )
    }

    if (showPickLockSourceSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showPickLockSourceSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
                    .testTag("locked_pick_source_sheet"),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.locked_pdf_lock_a_pdf),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Button(
                    onClick = {
                        showPickLockSourceSheet = false
                        onPickToLockFromDevice()
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 50.dp)
                        .testTag("locked_pick_lock_device_button"),
                ) {
                    Text(
                        text = stringResource(R.string.manage_pick_from_device),
                        fontWeight = FontWeight.Bold,
                    )
                }
                OutlinedButton(
                    onClick = {
                        showPickLockSourceSheet = false
                        showPickUnlockableLocalSheet = true
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, extended.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("locked_pick_lock_files_button"),
                ) {
                    Text(
                        text = stringResource(R.string.manage_pick_from_my_docs),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }

    if (showPickUnlockSourceSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showPickUnlockSourceSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
                    .testTag("unlock_pick_source_sheet"),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.locked_pdf_unlock_a_pdf),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Button(
                    onClick = {
                        showPickUnlockSourceSheet = false
                        onPickToUnlockFromDevice()
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 50.dp)
                        .testTag("locked_pick_unlock_device_button"),
                ) {
                    Text(
                        text = stringResource(R.string.manage_pick_from_device),
                        fontWeight = FontWeight.Bold,
                    )
                }
                OutlinedButton(
                    onClick = {
                        showPickUnlockSourceSheet = false
                        showPickLockedLocalSheet = true
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, extended.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("locked_pick_unlock_files_button"),
                ) {
                    Text(
                        text = stringResource(R.string.locked_pdf_unlock_from_my_docs),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }

    if (showPickUnlockableLocalSheet) {
        PickFromMyDocsPdfSheet(
            myDocuments = myDocuments,
            onlyLocked = false,
            onSelectPdf = { onStartLockLocalFile(it.file) },
            onDismiss = { showPickUnlockableLocalSheet = false },
        )
    }

    if (showPickLockedLocalSheet) {
        PickFromMyDocsPdfSheet(
            myDocuments = myDocuments,
            onlyLocked = true,
            onSelectPdf = { onStartUnlockLocalFile(it.file) },
            onDismiss = { showPickLockedLocalSheet = false },
        )
    }

    val deleteDoc = deleteTargetDoc
    if (deleteDoc != null) {
        DeleteFileConfirmDialog(
            fileName = deleteDoc.displayName,
            onConfirm = {
                deleteTargetDoc = null
                onDeleteDocument(deleteDoc)
            },
            onDismiss = { deleteTargetDoc = null },
        )
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("locked_pdf_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Column(modifier = Modifier.background(extended.softHeaderBrush)) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                        navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("locked_pdf_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.viewer_back_desc),
                            )
                        }
                    },
                    title = {
                        Text(
                            text = stringResource(R.string.locked_pdf_screen_title_both),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    },
                )
                HorizontalDivider(color = extended.cardBorder)
                if (uiState.isImporting) {
                    LinearProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    )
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
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .testTag("locked_pdf_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "locked_actions_row") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = { showPickLockSourceSheet = true },
                            enabled = !uiState.isImporting && !uiState.isBusy,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = Color.White,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 52.dp)
                                .testTag("locked_pdf_lock_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.locked_pdf_lock_a_pdf),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        OutlinedButton(
                            onClick = { showPickUnlockSourceSheet = true },
                            enabled = !uiState.isImporting && !uiState.isBusy,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, extended.cardBorder),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 52.dp)
                                .testTag("locked_pdf_unlock_device_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LockOpen,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.locked_pdf_unlock_a_pdf),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.locked_pdf_unlock_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                item(key = "locked_list_header") {
                    Text(
                        text = stringResource(R.string.locked_pdf_list_header, lockedDocs.size),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }

                if (lockedDocs.isEmpty()) {
                    item(key = "locked_empty_state") {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("locked_pdf_empty_card"),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            border = BorderStroke(1.dp, extended.cardBorder),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(30.dp),
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.locked_pdf_empty_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = stringResource(R.string.locked_pdf_empty_body),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                } else {
                    items(items = lockedDocs, key = { it.file.absolutePath }) { doc ->
                        LockedPdfListRowCard(
                            item = doc,
                            onOpen = { onOpenDocument(doc) },
                            onUnlock = { onStartUnlockLocalFile(doc.file) },
                            onShare = { onShareDocument(doc) },
                            onDelete = { deleteTargetDoc = doc },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LockedPdfListRowCard(
    item: MyDocumentFileItem,
    onOpen: () -> Unit,
    onUnlock: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    val sizeStr = remember(item.sizeBytes) { SafeFileShareHelper.formatFileSize(item.sizeBytes) }
    val (dateStr, _) = remember(item.lastModifiedMs) {
        SafeFileShareHelper.formatDateTime(item.lastModifiedMs, Locale.getDefault())
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onOpen)
            .testTag("locked_pdf_item_${item.displayName}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, extended.cardBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DocumentThumbnailBox(
                file = item.file,
                isPdf = true,
                isLocked = true,
                modifier = Modifier.size(width = 48.dp, height = 62.dp),
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "$sizeStr  •  $dateStr",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = stringResource(R.string.locked_pdf_badge),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .defaultMinSize(minHeight = 40.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onUnlock)
                    .testTag("locked_pdf_unlock_item_${item.displayName}"),
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primary,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.LockOpen,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.locked_pdf_unlock_action),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            IconButton(
                onClick = onShare,
                modifier = Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 44.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = stringResource(R.string.file_action_share),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 44.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = stringResource(R.string.file_action_delete),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
