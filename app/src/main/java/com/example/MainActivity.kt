package com.example

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.print.PrintAttributes
import android.print.PrintManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ads.AdMobManager
import com.example.convert.CompressPdfViewModel
import com.example.convert.PdfTextConvertViewModel
import com.example.convert.PdfToImageViewModel
import com.example.core.ExternalIntentHandler
import com.example.core.UserPreferencesRepository
import com.example.editor.PdfEditorViewModel
import com.example.gallery.GalleryPdfViewModel
import com.example.idcard.IdCardViewModel
import com.example.manage.LockedPdfViewModel
import com.example.manage.ManagePagesViewModel
import com.example.manage.MergeSplitPdfViewModel
import com.example.ocr.OcrViewModel
import com.example.scanner.ScanToPdfViewModel
import com.example.signature.CreateSignViewModel
import com.example.stage5a.Stage5aViewModel
import com.example.stage5b.Stage5bViewModel
import com.example.stage6.Stage6AiViewModel
import com.example.stage6.configureAppCheck
import com.example.tools.PdfDecorateViewModel
import com.example.tools.PdfExtraToolsViewModel
import com.example.ui.SmartDocApp
import com.example.ui.SmartDocViewModel
import com.example.viewer.PdfFilePrintDocumentAdapter
import com.example.viewer.PdfViewerViewModel
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow

data class IncomingIntentEnvelope(
    val token: Long,
    val intent: Intent,
)

class MainActivity : ComponentActivity() {

    private val incomingIntentToken = AtomicLong(0L)
    private val incomingIntentFlow = MutableStateFlow<IncomingIntentEnvelope?>(null)

    private val preferencesRepository by lazy {
        UserPreferencesRepository(applicationContext)
    }

    private val viewModel: SmartDocViewModel by viewModels {
        SmartDocViewModel.Factory(
            appContext = applicationContext,
            preferencesRepository = preferencesRepository,
        )
    }

    private val pdfViewerViewModel: PdfViewerViewModel by viewModels {
        PdfViewerViewModel.Factory(appContext = applicationContext)
    }

    private val galleryPdfViewModel: GalleryPdfViewModel by viewModels {
        GalleryPdfViewModel.Factory(appContext = applicationContext)
    }

    private val scanToPdfViewModel: ScanToPdfViewModel by viewModels {
        ScanToPdfViewModel.Factory(appContext = applicationContext)
    }

    private val ocrViewModel: OcrViewModel by viewModels {
        OcrViewModel.Factory(appContext = applicationContext)
    }

    private val mergeSplitPdfViewModel: MergeSplitPdfViewModel by viewModels {
        MergeSplitPdfViewModel.Factory(appContext = applicationContext)
    }

    private val managePagesViewModel: ManagePagesViewModel by viewModels {
        ManagePagesViewModel.Factory(appContext = applicationContext)
    }

    private val lockedPdfViewModel: LockedPdfViewModel by viewModels {
        LockedPdfViewModel.Factory(appContext = applicationContext)
    }

    private val compressPdfViewModel: CompressPdfViewModel by viewModels {
        CompressPdfViewModel.Factory(appContext = applicationContext)
    }

    private val pdfToImageViewModel: PdfToImageViewModel by viewModels {
        PdfToImageViewModel.Factory(appContext = applicationContext)
    }

    private val pdfTextConvertViewModel: PdfTextConvertViewModel by viewModels {
        PdfTextConvertViewModel.Factory(appContext = applicationContext)
    }

    private val pdfDecorateViewModel: PdfDecorateViewModel by viewModels {
        PdfDecorateViewModel.Factory(appContext = applicationContext)
    }

    private val pdfExtraToolsViewModel: PdfExtraToolsViewModel by viewModels {
        PdfExtraToolsViewModel.Factory(appContext = applicationContext)
    }

    private val pdfEditorViewModel: PdfEditorViewModel by viewModels {
        PdfEditorViewModel.Factory(appContext = applicationContext)
    }

    private val createSignViewModel: CreateSignViewModel by viewModels {
        CreateSignViewModel.Factory(appContext = applicationContext)
    }

    private val idCardViewModel: IdCardViewModel by viewModels {
        IdCardViewModel.Factory(appContext = applicationContext)
    }

    private val stage5aViewModel: Stage5aViewModel by viewModels {
        Stage5aViewModel.Factory(appContext = applicationContext)
    }

    private val stage5bViewModel: Stage5bViewModel by viewModels {
        Stage5bViewModel.Factory(appContext = applicationContext)
    }

    private val stage6AiViewModel: Stage6AiViewModel by viewModels {
        Stage6AiViewModel.Factory(
            appContext = applicationContext,
            preferencesRepository = preferencesRepository,
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        if (savedInstanceState == null) {
            dispatchIncomingIntentIfSupported(intent)
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val incomingIntent by incomingIntentFlow.collectAsStateWithLifecycle()
            val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
            val isDark = when (uiState.preferences.themeMode) {
                com.example.core.AppThemeMode.SYSTEM -> systemDark
                com.example.core.AppThemeMode.LIGHT -> false
                com.example.core.AppThemeMode.DARK -> true
            }

            LaunchedEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                )
            }

            SmartDocApp(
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
                onLanguageChange = viewModel::setLanguage,
                onThemeModeChange = viewModel::setThemeMode,
                onDarkThemeChange = viewModel::setDarkTheme,
                onCloudAiConsentChange = viewModel::setCloudAiConsentGranted,
                onSetFilesCategoryFilter = viewModel::setFilesCategoryFilter,
                onSetFilesSortOption = viewModel::setFilesSortOption,
                onToggleFilesGridView = viewModel::toggleFilesGridView,
                onToggleFavourite = viewModel::toggleFavourite,
                onRenameDocument = viewModel::renameDocument,
                onDeleteDocument = viewModel::deleteDocument,
                onCreateFolder = viewModel::createFolder,
                onRenameFolder = viewModel::renameFolder,
                onDeleteFolder = viewModel::deleteFolder,
                onMoveDocumentToFolder = viewModel::moveDocumentToFolder,
                onSetDocumentTags = viewModel::setDocumentTags,
                onRestoreTrashedDocument = viewModel::restoreTrashedDocument,
                onDeleteTrashedDocumentPermanently = viewModel::deleteTrashedDocumentPermanently,
                onEmptyTrash = viewModel::emptyTrash,
                onScanDuplicates = viewModel::scanForDuplicates,
                onRefreshStorageUsage = viewModel::refreshStorageUsage,
                onClearCache = viewModel::clearAppCache,
                onPrintPdf = ::printPdfDocument,
                incomingIntent = incomingIntent,
                onConsumeIncomingIntent = { consumedToken ->
                    if (incomingIntentFlow.value?.token == consumedToken) {
                        incomingIntentFlow.value = null
                    }
                },
            )
        }
        // Start UMP consent & non-blocking AdMob initialization after setContent so cold start stays instant.
        AdMobManager.startConsentAndInitialize(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        configureAppCheck(this, intent)
        dispatchIncomingIntentIfSupported(intent)
    }

    private fun dispatchIncomingIntentIfSupported(intent: Intent?) {
        if (intent != null && ExternalIntentHandler.isSupportedExternalIntent(intent)) {
            incomingIntentFlow.value = IncomingIntentEnvelope(
                token = incomingIntentToken.incrementAndGet(),
                intent = Intent(intent),
            )
        }
    }

    private fun printPdfDocument(file: File, documentName: String, pageCount: Int): Boolean {
        return runCatching {
            val printManager = getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return false
            val jobName = "${getString(R.string.app_name)} - $documentName"
            val adapter = PdfFilePrintDocumentAdapter(
                pdfFile = file,
                documentName = documentName,
                pageCount = pageCount,
            )
            printManager.print(jobName, adapter, PrintAttributes.Builder().build())
            true
        }.getOrDefault(false)
    }
}
