package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.core.AppLanguage
import com.example.core.AppThemeMode
import com.example.core.SafeFileShareHelper
import com.example.core.StorageUsageInfo
import com.example.core.UserPreferences
import com.example.ui.components.SmartDocBrandMark
import com.example.ui.theme.LocalSmartDocColors

/**
 * Settings screen organized into:
 * - General: Favourites, Language (Hindi/English), Theme (Light/Dark/System)
 * - Privacy & Security: Lock PDF, AI Consent status + Withdraw button, Clear AI Chat History,
 *   Clear All Saved AI Data, plain-language Local-First Privacy Note
 * - Storage: Usage breakdown (Documents, Trash, AI data, Cache, Total), Clear Cache, Clear Trash
 * - About: App Version, Send Feedback (email intent), Privacy Policy
 */
@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    storageUsage: StorageUsageInfo,
    onBack: () -> Unit,
    onOpenFavourites: () -> Unit,
    onOpenLockedPdf: () -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onDarkThemeChange: (Boolean) -> Unit,
    onCloudAiConsentChange: (Boolean) -> Unit,
    onClearAiChatHistoryClick: () -> Unit,
    onClearAllAiDataClick: () -> Unit,
    onClearCacheClick: () -> Unit,
    onClearTrashClick: () -> Unit,
    onSendFeedbackClick: () -> Unit,
    onPrivacyClick: () -> Unit,
    showAdPrivacyOptions: Boolean = false,
    onOpenAdPrivacyOptions: () -> Unit = {},
    crashLogCount: Int = 0,
    onViewCrashLogsClick: () -> Unit = {},
    onClearCrashLogsClick: () -> Unit = {},
) {
    val extended = LocalSmartDocColors.current
    val systemDark = isSystemInDarkTheme()
    val effectiveDark = when (preferences.themeMode) {
        AppThemeMode.SYSTEM -> systemDark
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    var showLanguageDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showWithdrawAiConsentDialog by remember { mutableStateOf(false) }
    var showClearChatConfirmDialog by remember { mutableStateOf(false) }
    var showClearAllAiConfirmDialog by remember { mutableStateOf(false) }
    var showClearTrashConfirmDialog by remember { mutableStateOf(false) }
    var showClearCrashLogsConfirmDialog by remember { mutableStateOf(false) }

    val formattedDocs = SafeFileShareHelper.formatFileSize(storageUsage.documentsBytes)
    val formattedTrash = SafeFileShareHelper.formatFileSize(storageUsage.trashBytes)
    val formattedAi = SafeFileShareHelper.formatFileSize(storageUsage.aiDataBytes)
    val formattedCache = SafeFileShareHelper.formatFileSize(storageUsage.cacheBytes)
    val formattedTotal = SafeFileShareHelper.formatFileSize(storageUsage.totalBytes)

    val themeModeLabel = stringResource(
        when (preferences.themeMode) {
            AppThemeMode.SYSTEM -> R.string.settings_theme_system
            AppThemeMode.LIGHT -> R.string.settings_theme_light
            AppThemeMode.DARK -> R.string.settings_theme_dark
        },
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("settings_screen"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .background(extended.headerGradientBrush),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("settings_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.viewer_back_desc),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Text(
                    text = stringResource(R.string.settings_screen_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // SECTION 1: GENERAL (Favourites, Language, Theme)
                SettingsSectionHeader(text = stringResource(R.string.settings_section_general))
                SettingsGroupCard(isDark = extended.isDark, borderColor = extended.cardBorder) {
                    SettingsListRow(
                        icon = Icons.Filled.FavoriteBorder,
                        title = stringResource(R.string.settings_row_favourites),
                        onClick = onOpenFavourites,
                        testTag = "settings_favourites_row",
                    )
                    SettingsRowDivider()

                    SettingsListRow(
                        icon = Icons.Filled.Language,
                        title = stringResource(R.string.settings_row_language),
                        trailingValue = stringResource(
                            if (preferences.language == AppLanguage.HINDI) {
                                R.string.settings_language_hindi
                            } else {
                                R.string.settings_language_english
                            },
                        ),
                        onClick = { showLanguageDialog = true },
                        testTag = "settings_language_row",
                    )
                    SettingsRowDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 56.dp)
                            .clickable { showThemeDialog = true }
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .testTag("settings_theme_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DarkMode,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_row_theme),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = themeModeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = effectiveDark,
                            onCheckedChange = onDarkThemeChange,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier.testTag("settings_theme_switch"),
                        )
                    }
                }

                // SECTION 2: PRIVACY & SECURITY
                SettingsSectionHeader(text = stringResource(R.string.settings_section_privacy_security))
                SettingsGroupCard(isDark = extended.isDark, borderColor = extended.cardBorder) {
                    SettingsListRow(
                        icon = Icons.Filled.Lock,
                        title = stringResource(R.string.settings_row_lock_pdf),
                        onClick = onOpenLockedPdf,
                        testTag = "settings_lock_pdf_row",
                    )
                    SettingsRowDivider()

                    // AI Consent Status + Explicit Withdraw Button
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (preferences.hasGrantedCloudAiConsent) {
                                    showWithdrawAiConsentDialog = true
                                } else {
                                    onCloudAiConsentChange(true)
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("settings_ai_consent_row"),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_row_ai_consent),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(
                                        if (preferences.hasGrantedCloudAiConsent) {
                                            R.string.settings_ai_consent_allowed_desc
                                        } else {
                                            R.string.settings_ai_consent_off_desc
                                        },
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = preferences.hasGrantedCloudAiConsent,
                                onCheckedChange = { checked ->
                                    if (!checked && preferences.hasGrantedCloudAiConsent) {
                                        showWithdrawAiConsentDialog = true
                                    } else {
                                        onCloudAiConsentChange(checked)
                                    }
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                                ),
                                modifier = Modifier.testTag("settings_ai_consent_switch"),
                            )
                        }

                        if (preferences.hasGrantedCloudAiConsent) {
                            OutlinedButton(
                                onClick = { showWithdrawAiConsentDialog = true },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 44.dp)
                                    .testTag("settings_ai_withdraw_button"),
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_ai_withdraw_confirm),
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                    SettingsRowDivider()

                    SettingsListRow(
                        icon = Icons.Filled.Forum,
                        title = stringResource(R.string.settings_clear_ai_chat_title),
                        trailingValue = if (storageUsage.aiChatFilesCount > 0) {
                            "${storageUsage.aiChatFilesCount}"
                        } else {
                            null
                        },
                        onClick = { showClearChatConfirmDialog = true },
                        testTag = "settings_clear_ai_chat_row",
                    )
                    SettingsRowDivider()

                    SettingsListRow(
                        icon = Icons.Filled.CleaningServices,
                        title = stringResource(R.string.settings_clear_all_ai_data_title),
                        trailingValue = formattedAi,
                        onClick = { showClearAllAiConfirmDialog = true },
                        testTag = "settings_clear_all_ai_data_row",
                    )
                }

                // Short plain-language Privacy Note
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_privacy_note_card"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PrivacyTip,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.settings_privacy_note_title),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.settings_privacy_note_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // SECTION 3: STORAGE
                SettingsSectionHeader(text = stringResource(R.string.settings_section_storage))
                SettingsGroupCard(isDark = extended.isDark, borderColor = extended.cardBorder) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("settings_storage_summary_card"),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Storage,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = stringResource(R.string.settings_row_storage),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = formattedTotal,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        StorageBreakdownRow(
                            label = stringResource(R.string.settings_storage_documents_label, storageUsage.documentsCount),
                            value = formattedDocs,
                        )
                        StorageBreakdownRow(
                            label = stringResource(R.string.settings_storage_trash_label, storageUsage.trashCount),
                            value = formattedTrash,
                        )
                        StorageBreakdownRow(
                            label = stringResource(R.string.settings_storage_ai_data_label),
                            value = formattedAi,
                        )
                        StorageBreakdownRow(
                            label = stringResource(R.string.settings_storage_cache_label),
                            value = formattedCache,
                        )
                    }
                    SettingsRowDivider()
                    SettingsListRow(
                        icon = Icons.Filled.DeleteSweep,
                        title = stringResource(R.string.action_clear_cache),
                        trailingValue = formattedCache,
                        onClick = onClearCacheClick,
                        testTag = "settings_clear_cache_button",
                    )
                    SettingsRowDivider()
                    SettingsListRow(
                        icon = Icons.Filled.DeleteOutline,
                        title = stringResource(R.string.settings_clear_trash_title),
                        trailingValue = if (storageUsage.trashCount > 0) {
                            "${storageUsage.trashCount} • $formattedTrash"
                        } else {
                            formattedTrash
                        },
                        onClick = {
                            if (storageUsage.trashCount > 0) {
                                showClearTrashConfirmDialog = true
                            } else {
                                onClearTrashClick()
                            }
                        },
                        testTag = "settings_clear_trash_button",
                    )
                }

                // SECTION 4: ABOUT
                SettingsSectionHeader(text = stringResource(R.string.settings_section_about))
                SettingsGroupCard(isDark = extended.isDark, borderColor = extended.cardBorder) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 56.dp)
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("settings_version_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        SmartDocBrandMark(size = 28.dp)
                        Text(
                            text = "${stringResource(R.string.app_name)} • ${stringResource(R.string.settings_row_version)}",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = BuildConfig.VERSION_NAME,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    SettingsRowDivider()
                    SettingsListRow(
                        icon = Icons.Filled.Feedback,
                        title = stringResource(R.string.settings_row_send_feedback),
                        onClick = onSendFeedbackClick,
                        testTag = "settings_feedback_row",
                    )
                    SettingsRowDivider()
                    SettingsListRow(
                        icon = Icons.Filled.Shield,
                        title = stringResource(R.string.settings_row_privacy_policy),
                        onClick = onPrivacyClick,
                        testTag = "settings_privacy_row",
                    )
                    if (showAdPrivacyOptions) {
                        SettingsRowDivider()
                        SettingsListRow(
                            icon = Icons.Filled.PrivacyTip,
                            title = stringResource(R.string.settings_row_ad_privacy),
                            onClick = onOpenAdPrivacyOptions,
                            testTag = "settings_ad_privacy_row",
                        )
                    }
                    SettingsRowDivider()
                    SettingsListRow(
                        icon = Icons.Filled.BugReport,
                        title = stringResource(R.string.settings_row_view_crash_logs),
                        trailingValue = if (crashLogCount > 0) "$crashLogCount" else null,
                        onClick = onViewCrashLogsClick,
                        testTag = "settings_view_crash_logs_row",
                    )
                    SettingsRowDivider()
                    SettingsListRow(
                        icon = Icons.Filled.DeleteOutline,
                        title = stringResource(R.string.settings_row_clear_crash_logs),
                        trailingValue = if (crashLogCount > 0) "$crashLogCount" else null,
                        onClick = {
                            if (crashLogCount > 0) {
                                showClearCrashLogsConfirmDialog = true
                            } else {
                                onClearCrashLogsClick()
                            }
                        },
                        testTag = "settings_clear_crash_logs_row",
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = {
                Text(
                    text = stringResource(R.string.settings_language_dialog_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SettingsChoiceDialogRow(
                        label = stringResource(R.string.settings_language_english),
                        selected = preferences.language == AppLanguage.ENGLISH,
                        onClick = {
                            onLanguageChange(AppLanguage.ENGLISH)
                            showLanguageDialog = false
                        },
                        testTag = "settings_language_english",
                    )
                    SettingsChoiceDialogRow(
                        label = stringResource(R.string.settings_language_hindi),
                        selected = preferences.language == AppLanguage.HINDI,
                        onClick = {
                            onLanguageChange(AppLanguage.HINDI)
                            showLanguageDialog = false
                        },
                        testTag = "settings_language_hindi",
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) {
                    Text(
                        text = stringResource(R.string.action_close),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            },
        )
    }

    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = {
                Text(
                    text = stringResource(R.string.settings_theme_dialog_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SettingsChoiceDialogRow(
                        label = stringResource(R.string.settings_theme_system),
                        selected = preferences.themeMode == AppThemeMode.SYSTEM,
                        onClick = {
                            onThemeModeChange(AppThemeMode.SYSTEM)
                            showThemeDialog = false
                        },
                        testTag = "settings_theme_system",
                    )
                    SettingsChoiceDialogRow(
                        label = stringResource(R.string.settings_theme_light),
                        selected = preferences.themeMode == AppThemeMode.LIGHT,
                        onClick = {
                            onThemeModeChange(AppThemeMode.LIGHT)
                            showThemeDialog = false
                        },
                        testTag = "settings_theme_light",
                    )
                    SettingsChoiceDialogRow(
                        label = stringResource(R.string.settings_theme_dark),
                        selected = preferences.themeMode == AppThemeMode.DARK,
                        onClick = {
                            onThemeModeChange(AppThemeMode.DARK)
                            showThemeDialog = false
                        },
                        testTag = "settings_theme_dark",
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) {
                    Text(
                        text = stringResource(R.string.action_close),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            },
        )
    }

    if (showWithdrawAiConsentDialog) {
        AlertDialog(
            onDismissRequest = { showWithdrawAiConsentDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = {
                Text(
                    text = stringResource(R.string.settings_ai_withdraw_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.settings_ai_withdraw_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { showWithdrawAiConsentDialog = false },
                    modifier = Modifier.testTag("settings_ai_withdraw_cancel"),
                ) {
                    Text(
                        text = stringResource(R.string.dialog_cancel),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showWithdrawAiConsentDialog = false
                        onCloudAiConsentChange(false)
                    },
                    modifier = Modifier.testTag("settings_ai_withdraw_confirm"),
                ) {
                    Text(
                        text = stringResource(R.string.settings_ai_withdraw_confirm),
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
        )
    }

    if (showClearChatConfirmDialog) {
        SettingsDestructiveConfirmDialog(
            title = stringResource(R.string.settings_clear_ai_chat_title),
            body = stringResource(R.string.settings_clear_ai_chat_confirm_body),
            confirmLabel = stringResource(R.string.settings_clear_action),
            onConfirm = {
                showClearChatConfirmDialog = false
                onClearAiChatHistoryClick()
            },
            onDismiss = { showClearChatConfirmDialog = false },
            confirmTag = "settings_clear_ai_chat_confirm",
        )
    }

    if (showClearAllAiConfirmDialog) {
        SettingsDestructiveConfirmDialog(
            title = stringResource(R.string.settings_clear_all_ai_data_title),
            body = stringResource(R.string.settings_clear_all_ai_data_confirm_body),
            confirmLabel = stringResource(R.string.settings_clear_action),
            onConfirm = {
                showClearAllAiConfirmDialog = false
                onClearAllAiDataClick()
            },
            onDismiss = { showClearAllAiConfirmDialog = false },
            confirmTag = "settings_clear_all_ai_data_confirm",
        )
    }

    if (showClearTrashConfirmDialog) {
        SettingsDestructiveConfirmDialog(
            title = stringResource(R.string.files_trash_empty_confirm_title),
            body = stringResource(R.string.files_trash_empty_confirm_body, storageUsage.trashCount),
            confirmLabel = stringResource(R.string.files_trash_empty_action),
            onConfirm = {
                showClearTrashConfirmDialog = false
                onClearTrashClick()
            },
            onDismiss = { showClearTrashConfirmDialog = false },
            confirmTag = "settings_clear_trash_confirm",
        )
    }

    if (showClearCrashLogsConfirmDialog) {
        SettingsDestructiveConfirmDialog(
            title = stringResource(R.string.settings_row_clear_crash_logs),
            body = stringResource(R.string.settings_clear_crash_logs_confirm_body, crashLogCount),
            confirmLabel = stringResource(R.string.settings_clear_action),
            onConfirm = {
                showClearCrashLogsConfirmDialog = false
                onClearCrashLogsClick()
            },
            onDismiss = { showClearCrashLogsConfirmDialog = false },
            confirmTag = "settings_clear_crash_logs_confirm",
        )
    }
}

@Composable
private fun SettingsSectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
    )
}

@Composable
private fun SettingsGroupCard(
    isDark: Boolean,
    borderColor: Color,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isDark) 0.dp else 1.5.dp),
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun StorageBreakdownRow(
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 34.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun SettingsDestructiveConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirmTag: String,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        icon = {
            Icon(
                imageVector = Icons.Filled.DeleteForever,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
            )
        },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.dialog_cancel))
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = Color.White,
                ),
                modifier = Modifier.testTag(confirmTag),
            ) {
                Text(confirmLabel)
            }
        },
    )
}

@Composable
private fun SettingsListRow(
    icon: ImageVector,
    title: String,
    trailingValue: String? = null,
    showChevron: Boolean = true,
    onClick: (() -> Unit)?,
    testTag: String,
) {
    val rowModifier = Modifier
        .fillMaxWidth()
        .defaultMinSize(minHeight = 56.dp)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
        .padding(horizontal = 16.dp, vertical = 14.dp)
        .testTag(testTag)

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (!trailingValue.isNullOrBlank()) {
            Text(
                text = trailingValue,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (showChevron) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun SettingsRowDivider() {
    HorizontalDivider(
        color = LocalSmartDocColors.current.cardBorder,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

@Composable
private fun SettingsChoiceDialogRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
        if (selected) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
