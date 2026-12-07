package com.example.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.stage5b.HtmlToPdfUiState
import com.example.stage5b.WebAndHtmlPdfEngine
import com.example.ui.components.SmartDocLoadingDialog
import com.example.ui.theme.LocalSmartDocColors
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HtmlToPdfScreen(
    uiState: HtmlToPdfUiState,
    onBack: () -> Unit,
    onPickHtmlFile: () -> Unit,
    onHtmlInputChange: (String) -> Unit,
    onLoadSampleHtml: () -> Unit,
    onClearHtml: () -> Unit,
    onSetPreviewTab: (Boolean) -> Unit,
    onOutputFileNameChange: (String) -> Unit,
    onSaveHtmlWebViewAsPdf: (WebView) -> Unit,
    onCancelExport: () -> Unit,
    onOpenSaved: () -> Unit,
    onMailSaved: () -> Unit,
    onShareSaved: () -> Unit,
    onRenameSaved: (File, String, (Boolean, File?) -> Unit) -> Unit,
    onDismissSaved: () -> Unit,
) {
    val context = LocalContext.current
    val extended = LocalSmartDocColors.current
    var previewWebView by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            WebAndHtmlPdfEngine.releaseWebView(previewWebView)
            previewWebView = null
        }
    }

    val renderedHtml = remember(uiState.htmlInput, uiState.previewRevision) {
        WebAndHtmlPdfEngine.prepareUtf8HindiSafeHtml(uiState.htmlInput)
    }

    // Keep offline preview WebView updated whenever HTML changes or user switches to Preview
    LaunchedEffect(renderedHtml, uiState.isPreviewTab, previewWebView) {
        val wv = previewWebView ?: return@LaunchedEffect
        if (uiState.isPreviewTab && renderedHtml.isNotBlank()) {
            wv.loadDataWithBaseURL(
                null,
                renderedHtml,
                "text/html; charset=utf-8",
                "UTF-8",
                null,
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .testTag("html_to_pdf_screen"),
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
                onClick = onBack,
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("html_to_pdf_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.viewer_back_desc),
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            Text(
                text = stringResource(R.string.html_to_pdf_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 4.dp),
            )
        }

        // Mode Toggle (HTML Input / Live Preview) + Quick Actions
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = !uiState.isPreviewTab,
                    onClick = { onSetPreviewTab(false) },
                    leadingIcon = { Icon(Icons.Filled.Code, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(stringResource(R.string.html_to_pdf_tab_edit)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier.testTag("html_to_pdf_tab_edit"),
                )
                FilterChip(
                    selected = uiState.isPreviewTab,
                    onClick = { onSetPreviewTab(true) },
                    leadingIcon = { Icon(Icons.Filled.Preview, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(stringResource(R.string.html_to_pdf_tab_preview)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier.testTag("html_to_pdf_tab_preview"),
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedButton(
                    onClick = onPickHtmlFile,
                    enabled = !uiState.isImporting && !uiState.isExporting,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("html_to_pdf_pick_file_button"),
                ) {
                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.html_to_pdf_pick_file))
                }
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val pasted = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                        if (!pasted.isNullOrBlank()) {
                            onHtmlInputChange(pasted)
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("html_to_pdf_paste_button"),
                ) {
                    Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.html_to_pdf_paste_action))
                }
                OutlinedButton(
                    onClick = onLoadSampleHtml,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("html_to_pdf_sample_button"),
                ) {
                    Icon(Icons.Filled.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.html_to_pdf_sample_action))
                }
                if (uiState.htmlInput.isNotBlank()) {
                    OutlinedButton(
                        onClick = onClearHtml,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("html_to_pdf_clear_button"),
                    ) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.html_to_pdf_clear_action))
                    }
                }
            }

            if (!uiState.loadedFileName.isNullOrBlank()) {
                Text(
                    text = stringResource(R.string.html_to_pdf_loaded_file_format, uiState.loadedFileName),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = stringResource(R.string.html_to_pdf_offline_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Main Area: Either HTML Input Editor OR Live UTF-8 Offline Preview WebView
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .weight(1f)
                .padding(horizontal = 14.dp),
        ) {
            if (!uiState.isPreviewTab) {
                OutlinedTextField(
                    value = uiState.htmlInput,
                    onValueChange = onHtmlInputChange,
                    label = { Text(stringResource(R.string.html_to_pdf_input_label)) },
                    placeholder = { Text(stringResource(R.string.html_to_pdf_input_hint)) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("html_to_pdf_code_input"),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White),
                ) {
                    AndroidView(
                        factory = { ctx ->
                            WebAndHtmlPdfEngine.prepareWebView(ctx)
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                                // Strictly local, offline HTML rendering sandbox (UTF-8 Hindi safe)
                                settings.defaultTextEncodingName = "UTF-8"
                                settings.javaScriptEnabled = false
                                settings.allowFileAccess = false
                                settings.allowContentAccess = false
                                settings.blockNetworkLoads = true
                                settings.cacheMode = WebSettings.LOAD_NO_CACHE
                                @Suppress("DEPRECATION")
                                settings.allowFileAccessFromFileURLs = false
                                @Suppress("DEPRECATION")
                                settings.allowUniversalAccessFromFileURLs = false
                                settings.builtInZoomControls = true
                                settings.displayZoomControls = false

                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                    ): Boolean = true
                                }
                                if (renderedHtml.isNotBlank()) {
                                    loadDataWithBaseURL(
                                        null,
                                        renderedHtml,
                                        "text/html; charset=utf-8",
                                        "UTF-8",
                                        null,
                                    )
                                }
                                previewWebView = this
                            }
                        },
                        onRelease = { wv ->
                            if (previewWebView === wv) {
                                previewWebView = null
                            }
                            WebAndHtmlPdfEngine.releaseWebView(wv)
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("html_to_pdf_preview_webview"),
                    )
                }
            }
        }

        // Bottom Export Controls
        Card(
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, extended.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .padding(top = 8.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = uiState.outputFileName,
                    onValueChange = onOutputFileNameChange,
                    label = { Text(stringResource(R.string.stage5a_output_name_label)) },
                    singleLine = true,
                    suffix = { Text(".pdf") },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("html_to_pdf_filename_input"),
                )
                if (!uiState.isPreviewTab) {
                    Button(
                        onClick = { onSetPreviewTab(true) },
                        enabled = uiState.htmlInput.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 50.dp)
                            .testTag("html_to_pdf_preview_button"),
                    ) {
                        Icon(Icons.Filled.Preview, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.html_to_pdf_preview_action),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                } else {
                    Button(
                        onClick = {
                            val wv = previewWebView ?: return@Button
                            onSaveHtmlWebViewAsPdf(wv)
                        },
                        enabled = uiState.htmlInput.isNotBlank() && !uiState.isExporting,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 50.dp)
                            .testTag("html_to_pdf_save_button"),
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.html_to_pdf_save_action),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }

    val progress = uiState.exportProgress
    if (uiState.isExporting && progress != null) {
        SmartDocLoadingDialog(
            message = stringResource(
                R.string.html_to_pdf_capturing_progress,
                progress.currentStep,
                maxOf(1, progress.totalSteps),
            ),
            onCancel = onCancelExport,
        )
    }

    val saved = uiState.savedResult
    if (saved != null) {
        Stage5bSavedSuccessDialog(
            result = saved,
            onOpen = onOpenSaved,
            onMail = onMailSaved,
            onShare = onShareSaved,
            onRenameFile = onRenameSaved,
            onDismiss = onDismissSaved,
        )
    }
}
