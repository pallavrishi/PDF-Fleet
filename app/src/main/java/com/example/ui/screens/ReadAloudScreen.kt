package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.R
import com.example.core.SafeFileShareHelper
import com.example.stage5b.ReadAloudLanguage
import com.example.stage5b.ReadAloudPlaybackState
import com.example.stage5b.ReadAloudTextSource
import com.example.stage5b.ReadAloudUiState
import com.example.ui.MyDocumentFileItem
import com.example.ui.components.DocumentThumbnailBox
import com.example.ui.theme.LocalSmartDocColors
import java.io.File

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ReadAloudScreen(
    uiState: ReadAloudUiState,
    myDocuments: List<MyDocumentFileItem>,
    onBack: () -> Unit,
    onPickFromDevice: () -> Unit,
    onPickLocalFile: (File) -> Unit,
    onSwitchSource: (ReadAloudTextSource) -> Unit,
    onSetLanguage: (ReadAloudLanguage) -> Unit,
    onSetSpeed: (Float) -> Unit,
    onSelectPage: (Int) -> Unit,
    onSetAutoAdvance: (Boolean) -> Unit,
    onPlayOrResume: () -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
    onRecheckVoices: () -> Unit,
    onRunOcrOnFile: (File, String) -> Unit,
    onShowMessage: (Int) -> Unit,
) {
    val context = LocalContext.current
    val extended = LocalSmartDocColors.current
    var showMyDocsSheet by remember { mutableStateOf(false) }

    val readableLocalDocs = remember(myDocuments) {
        myDocuments.filter { (it.isPdf && !it.isLocked) || it.isTxt }
    }

    // Recheck TTS voices whenever user returns from system TTS settings
    LifecycleResumeEffect(Unit) {
        onRecheckVoices()
        onPauseOrDispose { }
    }

    // Stop speaking cleanly when leaving Read Aloud screen
    DisposableEffect(Unit) {
        onDispose { onStop() }
    }

    fun openSystemTtsSettings() {
        val candidates = listOf(
            Intent("com.android.settings.TTS_SETTINGS"),
            Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA),
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
            Intent(Settings.ACTION_SETTINGS),
        )
        val launched = candidates.any { intent ->
            runCatching {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                true
            }.getOrDefault(false)
        }
        if (!launched) {
            onShowMessage(R.string.stage5b_error_open_tts_settings_failed)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("read_aloud_screen"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = {
                    onStop()
                    onBack()
                },
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("read_aloud_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.viewer_back_desc),
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            Text(
                text = stringResource(R.string.tool_read_aloud),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 4.dp),
            )
            if (uiState.document != null) {
                TextButton(
                    onClick = { showMyDocsSheet = true },
                    modifier = Modifier.testTag("read_aloud_change_file_button"),
                ) {
                    Text(
                        text = stringResource(R.string.manage_change_pdf),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        val doc = uiState.document
        if (uiState.isLoadingDocument) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = stringResource(R.string.read_aloud_loading_text),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else if (doc == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.Center,
            ) {
                ManageEmptyPickCard(
                    icon = Icons.AutoMirrored.Filled.VolumeUp,
                    iconTint = MaterialTheme.colorScheme.primary,
                    title = stringResource(R.string.read_aloud_empty_title),
                    body = stringResource(R.string.read_aloud_empty_body),
                    isImporting = false,
                    onPickFromDevice = onPickFromDevice,
                    onPickFromMyDocs = if (readableLocalDocs.isNotEmpty()) {
                        { showMyDocsSheet = true }
                    } else null,
                    testTagPrefix = "read_aloud",
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Document Header + Source Toggle
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, extended.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.RecordVoiceOver,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = doc.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = stringResource(
                                        when (doc.activeSource) {
                                            ReadAloudTextSource.PDF_TEXT -> R.string.read_aloud_source_pdf_text
                                            ReadAloudTextSource.SAVED_OCR -> R.string.read_aloud_source_ocr_text
                                            ReadAloudTextSource.TXT_FILE -> R.string.read_aloud_source_txt_file
                                        },
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }

                        if (!doc.isTxtFile && doc.hasPdfText && doc.hasOcrText) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                FilterChip(
                                    selected = doc.activeSource == ReadAloudTextSource.PDF_TEXT,
                                    onClick = { onSwitchSource(ReadAloudTextSource.PDF_TEXT) },
                                    label = { Text(stringResource(R.string.read_aloud_source_toggle_pdf)) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                                    ),
                                    modifier = Modifier.testTag("read_aloud_source_pdf_chip"),
                                )
                                FilterChip(
                                    selected = doc.activeSource == ReadAloudTextSource.SAVED_OCR,
                                    onClick = { onSwitchSource(ReadAloudTextSource.SAVED_OCR) },
                                    label = { Text(stringResource(R.string.read_aloud_source_toggle_ocr)) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                                    ),
                                    modifier = Modifier.testTag("read_aloud_source_ocr_chip"),
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.read_aloud_offline_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Missing Hindi Voice Banner with System TTS Settings launcher
                if (uiState.language == ReadAloudLanguage.HINDI && uiState.isHindiVoiceMissing) {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.tertiary.copy(
                                alpha = if (extended.isDark) 0.18f else 0.12f,
                            ),
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("read_aloud_hindi_missing_banner"),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                )
                                Text(
                                    text = stringResource(R.string.read_aloud_hindi_missing_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Text(
                                text = stringResource(R.string.read_aloud_hindi_missing_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = ::openSystemTtsSettings,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = Color.White,
                                    ),
                                    modifier = Modifier.testTag("read_aloud_open_tts_settings_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Settings,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.read_aloud_open_tts_settings))
                                }
                                OutlinedButton(
                                    onClick = onRecheckVoices,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("read_aloud_recheck_voice_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(stringResource(R.string.read_aloud_recheck_voice))
                                }
                            }
                        }
                    }
                }

                // Scanned PDF with no text layer? Offer direct OCR jump
                if (!doc.hasAnyReadableText && !doc.isTxtFile) {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.read_aloud_run_ocr_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Button(
                                onClick = { onRunOcrOnFile(doc.sourceFile, doc.displayName) },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = Color.White,
                                ),
                                modifier = Modifier.testTag("read_aloud_run_ocr_button"),
                            ) {
                                Icon(Icons.Filled.TextFields, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.read_aloud_run_ocr_action))
                            }
                        }
                    }
                }

                // Playback Controls Card (Play/Resume, Pause, Stop + status)
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, extended.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        val totalChunks = maxOf(1, uiState.currentChunks.size)
                        val chunkDisplay = (uiState.currentChunkIndex + 1).coerceIn(1, totalChunks)
                        val pageNumDisplay = uiState.currentPageIndex + 1
                        val statusText = when (uiState.playbackState) {
                            ReadAloudPlaybackState.IDLE -> stringResource(R.string.read_aloud_status_ready)
                            ReadAloudPlaybackState.PLAYING -> stringResource(
                                R.string.read_aloud_status_playing,
                                pageNumDisplay,
                                chunkDisplay,
                                totalChunks,
                            )
                            ReadAloudPlaybackState.PAUSED -> stringResource(
                                R.string.read_aloud_status_paused,
                                pageNumDisplay,
                                chunkDisplay,
                                totalChunks,
                            )
                            ReadAloudPlaybackState.FINISHED -> stringResource(R.string.read_aloud_status_finished)
                        }

                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("read_aloud_status_text"),
                        )

                        if (uiState.currentChunks.isNotEmpty()) {
                            val progressFraction = if (uiState.playbackState == ReadAloudPlaybackState.FINISHED) {
                                1f
                            } else if (uiState.playbackState == ReadAloudPlaybackState.IDLE) {
                                0f
                            } else {
                                chunkDisplay.toFloat() / totalChunks.toFloat()
                            }
                            LinearProgressIndicator(
                                progress = { progressFraction },
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                            )
                        }

                        // Transport Buttons: Play/Resume, Pause, Stop
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val isPlaying = uiState.playbackState == ReadAloudPlaybackState.PLAYING
                            val isPaused = uiState.playbackState == ReadAloudPlaybackState.PAUSED

                            Button(
                                onClick = onPlayOrResume,
                                enabled = !isPlaying && uiState.currentPageText.isNotBlank(),
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = Color.White,
                                ),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("read_aloud_play_button"),
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(
                                        if (isPaused) R.string.read_aloud_resume else R.string.read_aloud_play,
                                    ),
                                    fontWeight = FontWeight.Bold,
                                )
                            }

                            OutlinedButton(
                                onClick = onPause,
                                enabled = isPlaying,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("read_aloud_pause_button"),
                            ) {
                                Icon(Icons.Filled.Pause, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.read_aloud_pause))
                            }

                            OutlinedButton(
                                onClick = onStop,
                                enabled = isPlaying || isPaused,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("read_aloud_stop_button"),
                            ) {
                                Icon(Icons.Filled.Stop, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.read_aloud_stop))
                            }
                        }
                    }
                }

                // Language & Speed Controls Card
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, extended.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.read_aloud_language_label),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FilterChip(
                                selected = uiState.language == ReadAloudLanguage.ENGLISH,
                                onClick = { onSetLanguage(ReadAloudLanguage.ENGLISH) },
                                label = { Text(stringResource(R.string.read_aloud_lang_english)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                ),
                                modifier = Modifier.testTag("read_aloud_lang_english_chip"),
                            )
                            FilterChip(
                                selected = uiState.language == ReadAloudLanguage.HINDI,
                                onClick = { onSetLanguage(ReadAloudLanguage.HINDI) },
                                label = { Text(stringResource(R.string.read_aloud_lang_hindi)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                ),
                                modifier = Modifier.testTag("read_aloud_lang_hindi_chip"),
                            )
                        }

                        Text(
                            text = stringResource(R.string.read_aloud_speed_label),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            speeds.forEach { spd ->
                                val selected = kotlin.math.abs(uiState.speed - spd) < 0.01f
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSetSpeed(spd) },
                                    label = { Text("${spd}x") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                                    ),
                                    modifier = Modifier.testTag("read_aloud_speed_$spd"),
                                )
                            }
                        }
                    }
                }

                // Page Selection Card (when multi-page)
                val totalPages = maxOf(1, doc.activePages.size)
                if (totalPages > 1) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, extended.cardBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.read_aloud_page_selector_label),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                IconButton(
                                    onClick = { onSelectPage(uiState.currentPageIndex - 1) },
                                    enabled = uiState.currentPageIndex > 0,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f))
                                        .testTag("read_aloud_prev_page_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ChevronLeft,
                                        contentDescription = stringResource(R.string.read_aloud_prev_page_desc),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Text(
                                    text = stringResource(
                                        R.string.read_aloud_page_indicator,
                                        uiState.currentPageIndex + 1,
                                        totalPages,
                                    ),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.testTag("read_aloud_page_indicator"),
                                )
                                IconButton(
                                    onClick = { onSelectPage(uiState.currentPageIndex + 1) },
                                    enabled = uiState.currentPageIndex < totalPages - 1,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f))
                                        .testTag("read_aloud_next_page_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ChevronRight,
                                        contentDescription = stringResource(R.string.read_aloud_next_page_desc),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.read_aloud_auto_advance),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Switch(
                                    checked = uiState.autoAdvancePages,
                                    onCheckedChange = onSetAutoAdvance,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                                    ),
                                    modifier = Modifier.testTag("read_aloud_auto_advance_switch"),
                                )
                            }
                        }
                    }
                }

                // Current Page Text Preview (with active spoken chunk highlighted)
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, extended.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val chunks = uiState.currentChunks
                        if (chunks.isEmpty()) {
                            Text(
                                text = stringResource(R.string.read_aloud_page_no_text),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            chunks.forEachIndexed { idx, chunk ->
                                val isActiveChunk = idx == uiState.currentChunkIndex &&
                                    (
                                        uiState.playbackState == ReadAloudPlaybackState.PLAYING ||
                                            uiState.playbackState == ReadAloudPlaybackState.PAUSED
                                        )
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isActiveChunk) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        Color.Transparent
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = chunk,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isActiveChunk) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (isActiveChunk) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))
            }
        }
    }

    // Picker sheet for My Documents (unlocked PDFs & TXT files) + Device option
    if (showMyDocsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showMyDocsSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.read_aloud_pick_pdf_or_txt),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    TextButton(
                        onClick = {
                            showMyDocsSheet = false
                            onPickFromDevice()
                        },
                    ) {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.manage_pick_from_device))
                    }
                }

                if (readableLocalDocs.isEmpty()) {
                    Text(
                        text = stringResource(R.string.files_empty_title),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp),
                        contentPadding = PaddingValues(bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(readableLocalDocs, key = { it.file.absolutePath }) { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        showMyDocsSheet = false
                                        onPickLocalFile(item.file)
                                    }
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                DocumentThumbnailBox(
                                    file = item.file,
                                    isPdf = item.isPdf,
                                    isTxt = item.isTxt,
                                    isLocked = item.isLocked,
                                    modifier = Modifier.size(width = 40.dp, height = 52.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = SafeFileShareHelper.formatFileSize(item.sizeBytes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Filled.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
