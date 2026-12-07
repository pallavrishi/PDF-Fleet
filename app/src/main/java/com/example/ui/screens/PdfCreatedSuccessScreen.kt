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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.example.R
import com.example.core.SafeFileShareHelper
import com.example.ui.components.CompactRowActionChip
import com.example.ui.components.DocumentThumbnailBox
import com.example.ui.components.FullScreenEdgeToEdgeDialog
import com.example.ui.theme.LocalSmartDocColors
import java.io.File
import java.util.Locale

/**
 * Reference Screen 13: Full-screen "PDF File Created Successfully!" confirmation screen
 * with light green gradient header, green check circle, file card + Rename, green Open pill, Mail & Share.
 */
@Composable
fun PdfCreatedSuccessScreenDialog(
    displayName: String,
    file: File?,
    isPdf: Boolean,
    lastModifiedMs: Long = System.currentTimeMillis(),
    isTxt: Boolean = false,
    isLocked: Boolean = false,
    customTitle: String? = null,
    subtitleNote: String? = null,
    canOpen: Boolean = true,
    canRename: Boolean = false,
    onOpen: () -> Unit,
    onMail: () -> Unit,
    onShare: () -> Unit,
    onRenameClick: (() -> Unit)? = null,
    onExtractTextOcr: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    val (dateStr, timeStr) = remember(lastModifiedMs) {
        SafeFileShareHelper.formatDateTime(lastModifiedMs, Locale.getDefault())
    }

    FullScreenEdgeToEdgeDialog(
        onDismissRequest = onDismiss,
        dismissOnClickOutside = false,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .testTag("pdf_created_success_screen"),
        ) {
            // Top light-green gradient wash matching reference screen 13
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(290.dp)
                    .background(extended.headerGradientBrush),
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("success_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.viewer_back_desc),
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(28.dp))

                // Green #00BF63 checkmark badge
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(38.dp),
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = customTitle ?: stringResource(
                        when {
                            isPdf -> R.string.success_pdf_created_title
                            isTxt -> R.string.success_txt_created_title
                            else -> R.string.success_jpeg_created_title
                        },
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("success_title_text"),
                )

                if (!subtitleNote.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = subtitleNote,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("success_subtitle_note"),
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                // White File Card with thumbnail, name, date/time, and Rename chip
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 520.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = if (extended.isDark) 0.dp else 2.dp),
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
                            file = file,
                            isPdf = isPdf,
                            isTxt = isTxt,
                            isLocked = isLocked,
                            modifier = Modifier.size(width = 48.dp, height = 62.dp),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = displayName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "$dateStr   $timeStr",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (canRename && onRenameClick != null) {
                            CompactRowActionChip(
                                icon = Icons.Filled.Edit,
                                label = stringResource(R.string.files_action_rename),
                                onClick = onRenameClick,
                                testTag = "success_rename_button",
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(26.dp))

                // Primary Green Pill "Open" button
                if (canOpen) {
                    Button(
                        onClick = onOpen,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .fillMaxWidth(0.76f)
                            .widthIn(max = 320.dp)
                            .defaultMinSize(minHeight = 50.dp)
                            .testTag("success_open_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.success_action_open),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Mail, Share (+ optional OCR) icon row
                Row(
                    horizontalArrangement = Arrangement.spacedBy(36.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SuccessIconAction(
                        icon = Icons.Filled.Email,
                        label = stringResource(R.string.success_action_mail),
                        onClick = onMail,
                        testTag = "success_mail_button",
                    )
                    SuccessIconAction(
                        icon = Icons.Filled.Share,
                        label = stringResource(R.string.success_action_share),
                        onClick = onShare,
                        testTag = "success_share_button",
                    )
                    if (onExtractTextOcr != null) {
                        SuccessIconAction(
                            icon = Icons.Filled.TextSnippet,
                            label = stringResource(R.string.ocr_badge_saved_short),
                            onClick = onExtractTextOcr,
                            testTag = "success_ocr_button",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SuccessIconAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String,
) {
    Column(
        modifier = Modifier
            .defaultMinSize(minWidth = 56.dp, minHeight = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(24.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}
