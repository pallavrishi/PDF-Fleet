package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.core.SafeFileShareHelper
import com.example.stage6.AiConsentModalState
import com.example.stage6.AiDocumentContext
import com.example.stage6.AiErrorReason
import com.example.stage6.AiInclusionNotice
import com.example.stage6.AiProgressInfo
import com.example.stage6.AiTextSource
import com.example.stage6.getLocalAppCheckDebugToken
import com.example.ui.theme.LocalSmartDocColors

/**
 * Renders either the First-Use Cloud AI Consent Dialog or the Per-Document Confirmation Dialog.
 * Guarantees no document text is ever sent to Gemini without explicit user confirmation.
 */
@Composable
fun AiConsentFlowDialogs(
    modalState: AiConsentModalState,
    onAllowFirstUse: () -> Unit,
    onConfirmDocumentSend: () -> Unit,
    onCancel: () -> Unit,
) {
    when (modalState) {
        AiConsentModalState.None -> Unit

        AiConsentModalState.FirstUseConsent -> {
            AlertDialog(
                onDismissRequest = onCancel,
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                icon = {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                },
                title = {
                    Text(
                        text = stringResource(R.string.ai_consent_first_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = stringResource(R.string.ai_consent_first_intro),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        ConsentBulletItem(text = stringResource(R.string.ai_consent_bullet_gemini))
                        ConsentBulletItem(text = stringResource(R.string.ai_consent_bullet_internet))
                        ConsentBulletItem(text = stringResource(R.string.ai_consent_bullet_text_only))
                        ConsentBulletItem(text = stringResource(R.string.ai_consent_bullet_withdraw))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("ai_consent_cancel_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.dialog_cancel),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = onAllowFirstUse,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("ai_consent_allow_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.ai_consent_allow_action),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                },
            )
        }

        is AiConsentModalState.DocumentSendConfirm -> {
            AlertDialog(
                onDismissRequest = onCancel,
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                icon = {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudUpload,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                },
                title = {
                    Text(
                        text = stringResource(R.string.ai_doc_confirm_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, LocalSmartDocColors.current.cardBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PictureAsPdf,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = modalState.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.ai_doc_page_count_format,
                                            modalState.totalPages,
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        Text(
                            text = stringResource(R.string.ai_doc_confirm_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (modalState.isTruncated) {
                            Text(
                                text = stringResource(
                                    R.string.ai_doc_confirm_large_note,
                                    modalState.includedPagesCount,
                                    modalState.totalPages,
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("ai_doc_confirm_cancel_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.dialog_cancel),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = onConfirmDocumentSend,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("ai_doc_confirm_send_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.ai_doc_confirm_send_action),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                },
            )
        }
    }
}

@Composable
private fun ConsentBulletItem(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = "•",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * Compact header card displaying the selected PDF's name, size, page count, text source badge,
 * optional large-document inclusion notice, and Change PDF button.
 */
@Composable
fun AiDocumentHeaderCard(
    document: AiDocumentContext,
    inclusionNotice: AiInclusionNotice?,
    onChangePdf: () -> Unit,
    modifier: Modifier = Modifier,
    dailyRemaining: Int? = null,
    dailyLimit: Int? = null,
) {
    val extended = LocalSmartDocColors.current
    val sourceLabelRes = when (document.textSource) {
        AiTextSource.PDF_TEXT_LAYER -> R.string.ai_source_text_layer
        AiTextSource.SAVED_OCR -> R.string.ai_source_saved_ocr
        AiTextSource.ON_DEVICE_OCR -> R.string.ai_source_device_ocr
        AiTextSource.SCANNED_NEEDS_OCR -> R.string.ai_source_scanned_needs_ocr
        AiTextSource.EMPTY -> R.string.ai_source_empty
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, extended.cardBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.PictureAsPdf,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = document.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(
                            R.string.ai_doc_meta_format,
                            SafeFileShareHelper.formatFileSize(document.sizeBytes),
                            document.totalPages,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(
                    onClick = onChangePdf,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 44.dp)
                        .testTag("ai_change_pdf_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SwapHoriz,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.ai_change_pdf),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (document.hasUsableText) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    },
                ) {
                    Text(
                        text = stringResource(sourceLabelRes),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (document.hasUsableText) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }

                if (dailyRemaining != null && dailyLimit != null && dailyLimit > 0) {
                    Spacer(modifier = Modifier.weight(1f))
                    AiDailyQuotaChip(
                        remaining = dailyRemaining,
                        limit = dailyLimit,
                        testTag = "ai_daily_quota_chip",
                    )
                }
            }

            if (inclusionNotice != null && (inclusionNotice.isTruncated || inclusionNotice.chunkCount > 1)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_large_pdf_notice"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        val msg = if (inclusionNotice.chunkCount > 1) {
                            stringResource(
                                R.string.ai_large_pdf_chunked_notice,
                                inclusionNotice.includedPagesCount,
                                inclusionNotice.totalPages,
                                inclusionNotice.chunkCount,
                            )
                        } else {
                            stringResource(
                                R.string.ai_large_pdf_truncated_notice,
                                inclusionNotice.includedPagesCount,
                                inclusionNotice.totalPages,
                                inclusionNotice.pageRangeSummary,
                            )
                        }
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Shown when a selected PDF is scanned (image-only) and has no saved OCR text yet.
 * Lets the user run existing on-device Hindi/English ML Kit OCR locally with progress & cancel.
 */
@Composable
fun AiScannedPdfPromptCard(
    isRunningOcr: Boolean,
    ocrProgress: AiProgressInfo?,
    onRunOcr: () -> Unit,
    onCancelOcr: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extended = LocalSmartDocColors.current
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ai_scanned_ocr_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.DocumentScanner,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.ai_scanned_pdf_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.ai_scanned_pdf_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (isRunningOcr) {
                val cur = ocrProgress?.currentStep ?: 1
                val total = (ocrProgress?.totalSteps ?: 1).coerceAtLeast(1)
                LinearProgressIndicator(
                    progress = { (cur.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.ai_ocr_progress_format, cur, total),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(
                        onClick = onCancelOcr,
                        modifier = Modifier.testTag("ai_ocr_cancel_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.dialog_cancel),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            } else {
                Button(
                    onClick = onRunOcr,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("ai_run_ocr_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Description,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.ai_run_ocr_action),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

/**
 * Friendly localized error card for all Stage 6 failure states with optional Retry action.
 */
@Composable
fun AiErrorBannerCard(
    reason: AiErrorReason,
    detail: String?,
    onRetry: (() -> Unit)?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val icon = when (reason) {
        AiErrorReason.NO_INTERNET -> Icons.Filled.WifiOff
        AiErrorReason.RATE_LIMIT_QUOTA,
        AiErrorReason.DAILY_LIMIT_REACHED,
        AiErrorReason.COOLDOWN_ACTIVE,
        AiErrorReason.SCANNED_NEEDS_OCR -> Icons.Filled.Warning
        else -> Icons.Filled.ErrorOutline
    }
    val message = aiErrorMessage(reason, detail)

    val context = LocalContext.current
    val debugToken = remember(context, reason, detail) {
        if (BuildConfig.DEBUG && reason == AiErrorReason.APP_CHECK_OR_CONFIG) {
            getLocalAppCheckDebugToken(context)
        } else {
            null
        }
    }
    var debugTokenCopied by remember(debugToken) { mutableStateOf(false) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ai_error_banner"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    if (!detail.isNullOrBlank() &&
                        (reason == AiErrorReason.APP_CHECK_OR_CONFIG || reason == AiErrorReason.SERVER_ERROR)
                    ) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = detail.take(180),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f),
                        )
                    }
                }
            }
            if (BuildConfig.DEBUG && !debugToken.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.ai_error_debug_token_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = debugToken,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("ai_debug_token_value"),
                        )
                        OutlinedButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(
                                    ClipData.newPlainText("App Check Debug Token", debugToken),
                                )
                                debugTokenCopied = true
                            },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("ai_copy_debug_token_button"),
                        ) {
                            Icon(
                                imageVector = if (debugTokenCopied) Icons.Filled.Check else Icons.Filled.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(
                                    if (debugTokenCopied) {
                                        R.string.ai_debug_token_copied
                                    } else {
                                        R.string.ai_copy_debug_token_action
                                    },
                                ),
                            )
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss) {
                    Text(
                        text = stringResource(R.string.action_close),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
                if (onRetry != null &&
                    reason != AiErrorReason.SCANNED_NEEDS_OCR &&
                    reason != AiErrorReason.EMPTY_TEXT &&
                    reason != AiErrorReason.PASSWORD_PROTECTED &&
                    reason != AiErrorReason.DAILY_LIMIT_REACHED
                ) {
                    Spacer(modifier = Modifier.width(6.dp))
                    OutlinedButton(
                        onClick = onRetry,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                        modifier = Modifier.testTag("ai_error_retry_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.web_to_pdf_retry_action),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AiDailyQuotaChip(
    remaining: Int,
    limit: Int,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val isExhausted = remaining <= 0
    val isLow = remaining in 1..3
    val containerColor = when {
        isExhausted -> MaterialTheme.colorScheme.errorContainer
        isLow -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    val contentColor = when {
        isExhausted -> MaterialTheme.colorScheme.onErrorContainer
        isLow -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }
    val label = if (isExhausted) {
        stringResource(R.string.ai_daily_quota_empty_badge, limit)
    } else {
        stringResource(R.string.ai_daily_quota_badge, remaining, limit)
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        modifier = modifier.testTag(testTag),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun aiErrorMessage(reason: AiErrorReason, detail: String? = null): String {
    return when (reason) {
        AiErrorReason.NO_INTERNET -> stringResource(R.string.ai_error_no_internet)
        AiErrorReason.RATE_LIMIT_QUOTA -> stringResource(R.string.ai_error_rate_limit)
        AiErrorReason.DAILY_LIMIT_REACHED -> {
            val limit = detail?.toIntOrNull() ?: com.example.stage6.AiFreeTierGuard.DEFAULT_DAILY_LIMIT
            stringResource(R.string.ai_error_daily_limit, limit)
        }
        AiErrorReason.COOLDOWN_ACTIVE -> {
            val seconds = detail?.toIntOrNull()
            if (seconds != null && seconds > 0) {
                stringResource(R.string.ai_error_cooldown_seconds, seconds)
            } else {
                stringResource(R.string.ai_error_cooldown)
            }
        }
        AiErrorReason.EMPTY_TEXT -> stringResource(R.string.ai_error_empty_text)
        AiErrorReason.SCANNED_NEEDS_OCR -> stringResource(R.string.ai_error_scanned_needs_ocr)
        AiErrorReason.CANCELLED -> stringResource(R.string.ai_error_cancelled)
        AiErrorReason.PASSWORD_PROTECTED -> stringResource(R.string.manage_error_password_protected)
        AiErrorReason.CORRUPTED_FILE -> stringResource(R.string.manage_error_corrupted)
        AiErrorReason.TIMEOUT -> stringResource(R.string.ai_error_timeout)
        AiErrorReason.APP_CHECK_OR_CONFIG -> stringResource(R.string.ai_error_config)
        AiErrorReason.SERVER_ERROR -> stringResource(R.string.ai_error_server)
        AiErrorReason.SAVE_FAILED -> stringResource(R.string.convert_error_save_failed)
    }
}

/**
 * Mandatory short note: "AI answers can be wrong. Check important information."
 */
@Composable
fun AiDisclaimerBanner(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .testTag("ai_disclaimer_note"),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Filled.AutoAwesome,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = stringResource(R.string.ai_disclaimer_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
