package com.example.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.BuildConfig
import com.example.IncomingIntentEnvelope
import com.example.R
import com.example.ads.AdaptiveBannerAdBar
import com.example.ads.AdMobManager
import com.example.convert.CompressPdfViewModel
import com.example.convert.CompressionLevel
import com.example.convert.ConvertEvent
import com.example.convert.ConvertFailureReason
import com.example.convert.PdfTextConvertViewModel
import com.example.convert.PdfToImageViewModel
import com.example.core.AppLanguage
import com.example.core.AppThemeMode
import com.example.core.CrashLogEntry
import com.example.core.ExternalIntentHandler
import com.example.core.IncomingIntentError
import com.example.core.IncomingIntentResolution
import com.example.core.LocalCrashLogger
import com.example.core.SafeFileShareHelper
import com.example.editor.EditorEvent
import com.example.editor.EditorFailureReason
import com.example.editor.PdfEditorViewModel
import com.example.gallery.GalleryEvent
import com.example.gallery.GalleryFailureReason
import com.example.gallery.GalleryPdfViewModel
import com.example.manage.LockedPdfViewModel
import com.example.manage.ManageEvent
import com.example.manage.ManageFailureReason
import com.example.manage.ManagePagesViewModel
import com.example.manage.MergeSplitPdfViewModel
import com.example.idcard.IdCardEvent
import com.example.idcard.IdCardFailureReason
import com.example.idcard.IdCardViewModel
import com.example.manage.PdfPageToolMode
import com.example.ocr.OcrEvent
import com.example.ocr.OcrFailureReason
import com.example.ocr.OcrPdfLaunchRequest
import com.example.ocr.OcrViewModel
import com.example.scanner.ScanEvent
import com.example.scanner.ScanFailureReason
import com.example.scanner.ScanMode
import com.example.scanner.ScanSaveFormat
import com.example.scanner.ScanToPdfViewModel
import com.example.signature.CreateSignViewModel
import com.example.signature.SignatureEvent
import com.example.signature.SignatureFailureReason
import com.example.stage5a.CompareReportLabels
import com.example.stage5a.Stage5aEvent
import com.example.stage5a.Stage5aFailureReason
import com.example.stage5a.Stage5aViewModel
import com.example.stage5b.BatchActionType
import com.example.stage5b.Stage5bEvent
import com.example.stage5b.Stage5bFailureReason
import com.example.stage5b.Stage5bViewModel
import com.example.stage6.AiErrorReason
import com.example.stage6.Stage6AiViewModel
import com.example.stage6.Stage6Event
import com.example.tools.LONG_IMAGE_MAX_PAGES
import com.example.tools.OfficeConversionTarget
import com.example.tools.PdfDecorateViewModel
import com.example.tools.PdfExtraToolsViewModel
import com.example.tools.Stage3cEvent
import com.example.tools.Stage3cFailureReason
import com.example.ui.components.CrashLogsViewerDialog
import com.example.ui.components.IncomingImageChoiceDialog
import com.example.ui.components.IncomingIntentErrorDialog
import com.example.ui.components.LastCrashDetectedDialog
import com.example.ui.components.PrivacyInfoDialog
import com.example.ui.navigation.ARG_OFFICE_TARGET
import com.example.ui.navigation.ARG_PAGE_TOOL_MODE
import com.example.ui.navigation.ROUTE_AI_CHAT
import com.example.ui.navigation.ROUTE_AI_SUMMARY
import com.example.ui.navigation.ROUTE_BATCH_PROCESS
import com.example.ui.navigation.ROUTE_BOOKMARKS_TOC
import com.example.ui.navigation.ROUTE_COMPARE_PDF
import com.example.ui.navigation.ROUTE_COMPRESS_PDF
import com.example.ui.navigation.ROUTE_CONVERT
import com.example.ui.navigation.ROUTE_CREATE_SIGN
import com.example.ui.navigation.ROUTE_DOCUMENTS
import com.example.ui.navigation.ROUTE_EDIT_PDF
import com.example.ui.navigation.ROUTE_EXTRACT_IMAGES
import com.example.ui.navigation.ROUTE_FAVOURITES
import com.example.ui.navigation.ROUTE_FORM_FILLER
import com.example.ui.navigation.ROUTE_GALLERY_TO_PDF
import com.example.ui.navigation.ROUTE_HEADER_FOOTER
import com.example.ui.navigation.ROUTE_HOME
import com.example.ui.navigation.ROUTE_HTML_TO_PDF
import com.example.ui.navigation.ROUTE_ID_CARD
import com.example.ui.navigation.ROUTE_IMAGE_VIEWER
import com.example.ui.navigation.ROUTE_LOCKED_PDF
import com.example.ui.navigation.ROUTE_LONG_IMAGE
import com.example.ui.navigation.ROUTE_MANAGE_PAGES
import com.example.ui.navigation.ROUTE_MERGE_PDF
import com.example.ui.navigation.ROUTE_METADATA_EDITOR
import com.example.ui.navigation.ROUTE_MORE_TOOLS
import com.example.ui.navigation.ROUTE_OCR
import com.example.ui.navigation.ROUTE_PAGE_NUMBERS
import com.example.ui.navigation.ROUTE_PDF_TO_IMAGE
import com.example.ui.navigation.ROUTE_PDF_TO_OFFICE
import com.example.ui.navigation.ROUTE_PDF_TO_TXT
import com.example.ui.navigation.ROUTE_PDF_VIEWER
import com.example.ui.navigation.ROUTE_PRINT_PDF
import com.example.ui.navigation.ROUTE_READ_ALOUD
import com.example.ui.navigation.ROUTE_SCAN_TO_PDF
import com.example.ui.navigation.ROUTE_SECURE_REDACT
import com.example.ui.navigation.ROUTE_SETTINGS
import com.example.ui.navigation.ROUTE_SMART_SEARCH
import com.example.ui.navigation.ROUTE_SPLIT_PDF
import com.example.ui.navigation.ROUTE_TEXT_TO_PDF
import com.example.ui.navigation.ROUTE_WATERMARK_PDF
import com.example.ui.navigation.ROUTE_WEB_TO_PDF
import com.example.ui.navigation.managePagesRoute
import com.example.ui.navigation.pdfToOfficeRoute
import com.example.ui.screens.AiChatPdfScreen
import com.example.ui.screens.AiConsentFlowDialogs
import com.example.ui.screens.AiSummaryScreen
import com.example.ui.screens.BatchProcessScreen
import com.example.ui.screens.BookmarksTocScreen
import com.example.ui.screens.ComparePdfScreen
import com.example.ui.screens.CompressPdfScreen
import com.example.ui.screens.CreateSignScreen
import com.example.ui.screens.DocumentsScreen
import com.example.ui.screens.ExtractImagesScreen
import com.example.ui.screens.FavouritesScreen
import com.example.ui.screens.GalleryToPdfScreen
import com.example.ui.screens.HeaderFooterScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.HtmlToPdfScreen
import com.example.ui.screens.IdCardScreen
import com.example.ui.screens.ImageViewerScreen
import com.example.ui.screens.LockedPdfScreen
import com.example.ui.screens.LongImageScreen
import com.example.ui.screens.ManagePagesScreen
import com.example.ui.screens.MergePdfScreen
import com.example.ui.screens.MetadataEditorScreen
import com.example.ui.screens.MoreToolsScreen
import com.example.ui.screens.OcrScreen
import com.example.ui.screens.PageNumbersScreen
import com.example.ui.screens.PdfEditorScreen
import com.example.ui.screens.PdfFormFillerScreen
import com.example.ui.screens.PdfToImageScreen
import com.example.ui.screens.PdfToOfficeScreen
import com.example.ui.screens.PdfToTxtScreen
import com.example.ui.screens.PdfViewerScreen
import com.example.ui.screens.PrintPdfToolScreen
import com.example.ui.screens.ReadAloudScreen
import com.example.ui.screens.ScanToPdfScreen
import com.example.ui.screens.SecureRedactionScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SmartSearchScreen
import com.example.ui.screens.SplitPdfScreen
import com.example.ui.screens.TextToPdfScreen
import com.example.ui.screens.UnifiedConvertScreen
import com.example.ui.screens.WatermarkPdfScreen
import com.example.ui.screens.WebToPdfScreen
import com.example.ui.theme.SmartDocTheme
import com.example.viewer.PdfDocumentState
import com.example.viewer.PdfViewerViewModel
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SmartDocApp(
    uiState: SmartDocUiState,
    pdfViewerViewModel: PdfViewerViewModel,
    galleryPdfViewModel: GalleryPdfViewModel,
    scanToPdfViewModel: ScanToPdfViewModel,
    ocrViewModel: OcrViewModel,
    mergeSplitPdfViewModel: MergeSplitPdfViewModel,
    managePagesViewModel: ManagePagesViewModel,
    lockedPdfViewModel: LockedPdfViewModel,
    compressPdfViewModel: CompressPdfViewModel,
    pdfToImageViewModel: PdfToImageViewModel,
    pdfTextConvertViewModel: PdfTextConvertViewModel,
    pdfDecorateViewModel: PdfDecorateViewModel,
    pdfExtraToolsViewModel: PdfExtraToolsViewModel,
    pdfEditorViewModel: PdfEditorViewModel,
    createSignViewModel: CreateSignViewModel,
    idCardViewModel: IdCardViewModel,
    stage5aViewModel: Stage5aViewModel,
    stage5bViewModel: Stage5bViewModel,
    stage6AiViewModel: Stage6AiViewModel,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit = {},
    onDarkThemeChange: (Boolean) -> Unit,
    onCloudAiConsentChange: (Boolean) -> Unit,
    onSetFilesCategoryFilter: (FileCategoryFilter) -> Unit,
    onSetFilesSortOption: (FileSortOption) -> Unit,
    onToggleFilesGridView: () -> Unit,
    onToggleFavourite: (fileName: String, onResult: (Boolean) -> Unit) -> Unit,
    onRenameDocument: (file: File, requestedBaseName: String, onResult: (Boolean, File?) -> Unit) -> Unit,
    onDeleteDocument: (file: File, onResult: (Boolean) -> Unit) -> Unit,
    onCreateFolder: (name: String, onResult: (Boolean, String?) -> Unit) -> Unit = { _, cb -> cb(false, null) },
    onRenameFolder: (folderId: String, newName: String, onResult: (Boolean) -> Unit) -> Unit = { _, _, cb -> cb(false) },
    onDeleteFolder: (folderId: String, onResult: (Boolean) -> Unit) -> Unit = { _, cb -> cb(false) },
    onMoveDocumentToFolder: (fileName: String, folderId: String?, onResult: (Boolean) -> Unit) -> Unit = { _, _, cb -> cb(false) },
    onSetDocumentTags: (fileName: String, tags: List<String>, onResult: (Boolean) -> Unit) -> Unit = { _, _, cb -> cb(false) },
    onRestoreTrashedDocument: (trashId: String, onResult: (File?) -> Unit) -> Unit = { _, cb -> cb(null) },
    onDeleteTrashedDocumentPermanently: (trashId: String, onResult: (Boolean) -> Unit) -> Unit = { _, cb -> cb(false) },
    onEmptyTrash: (onResult: (Int) -> Unit) -> Unit = { cb -> cb(0) },
    onScanDuplicates: (onComplete: ((Int) -> Unit)?) -> Unit = { it?.invoke(0) },
    onRefreshStorageUsage: () -> Unit,
    onClearCache: (onComplete: (Boolean) -> Unit) -> Unit,
    onPrintPdf: (file: File, documentName: String, pageCount: Int) -> Boolean,
    incomingIntent: IncomingIntentEnvelope? = null,
    onConsumeIncomingIntent: (Long) -> Unit = {},
) {
    val baseContext = LocalContext.current
    val activityResultRegistryOwner = LocalActivityResultRegistryOwner.current
    val onBackPressedDispatcherOwner = LocalOnBackPressedDispatcherOwner.current
    val language = uiState.preferences.language
    val systemDark = isSystemInDarkTheme()
    val isDarkTheme = when (uiState.preferences.themeMode) {
        AppThemeMode.SYSTEM -> systemDark
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    val (localizedContext, localizedConfig) = remember(baseContext, language) {
        val locale = Locale(language.code)
        Locale.setDefault(locale)
        val config = Configuration(baseContext.resources.configuration).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
        val configContext = baseContext.createConfigurationContext(config)
        val wrappedContext = object : ContextWrapper(baseContext) {
            override fun getResources(): Resources = configContext.resources
            override fun getAssets(): AssetManager = configContext.assets
        }
        wrappedContext to configContext.resources.configuration
    }

    val providedValues = remember(
        localizedContext,
        localizedConfig,
        activityResultRegistryOwner,
        onBackPressedDispatcherOwner,
    ) {
        buildList {
            add(LocalContext provides localizedContext)
            add(LocalConfiguration provides localizedConfig)
            activityResultRegistryOwner?.let { add(LocalActivityResultRegistryOwner provides it) }
            onBackPressedDispatcherOwner?.let { add(LocalOnBackPressedDispatcherOwner provides it) }
        }.toTypedArray()
    }

    CompositionLocalProvider(*providedValues) {
        SmartDocTheme(
            darkTheme = isDarkTheme,
            isHindi = language == AppLanguage.HINDI,
        ) {
            com.example.ui.components.SmartDocOverlayHostContainer {
                SmartDocRootScaffold(
                    uiState = uiState,
                    pdfViewerViewModel = pdfViewerViewModel,
                    galleryPdfViewModel = galleryPdfViewModel,
                    scanToPdfViewModel = scanToPdfViewModel,
                    ocrViewModel = ocrViewModel,
                    mergeSplitPdfViewModel = mergeSplitPdfViewModel,
                    managePagesViewModel = managePagesViewModel,
                    lockedPdfViewModel = lockedPdfViewModel,
                    compressPdfViewModel = compressPdfViewModel,
                    pdfToImageViewModel = pdfToImageViewModel,
                    pdfTextConvertViewModel = pdfTextConvertViewModel,
                    pdfDecorateViewModel = pdfDecorateViewModel,
                    pdfExtraToolsViewModel = pdfExtraToolsViewModel,
                    pdfEditorViewModel = pdfEditorViewModel,
                    createSignViewModel = createSignViewModel,
                    idCardViewModel = idCardViewModel,
                    stage5aViewModel = stage5aViewModel,
                    stage5bViewModel = stage5bViewModel,
                    stage6AiViewModel = stage6AiViewModel,
                    onLanguageChange = onLanguageChange,
                    onThemeModeChange = onThemeModeChange,
                    onDarkThemeChange = onDarkThemeChange,
                    onCloudAiConsentChange = onCloudAiConsentChange,
                    onSetFilesCategoryFilter = onSetFilesCategoryFilter,
                    onSetFilesSortOption = onSetFilesSortOption,
                    onToggleFilesGridView = onToggleFilesGridView,
                    onToggleFavourite = onToggleFavourite,
                    onRenameDocument = onRenameDocument,
                    onDeleteDocument = onDeleteDocument,
                    onCreateFolder = onCreateFolder,
                    onRenameFolder = onRenameFolder,
                    onDeleteFolder = onDeleteFolder,
                    onMoveDocumentToFolder = onMoveDocumentToFolder,
                    onSetDocumentTags = onSetDocumentTags,
                    onRestoreTrashedDocument = onRestoreTrashedDocument,
                    onDeleteTrashedDocumentPermanently = onDeleteTrashedDocumentPermanently,
                    onEmptyTrash = onEmptyTrash,
                    onScanDuplicates = onScanDuplicates,
                    onRefreshStorageUsage = onRefreshStorageUsage,
                    onClearCache = onClearCache,
                    onPrintPdf = onPrintPdf,
                    incomingIntent = incomingIntent,
                    onConsumeIncomingIntent = onConsumeIncomingIntent,
                )
            }
        }
    }
}

@Composable
private fun SmartDocRootScaffold(
    uiState: SmartDocUiState,
    pdfViewerViewModel: PdfViewerViewModel,
    galleryPdfViewModel: GalleryPdfViewModel,
    scanToPdfViewModel: ScanToPdfViewModel,
    ocrViewModel: OcrViewModel,
    mergeSplitPdfViewModel: MergeSplitPdfViewModel,
    managePagesViewModel: ManagePagesViewModel,
    lockedPdfViewModel: LockedPdfViewModel,
    compressPdfViewModel: CompressPdfViewModel,
    pdfToImageViewModel: PdfToImageViewModel,
    pdfTextConvertViewModel: PdfTextConvertViewModel,
    pdfDecorateViewModel: PdfDecorateViewModel,
    pdfExtraToolsViewModel: PdfExtraToolsViewModel,
    pdfEditorViewModel: PdfEditorViewModel,
    createSignViewModel: CreateSignViewModel,
    idCardViewModel: IdCardViewModel,
    stage5aViewModel: Stage5aViewModel,
    stage5bViewModel: Stage5bViewModel,
    stage6AiViewModel: Stage6AiViewModel,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onDarkThemeChange: (Boolean) -> Unit,
    onCloudAiConsentChange: (Boolean) -> Unit,
    onSetFilesCategoryFilter: (FileCategoryFilter) -> Unit,
    onSetFilesSortOption: (FileSortOption) -> Unit,
    onToggleFilesGridView: () -> Unit,
    onToggleFavourite: (fileName: String, onResult: (Boolean) -> Unit) -> Unit,
    onRenameDocument: (file: File, requestedBaseName: String, onResult: (Boolean, File?) -> Unit) -> Unit,
    onDeleteDocument: (file: File, onResult: (Boolean) -> Unit) -> Unit,
    onCreateFolder: (name: String, onResult: (Boolean, String?) -> Unit) -> Unit,
    onRenameFolder: (folderId: String, newName: String, onResult: (Boolean) -> Unit) -> Unit,
    onDeleteFolder: (folderId: String, onResult: (Boolean) -> Unit) -> Unit,
    onMoveDocumentToFolder: (fileName: String, folderId: String?, onResult: (Boolean) -> Unit) -> Unit,
    onSetDocumentTags: (fileName: String, tags: List<String>, onResult: (Boolean) -> Unit) -> Unit,
    onRestoreTrashedDocument: (trashId: String, onResult: (File?) -> Unit) -> Unit,
    onDeleteTrashedDocumentPermanently: (trashId: String, onResult: (Boolean) -> Unit) -> Unit,
    onEmptyTrash: (onResult: (Int) -> Unit) -> Unit,
    onScanDuplicates: (onComplete: ((Int) -> Unit)?) -> Unit,
    onRefreshStorageUsage: () -> Unit,
    onClearCache: (onComplete: (Boolean) -> Unit) -> Unit,
    onPrintPdf: (file: File, documentName: String, pageCount: Int) -> Boolean,
    incomingIntent: IncomingIntentEnvelope? = null,
    onConsumeIncomingIntent: (Long) -> Unit = {},
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_HOME

    val viewerUiState by pdfViewerViewModel.uiState.collectAsStateWithLifecycle()
    val galleryUiState by galleryPdfViewModel.uiState.collectAsStateWithLifecycle()
    val galleryEvent by galleryPdfViewModel.events.collectAsStateWithLifecycle()
    val scanUiState by scanToPdfViewModel.uiState.collectAsStateWithLifecycle()
    val scanEvent by scanToPdfViewModel.events.collectAsStateWithLifecycle()
    val ocrUiState by ocrViewModel.uiState.collectAsStateWithLifecycle()
    val ocrEvent by ocrViewModel.events.collectAsStateWithLifecycle()
    val mergeState by mergeSplitPdfViewModel.mergeState.collectAsStateWithLifecycle()
    val splitState by mergeSplitPdfViewModel.splitState.collectAsStateWithLifecycle()
    val mergeSplitEvent by mergeSplitPdfViewModel.events.collectAsStateWithLifecycle()
    val managePagesState by managePagesViewModel.uiState.collectAsStateWithLifecycle()
    val managePagesEvent by managePagesViewModel.events.collectAsStateWithLifecycle()
    val lockedPdfState by lockedPdfViewModel.uiState.collectAsStateWithLifecycle()
    val lockedPdfEvent by lockedPdfViewModel.events.collectAsStateWithLifecycle()
    val compressState by compressPdfViewModel.uiState.collectAsStateWithLifecycle()
    val compressEvent by compressPdfViewModel.events.collectAsStateWithLifecycle()
    val pdfToImageState by pdfToImageViewModel.uiState.collectAsStateWithLifecycle()
    val pdfToImageEvent by pdfToImageViewModel.events.collectAsStateWithLifecycle()
    val pdfToTxtState by pdfTextConvertViewModel.pdfToTxtState.collectAsStateWithLifecycle()
    val textToPdfState by pdfTextConvertViewModel.textToPdfState.collectAsStateWithLifecycle()
    val pdfTextEvent by pdfTextConvertViewModel.events.collectAsStateWithLifecycle()
    val watermarkState by pdfDecorateViewModel.watermarkState.collectAsStateWithLifecycle()
    val pageNumbersState by pdfDecorateViewModel.pageNumbersState.collectAsStateWithLifecycle()
    val headerFooterState by pdfDecorateViewModel.headerFooterState.collectAsStateWithLifecycle()
    val decorateEvent by pdfDecorateViewModel.events.collectAsStateWithLifecycle()
    val extractImagesState by pdfExtraToolsViewModel.extractImagesState.collectAsStateWithLifecycle()
    val longImageState by pdfExtraToolsViewModel.longImageState.collectAsStateWithLifecycle()
    val printPdfState by pdfExtraToolsViewModel.printPdfState.collectAsStateWithLifecycle()
    val officeState by pdfExtraToolsViewModel.officeState.collectAsStateWithLifecycle()
    val extraToolsEvent by pdfExtraToolsViewModel.events.collectAsStateWithLifecycle()
    val editorState by pdfEditorViewModel.uiState.collectAsStateWithLifecycle()
    val editorEvent by pdfEditorViewModel.events.collectAsStateWithLifecycle()
    val createSignState by createSignViewModel.uiState.collectAsStateWithLifecycle()
    val createSignEvent by createSignViewModel.events.collectAsStateWithLifecycle()
    val idCardState by idCardViewModel.uiState.collectAsStateWithLifecycle()
    val idCardEvent by idCardViewModel.events.collectAsStateWithLifecycle()
    val formFillerState by stage5aViewModel.formFillerState.collectAsStateWithLifecycle()
    val redactState by stage5aViewModel.redactState.collectAsStateWithLifecycle()
    val bookmarksState by stage5aViewModel.bookmarksState.collectAsStateWithLifecycle()
    val metadataState by stage5aViewModel.metadataState.collectAsStateWithLifecycle()
    val compareState by stage5aViewModel.compareState.collectAsStateWithLifecycle()
    val stage5aEvent by stage5aViewModel.events.collectAsStateWithLifecycle()
    val readAloudState by stage5bViewModel.readAloudState.collectAsStateWithLifecycle()
    val smartSearchState by stage5bViewModel.smartSearchState.collectAsStateWithLifecycle()
    val batchState by stage5bViewModel.batchState.collectAsStateWithLifecycle()
    val webToPdfState by stage5bViewModel.webToPdfState.collectAsStateWithLifecycle()
    val htmlToPdfState by stage5bViewModel.htmlToPdfState.collectAsStateWithLifecycle()
    val stage5bEvent by stage5bViewModel.events.collectAsStateWithLifecycle()
    val aiChatState by stage6AiViewModel.chatState.collectAsStateWithLifecycle()
    val aiSummaryState by stage6AiViewModel.summaryState.collectAsStateWithLifecycle()
    val aiConsentModalState by stage6AiViewModel.consentModalState.collectAsStateWithLifecycle()
    val stage6Event by stage6AiViewModel.events.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val localizedContext = LocalContext.current
    val hostActivity = remember(localizedContext) { localizedContext.findActivity() }
    val isAdPrivacyOptionsRequired by AdMobManager.isPrivacyOptionsRequired.collectAsStateWithLifecycle()
    val onExportCompletedRefresh: () -> Unit = {
        onRefreshStorageUsage()
        AdMobManager.onDocumentExportCompleted(hostActivity)
    }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var imageViewerFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var editorPickedSignImageUri by remember { mutableStateOf<Uri?>(null) }

    // Task A: Local crash logger state
    var pendingCrashLog by remember { mutableStateOf<CrashLogEntry?>(null) }
    var crashLogCount by remember { mutableStateOf(0) }
    var showCrashLogsDialog by remember { mutableStateOf(false) }
    var storedCrashLogs by remember { mutableStateOf<List<CrashLogEntry>>(emptyList()) }

    // Task B: Incoming Open with / Share to state
    var pendingIncomingImageUris by remember { mutableStateOf<List<Uri>?>(null) }
    var incomingIntentError by remember { mutableStateOf<IncomingIntentError?>(null) }

    LaunchedEffect(Unit) {
        val (pending, count) = withContext(Dispatchers.IO) {
            LocalCrashLogger.getPendingCrashLog(localizedContext) to
                LocalCrashLogger.getCrashLogCount(localizedContext)
        }
        pendingCrashLog = pending
        crashLogCount = count
    }

    LaunchedEffect(currentRoute) {
        LocalCrashLogger.setCurrentRoute(currentRoute)
        if (
            currentRoute == ROUTE_HOME ||
            currentRoute == ROUTE_DOCUMENTS ||
            currentRoute == ROUTE_FAVOURITES ||
            currentRoute == ROUTE_SETTINGS
        ) {
            onRefreshStorageUsage()
        }
        if (currentRoute == ROUTE_SETTINGS) {
            crashLogCount = withContext(Dispatchers.IO) {
                LocalCrashLogger.getCrashLogCount(localizedContext)
            }
        }
    }

    fun showMessageSnackbar(message: String) {
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = message,
                duration = SnackbarDuration.Short,
            )
        }
    }

    fun showPlainSnackbar(messageRes: Int) {
        showMessageSnackbar(localizedContext.getString(messageRes))
    }

    fun navigateSingle(route: String) {
        if (currentRoute != route) {
            navController.navigate(route) {
                launchSingleTop = true
            }
        }
    }

    fun launchFeedbackEmail() {
        val ok = runCatching {
            val intent = SafeFileShareHelper.createFeedbackEmailIntent(
                recipientEmail = "appfleet.help@gmail.com",
                subject = localizedContext.getString(
                    R.string.settings_feedback_email_subject,
                    BuildConfig.VERSION_NAME,
                ),
                body = localizedContext.getString(
                    R.string.settings_feedback_email_body,
                    BuildConfig.VERSION_NAME,
                ),
                chooserTitle = localizedContext.getString(R.string.settings_feedback_chooser_title),
            )
            localizedContext.startActivity(intent)
        }.isSuccess
        if (!ok) {
            showPlainSnackbar(R.string.settings_feedback_no_email_app)
        }
    }

    fun openMergePdf(preselectedFile: File? = null) {
        mergeSplitPdfViewModel.startFreshMergeWithLocalFile(preselectedFile)
        navigateSingle(ROUTE_MERGE_PDF)
    }

    fun openSplitPdf(preselectedFile: File? = null) {
        mergeSplitPdfViewModel.startFreshSplitWithLocalFile(preselectedFile)
        navigateSingle(ROUTE_SPLIT_PDF)
    }

    fun openManagePages(mode: PdfPageToolMode, preselectedFile: File? = null) {
        managePagesViewModel.startWithMode(mode, preselectedFile)
        navController.navigate(managePagesRoute(mode)) {
            launchSingleTop = true
        }
    }

    fun openLockPdfForFile(file: File) {
        navigateSingle(ROUTE_LOCKED_PDF)
        lockedPdfViewModel.startLockLocalFile(file)
    }

    fun openUnlockPdfForFile(file: File) {
        navigateSingle(ROUTE_LOCKED_PDF)
        lockedPdfViewModel.startUnlockLocalFile(file)
    }

    fun openCompressPdf(preselectedFile: File? = null) {
        compressPdfViewModel.startFreshWithLocalFile(preselectedFile)
        navigateSingle(ROUTE_COMPRESS_PDF)
    }

    fun openPdfToImage(preselectedFile: File? = null) {
        pdfToImageViewModel.startFreshWithLocalFile(preselectedFile)
        navigateSingle(ROUTE_PDF_TO_IMAGE)
    }

    fun openPdfToTxt(preselectedFile: File? = null) {
        val pageWord = localizedContext.getString(R.string.ocr_page_header_word)
        pdfTextConvertViewModel.startFreshPdfToTxt(preselectedFile, pageWord)
        navigateSingle(ROUTE_PDF_TO_TXT)
    }

    fun openTextToPdf(preselectedTxtFile: File? = null) {
        pdfTextConvertViewModel.startFreshTextToPdf(preselectedTxtFile)
        navigateSingle(ROUTE_TEXT_TO_PDF)
    }

    fun openImageViewer(files: List<File>) {
        if (files.isEmpty()) {
            showPlainSnackbar(R.string.image_viewer_load_error)
            return
        }
        imageViewerFiles = files
        navigateSingle(ROUTE_IMAGE_VIEWER)
    }

    fun openWatermarkPdf(preselectedFile: File? = null) {
        pdfDecorateViewModel.startFreshWatermark(preselectedFile)
        navigateSingle(ROUTE_WATERMARK_PDF)
    }

    fun openPageNumbers(preselectedFile: File? = null) {
        pdfDecorateViewModel.startFreshPageNumbers(preselectedFile)
        navigateSingle(ROUTE_PAGE_NUMBERS)
    }

    fun openHeaderFooter(preselectedFile: File? = null) {
        pdfDecorateViewModel.startFreshHeaderFooter(preselectedFile)
        navigateSingle(ROUTE_HEADER_FOOTER)
    }

    fun openExtractImages(preselectedFile: File? = null) {
        pdfExtraToolsViewModel.startFreshExtractImages(preselectedFile)
        navigateSingle(ROUTE_EXTRACT_IMAGES)
    }

    fun openLongImage(preselectedFile: File? = null) {
        pdfExtraToolsViewModel.startFreshLongImage(preselectedFile)
        navigateSingle(ROUTE_LONG_IMAGE)
    }

    fun openPrintPdfTool(preselectedFile: File? = null) {
        pdfExtraToolsViewModel.startFreshPrintPdf(preselectedFile)
        navigateSingle(ROUTE_PRINT_PDF)
    }

    fun openPdfToOffice(target: OfficeConversionTarget, preselectedFile: File? = null) {
        pdfExtraToolsViewModel.startFreshOfficeConvert(target, preselectedFile)
        navController.navigate(pdfToOfficeRoute(target)) {
            launchSingleTop = true
        }
    }

    fun openEditPdfPicker() {
        pdfEditorViewModel.openEntryPicker()
        navigateSingle(ROUTE_EDIT_PDF)
    }

    fun openEditPdfForFile(
        file: File,
        displayNameOverride: String? = null,
        initialPage: Int = 0,
    ) {
        pdfEditorViewModel.openLocalFile(
            file = file,
            displayNameOverride = displayNameOverride,
            initialPage = initialPage,
        )
        navigateSingle(ROUTE_EDIT_PDF)
    }

    fun openFormFiller(preselectedFile: File? = null) {
        stage5aViewModel.startFreshFormFiller(preselectedFile)
        navigateSingle(ROUTE_FORM_FILLER)
    }

    fun openSecureRedact(preselectedFile: File? = null) {
        stage5aViewModel.startFreshRedaction(preselectedFile)
        navigateSingle(ROUTE_SECURE_REDACT)
    }

    fun openBookmarksToc(preselectedFile: File? = null) {
        stage5aViewModel.startFreshBookmarks(preselectedFile)
        navigateSingle(ROUTE_BOOKMARKS_TOC)
    }

    fun openMetadataEditor(preselectedFile: File? = null) {
        stage5aViewModel.startFreshMetadata(preselectedFile)
        navigateSingle(ROUTE_METADATA_EDITOR)
    }

    fun openComparePdf(preselectedFirstFile: File? = null) {
        stage5aViewModel.startFreshCompare(preselectedFirstFile)
        navigateSingle(ROUTE_COMPARE_PDF)
    }

    fun openReadAloud(preselectedFile: File? = null) {
        stage5bViewModel.startFreshReadAloud(
            preselectedFile = preselectedFile,
            defaultHindi = uiState.preferences.language == AppLanguage.HINDI,
        )
        navigateSingle(ROUTE_READ_ALOUD)
    }

    fun openSmartSearch() {
        stage5bViewModel.startFreshSmartSearch()
        navigateSingle(ROUTE_SMART_SEARCH)
    }

    fun openBatchProcess(preselectedFile: File? = null) {
        stage5bViewModel.startFreshBatchProcess(preselectedFile)
        navigateSingle(ROUTE_BATCH_PROCESS)
    }

    fun openWebToPdf() {
        stage5bViewModel.startFreshWebToPdf()
        navigateSingle(ROUTE_WEB_TO_PDF)
    }

    fun openHtmlToPdf() {
        stage5bViewModel.startFreshHtmlToPdf()
        navigateSingle(ROUTE_HTML_TO_PDF)
    }

    fun openAiChat(
        preselectedFile: File? = null,
        displayNameOverride: String? = null,
    ) {
        stage6AiViewModel.openChatScreen(
            preselectedFile = preselectedFile,
            displayNameOverride = displayNameOverride,
        )
        navigateSingle(ROUTE_AI_CHAT)
    }

    fun openAiSummary(
        preselectedFile: File? = null,
        displayNameOverride: String? = null,
    ) {
        stage6AiViewModel.openSummaryScreen(
            preselectedFile = preselectedFile,
            displayNameOverride = displayNameOverride,
            defaultLanguage = uiState.preferences.language,
        )
        navigateSingle(ROUTE_AI_SUMMARY)
    }

    fun copyAiTextToClipboard(text: String) {
        val ok = runCatching {
            val cm = localizedContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("PDF Fleet AI", text))
            cm != null
        }.getOrDefault(false)
        if (ok) {
            showPlainSnackbar(R.string.ai_copied_to_clipboard)
        } else {
            showPlainSnackbar(R.string.error_generic)
        }
    }

    fun printDocumentDirectly(doc: MyDocumentFileItem) {
        val ok = onPrintPdf(doc.file, doc.displayName, 0)
        if (!ok) {
            showPlainSnackbar(R.string.viewer_print_failed)
        }
    }

    fun openOfficeFileExternally(file: File?, mimeType: String) {
        if (file == null || !file.exists()) {
            showPlainSnackbar(R.string.office_open_no_app)
            return
        }
        val ok = runCatching {
            val intent = SafeFileShareHelper.createViewFileIntent(
                context = localizedContext,
                file = file,
                mimeType = mimeType,
                chooserTitle = localizedContext.getString(R.string.office_open_chooser_title),
            )
            localizedContext.startActivity(intent)
        }.isSuccess
        if (!ok) {
            showPlainSnackbar(R.string.office_open_no_app)
        }
    }

    fun showStage3cEvent(event: Stage3cEvent) {
        when (event) {
            is Stage3cEvent.Cancelled -> showPlainSnackbar(R.string.manage_error_cancelled)
            is Stage3cEvent.Error -> {
                when (event.reason) {
                    Stage3cFailureReason.PAGE_LIMIT_EXCEEDED -> showMessageSnackbar(
                        localizedContext.getString(R.string.stage3c_error_page_limit, LONG_IMAGE_MAX_PAGES),
                    )
                    Stage3cFailureReason.CORRUPTED_FILE -> showPlainSnackbar(R.string.manage_error_corrupted)
                    Stage3cFailureReason.PASSWORD_PROTECTED -> showPlainSnackbar(R.string.manage_error_password_protected)
                    Stage3cFailureReason.LOW_STORAGE -> showPlainSnackbar(R.string.manage_error_low_storage)
                    Stage3cFailureReason.OUT_OF_MEMORY -> showPlainSnackbar(R.string.convert_error_oom)
                    Stage3cFailureReason.EMPTY_INPUT -> showPlainSnackbar(R.string.convert_error_empty_input)
                    Stage3cFailureReason.NO_IMAGES_FOUND -> showPlainSnackbar(R.string.stage3c_error_no_images)
                    Stage3cFailureReason.NO_TEXT_FOUND -> showPlainSnackbar(R.string.stage3c_error_no_text)
                    Stage3cFailureReason.INVALID_PAGE_SELECTION -> showPlainSnackbar(R.string.stage3c_error_invalid_pages)
                    Stage3cFailureReason.SAVE_FAILED -> showPlainSnackbar(R.string.convert_error_save_failed)
                    Stage3cFailureReason.READ_FAILED -> showPlainSnackbar(R.string.convert_error_read_failed)
                    Stage3cFailureReason.PRINT_FAILED -> showPlainSnackbar(R.string.viewer_print_failed)
                }
            }
        }
    }

    fun showConvertEvent(event: ConvertEvent) {
        when (event) {
            is ConvertEvent.Cancelled -> showPlainSnackbar(R.string.manage_error_cancelled)
            is ConvertEvent.Error -> {
                val res = when (event.reason) {
                    ConvertFailureReason.CORRUPTED_FILE -> R.string.manage_error_corrupted
                    ConvertFailureReason.PASSWORD_PROTECTED -> R.string.manage_error_password_protected
                    ConvertFailureReason.LOW_STORAGE -> R.string.manage_error_low_storage
                    ConvertFailureReason.OUT_OF_MEMORY -> R.string.convert_error_oom
                    ConvertFailureReason.EMPTY_INPUT -> R.string.convert_error_empty_input
                    ConvertFailureReason.SAVE_FAILED -> R.string.convert_error_save_failed
                    ConvertFailureReason.READ_FAILED -> R.string.convert_error_read_failed
                }
                showPlainSnackbar(res)
            }
        }
    }

    fun showManageEvent(event: ManageEvent) {
        when (event) {
            is ManageEvent.Cancelled -> showPlainSnackbar(R.string.manage_error_cancelled)
            is ManageEvent.Error -> {
                val res = when (event.reason) {
                    ManageFailureReason.CORRUPTED_FILE -> R.string.manage_error_corrupted
                    ManageFailureReason.PASSWORD_PROTECTED -> R.string.manage_error_password_protected
                    ManageFailureReason.ALREADY_PASSWORD_PROTECTED -> R.string.locked_pdf_already_encrypted
                    ManageFailureReason.NOT_PASSWORD_PROTECTED -> R.string.locked_pdf_not_encrypted
                    ManageFailureReason.WRONG_PASSWORD -> R.string.viewer_password_wrong
                    ManageFailureReason.LOW_STORAGE -> R.string.manage_error_low_storage
                    ManageFailureReason.EMPTY_RESULT -> R.string.manage_error_empty_result
                    ManageFailureReason.INVALID_PAGE_RANGE -> R.string.manage_error_corrupted
                    ManageFailureReason.SAVE_FAILED -> R.string.manage_error_save_failed
                    ManageFailureReason.READ_FAILED -> R.string.manage_error_read_failed
                }
                showPlainSnackbar(res)
            }
        }
    }

    fun renameManagedFile(
        file: File,
        newBase: String,
        onRenamed: (File) -> Unit,
        onResult: (Boolean, File?) -> Unit,
    ) {
        onRenameDocument(file, newBase) { ok, renamed ->
            if (ok && renamed != null) {
                onRenamed(renamed)
                showMessageSnackbar(
                    localizedContext.getString(R.string.snackbar_file_renamed, renamed.name),
                )
            } else {
                showPlainSnackbar(R.string.snackbar_file_rename_failed)
            }
            onResult(ok, renamed)
        }
    }

    fun sharePdfFile(file: File) {
        val ok = runCatching {
            val chooser = SafeFileShareHelper.createShareIntent(
                context = localizedContext,
                file = file,
                mimeType = "application/pdf",
                chooserTitle = localizedContext.getString(R.string.viewer_share_chooser_title),
            )
            localizedContext.startActivity(chooser)
        }.isSuccess
        if (!ok) showPlainSnackbar(R.string.viewer_share_failed)
    }

    fun shareFiles(
        files: List<File>,
        mimeType: String,
        chooserTitleRes: Int = R.string.scan_share_chooser_title,
    ) {
        if (files.isEmpty()) {
            showPlainSnackbar(R.string.viewer_share_failed)
            return
        }
        val ok = runCatching {
            val chooser = SafeFileShareHelper.createMultiShareIntent(
                context = localizedContext,
                files = files,
                mimeType = mimeType,
                chooserTitle = localizedContext.getString(chooserTitleRes),
            )
            localizedContext.startActivity(chooser)
        }.isSuccess
        if (!ok) showPlainSnackbar(R.string.viewer_share_failed)
    }

    fun mailFile(file: File?, mimeType: String) {
        if (file == null || !file.exists()) {
            showPlainSnackbar(R.string.success_mail_failed)
            return
        }
        val ok = runCatching {
            val chooser = SafeFileShareHelper.createEmailIntent(
                context = localizedContext,
                file = file,
                mimeType = mimeType,
                subject = file.name,
                chooserTitle = localizedContext.getString(R.string.success_mail_chooser_title),
            )
            localizedContext.startActivity(chooser)
        }.isSuccess
        if (!ok) showPlainSnackbar(R.string.success_mail_failed)
    }

    fun mailFiles(files: List<File>, mimeType: String) {
        val existing = files.filter { it.exists() }
        if (existing.isEmpty()) {
            showPlainSnackbar(R.string.success_mail_failed)
            return
        }
        if (existing.size == 1) {
            mailFile(existing.first(), mimeType)
            return
        }
        val ok = runCatching {
            val chooser = SafeFileShareHelper.createMultiEmailIntent(
                context = localizedContext,
                files = existing,
                mimeType = mimeType,
                subject = existing.first().name,
                chooserTitle = localizedContext.getString(R.string.success_mail_chooser_title),
            )
            localizedContext.startActivity(chooser)
        }.isSuccess
        if (!ok) showPlainSnackbar(R.string.success_mail_failed)
    }

    fun sharePlainText(text: String, subject: String) {
        val ok = runCatching {
            val chooser = SafeFileShareHelper.createSharePlainTextIntent(
                text = text,
                subject = subject,
                chooserTitle = localizedContext.getString(R.string.ocr_share_chooser_title),
            )
            localizedContext.startActivity(chooser)
        }.isSuccess
        if (!ok) showPlainSnackbar(R.string.viewer_share_failed)
    }

    fun copyToClipboard(text: String, isSinglePage: Boolean) {
        val ok = runCatching {
            val cm = localizedContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("PDF Fleet OCR", text))
            cm != null
        }.getOrDefault(false)
        if (ok) {
            showPlainSnackbar(if (isSinglePage) R.string.ocr_copied_page else R.string.ocr_copied_all)
        } else {
            showPlainSnackbar(R.string.error_generic)
        }
    }

    fun openMyDocument(doc: MyDocumentFileItem) {
        when {
            doc.isPdf -> {
                pdfViewerViewModel.openDocument(doc.contentUri)
                navigateSingle(ROUTE_PDF_VIEWER)
            }
            doc.isTxt -> {
                ocrViewModel.openPlainTxtFile(doc.file)
                navigateSingle(ROUTE_OCR)
            }
            doc.isDocx -> openOfficeFileExternally(doc.file, OfficeConversionTarget.WORD_DOCX.mimeType)
            doc.isXlsx -> openOfficeFileExternally(doc.file, OfficeConversionTarget.EXCEL_XLSX.mimeType)
            doc.isPptx -> openOfficeFileExternally(doc.file, OfficeConversionTarget.PPT_PPTX.mimeType)
            else -> {
                openImageViewer(listOf(doc.file))
            }
        }
    }

    fun shareMyDocument(doc: MyDocumentFileItem) {
        val mime = when {
            doc.isPdf -> "application/pdf"
            doc.isTxt -> "text/plain"
            doc.isDocx -> OfficeConversionTarget.WORD_DOCX.mimeType
            doc.isXlsx -> OfficeConversionTarget.EXCEL_XLSX.mimeType
            doc.isPptx -> OfficeConversionTarget.PPT_PPTX.mimeType
            doc.displayName.lowercase(Locale.US).endsWith(".png") -> "image/png"
            else -> "image/jpeg"
        }
        val titleRes = when {
            doc.isPdf -> R.string.viewer_share_chooser_title
            doc.isTxt -> R.string.ocr_share_chooser_title
            else -> R.string.scan_share_chooser_title
        }
        shareFiles(
            files = listOf(doc.file),
            mimeType = mime,
            chooserTitleRes = titleRes,
        )
    }

    fun handleRenameMyDocument(doc: MyDocumentFileItem, newBaseName: String) {
        onRenameDocument(doc.file, newBaseName) { ok, renamedFile ->
            if (ok && renamedFile != null) {
                showMessageSnackbar(
                    localizedContext.getString(R.string.snackbar_file_renamed, renamedFile.name),
                )
            } else {
                showPlainSnackbar(R.string.snackbar_file_rename_failed)
            }
        }
    }

    fun handleDeleteMyDocument(doc: MyDocumentFileItem) {
        onDeleteDocument(doc.file) { deleted ->
            showPlainSnackbar(
                if (deleted) R.string.snackbar_file_moved_to_trash else R.string.snackbar_file_delete_failed,
            )
        }
    }

    fun handleToggleFavourite(doc: MyDocumentFileItem) {
        onToggleFavourite(doc.displayName) { added ->
            showPlainSnackbar(
                if (added) R.string.file_added_favourite else R.string.file_removed_favourite,
            )
        }
    }

    // Event collectors for Gallery, Scan, OCR
    LaunchedEffect(galleryEvent) {
        val event = galleryEvent ?: return@LaunchedEffect
        when (event) {
            is GalleryEvent.UnreadableSome -> {
                showMessageSnackbar(
                    localizedContext.getString(R.string.gallery_error_unreadable_some, event.count),
                )
            }
            is GalleryEvent.Error -> {
                val res = when (event.reason) {
                    GalleryFailureReason.LOW_STORAGE -> R.string.gallery_error_low_storage
                    GalleryFailureReason.UNREADABLE_ALL -> R.string.gallery_error_unreadable_all
                    GalleryFailureReason.BUILD_FAILED -> R.string.gallery_error_build_failed
                    GalleryFailureReason.SAVE_FAILED -> R.string.gallery_error_save_failed
                }
                showPlainSnackbar(res)
            }
            is GalleryEvent.BuildCancelled -> showPlainSnackbar(R.string.gallery_build_cancelled)
            is GalleryEvent.ReadyToShare -> sharePdfFile(event.file)
        }
        galleryPdfViewModel.consumeEvent()
    }

    LaunchedEffect(scanEvent) {
        val event = scanEvent ?: return@LaunchedEffect
        when (event) {
            is ScanEvent.Error -> {
                val res = when (event.reason) {
                    ScanFailureReason.PERMISSION_DENIED -> R.string.error_permission_denied
                    ScanFailureReason.CAMERA_UNAVAILABLE -> R.string.scan_error_camera_unavailable
                    ScanFailureReason.AUTO_SCAN_FALLBACK_MANUAL -> R.string.scan_auto_fallback_banner
                    ScanFailureReason.CAPTURE_FAILED -> R.string.scan_error_capture_failed
                    ScanFailureReason.CAPTURE_CANCELLED -> R.string.scan_error_capture_cancelled
                    ScanFailureReason.LOW_STORAGE -> R.string.gallery_error_low_storage
                    ScanFailureReason.PROCESS_FAILED -> R.string.scan_error_process_failed
                    ScanFailureReason.SAVE_FAILED -> R.string.scan_error_save_failed
                }
                showPlainSnackbar(res)
            }
            is ScanEvent.InfoNotice -> {
                val res = when (event.reason) {
                    ScanFailureReason.AUTO_SCAN_FALLBACK_MANUAL -> R.string.scan_auto_fallback_banner
                    else -> R.string.error_generic
                }
                showPlainSnackbar(res)
            }
            is ScanEvent.ReadyToShare -> {
                shareFiles(
                    files = event.files,
                    mimeType = event.mimeType,
                    chooserTitleRes = if (event.mimeType == "application/pdf") {
                        R.string.viewer_share_chooser_title
                    } else {
                        R.string.scan_share_chooser_title
                    },
                )
            }
        }
        scanToPdfViewModel.consumeEvent()
    }

    LaunchedEffect(ocrEvent) {
        val event = ocrEvent ?: return@LaunchedEffect
        when (event) {
            is OcrEvent.CopyText -> copyToClipboard(event.text, event.isSinglePage)
            is OcrEvent.SharePlainText -> sharePlainText(event.text, event.subject)
            is OcrEvent.ShareTxtFile -> {
                shareFiles(
                    files = listOf(event.file),
                    mimeType = "text/plain",
                    chooserTitleRes = R.string.ocr_share_chooser_title,
                )
            }
            is OcrEvent.SavedTxtSuccess -> {
                showMessageSnackbar(
                    localizedContext.getString(
                        R.string.ocr_saved_txt_snackbar,
                        event.displayName,
                        SafeFileShareHelper.formatFileSize(event.sizeBytes),
                    ),
                )
            }
            is OcrEvent.SavedWithDocumentSuccess -> {
                showMessageSnackbar(
                    localizedContext.getString(
                        R.string.ocr_saved_with_doc_snackbar,
                        event.documentName,
                    ),
                )
            }
            is OcrEvent.Notice, is OcrEvent.Error -> {
                val reason = when (event) {
                    is OcrEvent.Notice -> event.reason
                    is OcrEvent.Error -> event.reason
                    else -> OcrFailureReason.UNREADABLE_INPUT
                }
                val res = when (reason) {
                    OcrFailureReason.NO_TEXT_FOUND -> R.string.ocr_error_no_text_found
                    OcrFailureReason.BLURRY_NO_TEXT -> R.string.ocr_error_blurry_image
                    OcrFailureReason.MODEL_UNAVAILABLE -> R.string.ocr_error_model_unavailable
                    OcrFailureReason.CANCELLED -> R.string.ocr_error_cancelled
                    OcrFailureReason.LOW_MEMORY -> R.string.ocr_error_low_memory
                    OcrFailureReason.UNREADABLE_INPUT -> R.string.ocr_error_unreadable
                    OcrFailureReason.PERMISSION_LOST -> R.string.ocr_error_permission_lost
                    OcrFailureReason.IMAGE_TOO_LARGE -> R.string.ocr_error_image_too_large
                    OcrFailureReason.UNSUPPORTED_FORMAT -> R.string.ocr_error_unsupported_format
                    OcrFailureReason.FILE_NOT_FOUND -> R.string.ocr_error_file_not_found
                    OcrFailureReason.CORRUPTED_FILE -> R.string.ocr_error_corrupted_file
                    OcrFailureReason.PDF_PASSWORD_PROTECTED -> R.string.ocr_error_pdf_password_protected
                    OcrFailureReason.SAVE_FAILED -> R.string.ocr_error_save_failed
                }
                showPlainSnackbar(res)
            }
        }
        ocrViewModel.consumeEvent()
    }

    LaunchedEffect(mergeSplitEvent) {
        val event = mergeSplitEvent ?: return@LaunchedEffect
        showManageEvent(event)
        mergeSplitPdfViewModel.consumeEvent()
    }

    LaunchedEffect(managePagesEvent) {
        val event = managePagesEvent ?: return@LaunchedEffect
        showManageEvent(event)
        managePagesViewModel.consumeEvent()
    }

    LaunchedEffect(lockedPdfEvent) {
        val event = lockedPdfEvent ?: return@LaunchedEffect
        showManageEvent(event)
        lockedPdfViewModel.consumeEvent()
    }

    LaunchedEffect(compressEvent) {
        val event = compressEvent ?: return@LaunchedEffect
        showConvertEvent(event)
        compressPdfViewModel.consumeEvent()
    }

    LaunchedEffect(pdfToImageEvent) {
        val event = pdfToImageEvent ?: return@LaunchedEffect
        showConvertEvent(event)
        pdfToImageViewModel.consumeEvent()
    }

    LaunchedEffect(editorEvent) {
        val event = editorEvent ?: return@LaunchedEffect
        when (event) {
            is EditorEvent.Cancelled -> showPlainSnackbar(R.string.manage_error_cancelled)
            is EditorEvent.DraftRecovered -> showPlainSnackbar(R.string.editor_draft_recovered_snackbar)
            is EditorEvent.DraftAutosaved -> showPlainSnackbar(R.string.editor_draft_autosaved_snackbar)
            is EditorEvent.PageOperationDone -> showPlainSnackbar(event.messageRes)
            is EditorEvent.ExtractedPdfSaved -> {
                showMessageSnackbar(
                    localizedContext.getString(
                        R.string.editor_page_extracted_snackbar,
                        event.pageCount,
                        event.file.name,
                    ),
                )
            }
            is EditorEvent.ReadyToShareExport -> {
                if (event.file.exists()) {
                    sharePdfFile(event.file)
                } else {
                    showPlainSnackbar(R.string.viewer_share_failed)
                }
            }
            is EditorEvent.ReadyToPrintExport -> {
                val started = onPrintPdf(event.file, event.displayName, event.pageCount)
                if (!started) {
                    showPlainSnackbar(R.string.editor_error_print_failed)
                }
            }
            is EditorEvent.Error -> {
                val res = when (event.reason) {
                    EditorFailureReason.CORRUPTED_FILE -> R.string.manage_error_corrupted
                    EditorFailureReason.PASSWORD_PROTECTED -> R.string.manage_error_password_protected
                    EditorFailureReason.LOW_STORAGE -> R.string.manage_error_low_storage
                    EditorFailureReason.OUT_OF_MEMORY -> R.string.convert_error_oom
                    EditorFailureReason.READ_FAILED -> R.string.convert_error_read_failed
                    EditorFailureReason.IMAGE_READ_FAILED -> R.string.editor_error_image_read
                    EditorFailureReason.SAVE_FAILED -> R.string.convert_error_save_failed
                    EditorFailureReason.CANNOT_DELETE_LAST_PAGE -> R.string.editor_error_cannot_delete_last_page
                    EditorFailureReason.EMPTY_PASSWORD -> R.string.dialog_password_empty_error
                    EditorFailureReason.INVALID_PAGE_SELECTION -> R.string.editor_error_invalid_page_selection
                    EditorFailureReason.PAGE_OPERATION_FAILED -> R.string.editor_error_page_op_failed
                    EditorFailureReason.PRINT_FAILED -> R.string.editor_error_print_failed
                }
                showPlainSnackbar(res)
            }
        }
        pdfEditorViewModel.consumeEvent()
    }

    LaunchedEffect(createSignEvent) {
        val event = createSignEvent ?: return@LaunchedEffect
        when (event) {
            is SignatureEvent.Saved -> {
                pdfEditorViewModel.refreshSavedSignatures()
                showPlainSnackbar(R.string.sign_saved_snackbar)
            }
            is SignatureEvent.Deleted -> {
                pdfEditorViewModel.refreshSavedSignatures()
                showPlainSnackbar(R.string.sign_deleted_snackbar)
            }
            is SignatureEvent.Error -> {
                val res = when (event.reason) {
                    SignatureFailureReason.EMPTY_SIGNATURE -> R.string.sign_error_empty
                    SignatureFailureReason.IMAGE_READ_FAILED -> R.string.editor_error_image_read
                    SignatureFailureReason.LOW_STORAGE -> R.string.manage_error_low_storage
                    SignatureFailureReason.OUT_OF_MEMORY -> R.string.convert_error_oom
                    SignatureFailureReason.SAVE_FAILED -> R.string.convert_error_save_failed
                }
                showPlainSnackbar(res)
            }
        }
        createSignViewModel.consumeEvent()
    }

    LaunchedEffect(idCardEvent) {
        val event = idCardEvent ?: return@LaunchedEffect
        when (event) {
            is IdCardEvent.Cancelled -> showPlainSnackbar(R.string.manage_error_cancelled)
            is IdCardEvent.Error -> {
                val res = when (event.reason) {
                    IdCardFailureReason.PERMISSION_DENIED -> R.string.scan_permission_denied_title
                    IdCardFailureReason.CAMERA_UNAVAILABLE -> R.string.scan_error_camera_unavailable
                    IdCardFailureReason.CAPTURE_FAILED -> R.string.scan_error_capture_failed
                    IdCardFailureReason.IMAGE_READ_FAILED -> R.string.editor_error_image_read
                    IdCardFailureReason.LOW_STORAGE -> R.string.manage_error_low_storage
                    IdCardFailureReason.OUT_OF_MEMORY -> R.string.convert_error_oom
                    IdCardFailureReason.SAVE_FAILED -> R.string.convert_error_save_failed
                    IdCardFailureReason.MISSING_SIDES -> R.string.id_card_error_missing_sides
                }
                showPlainSnackbar(res)
            }
        }
        idCardViewModel.consumeEvent()
    }

    LaunchedEffect(pdfTextEvent) {
        val event = pdfTextEvent ?: return@LaunchedEffect
        showConvertEvent(event)
        pdfTextConvertViewModel.consumeEvent()
    }

    LaunchedEffect(decorateEvent) {
        val event = decorateEvent ?: return@LaunchedEffect
        showStage3cEvent(event)
        pdfDecorateViewModel.consumeEvent()
    }

    LaunchedEffect(extraToolsEvent) {
        val event = extraToolsEvent ?: return@LaunchedEffect
        showStage3cEvent(event)
        pdfExtraToolsViewModel.consumeEvent()
    }

    LaunchedEffect(stage5aEvent) {
        val event = stage5aEvent ?: return@LaunchedEffect
        when (event) {
            is Stage5aEvent.Cancelled -> showPlainSnackbar(R.string.manage_error_cancelled)
            is Stage5aEvent.Error -> {
                val res = when (event.reason) {
                    Stage5aFailureReason.CORRUPTED_FILE -> R.string.manage_error_corrupted
                    Stage5aFailureReason.PASSWORD_PROTECTED -> R.string.manage_error_password_protected
                    Stage5aFailureReason.LOW_STORAGE -> R.string.manage_error_low_storage
                    Stage5aFailureReason.OUT_OF_MEMORY -> R.string.convert_error_oom
                    Stage5aFailureReason.READ_FAILED -> R.string.convert_error_read_failed
                    Stage5aFailureReason.SAVE_FAILED -> R.string.convert_error_save_failed
                    Stage5aFailureReason.EMPTY_INPUT -> R.string.convert_error_empty_input
                    Stage5aFailureReason.NO_REDACTIONS -> R.string.stage5a_error_no_redactions
                    Stage5aFailureReason.INVALID_INPUT -> R.string.stage5a_error_invalid_input
                    Stage5aFailureReason.FORM_ENCODING_UNSUPPORTED -> R.string.stage5a_error_form_encoding
                }
                showPlainSnackbar(res)
            }
        }
        stage5aViewModel.consumeEvent()
    }

    LaunchedEffect(stage5bEvent) {
        val event = stage5bEvent ?: return@LaunchedEffect
        when (event) {
            is Stage5bEvent.Cancelled -> showPlainSnackbar(R.string.manage_error_cancelled)
            is Stage5bEvent.Error -> {
                val res = when (event.reason) {
                    Stage5bFailureReason.CORRUPTED_FILE -> R.string.manage_error_corrupted
                    Stage5bFailureReason.PASSWORD_PROTECTED -> R.string.manage_error_password_protected
                    Stage5bFailureReason.LOW_STORAGE -> R.string.manage_error_low_storage
                    Stage5bFailureReason.OUT_OF_MEMORY -> R.string.convert_error_oom
                    Stage5bFailureReason.READ_FAILED -> R.string.convert_error_read_failed
                    Stage5bFailureReason.SAVE_FAILED -> R.string.convert_error_save_failed
                    Stage5bFailureReason.EMPTY_INPUT -> R.string.convert_error_empty_input
                    Stage5bFailureReason.NO_INTERNET -> R.string.stage5b_error_no_internet
                    Stage5bFailureReason.INVALID_URL -> R.string.stage5b_error_invalid_url
                    Stage5bFailureReason.PAGE_LOAD_FAILED -> R.string.stage5b_error_page_load_failed
                    Stage5bFailureReason.TTS_INIT_FAILED -> R.string.stage5b_error_tts_init_failed
                    Stage5bFailureReason.NO_READABLE_TEXT -> R.string.stage5b_error_no_readable_text
                    Stage5bFailureReason.NO_FILES_SELECTED -> R.string.stage5b_error_no_files_selected
                    Stage5bFailureReason.PASSWORDS_MISMATCH -> R.string.stage5b_error_passwords_mismatch
                    Stage5bFailureReason.EMPTY_HTML -> R.string.stage5b_error_empty_html
                    Stage5bFailureReason.HTML_TOO_LARGE -> R.string.stage5b_error_html_too_large
                }
                showPlainSnackbar(res)
            }
        }
        stage5bViewModel.consumeEvent()
    }

    LaunchedEffect(stage6Event) {
        val event = stage6Event ?: return@LaunchedEffect
        when (event) {
            is Stage6Event.CopyText -> copyAiTextToClipboard(event.text)
            is Stage6Event.ShareText -> sharePlainText(event.text, event.subject)
            is Stage6Event.SavedSummaryFile -> {
                showMessageSnackbar(
                    localizedContext.getString(
                        R.string.ai_summary_saved_snackbar,
                        event.saved.displayName,
                    ),
                )
            }
            Stage6Event.ChatCleared -> showPlainSnackbar(R.string.ai_chat_cleared_snackbar)
            Stage6Event.RequestCancelled -> showPlainSnackbar(R.string.ai_error_cancelled)
            Stage6Event.ConsentWithdrawn -> showPlainSnackbar(R.string.settings_ai_consent_withdrawn_snackbar)
            is Stage6Event.Error -> {
                when (event.reason) {
                    AiErrorReason.DAILY_LIMIT_REACHED -> {
                        val limit = event.detail?.toIntOrNull()
                            ?: com.example.stage6.AiFreeTierGuard.DEFAULT_DAILY_LIMIT
                        showMessageSnackbar(
                            localizedContext.getString(R.string.ai_error_daily_limit, limit),
                        )
                    }
                    AiErrorReason.COOLDOWN_ACTIVE -> {
                        val secs = event.detail?.toIntOrNull()
                        val msg = if (secs != null && secs > 0) {
                            localizedContext.getString(R.string.ai_error_cooldown_seconds, secs)
                        } else {
                            localizedContext.getString(R.string.ai_error_cooldown)
                        }
                        showMessageSnackbar(msg)
                    }
                    else -> {
                        val res = when (event.reason) {
                            AiErrorReason.NO_INTERNET -> R.string.ai_error_no_internet
                            AiErrorReason.RATE_LIMIT_QUOTA -> R.string.ai_error_rate_limit
                            AiErrorReason.EMPTY_TEXT -> R.string.ai_error_empty_text
                            AiErrorReason.SCANNED_NEEDS_OCR -> R.string.ai_error_scanned_needs_ocr
                            AiErrorReason.CANCELLED -> R.string.ai_error_cancelled
                            AiErrorReason.PASSWORD_PROTECTED -> R.string.manage_error_password_protected
                            AiErrorReason.CORRUPTED_FILE -> R.string.manage_error_corrupted
                            AiErrorReason.TIMEOUT -> R.string.ai_error_timeout
                            AiErrorReason.APP_CHECK_OR_CONFIG -> R.string.ai_error_config
                            AiErrorReason.SERVER_ERROR -> R.string.ai_error_server
                            AiErrorReason.SAVE_FAILED -> R.string.convert_error_save_failed
                            AiErrorReason.DAILY_LIMIT_REACHED,
                            AiErrorReason.COOLDOWN_ACTIVE -> R.string.ai_error_rate_limit
                        }
                        showPlainSnackbar(res)
                    }
                }
            }
        }
        stage6AiViewModel.consumeEvent()
    }

    // SAF & Photo Picker Launchers (zero broad storage permissions)
    val openPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            pdfViewerViewModel.openDocument(uri)
            navigateSingle(ROUTE_PDF_VIEWER)
        } else {
            showPlainSnackbar(R.string.viewer_picker_cancelled)
        }
    }

    val saveCopyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf"),
    ) { destUri: Uri? ->
        if (destUri != null) {
            pdfViewerViewModel.saveCopy(destUri) { saved ->
                showPlainSnackbar(
                    if (saved) R.string.viewer_copy_saved else R.string.viewer_copy_failed,
                )
            }
        } else {
            showPlainSnackbar(R.string.viewer_copy_cancelled)
        }
    }

    val pickPhotosLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(),
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            galleryPdfViewModel.importPickedPhotos(uris)
        } else {
            showPlainSnackbar(R.string.gallery_picker_cancelled)
        }
    }

    val saveGalleryPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf"),
    ) { destUri: Uri? ->
        if (destUri != null) {
            galleryPdfViewModel.saveToSafUri(destUri) { onRefreshStorageUsage() }
        } else {
            showPlainSnackbar(R.string.gallery_save_cancelled)
        }
    }

    val saveScanPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf"),
    ) { destUri: Uri? ->
        if (destUri != null) {
            scanToPdfViewModel.savePdfToSafUri(destUri) { onRefreshStorageUsage() }
        } else {
            showPlainSnackbar(R.string.gallery_save_cancelled)
        }
    }

    val saveScanJpegLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/jpeg"),
    ) { destUri: Uri? ->
        if (destUri != null) {
            scanToPdfViewModel.saveFirstJpegToSafUri(destUri) { onRefreshStorageUsage() }
        } else {
            showPlainSnackbar(R.string.gallery_save_cancelled)
        }
    }

    val pickOcrImagesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(),
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            ocrViewModel.startOcrFromGalleryUris(uris)
            navigateSingle(ROUTE_OCR)
        } else {
            showPlainSnackbar(R.string.gallery_picker_cancelled)
        }
    }

    val saveOcrTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { destUri: Uri? ->
        if (destUri != null) {
            val pageWord = localizedContext.getString(R.string.ocr_page_header_word)
            ocrViewModel.saveAsTxtToSafUri(destUri, pageWord)
        } else {
            showPlainSnackbar(R.string.gallery_save_cancelled)
        }
    }

    val mergePickPdfsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            mergeSplitPdfViewModel.addUrisToMerge(uris)
        } else {
            showPlainSnackbar(R.string.viewer_picker_cancelled)
        }
    }

    val splitPickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            mergeSplitPdfViewModel.setSplitUri(uri)
        } else {
            showPlainSnackbar(R.string.viewer_picker_cancelled)
        }
    }

    val managePagesPickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            managePagesViewModel.setSourceFromUri(uri)
        } else {
            showPlainSnackbar(R.string.viewer_picker_cancelled)
        }
    }

    val lockPickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            lockedPdfViewModel.pickFileToLockFromUri(uri)
        } else {
            showPlainSnackbar(R.string.viewer_picker_cancelled)
        }
    }

    val unlockPickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            lockedPdfViewModel.pickFileToUnlockFromUri(uri)
        } else {
            showPlainSnackbar(R.string.viewer_picker_cancelled)
        }
    }

    val compressPickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            compressPdfViewModel.setSourceFromUri(uri)
        } else {
            showPlainSnackbar(R.string.viewer_picker_cancelled)
        }
    }

    val pdfToImagePickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            pdfToImageViewModel.setSourceFromUri(uri)
        } else {
            showPlainSnackbar(R.string.viewer_picker_cancelled)
        }
    }

    val pdfToTxtPickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            val pageWord = localizedContext.getString(R.string.ocr_page_header_word)
            pdfTextConvertViewModel.setPdfToTxtFromUri(uri, pageWord)
        } else {
            showPlainSnackbar(R.string.viewer_picker_cancelled)
        }
    }

    val textToPdfPickTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            pdfTextConvertViewModel.importTxtFromUri(uri)
        } else {
            showPlainSnackbar(R.string.viewer_picker_cancelled)
        }
    }

    val watermarkPickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            pdfDecorateViewModel.setWatermarkSourceUri(uri)
        } else {
            showPlainSnackbar(R.string.viewer_picker_cancelled)
        }
    }

    val watermarkPickImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            pdfDecorateViewModel.updateWatermarkConfig { it.copy(imageUri = uri) }
        } else {
            showPlainSnackbar(R.string.gallery_picker_cancelled)
        }
    }

    val pageNumbersPickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            pdfDecorateViewModel.setPageNumbersSourceUri(uri)
        } else {
            showPlainSnackbar(R.string.viewer_picker_cancelled)
        }
    }

    val headerFooterPickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            pdfDecorateViewModel.setHeaderFooterSourceUri(uri)
        } else {
            showPlainSnackbar(R.string.viewer_picker_cancelled)
        }
    }

    val extractImagesPickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            pdfExtraToolsViewModel.setExtractImagesSourceUri(uri)
        } else {
            showPlainSnackbar(R.string.viewer_picker_cancelled)
        }
    }

    val longImagePickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            pdfExtraToolsViewModel.setLongImageSourceUri(uri)
        } else {
            showPlainSnackbar(R.string.viewer_picker_cancelled)
        }
    }

    val printToolPickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            pdfExtraToolsViewModel.setPrintSourceUri(uri)
        } else {
            showPlainSnackbar(R.string.viewer_picker_cancelled)
        }
    }

    val officePickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            pdfExtraToolsViewModel.setOfficeSourceUri(uri)
        } else {
            showPlainSnackbar(R.string.viewer_picker_cancelled)
        }
    }

    val editorPickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            pdfEditorViewModel.openFromUri(uri)
        } else {
            showPlainSnackbar(R.string.viewer_picker_cancelled)
        }
    }

    val editorPickImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            pdfEditorViewModel.addImageFromGalleryUri(uri)
        } else {
            showPlainSnackbar(R.string.gallery_picker_cancelled)
        }
    }

    val editorPickSignImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            editorPickedSignImageUri = uri
        } else {
            showPlainSnackbar(R.string.gallery_picker_cancelled)
        }
    }

    val editorPickWatermarkImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            pdfEditorViewModel.setWatermarkImageFromUri(uri)
        } else {
            showPlainSnackbar(R.string.gallery_picker_cancelled)
        }
    }

    val editorPickGalleryPageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            pdfEditorViewModel.addPageFromGalleryUri(uri)
        } else {
            showPlainSnackbar(R.string.gallery_picker_cancelled)
        }
    }

    val createSignPickImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            createSignViewModel.setPickedImageUri(uri)
        } else {
            showPlainSnackbar(R.string.gallery_picker_cancelled)
        }
    }

    val idCardPickImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            idCardViewModel.importGalleryUri(uri)
        } else {
            showPlainSnackbar(R.string.gallery_picker_cancelled)
        }
    }

    val formFillerPickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            stage5aViewModel.setFormSourceUri(uri)
        } else {
            showPlainSnackbar(R.string.viewer_picker_cancelled)
        }
    }

    val redactPickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            stage5aViewModel.setRedactSourceUri(uri)
        } else {
            showPlainSnackbar(R.string.viewer_picker_cancelled)
        }
    }

    val bookmarksPickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            stage5aViewModel.setBookmarksSourceUri(uri)
        } else {
            showPlainSnackbar(R.string.viewer_picker_cancelled)
        }
    }

    val metadataPickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            stage5aViewModel.setMetadataSourceUri(uri)
        } else {
            showPlainSnackbar(R.string.viewer_picker_cancelled)
        }
    }

    val comparePickFirstPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            stage5aViewModel.setCompareFirstUri(uri)
        } else {
            showPlainSnackbar(R.string.viewer_picker_cancelled)
        }
    }

    val comparePickSecondPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            stage5aViewModel.setCompareSecondUri(uri)
        } else {
            showPlainSnackbar(R.string.viewer_picker_cancelled)
        }
    }

    val readAloudPickFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            stage5bViewModel.loadReadAloudUri(uri)
        } else {
            showPlainSnackbar(R.string.viewer_picker_cancelled)
        }
    }

    val batchPickPdfsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            stage5bViewModel.addBatchUris(uris)
        } else {
            showPlainSnackbar(R.string.viewer_picker_cancelled)
        }
    }

    val htmlPickFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            stage5bViewModel.importHtmlFromUri(uri)
        } else {
            showPlainSnackbar(R.string.viewer_picker_cancelled)
        }
    }

    val aiChatPickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            stage6AiViewModel.loadChatFromUri(uri)
        } else {
            showPlainSnackbar(R.string.viewer_picker_cancelled)
        }
    }

    val aiSummaryPickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            stage6AiViewModel.loadSummaryFromUri(uri)
        } else {
            showPlainSnackbar(R.string.viewer_picker_cancelled)
        }
    }

    fun launchPdfPicker() {
        openPdfLauncher.launch(arrayOf("application/pdf"))
    }

    fun launchPhotoPicker() {
        pickPhotosLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
        )
    }

    fun launchOcrPhotoPicker() {
        pickOcrImagesLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
        )
    }

    LaunchedEffect(incomingIntent?.token) {
        val envelope = incomingIntent ?: return@LaunchedEffect
        val resolution = ExternalIntentHandler.resolveIntent(localizedContext, envelope.intent)
        onConsumeIncomingIntent(envelope.token)

        when (resolution) {
            IncomingIntentResolution.Ignored -> Unit

            is IncomingIntentResolution.OpenPdf -> {
                pdfViewerViewModel.openDocument(resolution.uri)
                navigateSingle(ROUTE_PDF_VIEWER)
                if (resolution.extraPdfCount > 0) {
                    showPlainSnackbar(R.string.incoming_multiple_pdfs_first_opened)
                }
            }

            is IncomingIntentResolution.ChooseImageAction -> {
                pendingIncomingImageUris = resolution.stagedImageUris
                if (resolution.skippedCount > 0) {
                    showMessageSnackbar(
                        localizedContext.getString(
                            R.string.incoming_images_skipped_snackbar,
                            resolution.skippedCount,
                        ),
                    )
                }
            }

            is IncomingIntentResolution.Error -> {
                incomingIntentError = resolution.reason
            }
        }
    }

    fun copyCrashDetailsToClipboard(text: String) {
        val ok = runCatching {
            val cm = localizedContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("PDF Fleet Crash Report", text))
            cm != null
        }.getOrDefault(false)
        if (ok) {
            showPlainSnackbar(R.string.crash_details_copied_snackbar)
        } else {
            showPlainSnackbar(R.string.error_generic)
        }
    }

    fun shareCrashDetailsText(text: String) {
        val ok = runCatching {
            val chooser = SafeFileShareHelper.createSharePlainTextIntent(
                text = text,
                subject = localizedContext.getString(R.string.crash_share_subject, BuildConfig.VERSION_NAME),
                chooserTitle = localizedContext.getString(R.string.crash_share_chooser_title),
            )
            localizedContext.startActivity(chooser)
        }.isSuccess
        if (!ok) {
            showPlainSnackbar(R.string.viewer_share_failed)
        }
    }

    if (showPrivacyDialog) {
        PrivacyInfoDialog(onDismiss = { showPrivacyDialog = false })
    }

    pendingCrashLog?.let { crashEntry ->
        LastCrashDetectedDialog(
            crashLog = crashEntry,
            onCopyDetails = ::copyCrashDetailsToClipboard,
            onShareDetails = ::shareCrashDetailsText,
            onDismiss = {
                pendingCrashLog = null
                coroutineScope.launch(Dispatchers.IO) {
                    LocalCrashLogger.markPendingCrashDismissed(localizedContext)
                }
            },
        )
    }

    if (showCrashLogsDialog) {
        CrashLogsViewerDialog(
            logs = storedCrashLogs,
            onCopyLog = ::copyCrashDetailsToClipboard,
            onShareLog = ::shareCrashDetailsText,
            onClearAllLogs = {
                coroutineScope.launch {
                    val removed = withContext(Dispatchers.IO) {
                        LocalCrashLogger.clearAllCrashLogs(localizedContext)
                    }
                    storedCrashLogs = emptyList()
                    crashLogCount = 0
                    pendingCrashLog = null
                    showPlainSnackbar(
                        if (removed > 0) {
                            R.string.settings_crash_logs_cleared_snackbar
                        } else {
                            R.string.settings_crash_logs_empty_snackbar
                        },
                    )
                }
            },
            onDismiss = { showCrashLogsDialog = false },
        )
    }

    pendingIncomingImageUris?.let { sharedImageUris ->
        IncomingImageChoiceDialog(
            imageCount = sharedImageUris.size,
            onConvertToPdf = {
                pendingIncomingImageUris = null
                galleryPdfViewModel.startFreshWithUris(sharedImageUris)
                navigateSingle(ROUTE_GALLERY_TO_PDF)
            },
            onExtractTextOcr = {
                pendingIncomingImageUris = null
                ocrViewModel.startOcrFromGalleryUris(sharedImageUris)
                navigateSingle(ROUTE_OCR)
            },
            onDismiss = {
                pendingIncomingImageUris = null
            },
        )
    }

    incomingIntentError?.let { errorReason ->
        IncomingIntentErrorDialog(
            reason = errorReason,
            onDismiss = { incomingIntentError = null },
        )
    }

    AiConsentFlowDialogs(
        modalState = aiConsentModalState,
        onAllowFirstUse = stage6AiViewModel::onFirstUseConsentAllowed,
        onConfirmDocumentSend = stage6AiViewModel::onDocumentSendConfirmed,
        onCancel = stage6AiViewModel::onConsentCancelled,
    )

    val showBannerOnCurrentRoute =
        currentRoute == ROUTE_HOME ||
            currentRoute == ROUTE_DOCUMENTS ||
            currentRoute == ROUTE_MORE_TOOLS

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            AdaptiveBannerAdBar(visible = showBannerOnCurrentRoute)
        },
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding(),
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    actionColor = MaterialTheme.colorScheme.primary,
                )
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = ROUTE_HOME,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            composable(ROUTE_HOME) {
                HomeScreen(
                    myDocuments = uiState.myDocuments,
                    recentExternalDocuments = viewerUiState.recentDocuments,
                    onOpenSettings = { navigateSingle(ROUTE_SETTINGS) },
                    onOpenAllFiles = { navigateSingle(ROUTE_DOCUMENTS) },
                    onOpenMoreTools = { navigateSingle(ROUTE_MORE_TOOLS) },
                    onOpenOcr = {
                        ocrViewModel.openForGallerySelection()
                        navigateSingle(ROUTE_OCR)
                    },
                    onOpenScanAuto = {
                        scanToPdfViewModel.setScanMode(ScanMode.AUTO)
                        navigateSingle(ROUTE_SCAN_TO_PDF)
                    },
                    onOpenScanManual = {
                        scanToPdfViewModel.setScanMode(ScanMode.MANUAL)
                        navigateSingle(ROUTE_SCAN_TO_PDF)
                    },
                    onOpenGalleryToPdf = { navigateSingle(ROUTE_GALLERY_TO_PDF) },
                    onImportPdf = ::launchPdfPicker,
                    onOpenIdCard = { navigateSingle(ROUTE_ID_CARD) },
                    onOpenCreateSign = {
                        createSignViewModel.refreshSignatures()
                        navigateSingle(ROUTE_CREATE_SIGN)
                    },
                    onOpenEditPdf = ::openEditPdfPicker,
                    onOpenMergePdf = { openMergePdf(null) },
                    onOpenSplitPdf = { openSplitPdf(null) },
                    onOpenLockedPdf = { navigateSingle(ROUTE_LOCKED_PDF) },
                    onOpenCompressPdf = { openCompressPdf(null) },
                    onOpenAiChat = { openAiChat(null) },
                    onOpenAiSummary = { openAiSummary(null) },
                    onChatWithPdfForFile = { file -> openAiChat(file) },
                    onAiSummaryForFile = { file -> openAiSummary(file) },
                    onEditPdfForFile = { file -> openEditPdfForFile(file) },
                    onOpenMergePdfForFile = { file -> openMergePdf(file) },
                    onOpenSplitPdfForFile = { file -> openSplitPdf(file) },
                    onOpenPageToolForFile = { mode, file -> openManagePages(mode, file) },
                    onCompressPdfForFile = { file -> openCompressPdf(file) },
                    onPdfToImageForFile = { file -> openPdfToImage(file) },
                    onPdfToTxtForFile = { file -> openPdfToTxt(file) },
                    onTextToPdfForFile = { file -> openTextToPdf(file) },
                    onWatermarkPdfForFile = { file -> openWatermarkPdf(file) },
                    onPageNumbersForFile = { file -> openPageNumbers(file) },
                    onHeaderFooterForFile = { file -> openHeaderFooter(file) },
                    onExtractImagesForFile = { file -> openExtractImages(file) },
                    onLongImageForFile = { file -> openLongImage(file) },
                    onPrintPdfForFile = ::printDocumentDirectly,
                    onPdfToOfficeForFile = { target, file -> openPdfToOffice(target, file) },
                    onFormFillerForFile = { file -> openFormFiller(file) },
                    onSecureRedactForFile = { file -> openSecureRedact(file) },
                    onBookmarksTocForFile = { file -> openBookmarksToc(file) },
                    onMetadataEditorForFile = { file -> openMetadataEditor(file) },
                    onComparePdfForFile = { file -> openComparePdf(file) },
                    onReadAloudForFile = { file -> openReadAloud(file) },
                    onBatchProcessForFile = { file -> openBatchProcess(file) },
                    onLockPdfFile = ::openLockPdfForFile,
                    onUnlockPdfFile = ::openUnlockPdfForFile,
                    onOpenMyDocument = ::openMyDocument,
                    onShareMyDocument = ::shareMyDocument,
                    onRenameMyDocument = ::handleRenameMyDocument,
                    onDeleteMyDocument = ::handleDeleteMyDocument,
                    onToggleFavourite = ::handleToggleFavourite,
                    onOpenRecentExternal = { recent ->
                        pdfViewerViewModel.openDocument(Uri.parse(recent.uriString))
                        navigateSingle(ROUTE_PDF_VIEWER)
                    },
                )
            }

            composable(ROUTE_MORE_TOOLS) {
                MoreToolsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenConvert = {
                        stage5bViewModel.refreshWebConnectivity()
                        navigateSingle(ROUTE_CONVERT)
                    },
                    onOpenSecureRedact = { openSecureRedact(null) },
                    onOpenFormFiller = { openFormFiller(null) },
                    onOpenBookmarksToc = { openBookmarksToc(null) },
                    onOpenMetadataEditor = { openMetadataEditor(null) },
                    onOpenExtractImages = { openExtractImages(null) },
                    onOpenLongImage = { openLongImage(null) },
                    onOpenPrintPdf = { openPrintPdfTool(null) },
                    onOpenBatchProcess = { openBatchProcess(null) },
                )
            }

            composable(ROUTE_CONVERT) {
                val pageWord = stringResource(R.string.ocr_page_header_word)
                val officePagePrefix = stringResource(R.string.office_slide_prefix)
                UnifiedConvertScreen(
                    myDocuments = uiState.myDocuments,
                    pdfToImageState = pdfToImageState,
                    pdfToTxtState = pdfToTxtState,
                    officeState = officeState,
                    galleryState = galleryUiState,
                    textToPdfState = textToPdfState,
                    htmlToPdfState = htmlToPdfState,
                    webToPdfState = webToPdfState,
                    onBack = { navController.popBackStack() },
                    // PDF -> JPG / PNG
                    onPickPdfForImages = { pdfToImagePickPdfLauncher.launch(arrayOf("application/pdf")) },
                    onSelectLocalPdfForImages = pdfToImageViewModel::setSourceFromLocalFile,
                    onPdfToImageFormatChange = pdfToImageViewModel::setFormat,
                    onPdfToImageQualityChange = pdfToImageViewModel::setQuality,
                    onPdfToImageAllPagesChange = pdfToImageViewModel::setExportAllPages,
                    onPdfToImageOutputNameChange = pdfToImageViewModel::updateOutputBaseName,
                    onExecutePdfToImages = {
                        pdfToImageViewModel.executeConvert(
                            buildMultiNote = { count, fmt ->
                                localizedContext.getString(
                                    R.string.pdf_to_img_multi_note,
                                    count,
                                    fmt.name,
                                )
                            },
                            onSavedToDocuments = onExportCompletedRefresh,
                        )
                    },
                    onCancelPdfToImages = pdfToImageViewModel::cancelActiveJob,
                    onOpenSavedPdfImages = {
                        val saved = pdfToImageState.savedResult
                        pdfToImageViewModel.dismissSavedResult()
                        if (saved != null && saved.shareFiles.isNotEmpty()) {
                            openImageViewer(saved.shareFiles)
                        }
                    },
                    onMailSavedPdfImages = {
                        val saved = pdfToImageState.savedResult
                        if (saved != null) {
                            mailFiles(saved.shareFiles, saved.mimeType)
                        } else {
                            showPlainSnackbar(R.string.success_mail_failed)
                        }
                    },
                    onShareSavedPdfImages = {
                        val saved = pdfToImageState.savedResult
                        if (saved != null && saved.shareFiles.isNotEmpty()) {
                            shareFiles(saved.shareFiles, saved.mimeType)
                        } else {
                            showPlainSnackbar(R.string.viewer_share_failed)
                        }
                    },
                    onRenameSavedPdfImages = { file, newBase, cb ->
                        renameManagedFile(
                            file = file,
                            newBase = newBase,
                            onRenamed = pdfToImageViewModel::updateSavedFile,
                            onResult = cb,
                        )
                    },
                    onDismissSavedPdfImages = pdfToImageViewModel::dismissSavedResult,
                    // PDF -> TXT
                    onPickPdfForTxt = { pdfToTxtPickPdfLauncher.launch(arrayOf("application/pdf")) },
                    onSelectLocalPdfForTxt = { file ->
                        pdfTextConvertViewModel.setPdfToTxtLocalFile(file, pageWord)
                    },
                    onPdfToTxtTextChange = pdfTextConvertViewModel::updateExtractedText,
                    onPdfToTxtOutputNameChange = pdfTextConvertViewModel::updatePdfToTxtFileName,
                    onCopyPdfToTxt = { text -> copyToClipboard(text, isSinglePage = false) },
                    onSavePdfToTxt = {
                        pdfTextConvertViewModel.saveExtractedTxt(onSavedToDocuments = onExportCompletedRefresh)
                    },
                    onRunOcrForPdfToTxt = {
                        val req = pdfTextConvertViewModel.buildOcrLaunchRequestForCurrentPdf()
                        if (req != null) {
                            ocrViewModel.startOcrFromPdf(req)
                            navigateSingle(ROUTE_OCR)
                        } else {
                            showPlainSnackbar(R.string.ocr_error_unreadable)
                        }
                    },
                    onCancelPdfToTxt = pdfTextConvertViewModel::cancelExtractJob,
                    onOpenSavedPdfTxt = {
                        val file = pdfToTxtState.savedResult?.primaryFile
                        pdfTextConvertViewModel.dismissPdfToTxtSavedResult()
                        if (file != null && file.exists()) {
                            ocrViewModel.openPlainTxtFile(file)
                            navigateSingle(ROUTE_OCR)
                        }
                    },
                    onMailSavedPdfTxt = {
                        mailFile(pdfToTxtState.savedResult?.primaryFile, "text/plain")
                    },
                    onShareSavedPdfTxt = {
                        val file = pdfToTxtState.savedResult?.primaryFile
                        if (file != null && file.exists()) {
                            shareFiles(
                                files = listOf(file),
                                mimeType = "text/plain",
                                chooserTitleRes = R.string.ocr_share_chooser_title,
                            )
                        } else {
                            showPlainSnackbar(R.string.viewer_share_failed)
                        }
                    },
                    onRenameSavedPdfTxt = { file, newBase, cb ->
                        renameManagedFile(
                            file = file,
                            newBase = newBase,
                            onRenamed = pdfTextConvertViewModel::updatePdfToTxtSavedFile,
                            onResult = cb,
                        )
                    },
                    onDismissSavedPdfTxt = pdfTextConvertViewModel::dismissPdfToTxtSavedResult,
                    // PDF -> Word / Excel / PowerPoint
                    onOfficeTargetChange = pdfExtraToolsViewModel::setOfficeTarget,
                    onPickPdfForOffice = { officePickPdfLauncher.launch(arrayOf("application/pdf")) },
                    onSelectLocalPdfForOffice = pdfExtraToolsViewModel::setOfficeSourceLocal,
                    onOfficeUseOcrChange = pdfExtraToolsViewModel::setUseOcrIfScanned,
                    onOfficeOcrLanguageChange = pdfExtraToolsViewModel::setOcrLanguage,
                    onOfficeOutputNameChange = pdfExtraToolsViewModel::updateOfficeFileName,
                    onExecuteOfficeConvert = {
                        pdfExtraToolsViewModel.executeOfficeConvert(
                            pageLabelPrefix = officePagePrefix,
                            buildSubtitleNote = { pages, usedOcr ->
                                localizedContext.getString(
                                    if (usedOcr) R.string.office_success_note_ocr else R.string.office_success_note_text_layer,
                                    pages,
                                )
                            },
                            onSavedToDocuments = onExportCompletedRefresh,
                        )
                    },
                    onCancelOfficeConvert = pdfExtraToolsViewModel::cancelActiveJob,
                    onOpenSavedOffice = {
                        val saved = officeState.savedResult
                        pdfExtraToolsViewModel.dismissOfficeSaved()
                        if (saved != null) {
                            openOfficeFileExternally(saved.primaryFile, saved.mimeType)
                        }
                    },
                    onMailSavedOffice = {
                        val saved = officeState.savedResult
                        mailFile(saved?.primaryFile, saved?.mimeType ?: officeState.target.mimeType)
                    },
                    onShareSavedOffice = {
                        val saved = officeState.savedResult
                        if (saved != null) shareFiles(saved.shareFiles, saved.mimeType)
                    },
                    onRenameSavedOffice = { file, newBase, cb ->
                        renameManagedFile(file, newBase, pdfExtraToolsViewModel::updateOfficeSavedFile, cb)
                    },
                    onDismissSavedOffice = pdfExtraToolsViewModel::dismissOfficeSaved,
                    // Images -> PDF
                    onPickGalleryImages = ::launchPhotoPicker,
                    onOpenGalleryReorderCrop = { navigateSingle(ROUTE_GALLERY_TO_PDF) },
                    onClearGalleryImages = galleryPdfViewModel::clearAllImages,
                    onGalleryPageSizeChange = galleryPdfViewModel::updatePageSize,
                    onGalleryOrientationChange = galleryPdfViewModel::updateOrientation,
                    onGalleryMarginChange = galleryPdfViewModel::updateMargin,
                    onGalleryQualityChange = galleryPdfViewModel::updateQuality,
                    onGalleryFileNameChange = galleryPdfViewModel::updateSuggestedFileName,
                    onConvertGalleryToPdf = {
                        galleryPdfViewModel.buildAndSaveToMyDocuments { onExportCompletedRefresh() }
                    },
                    onCancelGalleryBuild = galleryPdfViewModel::cancelActiveBuild,
                    onOpenSavedGalleryPdf = {
                        val saved = galleryUiState.savedResult
                        galleryPdfViewModel.dismissSavedResult()
                        if (saved != null) {
                            pdfViewerViewModel.openDocument(saved.viewerUri)
                            navigateSingle(ROUTE_PDF_VIEWER)
                        }
                    },
                    onMailSavedGalleryPdf = {
                        mailFile(galleryUiState.savedResult?.shareFile, "application/pdf")
                    },
                    onShareSavedGalleryPdf = {
                        val saved = galleryUiState.savedResult
                        if (saved != null && saved.shareFile.exists()) {
                            sharePdfFile(saved.shareFile)
                        } else {
                            galleryPdfViewModel.shareCurrentArtifact()
                        }
                    },
                    onRenameSavedGalleryPdf = { file, newBase, cb ->
                        renameManagedFile(
                            file = file,
                            newBase = newBase,
                            onRenamed = {},
                            onResult = cb,
                        )
                    },
                    onDismissSavedGalleryPdf = galleryPdfViewModel::dismissSavedResult,
                    // Text -> PDF
                    onPickTxtForPdf = {
                        textToPdfPickTxtLauncher.launch(arrayOf("text/plain", "text/*"))
                    },
                    onSelectLocalTxtForPdf = pdfTextConvertViewModel::importTxtFromLocalFile,
                    onTextToPdfTextChange = pdfTextConvertViewModel::updateTextContent,
                    onClearTextToPdf = pdfTextConvertViewModel::clearTextContent,
                    onTextToPdfFontSizeChange = pdfTextConvertViewModel::setFontSize,
                    onTextToPdfPageSizeChange = pdfTextConvertViewModel::setPageSize,
                    onTextToPdfFileNameChange = pdfTextConvertViewModel::updateTextToPdfFileName,
                    onExecuteTextToPdf = {
                        pdfTextConvertViewModel.executeTextToPdf(
                            buildPageCountNote = { pages ->
                                localizedContext.getString(
                                    R.string.text_to_pdf_pages_created_note,
                                    pages,
                                )
                            },
                            onSavedToDocuments = onExportCompletedRefresh,
                        )
                    },
                    onCancelTextToPdf = pdfTextConvertViewModel::cancelTextToPdfJob,
                    onOpenSavedTextPdf = {
                        val saved = textToPdfState.savedResult
                        pdfTextConvertViewModel.dismissTextToPdfSavedResult()
                        if (saved != null) {
                            pdfViewerViewModel.openDocument(saved.viewerUri)
                            navigateSingle(ROUTE_PDF_VIEWER)
                        }
                    },
                    onMailSavedTextPdf = {
                        mailFile(textToPdfState.savedResult?.primaryFile, "application/pdf")
                    },
                    onShareSavedTextPdf = {
                        val file = textToPdfState.savedResult?.primaryFile
                        if (file != null && file.exists()) {
                            sharePdfFile(file)
                        } else {
                            showPlainSnackbar(R.string.viewer_share_failed)
                        }
                    },
                    onRenameSavedTextPdf = { file, newBase, cb ->
                        renameManagedFile(
                            file = file,
                            newBase = newBase,
                            onRenamed = pdfTextConvertViewModel::updateTextToPdfSavedFile,
                            onResult = cb,
                        )
                    },
                    onDismissSavedTextPdf = pdfTextConvertViewModel::dismissTextToPdfSavedResult,
                    // HTML -> PDF
                    onPickHtmlFile = {
                        htmlPickFileLauncher.launch(arrayOf("text/html", "application/xhtml+xml", "text/plain"))
                    },
                    onHtmlInputChange = stage5bViewModel::updateHtmlInput,
                    onLoadSampleHtml = stage5bViewModel::loadSampleHtml,
                    onClearHtml = stage5bViewModel::clearHtmlInput,
                    onHtmlSetPreviewTab = stage5bViewModel::setHtmlPreviewTab,
                    onHtmlFileNameChange = stage5bViewModel::updateHtmlOutputFileName,
                    onConvertHtmlWebView = { webView ->
                        stage5bViewModel.saveHtmlWebViewAsPdf(
                            webView = webView,
                            buildSubtitleNote = { pages ->
                                localizedContext.getString(R.string.html_to_pdf_success_note, pages)
                            },
                            onSavedToDocuments = onExportCompletedRefresh,
                        )
                    },
                    onCancelHtmlExport = stage5bViewModel::cancelHtmlExport,
                    onOpenSavedHtmlPdf = {
                        val saved = htmlToPdfState.savedResult
                        stage5bViewModel.dismissHtmlSavedResult()
                        if (saved != null) {
                            pdfViewerViewModel.openDocument(saved.primaryViewerUri)
                            navigateSingle(ROUTE_PDF_VIEWER)
                        }
                    },
                    onMailSavedHtmlPdf = {
                        mailFile(htmlToPdfState.savedResult?.primaryFile, "application/pdf")
                    },
                    onShareSavedHtmlPdf = {
                        val file = htmlToPdfState.savedResult?.primaryFile
                        if (file != null && file.exists()) {
                            sharePdfFile(file)
                        } else {
                            showPlainSnackbar(R.string.viewer_share_failed)
                        }
                    },
                    onRenameSavedHtmlPdf = { file, newBase, cb ->
                        renameManagedFile(
                            file = file,
                            newBase = newBase,
                            onRenamed = stage5bViewModel::updateHtmlSavedAfterRename,
                            onResult = cb,
                        )
                    },
                    onDismissSavedHtmlPdf = stage5bViewModel::dismissHtmlSavedResult,
                    // Web URL -> PDF
                    onWebUrlInputChange = stage5bViewModel::updateWebUrlInput,
                    onWebFileNameChange = stage5bViewModel::updateWebOutputFileName,
                    onWebRequestLoadUrl = stage5bViewModel::requestLoadWebUrl,
                    onWebRefreshConnectivity = stage5bViewModel::refreshWebConnectivity,
                    onWebPageProgress = stage5bViewModel::onWebPageProgress,
                    onWebPageFinished = stage5bViewModel::onWebPageFinished,
                    onWebPageLoadError = stage5bViewModel::onWebPageLoadError,
                    onConvertWebView = { webView ->
                        stage5bViewModel.saveWebViewAsPdf(
                            webView = webView,
                            buildSubtitleNote = { pages ->
                                localizedContext.getString(R.string.web_to_pdf_success_note, pages)
                            },
                            onSavedToDocuments = onExportCompletedRefresh,
                        )
                    },
                    onCancelWebExport = stage5bViewModel::cancelWebExport,
                    onOpenSavedWebPdf = {
                        val saved = webToPdfState.savedResult
                        stage5bViewModel.dismissWebSavedResult()
                        if (saved != null) {
                            pdfViewerViewModel.openDocument(saved.primaryViewerUri)
                            navigateSingle(ROUTE_PDF_VIEWER)
                        }
                    },
                    onMailSavedWebPdf = {
                        mailFile(webToPdfState.savedResult?.primaryFile, "application/pdf")
                    },
                    onShareSavedWebPdf = {
                        val file = webToPdfState.savedResult?.primaryFile
                        if (file != null && file.exists()) {
                            sharePdfFile(file)
                        } else {
                            showPlainSnackbar(R.string.viewer_share_failed)
                        }
                    },
                    onRenameSavedWebPdf = { file, newBase, cb ->
                        renameManagedFile(
                            file = file,
                            newBase = newBase,
                            onRenamed = stage5bViewModel::updateWebSavedAfterRename,
                            onResult = cb,
                        )
                    },
                    onDismissSavedWebPdf = stage5bViewModel::dismissWebSavedResult,
                )
            }

            composable(ROUTE_DOCUMENTS) {
                DocumentsScreen(
                    myDocuments = uiState.myDocuments,
                    folders = uiState.folders,
                    allTags = uiState.allTags,
                    trashedDocuments = uiState.trashedDocuments,
                    duplicateGroups = uiState.duplicateGroups,
                    storageUsage = uiState.storageUsage,
                    selectedCategoryFilter = uiState.filesCategoryFilter,
                    selectedSortOption = uiState.filesSortOption,
                    isGridView = uiState.isFilesGridView,
                    onBack = { navController.popBackStack() },
                    onSelectCategoryFilter = onSetFilesCategoryFilter,
                    onSelectSortOption = onSetFilesSortOption,
                    onToggleGridView = onToggleFilesGridView,
                    onOpenDocument = ::openMyDocument,
                    onShareDocument = ::shareMyDocument,
                    onRenameDocument = ::handleRenameMyDocument,
                    onDeleteDocument = ::handleDeleteMyDocument,
                    onToggleFavourite = ::handleToggleFavourite,
                    onCreateFolder = { name ->
                        onCreateFolder(name) { ok, createdName ->
                            if (ok && createdName != null) {
                                showMessageSnackbar(
                                    localizedContext.getString(R.string.files_folder_created_snackbar, createdName),
                                )
                            } else {
                                showPlainSnackbar(R.string.files_folder_error_snackbar)
                            }
                        }
                    },
                    onRenameFolder = { folderId, newName ->
                        onRenameFolder(folderId, newName) { ok ->
                            showPlainSnackbar(
                                if (ok) R.string.files_folder_renamed_snackbar else R.string.files_folder_error_snackbar,
                            )
                        }
                    },
                    onDeleteFolder = { folderId ->
                        onDeleteFolder(folderId) { ok ->
                            showPlainSnackbar(
                                if (ok) R.string.files_folder_deleted_snackbar else R.string.files_folder_error_snackbar,
                            )
                        }
                    },
                    onMoveDocumentToFolder = { doc, folderId ->
                        onMoveDocumentToFolder(doc.displayName, folderId) { ok ->
                            showPlainSnackbar(
                                if (ok) R.string.files_folder_moved_snackbar else R.string.files_folder_error_snackbar,
                            )
                        }
                    },
                    onSaveDocumentTags = { doc, tags ->
                        onSetDocumentTags(doc.displayName, tags) { ok ->
                            showPlainSnackbar(
                                if (ok) R.string.files_tags_saved_snackbar else R.string.error_generic,
                            )
                        }
                    },
                    onRestoreTrashedDocument = { item ->
                        onRestoreTrashedDocument(item.trashId) { restored ->
                            if (restored != null) {
                                showMessageSnackbar(
                                    localizedContext.getString(R.string.files_trash_restored_snackbar, restored.name),
                                )
                            } else {
                                showPlainSnackbar(R.string.files_trash_restore_failed)
                            }
                        }
                    },
                    onDeleteTrashedDocumentPermanently = { item ->
                        onDeleteTrashedDocumentPermanently(item.trashId) { ok ->
                            showPlainSnackbar(
                                if (ok) R.string.files_trash_deleted_forever_snackbar else R.string.snackbar_file_delete_failed,
                            )
                        }
                    },
                    onEmptyTrash = {
                        onEmptyTrash { count ->
                            showPlainSnackbar(
                                if (count > 0) R.string.files_trash_emptied_snackbar else R.string.files_trash_already_empty_snackbar,
                            )
                        }
                    },
                    onScanDuplicates = { onScanDuplicates(null) },
                    onChatWithPdfForFile = { file -> openAiChat(file) },
                    onAiSummaryForFile = { file -> openAiSummary(file) },
                    onEditPdfForFile = { file -> openEditPdfForFile(file) },
                    onOpenMergePdfForFile = { file -> openMergePdf(file) },
                    onOpenSplitPdfForFile = { file -> openSplitPdf(file) },
                    onOpenPageToolForFile = { mode, file -> openManagePages(mode, file) },
                    onCompressPdfForFile = { file -> openCompressPdf(file) },
                    onPdfToImageForFile = { file -> openPdfToImage(file) },
                    onPdfToTxtForFile = { file -> openPdfToTxt(file) },
                    onTextToPdfForFile = { file -> openTextToPdf(file) },
                    onWatermarkPdfForFile = { file -> openWatermarkPdf(file) },
                    onPageNumbersForFile = { file -> openPageNumbers(file) },
                    onHeaderFooterForFile = { file -> openHeaderFooter(file) },
                    onExtractImagesForFile = { file -> openExtractImages(file) },
                    onLongImageForFile = { file -> openLongImage(file) },
                    onPrintPdfForFile = ::printDocumentDirectly,
                    onPdfToOfficeForFile = { target, file -> openPdfToOffice(target, file) },
                    onFormFillerForFile = { file -> openFormFiller(file) },
                    onSecureRedactForFile = { file -> openSecureRedact(file) },
                    onBookmarksTocForFile = { file -> openBookmarksToc(file) },
                    onMetadataEditorForFile = { file -> openMetadataEditor(file) },
                    onComparePdfForFile = { file -> openComparePdf(file) },
                    onReadAloudForFile = { file -> openReadAloud(file) },
                    onBatchProcessForFile = { file -> openBatchProcess(file) },
                    onOpenSmartSearch = ::openSmartSearch,
                    onLockPdfFile = ::openLockPdfForFile,
                    onUnlockPdfFile = ::openUnlockPdfForFile,
                )
            }

            composable(ROUTE_FAVOURITES) {
                FavouritesScreen(
                    myDocuments = uiState.myDocuments,
                    selectedSortOption = uiState.filesSortOption,
                    isGridView = uiState.isFilesGridView,
                    onBack = { navController.popBackStack() },
                    onSelectSortOption = onSetFilesSortOption,
                    onToggleGridView = onToggleFilesGridView,
                    onOpenDocument = ::openMyDocument,
                    onShareDocument = ::shareMyDocument,
                    onRenameDocument = ::handleRenameMyDocument,
                    onDeleteDocument = ::handleDeleteMyDocument,
                    onToggleFavourite = ::handleToggleFavourite,
                    onChatWithPdfForFile = { file -> openAiChat(file) },
                    onAiSummaryForFile = { file -> openAiSummary(file) },
                    onEditPdfForFile = { file -> openEditPdfForFile(file) },
                    onOpenMergePdfForFile = { file -> openMergePdf(file) },
                    onOpenSplitPdfForFile = { file -> openSplitPdf(file) },
                    onOpenPageToolForFile = { mode, file -> openManagePages(mode, file) },
                    onCompressPdfForFile = { file -> openCompressPdf(file) },
                    onPdfToImageForFile = { file -> openPdfToImage(file) },
                    onPdfToTxtForFile = { file -> openPdfToTxt(file) },
                    onTextToPdfForFile = { file -> openTextToPdf(file) },
                    onWatermarkPdfForFile = { file -> openWatermarkPdf(file) },
                    onPageNumbersForFile = { file -> openPageNumbers(file) },
                    onHeaderFooterForFile = { file -> openHeaderFooter(file) },
                    onExtractImagesForFile = { file -> openExtractImages(file) },
                    onLongImageForFile = { file -> openLongImage(file) },
                    onPrintPdfForFile = ::printDocumentDirectly,
                    onPdfToOfficeForFile = { target, file -> openPdfToOffice(target, file) },
                    onFormFillerForFile = { file -> openFormFiller(file) },
                    onSecureRedactForFile = { file -> openSecureRedact(file) },
                    onBookmarksTocForFile = { file -> openBookmarksToc(file) },
                    onMetadataEditorForFile = { file -> openMetadataEditor(file) },
                    onComparePdfForFile = { file -> openComparePdf(file) },
                    onReadAloudForFile = { file -> openReadAloud(file) },
                    onBatchProcessForFile = { file -> openBatchProcess(file) },
                    onLockPdfFile = ::openLockPdfForFile,
                    onUnlockPdfFile = ::openUnlockPdfForFile,
                )
            }

            composable(ROUTE_MERGE_PDF) {
                MergePdfScreen(
                    uiState = mergeState,
                    myDocuments = uiState.myDocuments,
                    onBack = { navController.popBackStack() },
                    onPickFromDevice = { mergePickPdfsLauncher.launch(arrayOf("application/pdf")) },
                    onPickLocalFile = mergeSplitPdfViewModel::addLocalPdfToMerge,
                    onMoveSource = mergeSplitPdfViewModel::moveMergeSource,
                    onRemoveSource = mergeSplitPdfViewModel::removeMergeSource,
                    onOutputNameChange = mergeSplitPdfViewModel::updateMergeOutputFileName,
                    onMergeClick = {
                        mergeSplitPdfViewModel.executeMerge(onSavedToDocuments = onExportCompletedRefresh)
                    },
                    onCancelMerge = mergeSplitPdfViewModel::cancelMerge,
                    onOpenSavedInViewer = {
                        val saved = mergeState.savedResult
                        mergeSplitPdfViewModel.dismissMergeSavedResult()
                        if (saved != null) {
                            pdfViewerViewModel.openDocument(saved.viewerUri)
                            navigateSingle(ROUTE_PDF_VIEWER)
                        }
                    },
                    onMailSaved = {
                        mailFile(mergeState.savedResult?.shareFile, "application/pdf")
                    },
                    onShareSaved = {
                        val file = mergeState.savedResult?.shareFile
                        if (file != null && file.exists()) {
                            sharePdfFile(file)
                        } else {
                            showPlainSnackbar(R.string.viewer_share_failed)
                        }
                    },
                    onRenameSaved = { file, newBase, cb ->
                        renameManagedFile(
                            file = file,
                            newBase = newBase,
                            onRenamed = mergeSplitPdfViewModel::updateMergeSavedFile,
                            onResult = cb,
                        )
                    },
                    onDismissSavedResult = mergeSplitPdfViewModel::dismissMergeSavedResult,
                )
            }

            composable(ROUTE_SPLIT_PDF) {
                SplitPdfScreen(
                    uiState = splitState,
                    myDocuments = uiState.myDocuments,
                    onBack = { navController.popBackStack() },
                    onPickFromDevice = { splitPickPdfLauncher.launch(arrayOf("application/pdf")) },
                    onPickLocalFile = mergeSplitPdfViewModel::setSplitLocalFile,
                    onModeChange = mergeSplitPdfViewModel::setSplitMode,
                    onRangeInputChange = mergeSplitPdfViewModel::updateSplitRangeInput,
                    onOutputBaseNameChange = mergeSplitPdfViewModel::updateSplitOutputBaseName,
                    onSplitClick = {
                        mergeSplitPdfViewModel.executeSplit(onSavedToDocuments = onExportCompletedRefresh)
                    },
                    onCancelSplit = mergeSplitPdfViewModel::cancelSplit,
                    onOpenSavedInViewer = {
                        val saved = splitState.savedResult
                        mergeSplitPdfViewModel.dismissSplitSavedResult()
                        if (saved != null) {
                            pdfViewerViewModel.openDocument(saved.viewerUri)
                            navigateSingle(ROUTE_PDF_VIEWER)
                        }
                    },
                    onMailSaved = {
                        mailFile(splitState.savedResult?.shareFile, "application/pdf")
                    },
                    onShareSaved = {
                        val file = splitState.savedResult?.shareFile
                        if (file != null && file.exists()) {
                            sharePdfFile(file)
                        } else {
                            showPlainSnackbar(R.string.viewer_share_failed)
                        }
                    },
                    onRenameSaved = { file, newBase, cb ->
                        renameManagedFile(
                            file = file,
                            newBase = newBase,
                            onRenamed = mergeSplitPdfViewModel::updateSplitSavedFile,
                            onResult = cb,
                        )
                    },
                    onDismissSavedResult = mergeSplitPdfViewModel::dismissSplitSavedResult,
                )
            }

            composable(
                route = ROUTE_MANAGE_PAGES,
                arguments = listOf(navArgument(ARG_PAGE_TOOL_MODE) { type = NavType.StringType }),
            ) {
                ManagePagesScreen(
                    uiState = managePagesState,
                    myDocuments = uiState.myDocuments,
                    onBack = { navController.popBackStack() },
                    onPickFromDevice = { managePagesPickPdfLauncher.launch(arrayOf("application/pdf")) },
                    onPickLocalFile = managePagesViewModel::setSourceFromLocalFile,
                    onRotateLeft = managePagesViewModel::rotatePageLeft,
                    onRotateRight = managePagesViewModel::rotatePageRight,
                    onRotateAllLeft = managePagesViewModel::rotateAllLeft,
                    onRotateAllRight = managePagesViewModel::rotateAllRight,
                    onResetRotations = managePagesViewModel::resetRotations,
                    onTogglePageSelection = managePagesViewModel::togglePageSelection,
                    onSelectAllPages = managePagesViewModel::selectAllPages,
                    onClearSelection = managePagesViewModel::clearSelection,
                    onMovePage = managePagesViewModel::movePage,
                    onOutputFileNameChange = managePagesViewModel::updateOutputFileName,
                    onSaveClick = {
                        managePagesViewModel.executeSave(onSavedToDocuments = onExportCompletedRefresh)
                    },
                    onCancelSave = managePagesViewModel::cancelActiveJob,
                    onOpenSavedInViewer = {
                        val saved = managePagesState.savedResult
                        managePagesViewModel.dismissSavedResult()
                        if (saved != null) {
                            pdfViewerViewModel.openDocument(saved.viewerUri)
                            navigateSingle(ROUTE_PDF_VIEWER)
                        }
                    },
                    onMailSaved = {
                        mailFile(managePagesState.savedResult?.shareFile, "application/pdf")
                    },
                    onShareSaved = {
                        val file = managePagesState.savedResult?.shareFile
                        if (file != null && file.exists()) {
                            sharePdfFile(file)
                        } else {
                            showPlainSnackbar(R.string.viewer_share_failed)
                        }
                    },
                    onRenameSaved = { file, newBase, cb ->
                        renameManagedFile(
                            file = file,
                            newBase = newBase,
                            onRenamed = managePagesViewModel::updateSavedFile,
                            onResult = cb,
                        )
                    },
                    onDismissSavedResult = managePagesViewModel::dismissSavedResult,
                    renderThumbnail = managePagesViewModel::renderThumbnail,
                )
            }

            composable(ROUTE_LOCKED_PDF) {
                LockedPdfScreen(
                    uiState = lockedPdfState,
                    myDocuments = uiState.myDocuments,
                    onBack = { navController.popBackStack() },
                    onPickToLockFromDevice = { lockPickPdfLauncher.launch(arrayOf("application/pdf")) },
                    onStartLockLocalFile = lockedPdfViewModel::startLockLocalFile,
                    onConfirmLock = { pwd ->
                        lockedPdfViewModel.confirmLock(pwd, onSavedToDocuments = onExportCompletedRefresh)
                    },
                    onDismissLockPrompt = lockedPdfViewModel::dismissLockPrompt,
                    onPickToUnlockFromDevice = { unlockPickPdfLauncher.launch(arrayOf("application/pdf")) },
                    onStartUnlockLocalFile = lockedPdfViewModel::startUnlockLocalFile,
                    onConfirmUnlock = { pwd ->
                        lockedPdfViewModel.confirmUnlock(pwd, onSavedToDocuments = onExportCompletedRefresh)
                    },
                    onDismissUnlockPrompt = lockedPdfViewModel::dismissUnlockPrompt,
                    onOpenDocument = ::openMyDocument,
                    onShareDocument = ::shareMyDocument,
                    onDeleteDocument = ::handleDeleteMyDocument,
                    onOpenSavedInViewer = {
                        val saved = lockedPdfState.savedResult
                        lockedPdfViewModel.dismissSavedResult()
                        if (saved != null) {
                            pdfViewerViewModel.openDocument(saved.viewerUri)
                            navigateSingle(ROUTE_PDF_VIEWER)
                        }
                    },
                    onMailSaved = {
                        mailFile(lockedPdfState.savedResult?.shareFile, "application/pdf")
                    },
                    onShareSaved = {
                        val file = lockedPdfState.savedResult?.shareFile
                        if (file != null && file.exists()) {
                            sharePdfFile(file)
                        } else {
                            showPlainSnackbar(R.string.viewer_share_failed)
                        }
                    },
                    onRenameSaved = { file, newBase, cb ->
                        renameManagedFile(
                            file = file,
                            newBase = newBase,
                            onRenamed = lockedPdfViewModel::updateSavedFile,
                            onResult = cb,
                        )
                    },
                    onDismissSavedResult = lockedPdfViewModel::dismissSavedResult,
                )
            }

            composable(ROUTE_COMPRESS_PDF) {
                val buildStatsSubtitle: (com.example.convert.CompressionStats) -> String = { stats ->
                    localizedContext.getString(
                        R.string.compress_success_subtitle,
                        SafeFileShareHelper.formatFileSize(stats.originalBytes),
                        SafeFileShareHelper.formatFileSize(stats.compressedBytes),
                        stats.savedPercent,
                    )
                }
                CompressPdfScreen(
                    uiState = compressState,
                    myDocuments = uiState.myDocuments,
                    onBack = { navController.popBackStack() },
                    onPickFromDevice = { compressPickPdfLauncher.launch(arrayOf("application/pdf")) },
                    onPickLocalFile = compressPdfViewModel::setSourceFromLocalFile,
                    onSelectLevel = compressPdfViewModel::selectLevel,
                    onOutputFileNameChange = compressPdfViewModel::updateOutputFileName,
                    onCompressClick = {
                        compressPdfViewModel.executeCompress(
                            buildSubtitleNote = buildStatsSubtitle,
                            onSavedToDocuments = onExportCompletedRefresh,
                        )
                    },
                    onTryHigherCompression = {
                        compressPdfViewModel.selectLevel(CompressionLevel.HIGH)
                        compressPdfViewModel.executeCompress(
                            buildSubtitleNote = buildStatsSubtitle,
                            onSavedToDocuments = onExportCompletedRefresh,
                        )
                    },
                    onSaveCopyAnyway = {
                        val sizeStr = SafeFileShareHelper.formatFileSize(
                            compressState.source?.sizeBytes ?: 0L,
                        )
                        compressPdfViewModel.saveUnreducedCopyAnyway(
                            subtitleNote = localizedContext.getString(
                                R.string.compress_unreduced_copy_note,
                                sizeStr,
                            ),
                            onSavedToDocuments = onExportCompletedRefresh,
                        )
                    },
                    onCancelCompress = compressPdfViewModel::cancelActiveJob,
                    onOpenSavedInViewer = {
                        val saved = compressState.savedResult
                        compressPdfViewModel.dismissSavedResult()
                        if (saved != null) {
                            pdfViewerViewModel.openDocument(saved.viewerUri)
                            navigateSingle(ROUTE_PDF_VIEWER)
                        }
                    },
                    onMailSaved = {
                        mailFile(compressState.savedResult?.primaryFile, "application/pdf")
                    },
                    onShareSaved = {
                        val file = compressState.savedResult?.primaryFile
                        if (file != null && file.exists()) {
                            sharePdfFile(file)
                        } else {
                            showPlainSnackbar(R.string.viewer_share_failed)
                        }
                    },
                    onRenameSaved = { file, newBase, cb ->
                        renameManagedFile(
                            file = file,
                            newBase = newBase,
                            onRenamed = compressPdfViewModel::updateSavedFile,
                            onResult = cb,
                        )
                    },
                    onDismissSavedResult = compressPdfViewModel::dismissSavedResult,
                )
            }

            composable(ROUTE_PDF_TO_IMAGE) {
                PdfToImageScreen(
                    uiState = pdfToImageState,
                    myDocuments = uiState.myDocuments,
                    onBack = { navController.popBackStack() },
                    onPickFromDevice = { pdfToImagePickPdfLauncher.launch(arrayOf("application/pdf")) },
                    onPickLocalFile = pdfToImageViewModel::setSourceFromLocalFile,
                    onExportAllPagesChange = pdfToImageViewModel::setExportAllPages,
                    onTogglePageSelection = pdfToImageViewModel::togglePageSelection,
                    onSelectAllPages = pdfToImageViewModel::selectAllPages,
                    onClearSelection = pdfToImageViewModel::clearPageSelection,
                    onFormatChange = pdfToImageViewModel::setFormat,
                    onQualityChange = pdfToImageViewModel::setQuality,
                    onOutputBaseNameChange = pdfToImageViewModel::updateOutputBaseName,
                    onConvertClick = {
                        pdfToImageViewModel.executeConvert(
                            buildMultiNote = { count, fmt ->
                                localizedContext.getString(
                                    R.string.pdf_to_img_multi_note,
                                    count,
                                    fmt.name,
                                )
                            },
                            onSavedToDocuments = onExportCompletedRefresh,
                        )
                    },
                    onCancelConvert = pdfToImageViewModel::cancelActiveJob,
                    onOpenSavedInViewer = {
                        val saved = pdfToImageState.savedResult
                        pdfToImageViewModel.dismissSavedResult()
                        if (saved != null && saved.shareFiles.isNotEmpty()) {
                            openImageViewer(saved.shareFiles)
                        }
                    },
                    onMailSaved = {
                        val saved = pdfToImageState.savedResult
                        if (saved != null) {
                            mailFiles(saved.shareFiles, saved.mimeType)
                        } else {
                            showPlainSnackbar(R.string.success_mail_failed)
                        }
                    },
                    onShareSaved = {
                        val saved = pdfToImageState.savedResult
                        if (saved != null && saved.shareFiles.isNotEmpty()) {
                            shareFiles(saved.shareFiles, saved.mimeType)
                        } else {
                            showPlainSnackbar(R.string.viewer_share_failed)
                        }
                    },
                    onRenameSaved = { file, newBase, cb ->
                        renameManagedFile(
                            file = file,
                            newBase = newBase,
                            onRenamed = pdfToImageViewModel::updateSavedFile,
                            onResult = cb,
                        )
                    },
                    onDismissSavedResult = pdfToImageViewModel::dismissSavedResult,
                    renderThumbnail = pdfToImageViewModel::renderThumbnail,
                )
            }

            composable(ROUTE_PDF_TO_TXT) {
                val pageWord = stringResource(R.string.ocr_page_header_word)
                PdfToTxtScreen(
                    uiState = pdfToTxtState,
                    myDocuments = uiState.myDocuments,
                    onBack = { navController.popBackStack() },
                    onPickFromDevice = { pdfToTxtPickPdfLauncher.launch(arrayOf("application/pdf")) },
                    onPickLocalFile = { file ->
                        pdfTextConvertViewModel.setPdfToTxtLocalFile(file, pageWord)
                    },
                    onTextChange = pdfTextConvertViewModel::updateExtractedText,
                    onOutputFileNameChange = pdfTextConvertViewModel::updatePdfToTxtFileName,
                    onCopyText = { text -> copyToClipboard(text, isSinglePage = false) },
                    onSaveTxtClick = {
                        pdfTextConvertViewModel.saveExtractedTxt(onSavedToDocuments = onExportCompletedRefresh)
                    },
                    onRunOcrInstead = {
                        val req = pdfTextConvertViewModel.buildOcrLaunchRequestForCurrentPdf()
                        if (req != null) {
                            ocrViewModel.startOcrFromPdf(req)
                            navigateSingle(ROUTE_OCR)
                        } else {
                            showPlainSnackbar(R.string.ocr_error_unreadable)
                        }
                    },
                    onCancelExtract = pdfTextConvertViewModel::cancelExtractJob,
                    onOpenSavedInViewer = {
                        val file = pdfToTxtState.savedResult?.primaryFile
                        pdfTextConvertViewModel.dismissPdfToTxtSavedResult()
                        if (file != null && file.exists()) {
                            ocrViewModel.openPlainTxtFile(file)
                            navigateSingle(ROUTE_OCR)
                        }
                    },
                    onMailSaved = {
                        mailFile(pdfToTxtState.savedResult?.primaryFile, "text/plain")
                    },
                    onShareSaved = {
                        val file = pdfToTxtState.savedResult?.primaryFile
                        if (file != null && file.exists()) {
                            shareFiles(
                                files = listOf(file),
                                mimeType = "text/plain",
                                chooserTitleRes = R.string.ocr_share_chooser_title,
                            )
                        } else {
                            showPlainSnackbar(R.string.viewer_share_failed)
                        }
                    },
                    onRenameSaved = { file, newBase, cb ->
                        renameManagedFile(
                            file = file,
                            newBase = newBase,
                            onRenamed = pdfTextConvertViewModel::updatePdfToTxtSavedFile,
                            onResult = cb,
                        )
                    },
                    onDismissSavedResult = pdfTextConvertViewModel::dismissPdfToTxtSavedResult,
                )
            }

            composable(ROUTE_TEXT_TO_PDF) {
                TextToPdfScreen(
                    uiState = textToPdfState,
                    myDocuments = uiState.myDocuments,
                    onBack = { navController.popBackStack() },
                    onOpenTxtFromDevice = {
                        textToPdfPickTxtLauncher.launch(arrayOf("text/plain", "text/*"))
                    },
                    onPickLocalTxtFile = pdfTextConvertViewModel::importTxtFromLocalFile,
                    onTextChange = pdfTextConvertViewModel::updateTextContent,
                    onClearText = pdfTextConvertViewModel::clearTextContent,
                    onFontSizeChange = pdfTextConvertViewModel::setFontSize,
                    onPageSizeChange = pdfTextConvertViewModel::setPageSize,
                    onOutputFileNameChange = pdfTextConvertViewModel::updateTextToPdfFileName,
                    onCreatePdfClick = {
                        pdfTextConvertViewModel.executeTextToPdf(
                            buildPageCountNote = { pages ->
                                localizedContext.getString(
                                    R.string.text_to_pdf_pages_created_note,
                                    pages,
                                )
                            },
                            onSavedToDocuments = onExportCompletedRefresh,
                        )
                    },
                    onCancelGenerate = pdfTextConvertViewModel::cancelTextToPdfJob,
                    onOpenSavedInViewer = {
                        val saved = textToPdfState.savedResult
                        pdfTextConvertViewModel.dismissTextToPdfSavedResult()
                        if (saved != null) {
                            pdfViewerViewModel.openDocument(saved.viewerUri)
                            navigateSingle(ROUTE_PDF_VIEWER)
                        }
                    },
                    onMailSaved = {
                        mailFile(textToPdfState.savedResult?.primaryFile, "application/pdf")
                    },
                    onShareSaved = {
                        val file = textToPdfState.savedResult?.primaryFile
                        if (file != null && file.exists()) {
                            sharePdfFile(file)
                        } else {
                            showPlainSnackbar(R.string.viewer_share_failed)
                        }
                    },
                    onRenameSaved = { file, newBase, cb ->
                        renameManagedFile(
                            file = file,
                            newBase = newBase,
                            onRenamed = pdfTextConvertViewModel::updateTextToPdfSavedFile,
                            onResult = cb,
                        )
                    },
                    onDismissSavedResult = pdfTextConvertViewModel::dismissTextToPdfSavedResult,
                )
            }

            composable(ROUTE_IMAGE_VIEWER) {
                ImageViewerScreen(
                    files = imageViewerFiles,
                    onBack = { navController.popBackStack() },
                    onShare = { file ->
                        val mime = if (file.name.lowercase(Locale.US).endsWith(".png")) {
                            "image/png"
                        } else {
                            "image/jpeg"
                        }
                        shareFiles(listOf(file), mime)
                    },
                    onMail = { file ->
                        val mime = if (file.name.lowercase(Locale.US).endsWith(".png")) {
                            "image/png"
                        } else {
                            "image/jpeg"
                        }
                        mailFile(file, mime)
                    },
                    onExtractTextOcr = { file ->
                        ocrViewModel.openMyDocumentOcr(file, isPdf = false)
                        navigateSingle(ROUTE_OCR)
                    },
                )
            }

            composable(ROUTE_SETTINGS) {
                SettingsScreen(
                    preferences = uiState.preferences,
                    storageUsage = uiState.storageUsage,
                    onBack = { navController.popBackStack() },
                    onOpenFavourites = { navigateSingle(ROUTE_FAVOURITES) },
                    onOpenLockedPdf = { navigateSingle(ROUTE_LOCKED_PDF) },
                    onLanguageChange = onLanguageChange,
                    onThemeModeChange = onThemeModeChange,
                    onDarkThemeChange = onDarkThemeChange,
                    onCloudAiConsentChange = { granted ->
                        onCloudAiConsentChange(granted)
                        if (!granted) {
                            showPlainSnackbar(R.string.settings_ai_consent_withdrawn_snackbar)
                        }
                    },
                    onClearAiChatHistoryClick = {
                        stage6AiViewModel.clearAllChatHistory { clearedCount ->
                            onRefreshStorageUsage()
                            showPlainSnackbar(
                                if (clearedCount > 0) {
                                    R.string.settings_ai_chat_cleared_snackbar
                                } else {
                                    R.string.settings_ai_chat_empty_snackbar
                                },
                            )
                        }
                    },
                    onClearAllAiDataClick = {
                        stage6AiViewModel.clearAllSavedAiData { clearedAny ->
                            onRefreshStorageUsage()
                            showPlainSnackbar(
                                if (clearedAny) {
                                    R.string.settings_all_ai_data_cleared_snackbar
                                } else {
                                    R.string.settings_all_ai_data_empty_snackbar
                                },
                            )
                        }
                    },
                    onClearCacheClick = {
                        onClearCache { hadCache ->
                            showPlainSnackbar(
                                if (hadCache) {
                                    R.string.settings_cache_cleared
                                } else {
                                    R.string.settings_cache_empty
                                },
                            )
                        }
                    },
                    onClearTrashClick = {
                        onEmptyTrash { count ->
                            showPlainSnackbar(
                                if (count > 0) {
                                    R.string.files_trash_emptied_snackbar
                                } else {
                                    R.string.files_trash_already_empty_snackbar
                                },
                            )
                        }
                    },
                    onSendFeedbackClick = ::launchFeedbackEmail,
                    onPrivacyClick = { showPrivacyDialog = true },
                    showAdPrivacyOptions = isAdPrivacyOptionsRequired,
                    onOpenAdPrivacyOptions = {
                        hostActivity?.let { AdMobManager.showPrivacyOptionsForm(it) }
                    },
                    crashLogCount = crashLogCount,
                    onViewCrashLogsClick = {
                        coroutineScope.launch {
                            val logs = withContext(Dispatchers.IO) {
                                LocalCrashLogger.loadCrashLogs(localizedContext)
                            }
                            storedCrashLogs = logs
                            crashLogCount = logs.size
                            showCrashLogsDialog = true
                        }
                    },
                    onClearCrashLogsClick = {
                        coroutineScope.launch {
                            val removed = withContext(Dispatchers.IO) {
                                LocalCrashLogger.clearAllCrashLogs(localizedContext)
                            }
                            storedCrashLogs = emptyList()
                            crashLogCount = 0
                            pendingCrashLog = null
                            showPlainSnackbar(
                                if (removed > 0) {
                                    R.string.settings_crash_logs_cleared_snackbar
                                } else {
                                    R.string.settings_crash_logs_empty_snackbar
                                },
                            )
                        }
                    },
                )
            }

            composable(ROUTE_PDF_VIEWER) {
                PdfViewerScreen(
                    uiState = viewerUiState,
                    onBack = { navController.popBackStack() },
                    onOpenPickerClick = ::launchPdfPicker,
                    onSubmitPassword = pdfViewerViewModel::submitPassword,
                    onCancelPassword = pdfViewerViewModel::cancelPasswordPrompt,
                    onToggleViewMode = pdfViewerViewModel::toggleViewMode,
                    onToggleFitMode = pdfViewerViewModel::toggleFitMode,
                    onCurrentPageChanged = pdfViewerViewModel::onCurrentPageChanged,
                    onJumpToPage = pdfViewerViewModel::jumpToPage,
                    onZoomScaleChange = pdfViewerViewModel::updateZoomScale,
                    onSetThumbnailsOpen = pdfViewerViewModel::setThumbnailsOpen,
                    onSetGoToPageOpen = pdfViewerViewModel::setGoToPageOpen,
                    onSetSearchVisible = pdfViewerViewModel::setSearchBarVisible,
                    onSearchQueryChange = pdfViewerViewModel::updateSearchQuery,
                    onRunSearch = pdfViewerViewModel::runSearch,
                    onNavigateSearchMatch = pdfViewerViewModel::navigateSearchMatch,
                    onShareClick = {
                        val file = pdfViewerViewModel.getShareableFile()
                        if (file != null) {
                            sharePdfFile(file)
                        } else {
                            showPlainSnackbar(R.string.viewer_share_failed)
                        }
                    },
                    onPrintClick = {
                        val loaded = viewerUiState.documentState as? PdfDocumentState.Loaded
                        val file = pdfViewerViewModel.getPrintableFile()
                        if (loaded != null && file != null) {
                            val started = onPrintPdf(
                                file,
                                loaded.metadata.displayName,
                                loaded.metadata.pageCount,
                            )
                            showPlainSnackbar(
                                if (started) R.string.viewer_print_started else R.string.viewer_print_failed,
                            )
                        } else {
                            showPlainSnackbar(R.string.viewer_print_failed)
                        }
                    },
                    onSaveCopyClick = {
                        saveCopyLauncher.launch(pdfViewerViewModel.suggestedCopyFileName())
                    },
                    onExtractTextOcr = {
                        val req = pdfViewerViewModel.buildOcrLaunchRequest()
                        if (req != null) {
                            ocrViewModel.startOcrFromPdf(req)
                            navigateSingle(ROUTE_OCR)
                        } else {
                            showPlainSnackbar(R.string.ocr_error_unreadable)
                        }
                    },
                    onEditPdfClick = {
                        val editable = pdfViewerViewModel.getEditableSessionInfo()
                        if (editable != null) {
                            val (file, name, pageIdx) = editable
                            openEditPdfForFile(file, displayNameOverride = name, initialPage = pageIdx)
                        } else {
                            showPlainSnackbar(R.string.convert_error_read_failed)
                        }
                    },
                    onChatWithPdfClick = {
                        val editable = pdfViewerViewModel.getEditableSessionInfo()
                        if (editable != null) {
                            val (file, name, _) = editable
                            openAiChat(preselectedFile = file, displayNameOverride = name)
                        } else {
                            showPlainSnackbar(R.string.convert_error_read_failed)
                        }
                    },
                    onAiSummaryClick = {
                        val editable = pdfViewerViewModel.getEditableSessionInfo()
                        if (editable != null) {
                            val (file, name, _) = editable
                            openAiSummary(preselectedFile = file, displayNameOverride = name)
                        } else {
                            showPlainSnackbar(R.string.convert_error_read_failed)
                        }
                    },
                    renderPage = pdfViewerViewModel::renderPage,
                    renderThumbnail = pdfViewerViewModel::renderThumbnail,
                )
            }

            composable(ROUTE_GALLERY_TO_PDF) {
                GalleryToPdfScreen(
                    uiState = galleryUiState,
                    onBack = { navController.popBackStack() },
                    onPickPhotosClick = ::launchPhotoPicker,
                    onMoveImage = galleryPdfViewModel::moveImage,
                    onRotateLeft = galleryPdfViewModel::rotateImageLeft,
                    onRotateRight = galleryPdfViewModel::rotateImageRight,
                    onOpenCrop = galleryPdfViewModel::openCropDialog,
                    onApplyCrop = galleryPdfViewModel::applyCrop,
                    onCloseCrop = galleryPdfViewModel::closeCropDialog,
                    onRemoveImage = galleryPdfViewModel::removeImage,
                    onPageSizeChange = galleryPdfViewModel::updatePageSize,
                    onOrientationChange = galleryPdfViewModel::updateOrientation,
                    onMarginChange = galleryPdfViewModel::updateMargin,
                    onQualityChange = galleryPdfViewModel::updateQuality,
                    onPreviewClick = galleryPdfViewModel::buildAndOpenPreview,
                    onSaveClick = galleryPdfViewModel::buildAndOpenSaveOptions,
                    onCancelBuild = galleryPdfViewModel::cancelActiveBuild,
                    onClosePreview = galleryPdfViewModel::closePreview,
                    onOpenSaveFromPreview = galleryPdfViewModel::openSaveSheetFromPreview,
                    onCloseSaveSheet = galleryPdfViewModel::closeSaveSheet,
                    onFileNameChange = galleryPdfViewModel::updateSuggestedFileName,
                    onSaveToDeviceSaf = {
                        saveGalleryPdfLauncher.launch(galleryPdfViewModel.suggestedSafFileName())
                    },
                    onSaveToMyDocuments = {
                        galleryPdfViewModel.saveToMyDocuments { onExportCompletedRefresh() }
                    },
                    onMailPdf = {
                        mailFile(galleryUiState.savedResult?.shareFile, "application/pdf")
                    },
                    onSharePdf = {
                        val saved = galleryUiState.savedResult
                        if (saved != null && saved.shareFile.exists()) {
                            sharePdfFile(saved.shareFile)
                        } else {
                            galleryPdfViewModel.shareCurrentArtifact()
                        }
                    },
                    onRenameSavedPdf = { newBase ->
                        val file = galleryUiState.savedResult?.shareFile
                        if (file != null && file.exists()) {
                            onRenameDocument(file, newBase) { ok, renamed ->
                                if (ok && renamed != null) {
                                    showMessageSnackbar(
                                        localizedContext.getString(R.string.snackbar_file_renamed, renamed.name),
                                    )
                                } else {
                                    showPlainSnackbar(R.string.snackbar_file_rename_failed)
                                }
                            }
                        }
                    },
                    onOpenSavedInViewer = {
                        val saved = galleryUiState.savedResult
                        galleryPdfViewModel.dismissSavedResult()
                        if (saved != null) {
                            pdfViewerViewModel.openDocument(saved.viewerUri)
                            navigateSingle(ROUTE_PDF_VIEWER)
                        }
                    },
                    onDismissSavedResult = galleryPdfViewModel::dismissSavedResult,
                    renderItemThumbnail = { item -> galleryPdfViewModel.renderItemThumbnail(item) },
                    renderCropBitmap = galleryPdfViewModel::renderCropPreviewBitmap,
                    renderPdfPreviewPage = galleryPdfViewModel::renderPdfPreviewPage,
                )
            }

            composable(ROUTE_SCAN_TO_PDF) {
                ScanToPdfScreen(
                    uiState = scanUiState,
                    onBack = { navController.popBackStack() },
                    onSyncPermission = scanToPdfViewModel::syncCameraPermission,
                    onPermissionResult = scanToPdfViewModel::markPermissionRequested,
                    onModeSelect = scanToPdfViewModel::setScanMode,
                    onToggleTorch = scanToPdfViewModel::toggleTorch,
                    onLiveDetectionUpdated = scanToPdfViewModel::onLiveDetectionUpdated,
                    onAutoScannerUnavailable = scanToPdfViewModel::onAutoScannerUnavailable,
                    onCameraUnavailable = scanToPdfViewModel::onCameraUnavailable,
                    onRetryCamera = scanToPdfViewModel::retryCamera,
                    onPrepareCaptureFile = scanToPdfViewModel::prepareCaptureOutputFile,
                    onCaptureStarted = scanToPdfViewModel::onCaptureStarted,
                    onPhotoCaptured = scanToPdfViewModel::onPhotoCaptured,
                    onCaptureFailed = scanToPdfViewModel::onCaptureFailed,
                    onBackToBatchFromCamera = scanToPdfViewModel::returnToBatchReviewFromCamera,
                    onRotatePendingLeft = scanToPdfViewModel::rotatePendingLeft,
                    onRotatePendingRight = scanToPdfViewModel::rotatePendingRight,
                    onPendingFilterChange = scanToPdfViewModel::setPendingFilter,
                    onOpenCropPending = scanToPdfViewModel::openCropForPending,
                    onRetakePending = scanToPdfViewModel::retakePendingCapture,
                    onCancelPendingToBatch = scanToPdfViewModel::cancelPendingAndReturnToBatchIfPossible,
                    onAcceptPending = scanToPdfViewModel::acceptPendingCapture,
                    onAddMorePages = scanToPdfViewModel::startAddMorePages,
                    onMovePage = scanToPdfViewModel::movePage,
                    onRotatePageLeft = scanToPdfViewModel::rotatePageLeft,
                    onRotatePageRight = scanToPdfViewModel::rotatePageRight,
                    onPageFilterChange = scanToPdfViewModel::setPageFilter,
                    onApplyFilterToAll = scanToPdfViewModel::applyFilterToAllPages,
                    onOpenCropPage = scanToPdfViewModel::openCropForPage,
                    onRetakePage = scanToPdfViewModel::startRetakePage,
                    onDeletePage = scanToPdfViewModel::deletePage,
                    onApplyCropQuad = scanToPdfViewModel::applyCropQuad,
                    onCloseCropDialog = scanToPdfViewModel::closeCropDialog,
                    onAutoDetectQuad = scanToPdfViewModel::detectQuadForPage,
                    onPreviewPdfClick = scanToPdfViewModel::buildAndOpenPdfPreview,
                    onSaveClick = { scanToPdfViewModel.openSaveSheet(fromPreview = false) },
                    onCancelProcessing = scanToPdfViewModel::cancelActiveProcessing,
                    onClosePdfPreview = scanToPdfViewModel::closePdfPreview,
                    onOpenSaveFromPreview = { scanToPdfViewModel.openSaveSheet(fromPreview = true) },
                    onCloseSaveSheet = scanToPdfViewModel::closeSaveSheet,
                    onSelectSaveFormat = scanToPdfViewModel::setSaveFormat,
                    onFileNameChange = scanToPdfViewModel::updateSuggestedFileName,
                    onSaveToMyDocuments = {
                        scanToPdfViewModel.saveToMyDocuments { onExportCompletedRefresh() }
                    },
                    onSaveToDeviceSaf = {
                        if (scanUiState.saveFormat == ScanSaveFormat.PDF) {
                            saveScanPdfLauncher.launch(scanToPdfViewModel.suggestedPdfSafFileName())
                        } else {
                            saveScanJpegLauncher.launch(scanToPdfViewModel.suggestedJpegSafFileName())
                        }
                    },
                    onShareCurrent = {
                        val formatOverride = if (scanUiState.isPdfPreviewOpen && !scanUiState.isSaveSheetOpen) {
                            ScanSaveFormat.PDF
                        } else {
                            null
                        }
                        scanToPdfViewModel.shareCurrentScan(formatOverride)
                    },
                    onOpenSavedInViewer = {
                        val saved = scanUiState.savedResult
                        scanToPdfViewModel.dismissSavedResult()
                        if (saved?.viewerUri != null) {
                            pdfViewerViewModel.openDocument(saved.viewerUri)
                            navigateSingle(ROUTE_PDF_VIEWER)
                        }
                    },
                    onExtractTextFromBatch = {
                        val pages = scanUiState.pages
                        if (pages.isNotEmpty()) {
                            ocrViewModel.startOcrFromScannedPages(
                                pages = pages,
                                documentName = scanUiState.suggestedFileName,
                            )
                            navigateSingle(ROUTE_OCR)
                        }
                    },
                    onExtractTextFromSaved = {
                        val saved = scanUiState.savedResult
                        val pages = scanUiState.pages
                        scanToPdfViewModel.dismissSavedResult()
                        val docsDir = SafeFileShareHelper.getDocumentsDir(localizedContext)
                        val linkedDoc = saved?.shareFiles?.firstOrNull {
                            it.parentFile?.absolutePath == docsDir.absolutePath
                        }
                        if (pages.isNotEmpty()) {
                            ocrViewModel.startOcrFromScannedPages(
                                pages = pages,
                                documentName = saved?.displayName ?: scanUiState.suggestedFileName,
                                linkedMyDocFile = linkedDoc,
                            )
                            navigateSingle(ROUTE_OCR)
                        } else if (linkedDoc != null) {
                            ocrViewModel.openMyDocumentOcr(
                                file = linkedDoc,
                                isPdf = saved.format == ScanSaveFormat.PDF,
                            )
                            navigateSingle(ROUTE_OCR)
                        }
                    },
                    onMailSaved = {
                        val saved = scanUiState.savedResult
                        val mime = if (saved?.format == ScanSaveFormat.PDF) "application/pdf" else "image/jpeg"
                        mailFile(saved?.shareFiles?.firstOrNull(), mime)
                    },
                    onShareSaved = {
                        val saved = scanUiState.savedResult
                        if (saved != null && saved.shareFiles.isNotEmpty()) {
                            val mime = if (saved.format == ScanSaveFormat.PDF) {
                                "application/pdf"
                            } else {
                                "image/jpeg"
                            }
                            shareFiles(saved.shareFiles, mime)
                        } else {
                            scanToPdfViewModel.shareCurrentScan()
                        }
                    },
                    onRenameSaved = { newBase ->
                        val file = scanUiState.savedResult?.shareFiles?.firstOrNull()
                        if (file != null && file.exists()) {
                            onRenameDocument(file, newBase) { ok, renamed ->
                                if (ok && renamed != null) {
                                    showMessageSnackbar(
                                        localizedContext.getString(R.string.snackbar_file_renamed, renamed.name),
                                    )
                                } else {
                                    showPlainSnackbar(R.string.snackbar_file_rename_failed)
                                }
                            }
                        }
                    },
                    onDismissSavedResult = scanToPdfViewModel::dismissSavedResult,
                    renderProcessedBitmap = scanToPdfViewModel::renderProcessedBitmap,
                    renderUncroppedBitmap = scanToPdfViewModel::renderUncroppedBitmap,
                    renderPdfPreviewPage = scanToPdfViewModel::renderPdfPreviewPage,
                )
            }

            composable(ROUTE_OCR) {
                val pageWord = stringResource(R.string.ocr_page_header_word)
                OcrScreen(
                    uiState = ocrUiState,
                    onBack = { navController.popBackStack() },
                    onPickGalleryImages = ::launchOcrPhotoPicker,
                    onSelectLanguage = ocrViewModel::selectLanguage,
                    onSelectTranslationMode = ocrViewModel::selectTranslationMode,
                    onRetryTranslation = ocrViewModel::retryTranslation,
                    onCancelTranslation = ocrViewModel::cancelTranslation,
                    onRerunOcr = { ocrViewModel.rerunActiveSource() },
                    onCancelOcr = ocrViewModel::cancelActiveOcr,
                    onUpdatePageText = ocrViewModel::updatePageText,
                    onCopyPage = ocrViewModel::copyPageText,
                    onSharePage = ocrViewModel::sharePageText,
                    onCopyAll = { ocrViewModel.copyAllText(pageWord) },
                    onShareAll = { ocrViewModel.shareAllText(pageWord) },
                    onOpenSaveSheet = ocrViewModel::openSaveSheet,
                    onCloseSaveSheet = ocrViewModel::closeSaveSheet,
                    onFileNameChange = ocrViewModel::updateSuggestedTxtFileName,
                    onSaveWithDocument = {
                        ocrViewModel.saveOcrWithDocument(onDocumentsUpdated = onExportCompletedRefresh)
                    },
                    onSaveTxtToMyDocuments = {
                        ocrViewModel.saveAsTxtToMyDocuments(
                            pageHeaderPrefix = pageWord,
                            onDocumentsUpdated = onExportCompletedRefresh,
                        )
                    },
                    onSaveTxtToDeviceSaf = {
                        saveOcrTxtLauncher.launch(ocrViewModel.suggestedSafTxtFileName())
                    },
                    onShareTxtFile = {
                        ocrViewModel.shareAsTxtFile(pageWord)
                    },
                )
            }

            // Stage 3c: Additional PDF Tools & Basic Office Conversions
            composable(ROUTE_WATERMARK_PDF) {
                WatermarkPdfScreen(
                    uiState = watermarkState,
                    myDocuments = uiState.myDocuments,
                    onBack = { navController.popBackStack() },
                    onPickFromDevice = { watermarkPickPdfLauncher.launch(arrayOf("application/pdf")) },
                    onPickLocalFile = pdfDecorateViewModel::setWatermarkSourceLocal,
                    onPickWatermarkImage = {
                        watermarkPickImageLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    onUpdateConfig = pdfDecorateViewModel::updateWatermarkConfig,
                    onTogglePage = pdfDecorateViewModel::toggleWatermarkPage,
                    onSelectAllPages = pdfDecorateViewModel::selectAllWatermarkPages,
                    onClearPages = pdfDecorateViewModel::clearWatermarkPages,
                    onOutputFileNameChange = pdfDecorateViewModel::updateWatermarkFileName,
                    onApplyClick = {
                        pdfDecorateViewModel.executeWatermark(
                            buildSubtitleNote = { count ->
                                localizedContext.getString(R.string.watermark_success_note, count)
                            },
                            onSavedToDocuments = onExportCompletedRefresh,
                        )
                    },
                    onCancelJob = pdfDecorateViewModel::cancelActiveJob,
                    onOpenSaved = {
                        val saved = watermarkState.savedResult
                        pdfDecorateViewModel.dismissWatermarkSaved()
                        if (saved != null) {
                            pdfViewerViewModel.openDocument(saved.viewerUri)
                            navigateSingle(ROUTE_PDF_VIEWER)
                        }
                    },
                    onMailSaved = {
                        val saved = watermarkState.savedResult
                        mailFile(saved?.primaryFile, "application/pdf")
                    },
                    onShareSaved = {
                        val saved = watermarkState.savedResult
                        if (saved != null) shareFiles(saved.shareFiles, saved.mimeType, R.string.viewer_share_chooser_title)
                    },
                    onRenameSaved = { file, newBase, cb ->
                        renameManagedFile(file, newBase, pdfDecorateViewModel::updateWatermarkSavedFile, cb)
                    },
                    onDismissSaved = pdfDecorateViewModel::dismissWatermarkSaved,
                    renderThumbnail = pdfDecorateViewModel::renderWatermarkPageThumbnail,
                )
            }

            composable(ROUTE_PAGE_NUMBERS) {
                val pageWord = stringResource(R.string.office_slide_prefix)
                val ofWord = stringResource(R.string.page_numbers_of_word)
                PageNumbersScreen(
                    uiState = pageNumbersState,
                    myDocuments = uiState.myDocuments,
                    onBack = { navController.popBackStack() },
                    onPickFromDevice = { pageNumbersPickPdfLauncher.launch(arrayOf("application/pdf")) },
                    onPickLocalFile = pdfDecorateViewModel::setPageNumbersSourceLocal,
                    onUpdateConfig = pdfDecorateViewModel::updatePageNumberConfig,
                    onOutputFileNameChange = pdfDecorateViewModel::updatePageNumbersFileName,
                    onApplyClick = {
                        pdfDecorateViewModel.executePageNumbers(
                            pageWord = pageWord,
                            ofWord = ofWord,
                            buildSubtitleNote = { count ->
                                localizedContext.getString(R.string.page_numbers_success_note, count)
                            },
                            onSavedToDocuments = onExportCompletedRefresh,
                        )
                    },
                    onCancelJob = pdfDecorateViewModel::cancelActiveJob,
                    onOpenSaved = {
                        val saved = pageNumbersState.savedResult
                        pdfDecorateViewModel.dismissPageNumbersSaved()
                        if (saved != null) {
                            pdfViewerViewModel.openDocument(saved.viewerUri)
                            navigateSingle(ROUTE_PDF_VIEWER)
                        }
                    },
                    onMailSaved = {
                        mailFile(pageNumbersState.savedResult?.primaryFile, "application/pdf")
                    },
                    onShareSaved = {
                        val saved = pageNumbersState.savedResult
                        if (saved != null) shareFiles(saved.shareFiles, saved.mimeType, R.string.viewer_share_chooser_title)
                    },
                    onRenameSaved = { file, newBase, cb ->
                        renameManagedFile(file, newBase, pdfDecorateViewModel::updatePageNumbersSavedFile, cb)
                    },
                    onDismissSaved = pdfDecorateViewModel::dismissPageNumbersSaved,
                )
            }

            composable(ROUTE_HEADER_FOOTER) {
                HeaderFooterScreen(
                    uiState = headerFooterState,
                    myDocuments = uiState.myDocuments,
                    onBack = { navController.popBackStack() },
                    onPickFromDevice = { headerFooterPickPdfLauncher.launch(arrayOf("application/pdf")) },
                    onPickLocalFile = pdfDecorateViewModel::setHeaderFooterSourceLocal,
                    onUpdateConfig = pdfDecorateViewModel::updateHeaderFooterConfig,
                    onOutputFileNameChange = pdfDecorateViewModel::updateHeaderFooterFileName,
                    onApplyClick = {
                        pdfDecorateViewModel.executeHeaderFooter(
                            buildSubtitleNote = { count ->
                                localizedContext.getString(R.string.header_footer_success_note, count)
                            },
                            onSavedToDocuments = onExportCompletedRefresh,
                        )
                    },
                    onCancelJob = pdfDecorateViewModel::cancelActiveJob,
                    onOpenSaved = {
                        val saved = headerFooterState.savedResult
                        pdfDecorateViewModel.dismissHeaderFooterSaved()
                        if (saved != null) {
                            pdfViewerViewModel.openDocument(saved.viewerUri)
                            navigateSingle(ROUTE_PDF_VIEWER)
                        }
                    },
                    onMailSaved = {
                        mailFile(headerFooterState.savedResult?.primaryFile, "application/pdf")
                    },
                    onShareSaved = {
                        val saved = headerFooterState.savedResult
                        if (saved != null) shareFiles(saved.shareFiles, saved.mimeType, R.string.viewer_share_chooser_title)
                    },
                    onRenameSaved = { file, newBase, cb ->
                        renameManagedFile(file, newBase, pdfDecorateViewModel::updateHeaderFooterSavedFile, cb)
                    },
                    onDismissSaved = pdfDecorateViewModel::dismissHeaderFooterSaved,
                )
            }

            composable(ROUTE_EXTRACT_IMAGES) {
                ExtractImagesScreen(
                    uiState = extractImagesState,
                    myDocuments = uiState.myDocuments,
                    onBack = { navController.popBackStack() },
                    onPickFromDevice = { extractImagesPickPdfLauncher.launch(arrayOf("application/pdf")) },
                    onPickLocalFile = pdfExtraToolsViewModel::setExtractImagesSourceLocal,
                    onOutputBaseNameChange = pdfExtraToolsViewModel::updateExtractImagesBaseName,
                    onExtractClick = {
                        pdfExtraToolsViewModel.executeExtractImages(
                            buildSubtitleNote = { count ->
                                localizedContext.getString(R.string.extract_images_success_note, count)
                            },
                            onSavedToDocuments = onExportCompletedRefresh,
                        )
                    },
                    onCancelJob = pdfExtraToolsViewModel::cancelActiveJob,
                    onOpenSaved = {
                        val saved = extractImagesState.savedResult
                        pdfExtraToolsViewModel.dismissExtractImagesSaved()
                        if (saved != null) openImageViewer(saved.shareFiles)
                    },
                    onMailSaved = {
                        val saved = extractImagesState.savedResult
                        if (saved != null) mailFiles(saved.shareFiles, saved.mimeType)
                    },
                    onShareSaved = {
                        val saved = extractImagesState.savedResult
                        if (saved != null) shareFiles(saved.shareFiles, saved.mimeType)
                    },
                    onRenameSaved = { file, newBase, cb ->
                        renameManagedFile(file, newBase, pdfExtraToolsViewModel::updateExtractImagesSavedFile, cb)
                    },
                    onDismissSaved = pdfExtraToolsViewModel::dismissExtractImagesSaved,
                )
            }

            composable(ROUTE_LONG_IMAGE) {
                LongImageScreen(
                    uiState = longImageState,
                    myDocuments = uiState.myDocuments,
                    onBack = { navController.popBackStack() },
                    onPickFromDevice = { longImagePickPdfLauncher.launch(arrayOf("application/pdf")) },
                    onPickLocalFile = pdfExtraToolsViewModel::setLongImageSourceLocal,
                    onRangeChange = pdfExtraToolsViewModel::setLongImageRange,
                    onFormatChange = pdfExtraToolsViewModel::setLongImageFormat,
                    onOutputFileNameChange = pdfExtraToolsViewModel::updateLongImageFileName,
                    onCreateClick = {
                        pdfExtraToolsViewModel.executeLongImage(
                            buildSubtitleNote = { pages ->
                                localizedContext.getString(R.string.long_image_success_note, pages)
                            },
                            onSavedToDocuments = onExportCompletedRefresh,
                        )
                    },
                    onCancelJob = pdfExtraToolsViewModel::cancelActiveJob,
                    onOpenSaved = {
                        val saved = longImageState.savedResult
                        pdfExtraToolsViewModel.dismissLongImageSaved()
                        if (saved != null) openImageViewer(saved.shareFiles)
                    },
                    onMailSaved = {
                        val saved = longImageState.savedResult
                        mailFile(saved?.primaryFile, saved?.mimeType ?: "image/jpeg")
                    },
                    onShareSaved = {
                        val saved = longImageState.savedResult
                        if (saved != null) shareFiles(saved.shareFiles, saved.mimeType)
                    },
                    onRenameSaved = { file, newBase, cb ->
                        renameManagedFile(file, newBase, pdfExtraToolsViewModel::updateLongImageSavedFile, cb)
                    },
                    onDismissSaved = pdfExtraToolsViewModel::dismissLongImageSaved,
                )
            }

            composable(ROUTE_PRINT_PDF) {
                PrintPdfToolScreen(
                    uiState = printPdfState,
                    myDocuments = uiState.myDocuments,
                    onBack = { navController.popBackStack() },
                    onPickFromDevice = { printToolPickPdfLauncher.launch(arrayOf("application/pdf")) },
                    onPickLocalFile = pdfExtraToolsViewModel::setPrintSourceLocal,
                    onPrintNow = { file, name, pageCount ->
                        val ok = onPrintPdf(file, name, pageCount)
                        if (!ok) {
                            showPlainSnackbar(R.string.viewer_print_failed)
                        }
                    },
                )
            }

            composable(
                route = ROUTE_PDF_TO_OFFICE,
                arguments = listOf(navArgument(ARG_OFFICE_TARGET) { type = NavType.StringType }),
            ) { entry ->
                val target = OfficeConversionTarget.fromName(entry.arguments?.getString(ARG_OFFICE_TARGET))
                LaunchedEffect(target) {
                    if (officeState.target != target) {
                        pdfExtraToolsViewModel.startFreshOfficeConvert(target, null)
                    }
                }
                val pagePrefix = stringResource(R.string.office_slide_prefix)
                PdfToOfficeScreen(
                    uiState = officeState,
                    myDocuments = uiState.myDocuments,
                    onBack = { navController.popBackStack() },
                    onPickFromDevice = { officePickPdfLauncher.launch(arrayOf("application/pdf")) },
                    onPickLocalFile = pdfExtraToolsViewModel::setOfficeSourceLocal,
                    onUseOcrChange = pdfExtraToolsViewModel::setUseOcrIfScanned,
                    onOcrLanguageChange = pdfExtraToolsViewModel::setOcrLanguage,
                    onOutputFileNameChange = pdfExtraToolsViewModel::updateOfficeFileName,
                    onConvertClick = {
                        pdfExtraToolsViewModel.executeOfficeConvert(
                            pageLabelPrefix = pagePrefix,
                            buildSubtitleNote = { pages, usedOcr ->
                                localizedContext.getString(
                                    if (usedOcr) R.string.office_success_note_ocr else R.string.office_success_note_text_layer,
                                    pages,
                                )
                            },
                            onSavedToDocuments = onExportCompletedRefresh,
                        )
                    },
                    onCancelJob = pdfExtraToolsViewModel::cancelActiveJob,
                    onOpenSaved = {
                        val saved = officeState.savedResult
                        pdfExtraToolsViewModel.dismissOfficeSaved()
                        if (saved != null) {
                            openOfficeFileExternally(saved.primaryFile, saved.mimeType)
                        }
                    },
                    onMailSaved = {
                        val saved = officeState.savedResult
                        mailFile(saved?.primaryFile, saved?.mimeType ?: target.mimeType)
                    },
                    onShareSaved = {
                        val saved = officeState.savedResult
                        if (saved != null) shareFiles(saved.shareFiles, saved.mimeType)
                    },
                    onRenameSaved = { file, newBase, cb ->
                        renameManagedFile(file, newBase, pdfExtraToolsViewModel::updateOfficeSavedFile, cb)
                    },
                    onDismissSaved = pdfExtraToolsViewModel::dismissOfficeSaved,
                )
            }

            composable(ROUTE_EDIT_PDF) {
                PdfEditorScreen(
                    uiState = editorState,
                    myDocuments = uiState.myDocuments,
                    onBack = { navController.popBackStack() },
                    onPickPdfFromDevice = { editorPickPdfLauncher.launch(arrayOf("application/pdf")) },
                    onPickLocalPdf = { file -> pdfEditorViewModel.openLocalFile(file) },
                    onPickGalleryImage = {
                        editorPickImageLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    onResumeDraft = pdfEditorViewModel::resumeRecoverableDraft,
                    onDiscardRecoverableDraft = pdfEditorViewModel::discardRecoverableDraft,
                    onKeepDraftAndExit = {
                        pdfEditorViewModel.keepDraftAndFlush()
                        showPlainSnackbar(R.string.editor_draft_autosaved_snackbar)
                        navController.popBackStack()
                    },
                    onDiscardActiveDraftAndExit = {
                        pdfEditorViewModel.discardActiveDraftAndClose()
                        navController.popBackStack()
                    },
                    onSelectTab = pdfEditorViewModel::selectTab,
                    onSelectTool = pdfEditorViewModel::selectTool,
                    onGoToPage = pdfEditorViewModel::goToPage,
                    onZoomScaleChange = pdfEditorViewModel::updateZoomScale,
                    onUndo = pdfEditorViewModel::undo,
                    onRedo = pdfEditorViewModel::redo,
                    onSelectObject = pdfEditorViewModel::selectObject,
                    onOpenAddTextDialog = pdfEditorViewModel::openAddTextDialog,
                    onTapEditExistingText = pdfEditorViewModel::handleEditTextTap,
                    onDismissNoTextFound = pdfEditorViewModel::dismissNoTextFoundPrompt,
                    onOfferAddTextFromNoText = pdfEditorViewModel::convertNoTextPromptToAddText,
                    onOpenEditTextDialog = pdfEditorViewModel::openEditExistingTextDialog,
                    onDismissTextDialog = pdfEditorViewModel::dismissTextDialog,
                    onConfirmTextDialog = pdfEditorViewModel::confirmTextDialog,
                    onOpenAddCommentDialog = pdfEditorViewModel::openAddCommentDialog,
                    onOpenViewCommentDialog = pdfEditorViewModel::openViewCommentDialog,
                    onDismissCommentDialog = pdfEditorViewModel::dismissCommentDialog,
                    onConfirmCommentDialog = pdfEditorViewModel::confirmCommentDialog,
                    onSetNotesListOpen = pdfEditorViewModel::setNotesListOpen,
                    onAddShape = pdfEditorViewModel::addShape,
                    onAddMarkup = pdfEditorViewModel::addMarkup,
                    onAddFreehandStroke = pdfEditorViewModel::addFreehandStroke,
                    onStartLiveGesture = pdfEditorViewModel::startLiveGesture,
                    onFinishLiveGesture = pdfEditorViewModel::finishLiveGesture,
                    onEraseAtLive = pdfEditorViewModel::eraseStrokesAtLive,
                    onMoveObjectLive = pdfEditorViewModel::moveObjectLive,
                    onResizeObjectLive = pdfEditorViewModel::resizeObjectLive,
                    onRotateImageLive = pdfEditorViewModel::rotateImageLive,
                    onRotateSelectedImageBy = pdfEditorViewModel::rotateSelectedImageBy,
                    onUpdateStyle = pdfEditorViewModel::updateStyle,
                    onApplyStyleToSelected = pdfEditorViewModel::applyStyleToSelectedObject,
                    onDeleteSelectedObject = pdfEditorViewModel::deleteSelectedObject,
                    onDeleteObjectById = pdfEditorViewModel::deleteObjectById,
                    onOpenPreview = pdfEditorViewModel::openPreview,
                    onClosePreview = pdfEditorViewModel::closePreview,
                    onOutputFileNameChange = pdfEditorViewModel::updateOutputFileName,
                    onSaveAsNewPdf = {
                        pdfEditorViewModel.saveAsNewPdf(onSavedToDocuments = onExportCompletedRefresh)
                    },
                    onCancelExport = pdfEditorViewModel::cancelExport,
                    onOpenSavedInViewer = {
                        val saved = editorState.savedResult
                        pdfEditorViewModel.dismissSavedResult()
                        if (saved != null) {
                            pdfViewerViewModel.openDocument(saved.viewerUri)
                            navigateSingle(ROUTE_PDF_VIEWER)
                        }
                    },
                    onMailSaved = {
                        mailFile(editorState.savedResult?.savedFile, "application/pdf")
                    },
                    onShareSaved = {
                        val file = editorState.savedResult?.savedFile
                        if (file != null && file.exists()) {
                            sharePdfFile(file)
                        } else {
                            showPlainSnackbar(R.string.viewer_share_failed)
                        }
                    },
                    onRenameSaved = { file, newBase, cb ->
                        renameManagedFile(
                            file = file,
                            newBase = newBase,
                            onRenamed = pdfEditorViewModel::updateSavedFileAfterRename,
                            onResult = cb,
                        )
                    },
                    onDismissSavedResult = pdfEditorViewModel::dismissSavedResult,
                    // Stage 4b: Sign tab
                    pickedSignImageUri = editorPickedSignImageUri,
                    onPickSignImage = {
                        editorPickSignImageLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    onClearPickedSignImage = { editorPickedSignImageUri = null },
                    onPickWatermarkImage = {
                        editorPickWatermarkImageLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    onPlaceSavedSignature = pdfEditorViewModel::placeSavedSignature,
                    onPlaceDrawnSignature = pdfEditorViewModel::placeDrawnSignature,
                    onPlaceTypedSignature = pdfEditorViewModel::placeTypedSignature,
                    onPlaceImageSignature = pdfEditorViewModel::placeImageSignature,
                    onAddDateTimeStamp = pdfEditorViewModel::addDateTimeStamp,
                    onAddStamp = pdfEditorViewModel::addStamp,
                    onApplyWatermark = { updated -> pdfEditorViewModel.updateWatermark { updated } },
                    onClearWatermark = pdfEditorViewModel::clearWatermark,
                    loadSavedSignatureBitmap = pdfEditorViewModel::loadSavedSignatureBitmap,
                    previewTypedSignature = pdfEditorViewModel::previewTypedSignature,
                    previewImageSignature = pdfEditorViewModel::previewImageSignature,
                    // Stage 4b: Page tab
                    onRotateCurrentPage = pdfEditorViewModel::rotateCurrentPage,
                    onCropCurrentPage = pdfEditorViewModel::cropCurrentPage,
                    onApplyPageLayoutAndStyle = pdfEditorViewModel::applyPageLayoutAndStyle,
                    onAddBlankPage = { pdfEditorViewModel.addBlankPageAfterCurrent() },
                    onPickGalleryPage = {
                        editorPickGalleryPageLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    onDuplicatePage = pdfEditorViewModel::duplicatePage,
                    onDeletePage = pdfEditorViewModel::deletePage,
                    onReorderPages = pdfEditorViewModel::reorderPages,
                    onExtractPages = { pages, outName ->
                        pdfEditorViewModel.extractSelectedPages(
                            selectedPageIndices = pages,
                            outputBaseName = outName,
                            onSavedToDocuments = onExportCompletedRefresh,
                        )
                    },
                    onApplyPageNumbers = pdfEditorViewModel::applyPageNumbers,
                    onClearPageNumbers = pdfEditorViewModel::clearPageNumbers,
                    onApplyHeaderFooter = pdfEditorViewModel::applyHeaderFooter,
                    onClearHeaderFooter = pdfEditorViewModel::clearHeaderFooter,
                    // Stage 4b: Export tab
                    onUpdateExportOptions = pdfEditorViewModel::updateExportOptions,
                    onExportShare = { pdfEditorViewModel.exportForImmediateShareOrPrint(forPrint = false) },
                    onExportPrint = { pdfEditorViewModel.exportForImmediateShareOrPrint(forPrint = true) },
                    renderPage = pdfEditorViewModel::renderPage,
                    loadObjectImage = pdfEditorViewModel::loadObjectImage,
                )
            }

            composable(ROUTE_CREATE_SIGN) {
                CreateSignScreen(
                    uiState = createSignState,
                    onBack = { navController.popBackStack() },
                    onOpenCreator = createSignViewModel::openCreator,
                    onCloseCreator = createSignViewModel::closeCreator,
                    onSelectTab = createSignViewModel::selectTab,
                    onNameChange = createSignViewModel::updateSignatureName,
                    onInkColorChange = createSignViewModel::updateInkColor,
                    onStrokeWidthChange = createSignViewModel::updateStrokeWidth,
                    onTypedTextChange = createSignViewModel::updateTypedText,
                    onTypedStyleChange = createSignViewModel::updateTypedStyle,
                    onPickImageFromGallery = {
                        createSignPickImageLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    onRemoveBackgroundChange = createSignViewModel::updateRemoveBackground,
                    onThresholdChange = createSignViewModel::updateBackgroundThreshold,
                    onSaveDrawn = { strokes, w, h ->
                        createSignViewModel.saveDrawnSignature(strokes, w, h)
                    },
                    onSaveTyped = { createSignViewModel.saveTypedSignature() },
                    onSaveImage = { createSignViewModel.saveImageSignature() },
                    onDeleteSignature = createSignViewModel::deleteSignature,
                    onRenameSignature = createSignViewModel::renameSignature,
                    loadSignatureBitmap = createSignViewModel::loadSignatureBitmap,
                    previewTypedSignature = createSignViewModel::previewTypedSignature,
                    previewImageSignature = createSignViewModel::previewImageSignature,
                )
            }

            composable(ROUTE_ID_CARD) {
                IdCardScreen(
                    uiState = idCardState,
                    onBack = { navController.popBackStack() },
                    onOpenCamera = idCardViewModel::openCameraFor,
                    onCloseCamera = idCardViewModel::closeCamera,
                    onPickFromGallery = { side ->
                        idCardViewModel.setPendingGallerySide(side)
                        idCardPickImageLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    onSyncCameraPermission = idCardViewModel::syncCameraPermission,
                    onPermissionResult = idCardViewModel::onPermissionResult,
                    onToggleTorch = idCardViewModel::toggleTorch,
                    onCameraUnavailable = idCardViewModel::onCameraUnavailable,
                    onPrepareCaptureFile = idCardViewModel::prepareCaptureFile,
                    onCaptureStarted = idCardViewModel::onCaptureStarted,
                    onPhotoCaptured = idCardViewModel::onPhotoCaptured,
                    onCaptureFailed = idCardViewModel::onCaptureFailed,
                    onOpenCrop = idCardViewModel::openCrop,
                    onCloseCrop = idCardViewModel::closeCrop,
                    onApplyCrop = idCardViewModel::applyCrop,
                    onRotateSide = idCardViewModel::rotateSide,
                    onSetSideFilter = idCardViewModel::setSideFilter,
                    onSwapSides = idCardViewModel::swapSides,
                    onClearSide = idCardViewModel::clearSide,
                    onOutputFileNameChange = idCardViewModel::updateOutputFileName,
                    onSetPreviewOpen = idCardViewModel::setPreviewOpen,
                    onSaveAsA4Pdf = {
                        idCardViewModel.saveAsA4Pdf(onSavedToDocuments = onExportCompletedRefresh)
                    },
                    onCancelExport = idCardViewModel::cancelExport,
                    onOpenSavedInViewer = {
                        val saved = idCardState.savedResult
                        idCardViewModel.dismissSavedResult()
                        if (saved != null) {
                            pdfViewerViewModel.openDocument(saved.viewerUri)
                            navigateSingle(ROUTE_PDF_VIEWER)
                        }
                    },
                    onMailSaved = {
                        mailFile(idCardState.savedResult?.savedFile, "application/pdf")
                    },
                    onShareSaved = {
                        val file = idCardState.savedResult?.savedFile
                        if (file != null && file.exists()) {
                            sharePdfFile(file)
                        } else {
                            showPlainSnackbar(R.string.viewer_share_failed)
                        }
                    },
                    onRenameSaved = { file, newBase, cb ->
                        renameManagedFile(
                            file = file,
                            newBase = newBase,
                            onRenamed = idCardViewModel::updateSavedFileAfterRename,
                            onResult = cb,
                        )
                    },
                    onDismissSavedResult = idCardViewModel::dismissSavedResult,
                    loadUncroppedBitmap = idCardViewModel::loadUncroppedBitmap,
                    loadProcessedSideBitmap = idCardViewModel::loadProcessedSideBitmap,
                    detectQuad = idCardViewModel::detectQuad,
                    renderCombinedA4Preview = idCardViewModel::renderCombinedA4Preview,
                )
            }

            // ==================== STAGE 5a ROUTES ====================

            composable(ROUTE_FORM_FILLER) {
                PdfFormFillerScreen(
                    uiState = formFillerState,
                    myDocuments = uiState.myDocuments,
                    onBack = { navController.popBackStack() },
                    onPickFromDevice = { formFillerPickPdfLauncher.launch(arrayOf("application/pdf")) },
                    onPickLocalFile = stage5aViewModel::setFormSourceLocal,
                    onUpdateTextField = stage5aViewModel::updateFormTextField,
                    onUpdateCheckbox = stage5aViewModel::updateFormCheckbox,
                    onUpdateSelection = stage5aViewModel::updateFormSelection,
                    onFlattenChange = stage5aViewModel::setFormFlattenOnSave,
                    onOutputFileNameChange = stage5aViewModel::updateFormOutputFileName,
                    onOpenInEditorInstead = { file, name ->
                        openEditPdfForFile(file, displayNameOverride = name)
                    },
                    onSaveClick = {
                        stage5aViewModel.saveFilledForm(
                            buildSubtitleNote = { count ->
                                localizedContext.getString(R.string.form_filler_success_note, count)
                            },
                            onSavedToDocuments = onExportCompletedRefresh,
                        )
                    },
                    onCancelJob = stage5aViewModel::cancelActiveJob,
                    onOpenSaved = {
                        val saved = formFillerState.savedResult
                        stage5aViewModel.dismissFormSavedResult()
                        if (saved != null) {
                            pdfViewerViewModel.openDocument(saved.viewerUri)
                            navigateSingle(ROUTE_PDF_VIEWER)
                        }
                    },
                    onMailSaved = {
                        mailFile(formFillerState.savedResult?.savedFile, "application/pdf")
                    },
                    onShareSaved = {
                        val file = formFillerState.savedResult?.savedFile
                        if (file != null && file.exists()) {
                            sharePdfFile(file)
                        } else {
                            showPlainSnackbar(R.string.viewer_share_failed)
                        }
                    },
                    onRenameSaved = { file, newBase, cb ->
                        renameManagedFile(
                            file = file,
                            newBase = newBase,
                            onRenamed = stage5aViewModel::updateFormSavedAfterRename,
                            onResult = cb,
                        )
                    },
                    onDismissSaved = stage5aViewModel::dismissFormSavedResult,
                )
            }

            composable(ROUTE_SECURE_REDACT) {
                SecureRedactionScreen(
                    uiState = redactState,
                    myDocuments = uiState.myDocuments,
                    onBack = { navController.popBackStack() },
                    onPickFromDevice = { redactPickPdfLauncher.launch(arrayOf("application/pdf")) },
                    onPickLocalFile = stage5aViewModel::setRedactSourceLocal,
                    onSetPage = stage5aViewModel::setRedactPage,
                    onAddBox = { pageIdx, rect -> stage5aViewModel.addRedactionBox(pageIdx, rect) },
                    onRemoveBox = stage5aViewModel::removeRedactionBox,
                    onUndoPage = stage5aViewModel::undoLastRedactionOnCurrentPage,
                    onClearPage = stage5aViewModel::clearRedactionsOnCurrentPage,
                    onClearAll = stage5aViewModel::clearAllRedactions,
                    onSearchQueryChange = stage5aViewModel::updateRedactSearchQuery,
                    onSearchClick = stage5aViewModel::searchRedactText,
                    onAddSearchMatch = stage5aViewModel::addSearchMatchToRedactions,
                    onAddAllSearchMatches = stage5aViewModel::addAllSearchMatchesToRedactions,
                    onOutputFileNameChange = stage5aViewModel::updateRedactOutputFileName,
                    onConfirmApplyRedaction = {
                        stage5aViewModel.applyPermanentRedaction(
                            buildSubtitleNote = { pageCount, boxCount ->
                                localizedContext.getString(R.string.redact_success_note, pageCount, boxCount)
                            },
                            onSavedToDocuments = onExportCompletedRefresh,
                        )
                    },
                    onCancelJob = stage5aViewModel::cancelActiveJob,
                    onOpenSaved = {
                        val saved = redactState.savedResult
                        stage5aViewModel.dismissRedactSavedResult()
                        if (saved != null) {
                            pdfViewerViewModel.openDocument(saved.viewerUri)
                            navigateSingle(ROUTE_PDF_VIEWER)
                        }
                    },
                    onMailSaved = {
                        mailFile(redactState.savedResult?.savedFile, "application/pdf")
                    },
                    onShareSaved = {
                        val file = redactState.savedResult?.savedFile
                        if (file != null && file.exists()) {
                            sharePdfFile(file)
                        } else {
                            showPlainSnackbar(R.string.viewer_share_failed)
                        }
                    },
                    onRenameSaved = { file, newBase, cb ->
                        renameManagedFile(
                            file = file,
                            newBase = newBase,
                            onRenamed = stage5aViewModel::updateRedactSavedAfterRename,
                            onResult = cb,
                        )
                    },
                    onDismissSaved = stage5aViewModel::dismissRedactSavedResult,
                    renderPage = stage5aViewModel::renderRedactPage,
                )
            }

            composable(ROUTE_BOOKMARKS_TOC) {
                BookmarksTocScreen(
                    uiState = bookmarksState,
                    myDocuments = uiState.myDocuments,
                    onBack = { navController.popBackStack() },
                    onPickFromDevice = { bookmarksPickPdfLauncher.launch(arrayOf("application/pdf")) },
                    onPickLocalFile = stage5aViewModel::setBookmarksSourceLocal,
                    onAddBookmark = stage5aViewModel::addBookmark,
                    onUpdateBookmark = stage5aViewModel::updateBookmark,
                    onDeleteBookmark = stage5aViewModel::deleteBookmark,
                    onMoveBookmark = stage5aViewModel::moveBookmark,
                    onPreviewPage = stage5aViewModel::setBookmarkPreviewPage,
                    onOpenInViewerAtPage = { file, pageIndex ->
                        stage5aViewModel.setBookmarkPreviewPage(null)
                        val uri = SafeFileShareHelper.getContentUri(localizedContext, file)
                        pdfViewerViewModel.openDocumentAtPage(uri, pageIndex)
                        navigateSingle(ROUTE_PDF_VIEWER)
                    },
                    onOutputFileNameChange = stage5aViewModel::updateBookmarksOutputFileName,
                    onSaveClick = {
                        stage5aViewModel.saveBookmarks(
                            buildSubtitleNote = { count ->
                                localizedContext.getString(R.string.bookmarks_success_note, count)
                            },
                            onSavedToDocuments = onExportCompletedRefresh,
                        )
                    },
                    onCancelJob = stage5aViewModel::cancelActiveJob,
                    onOpenSaved = {
                        val saved = bookmarksState.savedResult
                        stage5aViewModel.dismissBookmarksSavedResult()
                        if (saved != null) {
                            pdfViewerViewModel.openDocument(saved.viewerUri)
                            navigateSingle(ROUTE_PDF_VIEWER)
                        }
                    },
                    onMailSaved = {
                        mailFile(bookmarksState.savedResult?.savedFile, "application/pdf")
                    },
                    onShareSaved = {
                        val file = bookmarksState.savedResult?.savedFile
                        if (file != null && file.exists()) {
                            sharePdfFile(file)
                        } else {
                            showPlainSnackbar(R.string.viewer_share_failed)
                        }
                    },
                    onRenameSaved = { file, newBase, cb ->
                        renameManagedFile(
                            file = file,
                            newBase = newBase,
                            onRenamed = stage5aViewModel::updateBookmarksSavedAfterRename,
                            onResult = cb,
                        )
                    },
                    onDismissSaved = stage5aViewModel::dismissBookmarksSavedResult,
                    renderPage = stage5aViewModel::renderBookmarkPreviewPage,
                )
            }

            composable(ROUTE_METADATA_EDITOR) {
                MetadataEditorScreen(
                    uiState = metadataState,
                    myDocuments = uiState.myDocuments,
                    onBack = { navController.popBackStack() },
                    onPickFromDevice = { metadataPickPdfLauncher.launch(arrayOf("application/pdf")) },
                    onPickLocalFile = stage5aViewModel::setMetadataSourceLocal,
                    onUpdateMetadata = stage5aViewModel::updateMetadata,
                    onClearAllFields = stage5aViewModel::clearEditableMetadata,
                    onOutputFileNameChange = stage5aViewModel::updateMetadataOutputFileName,
                    onSaveClick = {
                        stage5aViewModel.saveMetadata(
                            subtitleNote = localizedContext.getString(R.string.metadata_success_note),
                            onSavedToDocuments = onExportCompletedRefresh,
                        )
                    },
                    onCancelJob = stage5aViewModel::cancelActiveJob,
                    onOpenSaved = {
                        val saved = metadataState.savedResult
                        stage5aViewModel.dismissMetadataSavedResult()
                        if (saved != null) {
                            pdfViewerViewModel.openDocument(saved.viewerUri)
                            navigateSingle(ROUTE_PDF_VIEWER)
                        }
                    },
                    onMailSaved = {
                        mailFile(metadataState.savedResult?.savedFile, "application/pdf")
                    },
                    onShareSaved = {
                        val file = metadataState.savedResult?.savedFile
                        if (file != null && file.exists()) {
                            sharePdfFile(file)
                        } else {
                            showPlainSnackbar(R.string.viewer_share_failed)
                        }
                    },
                    onRenameSaved = { file, newBase, cb ->
                        renameManagedFile(
                            file = file,
                            newBase = newBase,
                            onRenamed = stage5aViewModel::updateMetadataSavedAfterRename,
                            onResult = cb,
                        )
                    },
                    onDismissSaved = stage5aViewModel::dismissMetadataSavedResult,
                )
            }

            composable(ROUTE_COMPARE_PDF) {
                ComparePdfScreen(
                    uiState = compareState,
                    myDocuments = uiState.myDocuments,
                    onBack = { navController.popBackStack() },
                    onPickFirstFromDevice = { comparePickFirstPdfLauncher.launch(arrayOf("application/pdf")) },
                    onPickFirstLocal = stage5aViewModel::setCompareFirstLocal,
                    onPickSecondFromDevice = { comparePickSecondPdfLauncher.launch(arrayOf("application/pdf")) },
                    onPickSecondLocal = stage5aViewModel::setCompareSecondLocal,
                    onSwapSources = stage5aViewModel::swapCompareSources,
                    onRunCompare = stage5aViewModel::runComparison,
                    onToggleChangedOnly = stage5aViewModel::toggleCompareChangedOnly,
                    onRunOcrOnFile = { file, name ->
                        val docsDir = SafeFileShareHelper.getDocumentsDir(localizedContext)
                        val linked = if (file.parentFile == docsDir) file.name else null
                        ocrViewModel.startOcrFromPdf(
                            OcrPdfLaunchRequest(
                                pdfFile = file,
                                displayName = name,
                                sourceUri = null,
                                linkedFileName = linked,
                            ),
                        )
                        navigateSingle(ROUTE_OCR)
                    },
                    onOutputFileNameChange = stage5aViewModel::updateCompareOutputFileName,
                    onSaveReportPdf = {
                        val labels = CompareReportLabels(
                            reportTitle = localizedContext.getString(R.string.compare_report_title),
                            disclaimer = localizedContext.getString(R.string.compare_text_only_body),
                            docALabel = localizedContext.getString(R.string.compare_doc_a_label),
                            docBLabel = localizedContext.getString(R.string.compare_doc_b_label),
                            summaryPagesFormat = localizedContext.getString(R.string.compare_report_pages_format),
                            summaryChangesFormat = localizedContext.getString(R.string.compare_report_changes_format),
                            pageHeaderFormat = localizedContext.getString(R.string.compare_report_page_header_format),
                            identicalLabel = localizedContext.getString(R.string.compare_page_identical),
                            missingInALabel = localizedContext.getString(R.string.compare_page_only_in_b),
                            missingInBLabel = localizedContext.getString(R.string.compare_page_only_in_a),
                        )
                        stage5aViewModel.exportCompareReportPdf(
                            labels = labels,
                            subtitleNote = localizedContext.getString(R.string.compare_report_success_note),
                            onSavedToDocuments = onExportCompletedRefresh,
                        )
                    },
                    onCancelJob = stage5aViewModel::cancelActiveJob,
                    onOpenSaved = {
                        val saved = compareState.savedResult
                        stage5aViewModel.dismissCompareSavedResult()
                        if (saved != null) {
                            pdfViewerViewModel.openDocument(saved.viewerUri)
                            navigateSingle(ROUTE_PDF_VIEWER)
                        }
                    },
                    onMailSaved = {
                        mailFile(compareState.savedResult?.savedFile, "application/pdf")
                    },
                    onShareSaved = {
                        val file = compareState.savedResult?.savedFile
                        if (file != null && file.exists()) {
                            sharePdfFile(file)
                        } else {
                            showPlainSnackbar(R.string.viewer_share_failed)
                        }
                    },
                    onRenameSaved = { file, newBase, cb ->
                        renameManagedFile(
                            file = file,
                            newBase = newBase,
                            onRenamed = stage5aViewModel::updateCompareSavedAfterRename,
                            onResult = cb,
                        )
                    },
                    onDismissSaved = stage5aViewModel::dismissCompareSavedResult,
                )
            }

            composable(ROUTE_READ_ALOUD) {
                ReadAloudScreen(
                    uiState = readAloudState,
                    myDocuments = uiState.myDocuments,
                    onBack = {
                        stage5bViewModel.stopReadAloud()
                        navController.popBackStack()
                    },
                    onPickFromDevice = {
                        readAloudPickFileLauncher.launch(arrayOf("application/pdf", "text/plain"))
                    },
                    onPickLocalFile = stage5bViewModel::loadReadAloudLocalFile,
                    onSwitchSource = stage5bViewModel::switchReadAloudSource,
                    onSetLanguage = stage5bViewModel::setReadAloudLanguage,
                    onSetSpeed = stage5bViewModel::setReadAloudSpeed,
                    onSelectPage = stage5bViewModel::selectReadAloudPage,
                    onSetAutoAdvance = stage5bViewModel::setReadAloudAutoAdvance,
                    onPlayOrResume = stage5bViewModel::playOrResumeReadAloud,
                    onPause = stage5bViewModel::pauseReadAloud,
                    onStop = stage5bViewModel::stopReadAloud,
                    onRecheckVoices = stage5bViewModel::recheckReadAloudVoices,
                    onRunOcrOnFile = { file, name ->
                        stage5bViewModel.stopReadAloud()
                        val docsDir = SafeFileShareHelper.getDocumentsDir(localizedContext)
                        val linked = if (file.parentFile == docsDir) file.name else null
                        ocrViewModel.startOcrFromPdf(
                            OcrPdfLaunchRequest(
                                pdfFile = file,
                                displayName = name,
                                sourceUri = null,
                                linkedFileName = linked,
                            ),
                        )
                        navigateSingle(ROUTE_OCR)
                    },
                    onShowMessage = ::showPlainSnackbar,
                )
            }

            composable(ROUTE_SMART_SEARCH) {
                SmartSearchScreen(
                    uiState = smartSearchState,
                    savedDocumentsCount = uiState.myDocuments.size,
                    onBack = { navController.popBackStack() },
                    onQueryChange = stage5bViewModel::updateSmartSearchQuery,
                    onRunSearch = stage5bViewModel::runSmartSearch,
                    onCancelSearch = stage5bViewModel::cancelSmartSearch,
                    onOpenResult = { item ->
                        if (item.isPdf) {
                            pdfViewerViewModel.openDocumentAtPage(item.contentUri, item.pageIndex)
                            navigateSingle(ROUTE_PDF_VIEWER)
                        } else if (item.isTxt) {
                            ocrViewModel.openPlainTxtFile(item.file)
                            navigateSingle(ROUTE_OCR)
                        } else {
                            openImageViewer(listOf(item.file))
                        }
                    },
                )
            }

            composable(ROUTE_BATCH_PROCESS) {
                val pageWord = stringResource(R.string.ocr_page_header_word)
                val ofWord = stringResource(R.string.page_numbers_of_word)
                BatchProcessScreen(
                    uiState = batchState,
                    myDocuments = uiState.myDocuments,
                    onBack = { navController.popBackStack() },
                    onAddFromDevice = {
                        batchPickPdfsLauncher.launch(arrayOf("application/pdf"))
                    },
                    onAddLocalFiles = stage5bViewModel::addBatchLocalFiles,
                    onRemoveFile = stage5bViewModel::removeBatchFile,
                    onClearFiles = stage5bViewModel::clearBatchFiles,
                    onUpdateConfig = stage5bViewModel::updateBatchConfig,
                    onRunBatch = {
                        val actionLabelRes = when (batchState.config.action) {
                            BatchActionType.COMPRESS -> R.string.batch_action_compress
                            BatchActionType.ROTATE -> R.string.batch_action_rotate
                            BatchActionType.WATERMARK -> R.string.batch_action_watermark
                            BatchActionType.PAGE_NUMBERS -> R.string.batch_action_page_numbers
                            BatchActionType.LOCK -> R.string.batch_action_lock
                        }
                        val actionLabel = localizedContext.getString(actionLabelRes)
                        stage5bViewModel.runBatchProcess(
                            pageWord = pageWord,
                            ofWord = ofWord,
                            buildSuccessTitle = { count ->
                                localizedContext.getString(R.string.batch_success_screen_title, count)
                            },
                            buildSuccessSubtitle = { done, failed ->
                                localizedContext.getString(
                                    R.string.batch_success_screen_subtitle,
                                    actionLabel,
                                    done,
                                    failed,
                                )
                            },
                            onSavedToDocuments = onExportCompletedRefresh,
                        )
                    },
                    onCancelBatch = stage5bViewModel::cancelBatchProcess,
                    onOpenResultFile = { item ->
                        val uri = item.outputUri
                        if (uri != null) {
                            pdfViewerViewModel.openDocument(uri)
                            navigateSingle(ROUTE_PDF_VIEWER)
                        }
                    },
                    onOpenPrimarySaved = {
                        val saved = batchState.savedResult
                        stage5bViewModel.dismissBatchSavedResult()
                        if (saved != null) {
                            pdfViewerViewModel.openDocument(saved.primaryViewerUri)
                            navigateSingle(ROUTE_PDF_VIEWER)
                        }
                    },
                    onMailSaved = {
                        val files = batchState.savedResult?.savedFiles
                            ?: batchState.summary?.doneItems?.mapNotNull { it.outputFile }.orEmpty()
                        if (files.isNotEmpty()) {
                            mailFiles(files, "application/pdf")
                        } else {
                            showPlainSnackbar(R.string.success_mail_failed)
                        }
                    },
                    onShareSaved = {
                        val files = batchState.savedResult?.savedFiles
                            ?: batchState.summary?.doneItems?.mapNotNull { it.outputFile }.orEmpty()
                        if (files.isNotEmpty()) {
                            shareFiles(files, "application/pdf")
                        } else {
                            showPlainSnackbar(R.string.viewer_share_failed)
                        }
                    },
                    onRenameSaved = { file, newBase, cb ->
                        renameManagedFile(
                            file = file,
                            newBase = newBase,
                            onRenamed = stage5bViewModel::updateBatchSavedAfterRename,
                            onResult = cb,
                        )
                    },
                    onDismissSaved = stage5bViewModel::dismissBatchSavedResult,
                )
            }

            composable(ROUTE_WEB_TO_PDF) {
                WebToPdfScreen(
                    uiState = webToPdfState,
                    onBack = { navController.popBackStack() },
                    onUrlInputChange = stage5bViewModel::updateWebUrlInput,
                    onOutputFileNameChange = stage5bViewModel::updateWebOutputFileName,
                    onRequestLoadUrl = stage5bViewModel::requestLoadWebUrl,
                    onRefreshConnectivity = stage5bViewModel::refreshWebConnectivity,
                    onWebPageProgress = stage5bViewModel::onWebPageProgress,
                    onWebPageFinished = stage5bViewModel::onWebPageFinished,
                    onWebPageLoadError = stage5bViewModel::onWebPageLoadError,
                    onSaveWebViewAsPdf = { webView ->
                        stage5bViewModel.saveWebViewAsPdf(
                            webView = webView,
                            buildSubtitleNote = { pages ->
                                localizedContext.getString(R.string.web_to_pdf_success_note, pages)
                            },
                            onSavedToDocuments = onExportCompletedRefresh,
                        )
                    },
                    onCancelExport = stage5bViewModel::cancelWebExport,
                    onOpenSaved = {
                        val saved = webToPdfState.savedResult
                        stage5bViewModel.dismissWebSavedResult()
                        if (saved != null) {
                            pdfViewerViewModel.openDocument(saved.primaryViewerUri)
                            navigateSingle(ROUTE_PDF_VIEWER)
                        }
                    },
                    onMailSaved = {
                        mailFile(webToPdfState.savedResult?.primaryFile, "application/pdf")
                    },
                    onShareSaved = {
                        val file = webToPdfState.savedResult?.primaryFile
                        if (file != null && file.exists()) {
                            sharePdfFile(file)
                        } else {
                            showPlainSnackbar(R.string.viewer_share_failed)
                        }
                    },
                    onRenameSaved = { file, newBase, cb ->
                        renameManagedFile(
                            file = file,
                            newBase = newBase,
                            onRenamed = stage5bViewModel::updateWebSavedAfterRename,
                            onResult = cb,
                        )
                    },
                    onDismissSaved = stage5bViewModel::dismissWebSavedResult,
                )
            }

            composable(ROUTE_HTML_TO_PDF) {
                HtmlToPdfScreen(
                    uiState = htmlToPdfState,
                    onBack = { navController.popBackStack() },
                    onPickHtmlFile = {
                        htmlPickFileLauncher.launch(arrayOf("text/html", "application/xhtml+xml", "text/plain"))
                    },
                    onHtmlInputChange = stage5bViewModel::updateHtmlInput,
                    onLoadSampleHtml = stage5bViewModel::loadSampleHtml,
                    onClearHtml = stage5bViewModel::clearHtmlInput,
                    onSetPreviewTab = stage5bViewModel::setHtmlPreviewTab,
                    onOutputFileNameChange = stage5bViewModel::updateHtmlOutputFileName,
                    onSaveHtmlWebViewAsPdf = { webView ->
                        stage5bViewModel.saveHtmlWebViewAsPdf(
                            webView = webView,
                            buildSubtitleNote = { pages ->
                                localizedContext.getString(R.string.html_to_pdf_success_note, pages)
                            },
                            onSavedToDocuments = onExportCompletedRefresh,
                        )
                    },
                    onCancelExport = stage5bViewModel::cancelHtmlExport,
                    onOpenSaved = {
                        val saved = htmlToPdfState.savedResult
                        stage5bViewModel.dismissHtmlSavedResult()
                        if (saved != null) {
                            pdfViewerViewModel.openDocument(saved.primaryViewerUri)
                            navigateSingle(ROUTE_PDF_VIEWER)
                        }
                    },
                    onMailSaved = {
                        mailFile(htmlToPdfState.savedResult?.primaryFile, "application/pdf")
                    },
                    onShareSaved = {
                        val file = htmlToPdfState.savedResult?.primaryFile
                        if (file != null && file.exists()) {
                            sharePdfFile(file)
                        } else {
                            showPlainSnackbar(R.string.viewer_share_failed)
                        }
                    },
                    onRenameSaved = { file, newBase, cb ->
                        renameManagedFile(
                            file = file,
                            newBase = newBase,
                            onRenamed = stage5bViewModel::updateHtmlSavedAfterRename,
                            onResult = cb,
                        )
                    },
                    onDismissSaved = stage5bViewModel::dismissHtmlSavedResult,
                )
            }

            composable(ROUTE_AI_CHAT) {
                AiChatPdfScreen(
                    state = aiChatState,
                    myDocuments = uiState.myDocuments,
                    onBack = { navController.popBackStack() },
                    onPickFromDevice = {
                        aiChatPickPdfLauncher.launch(arrayOf("application/pdf"))
                    },
                    onSelectMyDocument = { doc ->
                        stage6AiViewModel.loadChatLocalFile(doc.file, doc.displayName)
                    },
                    onInputChanged = stage6AiViewModel::updateChatInput,
                    onSendQuestion = stage6AiViewModel::requestSendChatQuestion,
                    onCancelGeneration = stage6AiViewModel::cancelChatGeneration,
                    onRunOcr = stage6AiViewModel::runOcrForChatDocument,
                    onCancelOcr = stage6AiViewModel::cancelChatOcr,
                    onClearChat = stage6AiViewModel::clearChatHistory,
                    onRetryLastQuestion = stage6AiViewModel::retryLastChatQuestion,
                    onDismissError = stage6AiViewModel::dismissChatError,
                    onCopyAnswer = stage6AiViewModel::copyText,
                    onShareAnswer = stage6AiViewModel::shareText,
                    getPagePreviewText = stage6AiViewModel::getPagePreviewText,
                )
            }

            composable(ROUTE_AI_SUMMARY) {
                AiSummaryScreen(
                    state = aiSummaryState,
                    myDocuments = uiState.myDocuments,
                    onBack = { navController.popBackStack() },
                    onPickFromDevice = {
                        aiSummaryPickPdfLauncher.launch(arrayOf("application/pdf"))
                    },
                    onSelectMyDocument = { doc ->
                        stage6AiViewModel.loadSummaryLocalFile(doc.file, doc.displayName)
                    },
                    onSummaryTypeChange = stage6AiViewModel::setSummaryType,
                    onOutputLanguageChange = stage6AiViewModel::setSummaryOutputLanguage,
                    onGenerateSummary = { stage6AiViewModel.requestGenerateSummary(forceRefresh = false) },
                    onRegenerateSummary = { stage6AiViewModel.requestGenerateSummary(forceRefresh = true) },
                    onCancelGeneration = stage6AiViewModel::cancelSummaryGeneration,
                    onRunOcr = stage6AiViewModel::runOcrForSummaryDocument,
                    onCancelOcr = stage6AiViewModel::cancelSummaryOcr,
                    onDismissError = stage6AiViewModel::dismissSummaryError,
                    onCopySummary = stage6AiViewModel::copyText,
                    onShareSummary = stage6AiViewModel::shareText,
                    onSaveTxt = {
                        stage6AiViewModel.saveSummaryAsTxt(onSavedToDocuments = onExportCompletedRefresh)
                    },
                    onSavePdf = { header, disclaimer ->
                        stage6AiViewModel.saveSummaryAsPdf(
                            summaryHeader = header,
                            disclaimerText = disclaimer,
                            onSavedToDocuments = onExportCompletedRefresh,
                        )
                    },
                    onOpenSavedFile = { saved ->
                        if (saved.isPdf) {
                            pdfViewerViewModel.openDocument(saved.viewerUri)
                            navigateSingle(ROUTE_PDF_VIEWER)
                        }
                    },
                    onShareSavedFile = { saved ->
                        if (saved.file.exists()) {
                            shareFiles(
                                files = listOf(saved.file),
                                mimeType = if (saved.isPdf) "application/pdf" else "text/plain",
                            )
                        } else {
                            showPlainSnackbar(R.string.viewer_share_failed)
                        }
                    },
                )
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
