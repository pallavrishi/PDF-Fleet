package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.convert.PdfImageFormat
import com.example.convert.PdfImageQuality
import com.example.convert.PdfToImageUiState
import com.example.convert.PdfToTxtUiState
import com.example.convert.TextPdfFontSize
import com.example.convert.TextPdfPageSize
import com.example.convert.TextToPdfUiState
import com.example.core.SafeFileShareHelper
import com.example.gallery.GalleryToPdfUiState
import com.example.gallery.PdfMarginOption
import com.example.gallery.PdfOrientationOption
import com.example.gallery.PdfPageSizeOption
import com.example.gallery.PdfQualityOption
import com.example.ocr.OcrLanguage
import com.example.stage5b.HtmlToPdfUiState
import com.example.stage5b.WebAndHtmlPdfEngine
import com.example.stage5b.WebToPdfUiState
import com.example.tools.OfficeConversionTarget
import com.example.tools.PdfToOfficeUiState
import com.example.ui.MyDocumentFileItem
import com.example.ui.components.SmartDocLoadingDialog
import com.example.ui.theme.LocalSmartDocColors
import com.example.ui.theme.SmartWarningLight
import java.io.File

enum class ConvertSourceKind {
    PDF,
    IMAGES,
    TEXT,
    HTML,
    WEB_URL,
}

enum class ConvertOutputKind {
    PDF,
    JPG,
    PNG,
    TXT,
    WORD,
    EXCEL,
    POWERPOINT,
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UnifiedConvertScreen(
    myDocuments: List<MyDocumentFileItem>,
    pdfToImageState: PdfToImageUiState,
    pdfToTxtState: PdfToTxtUiState,
    officeState: PdfToOfficeUiState,
    galleryState: GalleryToPdfUiState,
    textToPdfState: TextToPdfUiState,
    htmlToPdfState: HtmlToPdfUiState,
    webToPdfState: WebToPdfUiState,
    onBack: () -> Unit,
    // PDF -> JPG / PNG
    onPickPdfForImages: () -> Unit,
    onSelectLocalPdfForImages: (File) -> Unit,
    onPdfToImageFormatChange: (PdfImageFormat) -> Unit,
    onPdfToImageQualityChange: (PdfImageQuality) -> Unit,
    onPdfToImageAllPagesChange: (Boolean) -> Unit,
    onPdfToImageOutputNameChange: (String) -> Unit,
    onExecutePdfToImages: () -> Unit,
    onCancelPdfToImages: () -> Unit,
    onOpenSavedPdfImages: () -> Unit,
    onMailSavedPdfImages: () -> Unit,
    onShareSavedPdfImages: () -> Unit,
    onRenameSavedPdfImages: (File, String, (Boolean, File?) -> Unit) -> Unit,
    onDismissSavedPdfImages: () -> Unit,
    // PDF -> TXT
    onPickPdfForTxt: () -> Unit,
    onSelectLocalPdfForTxt: (File) -> Unit,
    onPdfToTxtTextChange: (String) -> Unit,
    onPdfToTxtOutputNameChange: (String) -> Unit,
    onCopyPdfToTxt: (String) -> Unit,
    onSavePdfToTxt: () -> Unit,
    onRunOcrForPdfToTxt: () -> Unit,
    onCancelPdfToTxt: () -> Unit,
    onOpenSavedPdfTxt: () -> Unit,
    onMailSavedPdfTxt: () -> Unit,
    onShareSavedPdfTxt: () -> Unit,
    onRenameSavedPdfTxt: (File, String, (Boolean, File?) -> Unit) -> Unit,
    onDismissSavedPdfTxt: () -> Unit,
    // PDF -> Word / Excel / PowerPoint
    onOfficeTargetChange: (OfficeConversionTarget) -> Unit,
    onPickPdfForOffice: () -> Unit,
    onSelectLocalPdfForOffice: (File) -> Unit,
    onOfficeUseOcrChange: (Boolean) -> Unit,
    onOfficeOcrLanguageChange: (OcrLanguage) -> Unit,
    onOfficeOutputNameChange: (String) -> Unit,
    onExecuteOfficeConvert: () -> Unit,
    onCancelOfficeConvert: () -> Unit,
    onOpenSavedOffice: () -> Unit,
    onMailSavedOffice: () -> Unit,
    onShareSavedOffice: () -> Unit,
    onRenameSavedOffice: (File, String, (Boolean, File?) -> Unit) -> Unit,
    onDismissSavedOffice: () -> Unit,
    // Images -> PDF
    onPickGalleryImages: () -> Unit,
    onOpenGalleryReorderCrop: () -> Unit,
    onClearGalleryImages: () -> Unit,
    onGalleryPageSizeChange: (PdfPageSizeOption) -> Unit,
    onGalleryOrientationChange: (PdfOrientationOption) -> Unit,
    onGalleryMarginChange: (PdfMarginOption) -> Unit,
    onGalleryQualityChange: (PdfQualityOption) -> Unit,
    onGalleryFileNameChange: (String) -> Unit,
    onConvertGalleryToPdf: () -> Unit,
    onCancelGalleryBuild: () -> Unit,
    onOpenSavedGalleryPdf: () -> Unit,
    onMailSavedGalleryPdf: () -> Unit,
    onShareSavedGalleryPdf: () -> Unit,
    onRenameSavedGalleryPdf: (File, String, (Boolean, File?) -> Unit) -> Unit,
    onDismissSavedGalleryPdf: () -> Unit,
    // Text -> PDF
    onPickTxtForPdf: () -> Unit,
    onSelectLocalTxtForPdf: (File) -> Unit,
    onTextToPdfTextChange: (String) -> Unit,
    onClearTextToPdf: () -> Unit,
    onTextToPdfFontSizeChange: (TextPdfFontSize) -> Unit,
    onTextToPdfPageSizeChange: (TextPdfPageSize) -> Unit,
    onTextToPdfFileNameChange: (String) -> Unit,
    onExecuteTextToPdf: () -> Unit,
    onCancelTextToPdf: () -> Unit,
    onOpenSavedTextPdf: () -> Unit,
    onMailSavedTextPdf: () -> Unit,
    onShareSavedTextPdf: () -> Unit,
    onRenameSavedTextPdf: (File, String, (Boolean, File?) -> Unit) -> Unit,
    onDismissSavedTextPdf: () -> Unit,
    // HTML -> PDF
    onPickHtmlFile: () -> Unit,
    onHtmlInputChange: (String) -> Unit,
    onLoadSampleHtml: () -> Unit,
    onClearHtml: () -> Unit,
    onHtmlSetPreviewTab: (Boolean) -> Unit,
    onHtmlFileNameChange: (String) -> Unit,
    onConvertHtmlWebView: (WebView) -> Unit,
    onCancelHtmlExport: () -> Unit,
    onOpenSavedHtmlPdf: () -> Unit,
    onMailSavedHtmlPdf: () -> Unit,
    onShareSavedHtmlPdf: () -> Unit,
    onRenameSavedHtmlPdf: (File, String, (Boolean, File?) -> Unit) -> Unit,
    onDismissSavedHtmlPdf: () -> Unit,
    // Web URL -> PDF
    onWebUrlInputChange: (String) -> Unit,
    onWebFileNameChange: (String) -> Unit,
    onWebRequestLoadUrl: () -> String?,
    onWebRefreshConnectivity: () -> Boolean,
    onWebPageProgress: (Int, String?) -> Unit,
    onWebPageFinished: (String?, String?) -> Unit,
    onWebPageLoadError: () -> Unit,
    onConvertWebView: (WebView) -> Unit,
    onCancelWebExport: () -> Unit,
    onOpenSavedWebPdf: () -> Unit,
    onMailSavedWebPdf: () -> Unit,
    onShareSavedWebPdf: () -> Unit,
    onRenameSavedWebPdf: (File, String, (Boolean, File?) -> Unit) -> Unit,
    onDismissSavedWebPdf: () -> Unit,
) {
    val context = LocalContext.current
    val extended = LocalSmartDocColors.current

    var source by rememberSaveable { mutableStateOf(ConvertSourceKind.PDF) }
    var output by rememberSaveable { mutableStateOf(ConvertOutputKind.JPG) }

    var showMyDocsPdfSheet by remember { mutableStateOf(false) }
    var showMyDocsTxtSheet by remember { mutableStateOf(false) }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var htmlWebViewRef by remember { mutableStateOf<WebView?>(null) }
    var pendingHtmlExport by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            WebAndHtmlPdfEngine.releaseWebView(webViewRef)
            webViewRef = null
            WebAndHtmlPdfEngine.releaseWebView(htmlWebViewRef)
            htmlWebViewRef = null
        }
    }

    // Keep underlying format/target ViewModel fields synced with chosen Output chip
    LaunchedEffect(source, output) {
        if (source == ConvertSourceKind.PDF) {
            when (output) {
                ConvertOutputKind.JPG -> onPdfToImageFormatChange(PdfImageFormat.JPG)
                ConvertOutputKind.PNG -> onPdfToImageFormatChange(PdfImageFormat.PNG)
                ConvertOutputKind.WORD -> onOfficeTargetChange(OfficeConversionTarget.WORD_DOCX)
                ConvertOutputKind.EXCEL -> onOfficeTargetChange(OfficeConversionTarget.EXCEL_XLSX)
                ConvertOutputKind.POWERPOINT -> onOfficeTargetChange(OfficeConversionTarget.PPT_PPTX)
                else -> Unit
            }
        }
    }

    // Prepare offline HTML preview content
    val renderedHtml = remember(htmlToPdfState.htmlInput, htmlToPdfState.previewRevision) {
        WebAndHtmlPdfEngine.prepareUtf8HindiSafeHtml(htmlToPdfState.htmlInput)
    }

    LaunchedEffect(renderedHtml, source, htmlWebViewRef) {
        val wv = htmlWebViewRef ?: return@LaunchedEffect
        if (source == ConvertSourceKind.HTML && renderedHtml.isNotBlank()) {
            wv.loadDataWithBaseURL(
                null,
                renderedHtml,
                "text/html; charset=utf-8",
                "UTF-8",
                null,
            )
        }
    }

    fun selectSource(newSource: ConvertSourceKind) {
        source = newSource
        output = if (newSource == ConvertSourceKind.PDF) {
            if (output == ConvertOutputKind.PDF) ConvertOutputKind.JPG else output
        } else {
            ConvertOutputKind.PDF
        }
    }

    fun selectOutput(newOutput: ConvertOutputKind) {
        output = newOutput
        if (newOutput == ConvertOutputKind.PDF) {
            if (source == ConvertSourceKind.PDF) {
                source = ConvertSourceKind.IMAGES
            }
        } else {
            source = ConvertSourceKind.PDF
        }
    }

    fun isOutputValidForSource(out: ConvertOutputKind, src: ConvertSourceKind): Boolean {
        return if (src == ConvertSourceKind.PDF) out != ConvertOutputKind.PDF else out == ConvertOutputKind.PDF
    }

    // Determine primary Convert CTA readiness and action
    val canConvert: Boolean = when (source) {
        ConvertSourceKind.PDF -> when (output) {
            ConvertOutputKind.JPG, ConvertOutputKind.PNG ->
                pdfToImageState.source != null &&
                    !pdfToImageState.isProcessing &&
                    !pdfToImageState.isImporting &&
                    (pdfToImageState.exportAllPages || pdfToImageState.selectedPageIndices.isNotEmpty())
            ConvertOutputKind.TXT ->
                pdfToTxtState.source != null &&
                    !pdfToTxtState.isExtracting &&
                    !pdfToTxtState.isSaving &&
                    !pdfToTxtState.isScannedNoTextLayer &&
                    pdfToTxtState.extractedText.isNotBlank()
            ConvertOutputKind.WORD, ConvertOutputKind.EXCEL, ConvertOutputKind.POWERPOINT ->
                officeState.source != null && !officeState.isProcessing && !officeState.isImporting
            ConvertOutputKind.PDF -> false
        }
        ConvertSourceKind.IMAGES ->
            galleryState.images.isNotEmpty() && !galleryState.isImporting && galleryState.buildProgress == null
        ConvertSourceKind.TEXT ->
            textToPdfState.text.isNotBlank() && !textToPdfState.isGenerating
        ConvertSourceKind.HTML ->
            htmlToPdfState.htmlInput.isNotBlank() && !htmlToPdfState.isExporting
        ConvertSourceKind.WEB_URL ->
            webToPdfState.hasPageLoaded && !webToPdfState.isExporting
    }

    fun triggerConvert() {
        when (source) {
            ConvertSourceKind.PDF -> when (output) {
                ConvertOutputKind.JPG, ConvertOutputKind.PNG -> onExecutePdfToImages()
                ConvertOutputKind.TXT -> onSavePdfToTxt()
                ConvertOutputKind.WORD, ConvertOutputKind.EXCEL, ConvertOutputKind.POWERPOINT ->
                    onExecuteOfficeConvert()
                ConvertOutputKind.PDF -> Unit
            }
            ConvertSourceKind.IMAGES -> onConvertGalleryToPdf()
            ConvertSourceKind.TEXT -> onExecuteTextToPdf()
            ConvertSourceKind.HTML -> {
                val wv = htmlWebViewRef
                if (wv != null && htmlToPdfState.isPreviewTab) {
                    onConvertHtmlWebView(wv)
                } else {
                    onHtmlSetPreviewTab(true)
                    pendingHtmlExport = true
                }
            }
            ConvertSourceKind.WEB_URL -> {
                val wv = webViewRef ?: return
                onConvertWebView(wv)
            }
        }
    }

    // If user tapped Convert while HTML was on Edit tab, auto-convert once preview WebView mounts
    LaunchedEffect(pendingHtmlExport, htmlWebViewRef, htmlToPdfState.isPreviewTab) {
        val wv = htmlWebViewRef
        if (pendingHtmlExport && htmlToPdfState.isPreviewTab && wv != null && renderedHtml.isNotBlank()) {
            wv.loadDataWithBaseURL(null, renderedHtml, "text/html; charset=utf-8", "UTF-8", null)
            kotlinx.coroutines.delay(220)
            pendingHtmlExport = false
            onConvertHtmlWebView(wv)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("unified_convert_screen"),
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
            // Top Bar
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
                        .testTag("unified_convert_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.viewer_back_desc),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Text(
                    text = stringResource(R.string.unified_convert_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 4.dp),
                )
            }

            // Scrollable Main Body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Source & Output Picker Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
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
                            text = stringResource(R.string.unified_convert_source_label),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val sourceChips = listOf(
                                Triple(ConvertSourceKind.PDF, R.string.unified_convert_src_pdf, "convert_src_pdf"),
                                Triple(ConvertSourceKind.IMAGES, R.string.unified_convert_src_images, "convert_src_images"),
                                Triple(ConvertSourceKind.TEXT, R.string.unified_convert_src_text, "convert_src_text"),
                                Triple(ConvertSourceKind.HTML, R.string.unified_convert_src_html, "convert_src_html"),
                                Triple(ConvertSourceKind.WEB_URL, R.string.unified_convert_src_web, "convert_src_web"),
                            )
                            sourceChips.forEach { (kind, labelRes, tag) ->
                                FilterChip(
                                    selected = source == kind,
                                    onClick = { selectSource(kind) },
                                    label = {
                                        Text(
                                            text = stringResource(labelRes),
                                            fontWeight = if (source == kind) FontWeight.Bold else FontWeight.Medium,
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = Color.White,
                                    ),
                                    modifier = Modifier.testTag(tag),
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.unified_convert_output_label),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val outputChips = listOf(
                                Triple(ConvertOutputKind.PDF, R.string.unified_convert_out_pdf, "convert_out_pdf"),
                                Triple(ConvertOutputKind.JPG, R.string.unified_convert_out_jpg, "convert_out_jpg"),
                                Triple(ConvertOutputKind.PNG, R.string.unified_convert_out_png, "convert_out_png"),
                                Triple(ConvertOutputKind.TXT, R.string.unified_convert_out_txt, "convert_out_txt"),
                                Triple(ConvertOutputKind.WORD, R.string.unified_convert_out_word, "convert_out_word"),
                                Triple(ConvertOutputKind.EXCEL, R.string.unified_convert_out_excel, "convert_out_excel"),
                                Triple(ConvertOutputKind.POWERPOINT, R.string.unified_convert_out_ppt, "convert_out_ppt"),
                            )
                            outputChips.forEach { (kind, labelRes, tag) ->
                                val isSelected = output == kind
                                val matchesSource = isOutputValidForSource(kind, source)
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { selectOutput(kind) },
                                    label = {
                                        Text(
                                            text = stringResource(labelRes),
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = Color.White,
                                        containerColor = if (matchesSource) {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        } else {
                                            MaterialTheme.colorScheme.surface
                                        },
                                        labelColor = if (matchesSource) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                                        },
                                    ),
                                    modifier = Modifier.testTag(tag),
                                )
                            }
                        }
                    }
                }

                // Active Conversion Workspace
                when (source) {
                    ConvertSourceKind.PDF -> when (output) {
                        ConvertOutputKind.JPG, ConvertOutputKind.PNG -> {
                            UnifiedPdfToImageSection(
                                uiState = pdfToImageState,
                                output = output,
                                onPickFromDevice = onPickPdfForImages,
                                onOpenMyDocs = { showMyDocsPdfSheet = true },
                                onQualityChange = onPdfToImageQualityChange,
                                onAllPagesChange = onPdfToImageAllPagesChange,
                                onOutputBaseNameChange = onPdfToImageOutputNameChange,
                            )
                        }

                        ConvertOutputKind.TXT -> {
                            UnifiedPdfToTxtSection(
                                uiState = pdfToTxtState,
                                onPickFromDevice = onPickPdfForTxt,
                                onOpenMyDocs = { showMyDocsPdfSheet = true },
                                onTextChange = onPdfToTxtTextChange,
                                onOutputFileNameChange = onPdfToTxtOutputNameChange,
                                onCopyText = onCopyPdfToTxt,
                                onRunOcrInstead = onRunOcrForPdfToTxt,
                            )
                        }

                        ConvertOutputKind.WORD, ConvertOutputKind.EXCEL, ConvertOutputKind.POWERPOINT -> {
                            UnifiedPdfToOfficeSection(
                                uiState = officeState,
                                onPickFromDevice = onPickPdfForOffice,
                                onOpenMyDocs = { showMyDocsPdfSheet = true },
                                onUseOcrChange = onOfficeUseOcrChange,
                                onOcrLanguageChange = onOfficeOcrLanguageChange,
                                onOutputFileNameChange = onOfficeOutputNameChange,
                            )
                        }

                        ConvertOutputKind.PDF -> Unit
                    }

                    ConvertSourceKind.IMAGES -> {
                        UnifiedImagesToPdfSection(
                            uiState = galleryState,
                            onPickImages = onPickGalleryImages,
                            onOpenReorderCrop = onOpenGalleryReorderCrop,
                            onClearImages = onClearGalleryImages,
                            onPageSizeChange = onGalleryPageSizeChange,
                            onOrientationChange = onGalleryOrientationChange,
                            onMarginChange = onGalleryMarginChange,
                            onQualityChange = onGalleryQualityChange,
                            onFileNameChange = onGalleryFileNameChange,
                        )
                    }

                    ConvertSourceKind.TEXT -> {
                        UnifiedTextToPdfSection(
                            uiState = textToPdfState,
                            onPickTxtDevice = onPickTxtForPdf,
                            onOpenMyDocsTxt = { showMyDocsTxtSheet = true },
                            onTextChange = onTextToPdfTextChange,
                            onClearText = onClearTextToPdf,
                            onFontSizeChange = onTextToPdfFontSizeChange,
                            onPageSizeChange = onTextToPdfPageSizeChange,
                            onFileNameChange = onTextToPdfFileNameChange,
                        )
                    }

                    ConvertSourceKind.HTML -> {
                        UnifiedHtmlToPdfSection(
                            context = context,
                            uiState = htmlToPdfState,
                            renderedHtml = renderedHtml,
                            onPickHtmlFile = onPickHtmlFile,
                            onHtmlInputChange = onHtmlInputChange,
                            onLoadSampleHtml = onLoadSampleHtml,
                            onClearHtml = onClearHtml,
                            onSetPreviewTab = onHtmlSetPreviewTab,
                            onOutputFileNameChange = onHtmlFileNameChange,
                            onWebViewReady = { htmlWebViewRef = it },
                            onWebViewReleased = { released ->
                                if (htmlWebViewRef === released) htmlWebViewRef = null
                            },
                        )
                    }

                    ConvertSourceKind.WEB_URL -> {
                        UnifiedWebToPdfSection(
                            context = context,
                            uiState = webToPdfState,
                            onUrlInputChange = onWebUrlInputChange,
                            onOutputFileNameChange = onWebFileNameChange,
                            onRequestLoadUrl = onWebRequestLoadUrl,
                            onRefreshConnectivity = onWebRefreshConnectivity,
                            onWebPageProgress = onWebPageProgress,
                            onWebPageFinished = onWebPageFinished,
                            onWebPageLoadError = onWebPageLoadError,
                            onWebViewReady = { webViewRef = it },
                            onWebViewReleased = { released ->
                                if (webViewRef === released) webViewRef = null
                            },
                            getWebView = { webViewRef },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }

            // Primary Convert Bottom CTA Bar
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 2.dp,
                border = BorderStroke(1.dp, extended.cardBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Button(
                        onClick = { triggerConvert() },
                        enabled = canConvert,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 520.dp)
                            .defaultMinSize(minHeight = 52.dp)
                            .testTag("unified_convert_action_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SwapHoriz,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.unified_convert_action),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }

    // Pick PDF from My Files sheet
    if (showMyDocsPdfSheet) {
        PickFromMyDocsPdfSheet(
            myDocuments = myDocuments,
            onlyLocked = false,
            onSelectPdf = { doc ->
                when (output) {
                    ConvertOutputKind.JPG, ConvertOutputKind.PNG -> onSelectLocalPdfForImages(doc.file)
                    ConvertOutputKind.TXT -> onSelectLocalPdfForTxt(doc.file)
                    ConvertOutputKind.WORD, ConvertOutputKind.EXCEL, ConvertOutputKind.POWERPOINT ->
                        onSelectLocalPdfForOffice(doc.file)
                    ConvertOutputKind.PDF -> Unit
                }
            },
            onDismiss = { showMyDocsPdfSheet = false },
        )
    }

    // Pick TXT from My Files sheet
    if (showMyDocsTxtSheet) {
        PickFromMyDocsTxtSheet(
            myDocuments = myDocuments,
            onSelectTxt = { doc -> onSelectLocalTxtForPdf(doc.file) },
            onDismiss = { showMyDocsTxtSheet = false },
        )
    }

    // Progress & Saved Dialogs for each underlying flow
    pdfToImageState.progress?.let { progress ->
        if (pdfToImageState.isProcessing) {
            ConvertProgressDialog(progress = progress, onCancel = onCancelPdfToImages)
        }
    }
    pdfToImageState.savedResult?.let { saved ->
        ConvertSavedSuccessDialog(
            result = saved,
            onOpen = onOpenSavedPdfImages,
            onMail = onMailSavedPdfImages,
            onShare = onShareSavedPdfImages,
            onRenameFile = onRenameSavedPdfImages,
            onDismiss = onDismissSavedPdfImages,
        )
    }

    pdfToTxtState.progress?.let { progress ->
        if (pdfToTxtState.isExtracting) {
            ConvertProgressDialog(progress = progress, onCancel = onCancelPdfToTxt)
        }
    }
    pdfToTxtState.savedResult?.let { saved ->
        ConvertSavedSuccessDialog(
            result = saved,
            onOpen = onOpenSavedPdfTxt,
            onMail = onMailSavedPdfTxt,
            onShare = onShareSavedPdfTxt,
            onRenameFile = onRenameSavedPdfTxt,
            onDismiss = onDismissSavedPdfTxt,
        )
    }

    officeState.progress?.let { Stage3cProgressDialog(progress = it, onCancel = onCancelOfficeConvert) }
    officeState.savedResult?.let { saved ->
        Stage3cSavedSuccessDialog(
            result = saved,
            onOpen = onOpenSavedOffice,
            onMail = onMailSavedOffice,
            onShare = onShareSavedOffice,
            onRenameFile = onRenameSavedOffice,
            onDismiss = onDismissSavedOffice,
        )
    }

    galleryState.buildProgress?.let { progress ->
        SmartDocLoadingDialog(
            message = stringResource(
                R.string.gallery_building_progress,
                progress.currentPage,
                maxOf(1, progress.totalPages),
            ),
            onCancel = onCancelGalleryBuild,
        )
    }
    galleryState.savedResult?.let { saved ->
        GallerySavedSuccessDialog(
            result = saved,
            onOpenInViewer = onOpenSavedGalleryPdf,
            onMailPdf = onMailSavedGalleryPdf,
            onSharePdf = onShareSavedGalleryPdf,
            onRenamePdf = { newBase ->
                val f = saved.shareFile
                if (f.exists()) {
                    onRenameSavedGalleryPdf(f, newBase) { _, _ -> }
                }
            },
            onDismiss = onDismissSavedGalleryPdf,
        )
    }

    textToPdfState.progress?.let { progress ->
        if (textToPdfState.isGenerating) {
            ConvertProgressDialog(progress = progress, onCancel = onCancelTextToPdf)
        }
    }
    textToPdfState.savedResult?.let { saved ->
        ConvertSavedSuccessDialog(
            result = saved,
            onOpen = onOpenSavedTextPdf,
            onMail = onMailSavedTextPdf,
            onShare = onShareSavedTextPdf,
            onRenameFile = onRenameSavedTextPdf,
            onDismiss = onDismissSavedTextPdf,
        )
    }

    val htmlProgress = htmlToPdfState.exportProgress
    if (htmlToPdfState.isExporting && htmlProgress != null) {
        SmartDocLoadingDialog(
            message = stringResource(
                R.string.web_to_pdf_capturing_progress,
                htmlProgress.currentStep,
                maxOf(1, htmlProgress.totalSteps),
            ),
            onCancel = onCancelHtmlExport,
        )
    }
    htmlToPdfState.savedResult?.let { saved ->
        Stage5bSavedSuccessDialog(
            result = saved,
            onOpen = onOpenSavedHtmlPdf,
            onMail = onMailSavedHtmlPdf,
            onShare = onShareSavedHtmlPdf,
            onRenameFile = onRenameSavedHtmlPdf,
            onDismiss = onDismissSavedHtmlPdf,
        )
    }

    val webProgress = webToPdfState.exportProgress
    if (webToPdfState.isExporting && webProgress != null) {
        SmartDocLoadingDialog(
            message = stringResource(
                R.string.web_to_pdf_capturing_progress,
                webProgress.currentStep,
                maxOf(1, webProgress.totalSteps),
            ),
            onCancel = onCancelWebExport,
        )
    }
    webToPdfState.savedResult?.let { saved ->
        Stage5bSavedSuccessDialog(
            result = saved,
            onOpen = onOpenSavedWebPdf,
            onMail = onMailSavedWebPdf,
            onShare = onShareSavedWebPdf,
            onRenameFile = onRenameSavedWebPdf,
            onDismiss = onDismissSavedWebPdf,
        )
    }
}

@Composable
private fun PdfSourcePickerCard(
    selectedName: String?,
    selectedMeta: String?,
    isImporting: Boolean,
    hintText: String,
    onPickFromDevice: () -> Unit,
    onOpenMyDocs: () -> Unit,
) {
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (selectedName != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.PictureAsPdf,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!selectedMeta.isNullOrBlank()) {
                            Text(
                                text = selectedMeta,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = hintText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onPickFromDevice,
                    enabled = !isImporting,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("convert_pick_pdf_device"),
                ) {
                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.manage_pick_from_device),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    onClick = onOpenMyDocs,
                    enabled = !isImporting,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("convert_pick_pdf_mydocs"),
                ) {
                    Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.manage_pick_from_my_docs),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun UnifiedPdfToImageSection(
    uiState: PdfToImageUiState,
    output: ConvertOutputKind,
    onPickFromDevice: () -> Unit,
    onOpenMyDocs: () -> Unit,
    onQualityChange: (PdfImageQuality) -> Unit,
    onAllPagesChange: (Boolean) -> Unit,
    onOutputBaseNameChange: (String) -> Unit,
) {
    val extended = LocalSmartDocColors.current
    val src = uiState.source
    PdfSourcePickerCard(
        selectedName = src?.displayName,
        selectedMeta = src?.let {
            stringResource(
                R.string.manage_pages_count_format,
                it.pageCount,
                SafeFileShareHelper.formatFileSize(it.sizeBytes),
            )
        },
        isImporting = uiState.isImporting,
        hintText = stringResource(R.string.pdf_to_img_empty_body),
        onPickFromDevice = onPickFromDevice,
        onOpenMyDocs = onOpenMyDocs,
    )

    if (src != null) {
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
                    text = stringResource(R.string.pdf_to_img_quality_label),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        PdfImageQuality.HIGH to R.string.pdf_to_img_quality_high,
                        PdfImageQuality.MEDIUM to R.string.pdf_to_img_quality_medium,
                        PdfImageQuality.STANDARD to R.string.pdf_to_img_quality_standard,
                    ).forEach { (q, labelRes) ->
                        FilterChip(
                            selected = uiState.quality == q,
                            onClick = { onQualityChange(q) },
                            label = { Text(stringResource(labelRes)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    }
                }
                if (!uiState.exportAllPages) {
                    TextButton(onClick = { onAllPagesChange(true) }) {
                        Text(stringResource(R.string.pdf_to_img_mode_all, src.pageCount))
                    }
                }
                OutlinedTextField(
                    value = uiState.outputBaseName,
                    onValueChange = onOutputBaseNameChange,
                    label = { Text(stringResource(R.string.stage5a_output_name_label)) },
                    suffix = { Text(if (output == ConvertOutputKind.PNG) ".png" else ".jpg") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun UnifiedPdfToTxtSection(
    uiState: PdfToTxtUiState,
    onPickFromDevice: () -> Unit,
    onOpenMyDocs: () -> Unit,
    onTextChange: (String) -> Unit,
    onOutputFileNameChange: (String) -> Unit,
    onCopyText: (String) -> Unit,
    onRunOcrInstead: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    val src = uiState.source
    PdfSourcePickerCard(
        selectedName = src?.displayName,
        selectedMeta = src?.let {
            stringResource(
                R.string.manage_pages_count_format,
                it.pageCount,
                SafeFileShareHelper.formatFileSize(it.sizeBytes),
            )
        },
        isImporting = uiState.isImporting,
        hintText = stringResource(R.string.unified_convert_pdf_to_txt_hint),
        onPickFromDevice = onPickFromDevice,
        onOpenMyDocs = onOpenMyDocs,
    )

    if (src != null) {
        if (uiState.isScannedNoTextLayer) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, extended.cardBorder),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.pdf_to_txt_scanned_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(R.string.pdf_to_txt_scanned_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(onClick = onRunOcrInstead) {
                        Icon(Icons.Filled.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.pdf_to_txt_run_ocr_button))
                    }
                }
            }
        } else {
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
                    ) {
                        Text(
                            text = stringResource(R.string.pdf_to_txt_preview_label),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = { onCopyText(uiState.extractedText) },
                            enabled = uiState.extractedText.isNotBlank(),
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.ocr_copy_all))
                        }
                    }
                    OutlinedTextField(
                        value = uiState.extractedText,
                        onValueChange = onTextChange,
                        minLines = 5,
                        maxLines = 9,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = uiState.outputFileName,
                        onValueChange = onOutputFileNameChange,
                        label = { Text(stringResource(R.string.stage5a_output_name_label)) },
                        suffix = { Text(".txt") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnifiedPdfToOfficeSection(
    uiState: PdfToOfficeUiState,
    onPickFromDevice: () -> Unit,
    onOpenMyDocs: () -> Unit,
    onUseOcrChange: (Boolean) -> Unit,
    onOcrLanguageChange: (OcrLanguage) -> Unit,
    onOutputFileNameChange: (String) -> Unit,
) {
    val extended = LocalSmartDocColors.current
    val src = uiState.source

    // Honest warning banner required for Word / Excel / PowerPoint
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("unified_office_basic_warning_banner"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = SmartWarningLight.copy(alpha = 0.14f),
        ),
        border = BorderStroke(1.dp, SmartWarningLight.copy(alpha = 0.55f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Filled.WarningAmber,
                contentDescription = null,
                tint = SmartWarningLight,
                modifier = Modifier.size(22.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.office_basic_warning_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.office_basic_warning_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }

    PdfSourcePickerCard(
        selectedName = src?.displayName,
        selectedMeta = src?.let {
            stringResource(
                R.string.manage_pages_count_format,
                it.pageCount,
                SafeFileShareHelper.formatFileSize(it.sizeBytes),
            )
        },
        isImporting = uiState.isImporting,
        hintText = when (uiState.target) {
            OfficeConversionTarget.WORD_DOCX -> stringResource(R.string.office_word_empty_body)
            OfficeConversionTarget.EXCEL_XLSX -> stringResource(R.string.office_excel_empty_body)
            OfficeConversionTarget.PPT_PPTX -> stringResource(R.string.office_ppt_empty_body)
        },
        onPickFromDevice = onPickFromDevice,
        onOpenMyDocs = onOpenMyDocs,
    )

    if (src != null) {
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
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.office_ocr_fallback_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.office_ocr_fallback_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = uiState.useOcrIfScanned,
                        onCheckedChange = onUseOcrChange,
                        colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary),
                    )
                }

                if (uiState.useOcrIfScanned) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(
                            OcrLanguage.AUTO_BOTH to R.string.ocr_lang_auto_both,
                            OcrLanguage.ENGLISH to R.string.ocr_lang_english,
                            OcrLanguage.HINDI to R.string.ocr_lang_hindi,
                        ).forEach { (lang, labelRes) ->
                            FilterChip(
                                selected = uiState.ocrLanguage == lang,
                                onClick = { onOcrLanguageChange(lang) },
                                label = { Text(stringResource(labelRes)) },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = uiState.outputFileName,
                    onValueChange = onOutputFileNameChange,
                    label = { Text(stringResource(R.string.stage5a_output_name_label)) },
                    suffix = { Text(".${uiState.target.extension}") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnifiedImagesToPdfSection(
    uiState: GalleryToPdfUiState,
    onPickImages: () -> Unit,
    onOpenReorderCrop: () -> Unit,
    onClearImages: () -> Unit,
    onPageSizeChange: (PdfPageSizeOption) -> Unit,
    onOrientationChange: (PdfOrientationOption) -> Unit,
    onMarginChange: (PdfMarginOption) -> Unit,
    onQualityChange: (PdfQualityOption) -> Unit,
    onFileNameChange: (String) -> Unit,
) {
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.PhotoLibrary,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp),
                )
                Text(
                    text = if (uiState.images.isEmpty()) {
                        stringResource(R.string.unified_convert_images_empty)
                    } else {
                        stringResource(R.string.unified_convert_images_selected_fmt, uiState.images.size)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (uiState.images.isNotEmpty()) FontWeight.SemiBold else FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Button(
                    onClick = onPickImages,
                    enabled = !uiState.isImporting,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("convert_images_pick_btn"),
                ) {
                    if (uiState.isImporting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White,
                        )
                    } else {
                        Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.unified_convert_images_pick_btn))
                }

                if (uiState.images.isNotEmpty()) {
                    OutlinedButton(
                        onClick = onOpenReorderCrop,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("convert_images_manage_btn"),
                    ) {
                        Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.unified_convert_images_manage_btn))
                    }
                    TextButton(
                        onClick = onClearImages,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(stringResource(R.string.unified_convert_images_clear_btn))
                    }
                }
            }

            if (uiState.images.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.gallery_setting_page_size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        PdfPageSizeOption.A4 to R.string.gallery_size_a4,
                        PdfPageSizeOption.LETTER to R.string.gallery_size_letter,
                        PdfPageSizeOption.ORIGINAL to R.string.gallery_size_original,
                    ).forEach { (opt, res) ->
                        FilterChip(
                            selected = uiState.settings.pageSize == opt,
                            onClick = { onPageSizeChange(opt) },
                            label = { Text(stringResource(res)) },
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.gallery_setting_quality),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        PdfQualityOption.HIGH to R.string.gallery_quality_high,
                        PdfQualityOption.MEDIUM to R.string.gallery_quality_medium,
                        PdfQualityOption.LOW to R.string.gallery_quality_low,
                    ).forEach { (opt, res) ->
                        FilterChip(
                            selected = uiState.settings.quality == opt,
                            onClick = { onQualityChange(opt) },
                            label = { Text(stringResource(res)) },
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.gallery_setting_margins),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        PdfMarginOption.NONE to R.string.gallery_margin_none,
                        PdfMarginOption.SMALL to R.string.gallery_margin_small,
                        PdfMarginOption.LARGE to R.string.gallery_margin_large,
                    ).forEach { (opt, res) ->
                        FilterChip(
                            selected = uiState.settings.margin == opt,
                            onClick = { onMarginChange(opt) },
                            label = { Text(stringResource(res)) },
                        )
                    }
                }

                if (uiState.settings.pageSize != PdfPageSizeOption.ORIGINAL) {
                    Text(
                        text = stringResource(R.string.gallery_setting_orientation),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            PdfOrientationOption.PORTRAIT to R.string.gallery_orientation_portrait,
                            PdfOrientationOption.LANDSCAPE to R.string.gallery_orientation_landscape,
                        ).forEach { (opt, res) ->
                            FilterChip(
                                selected = uiState.settings.orientation == opt,
                                onClick = { onOrientationChange(opt) },
                                label = { Text(stringResource(res)) },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = uiState.suggestedFileName,
                    onValueChange = onFileNameChange,
                    label = { Text(stringResource(R.string.stage5a_output_name_label)) },
                    suffix = { Text(".pdf") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnifiedTextToPdfSection(
    uiState: TextToPdfUiState,
    onPickTxtDevice: () -> Unit,
    onOpenMyDocsTxt: () -> Unit,
    onTextChange: (String) -> Unit,
    onClearText: () -> Unit,
    onFontSizeChange: (TextPdfFontSize) -> Unit,
    onPageSizeChange: (TextPdfPageSize) -> Unit,
    onFileNameChange: (String) -> Unit,
) {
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedButton(onClick = onPickTxtDevice, shape = RoundedCornerShape(10.dp)) {
                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.text_to_pdf_open_txt_device))
                }
                OutlinedButton(onClick = onOpenMyDocsTxt, shape = RoundedCornerShape(10.dp)) {
                    Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.text_to_pdf_pick_txt_files))
                }
                if (uiState.text.isNotBlank()) {
                    TextButton(onClick = onClearText) {
                        Icon(Icons.Filled.Clear, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.text_to_pdf_clear_button))
                    }
                }
            }

            OutlinedTextField(
                value = uiState.text,
                onValueChange = onTextChange,
                label = { Text(stringResource(R.string.text_to_pdf_title)) },
                placeholder = { Text(stringResource(R.string.text_to_pdf_input_hint)) },
                minLines = 5,
                maxLines = 10,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("convert_text_input"),
            )

            Text(
                text = stringResource(R.string.text_to_pdf_font_size_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextPdfFontSize.entries.forEach { size ->
                    FilterChip(
                        selected = uiState.fontSize == size,
                        onClick = { onFontSizeChange(size) },
                        label = { Text(size.label) },
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = uiState.pageSize == TextPdfPageSize.A4,
                    onClick = { onPageSizeChange(TextPdfPageSize.A4) },
                    label = { Text(stringResource(R.string.text_to_pdf_page_a4)) },
                )
                FilterChip(
                    selected = uiState.pageSize == TextPdfPageSize.LETTER,
                    onClick = { onPageSizeChange(TextPdfPageSize.LETTER) },
                    label = { Text(stringResource(R.string.text_to_pdf_page_letter)) },
                )
            }

            OutlinedTextField(
                value = uiState.outputFileName,
                onValueChange = onFileNameChange,
                label = { Text(stringResource(R.string.stage5a_output_name_label)) },
                suffix = { Text(".pdf") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnifiedHtmlToPdfSection(
    context: Context,
    uiState: HtmlToPdfUiState,
    renderedHtml: String,
    onPickHtmlFile: () -> Unit,
    onHtmlInputChange: (String) -> Unit,
    onLoadSampleHtml: () -> Unit,
    onClearHtml: () -> Unit,
    onSetPreviewTab: (Boolean) -> Unit,
    onOutputFileNameChange: (String) -> Unit,
    onWebViewReady: (WebView) -> Unit,
    onWebViewReleased: (WebView) -> Unit,
) {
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.unified_convert_html_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !uiState.isPreviewTab,
                    onClick = { onSetPreviewTab(false) },
                    leadingIcon = { Icon(Icons.Filled.Code, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(stringResource(R.string.html_to_pdf_tab_edit)) },
                )
                FilterChip(
                    selected = uiState.isPreviewTab,
                    onClick = { onSetPreviewTab(true) },
                    leadingIcon = { Icon(Icons.Filled.Preview, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(stringResource(R.string.html_to_pdf_tab_preview)) },
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedButton(onClick = onPickHtmlFile, shape = RoundedCornerShape(10.dp)) {
                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.html_to_pdf_pick_file))
                }
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val pasted = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                        if (!pasted.isNullOrBlank()) onHtmlInputChange(pasted)
                    },
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.html_to_pdf_paste_action))
                }
                OutlinedButton(onClick = onLoadSampleHtml, shape = RoundedCornerShape(10.dp)) {
                    Icon(Icons.Filled.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.html_to_pdf_sample_action))
                }
                if (uiState.htmlInput.isNotBlank()) {
                    OutlinedButton(onClick = onClearHtml, shape = RoundedCornerShape(10.dp)) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.html_to_pdf_clear_action))
                    }
                }
            }

            if (!uiState.isPreviewTab) {
                OutlinedTextField(
                    value = uiState.htmlInput,
                    onValueChange = onHtmlInputChange,
                    label = { Text(stringResource(R.string.html_to_pdf_input_label)) },
                    placeholder = { Text(stringResource(R.string.html_to_pdf_input_hint)) },
                    minLines = 6,
                    maxLines = 10,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("convert_html_input"),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(RoundedCornerShape(12.dp))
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
                                    loadDataWithBaseURL(null, renderedHtml, "text/html; charset=utf-8", "UTF-8", null)
                                }
                                onWebViewReady(this)
                            }
                        },
                        onRelease = { wv ->
                            onWebViewReleased(wv)
                            WebAndHtmlPdfEngine.releaseWebView(wv)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            OutlinedTextField(
                value = uiState.outputFileName,
                onValueChange = onOutputFileNameChange,
                label = { Text(stringResource(R.string.stage5a_output_name_label)) },
                suffix = { Text(".pdf") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun UnifiedWebToPdfSection(
    context: Context,
    uiState: WebToPdfUiState,
    onUrlInputChange: (String) -> Unit,
    onOutputFileNameChange: (String) -> Unit,
    onRequestLoadUrl: () -> String?,
    onRefreshConnectivity: () -> Boolean,
    onWebPageProgress: (Int, String?) -> Unit,
    onWebPageFinished: (String?, String?) -> Unit,
    onWebPageLoadError: () -> Unit,
    onWebViewReady: (WebView) -> Unit,
    onWebViewReleased: (WebView) -> Unit,
    getWebView: () -> WebView?,
) {
    val extended = LocalSmartDocColors.current

    fun triggerLoad() {
        val url = onRequestLoadUrl()
        if (url != null) {
            getWebView()?.loadUrl(url)
        }
    }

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
                text = stringResource(R.string.unified_convert_web_load_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = uiState.urlInput,
                    onValueChange = onUrlInputChange,
                    label = { Text(stringResource(R.string.web_to_pdf_url_label)) },
                    placeholder = { Text(stringResource(R.string.web_to_pdf_url_hint)) },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val pasted = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
                                if (!pasted.isNullOrBlank()) onUrlInputChange(pasted)
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentPaste,
                                contentDescription = stringResource(R.string.web_to_pdf_paste_desc),
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Go,
                    ),
                    keyboardActions = KeyboardActions(onGo = { triggerLoad() }),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("convert_web_url_input"),
                )
                Button(
                    onClick = { triggerLoad() },
                    enabled = uiState.urlInput.isNotBlank() && !uiState.isExporting,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 52.dp)
                        .testTag("convert_web_load_btn"),
                ) {
                    Text(stringResource(R.string.web_to_pdf_load_action), fontWeight = FontWeight.Bold)
                }
            }

            if (uiState.isLoadingPage) {
                LinearProgressIndicator(
                    progress = { (uiState.loadProgressPercent / 100f).coerceIn(0.05f, 1f) },
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp)),
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surface),
            ) {
                AndroidView(
                    factory = { ctx ->
                        WebAndHtmlPdfEngine.prepareWebView(ctx)
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            @Suppress("DEPRECATION")
                            settings.allowFileAccessFromFileURLs = false
                            @Suppress("DEPRECATION")
                            settings.allowUniversalAccessFromFileURLs = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                settings.safeBrowsingEnabled = true
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    onWebPageProgress(newProgress, view?.title)
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): Boolean = !WebAndHtmlPdfEngine.isAllowedNavigationUrl(request?.url?.toString())

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    onWebPageFinished(url, view?.title)
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?,
                                ) {
                                    if (request?.isForMainFrame == true) onWebPageLoadError()
                                }
                            }
                            onWebViewReady(this)
                        }
                    },
                    onRelease = { wv ->
                        onWebViewReleased(wv)
                        WebAndHtmlPdfEngine.releaseWebView(wv)
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                if (uiState.isOffline && !uiState.hasPageLoaded) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CloudOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(40.dp),
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.web_to_pdf_offline_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    if (onRefreshConnectivity() && uiState.urlInput.isNotBlank()) triggerLoad()
                                },
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.web_to_pdf_retry_action))
                            }
                        }
                    }
                } else if (uiState.loadedUrl == null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Language,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp),
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.web_to_pdf_privacy_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = uiState.outputFileName,
                onValueChange = onOutputFileNameChange,
                label = { Text(stringResource(R.string.stage5a_output_name_label)) },
                suffix = { Text(".pdf") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
