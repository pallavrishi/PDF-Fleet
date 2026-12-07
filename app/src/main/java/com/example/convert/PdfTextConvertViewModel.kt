package com.example.convert

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.SafeFileShareHelper
import com.example.manage.ManageFailureReason
import com.example.manage.ManagePdfInspectionResult
import com.example.manage.ManagePdfSource
import com.example.manage.PdfManageEngine
import com.example.ocr.OcrPdfLaunchRequest
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PdfToTxtUiState(
    val source: ManagePdfSource? = null,
    val isImporting: Boolean = false,
    val isExtracting: Boolean = false,
    val progress: ConvertProgress? = null,
    val extractedText: String = "",
    val blankPageCount: Int = 0,
    val isScannedNoTextLayer: Boolean = false,
    val outputFileName: String = "",
    val isSaving: Boolean = false,
    val savedResult: ConvertSavedResult? = null,
)

data class TextToPdfUiState(
    val text: String = "",
    val importedFileName: String? = null,
    val fontSize: TextPdfFontSize = TextPdfFontSize.NORMAL,
    val pageSize: TextPdfPageSize = TextPdfPageSize.A4,
    val outputFileName: String = "",
    val isImportingTxt: Boolean = false,
    val isGenerating: Boolean = false,
    val progress: ConvertProgress? = null,
    val savedResult: ConvertSavedResult? = null,
)

class PdfTextConvertViewModel(
    private val appContext: Context,
) : ViewModel() {

    private val manageEngine = PdfManageEngine(appContext)
    private val convertEngine = PdfConvertEngine(appContext)

    private val _pdfToTxtState = MutableStateFlow(PdfToTxtUiState())
    val pdfToTxtState: StateFlow<PdfToTxtUiState> = _pdfToTxtState.asStateFlow()

    private val _textToPdfState = MutableStateFlow(
        TextToPdfUiState(outputFileName = defaultTextPdfName()),
    )
    val textToPdfState: StateFlow<TextToPdfUiState> = _textToPdfState.asStateFlow()

    private val _events = MutableStateFlow<ConvertEvent?>(null)
    val events: StateFlow<ConvertEvent?> = _events.asStateFlow()

    private var extractJob: Job? = null
    private var generatePdfJob: Job? = null

    fun consumeEvent() {
        _events.value = null
    }

    // --- PDF to TXT ---

    fun startFreshPdfToTxt(file: File?, pageHeaderPrefix: String) {
        extractJob?.cancel()
        cleanupPdfToTxtSource()
        _pdfToTxtState.value = PdfToTxtUiState()
        if (file != null) {
            setPdfToTxtLocalFile(file, pageHeaderPrefix)
        }
    }

    fun setPdfToTxtFromUri(uri: Uri, pageHeaderPrefix: String) {
        extractJob?.cancel()
        viewModelScope.launch {
            _pdfToTxtState.update {
                it.copy(
                    isImporting = true,
                    isScannedNoTextLayer = false,
                    extractedText = "",
                )
            }
            handlePdfToTxtInspection(manageEngine.inspectPdfFromUri(uri), pageHeaderPrefix)
        }
    }

    fun setPdfToTxtLocalFile(file: File, pageHeaderPrefix: String) {
        extractJob?.cancel()
        viewModelScope.launch {
            _pdfToTxtState.update {
                it.copy(
                    isImporting = true,
                    isScannedNoTextLayer = false,
                    extractedText = "",
                )
            }
            handlePdfToTxtInspection(manageEngine.inspectLocalFile(file), pageHeaderPrefix)
        }
    }

    private fun handlePdfToTxtInspection(
        res: ManagePdfInspectionResult,
        pageHeaderPrefix: String,
    ) {
        when (res) {
            is ManagePdfInspectionResult.Success -> {
                cleanupPdfToTxtSource()
                val base = convertEngine.sanitizeBaseName(res.source.displayName)
                _pdfToTxtState.update {
                    it.copy(
                        source = res.source,
                        outputFileName = "${base}_text",
                        isImporting = false,
                        extractedText = "",
                        blankPageCount = 0,
                        isScannedNoTextLayer = false,
                    )
                }
                extractTextLayer(res.source, pageHeaderPrefix)
            }
            is ManagePdfInspectionResult.PasswordProtected -> {
                if (!res.file.absolutePath.startsWith(SafeFileShareHelper.getDocumentsDir(appContext).absolutePath)) {
                    res.file.delete()
                }
                _pdfToTxtState.update { it.copy(isImporting = false) }
                _events.value = ConvertEvent.Error(ConvertFailureReason.PASSWORD_PROTECTED)
            }
            is ManagePdfInspectionResult.Failure -> {
                _pdfToTxtState.update { it.copy(isImporting = false) }
                _events.value = ConvertEvent.Error(mapManageFailure(res.reason))
            }
        }
    }

    private fun extractTextLayer(source: ManagePdfSource, pageHeaderPrefix: String) {
        extractJob?.cancel()
        extractJob = viewModelScope.launch {
            _pdfToTxtState.update {
                it.copy(
                    isExtracting = true,
                    progress = ConvertProgress(1, source.pageCount.coerceAtLeast(1)),
                    isScannedNoTextLayer = false,
                )
            }
            try {
                when (
                    val outcome = convertEngine.extractTextFromPdf(
                        sourceFile = source.file,
                        pageHeaderPrefix = pageHeaderPrefix,
                        onProgress = { cur, total ->
                            _pdfToTxtState.update { it.copy(progress = ConvertProgress(cur, total)) }
                        },
                    )
                ) {
                    is PdfToTxtOutcome.Success -> {
                        _pdfToTxtState.update {
                            it.copy(
                                isExtracting = false,
                                progress = null,
                                extractedText = outcome.combinedText,
                                blankPageCount = outcome.blankPageCount,
                                isScannedNoTextLayer = false,
                            )
                        }
                    }
                    is PdfToTxtOutcome.ScannedNoTextLayer -> {
                        _pdfToTxtState.update {
                            it.copy(
                                isExtracting = false,
                                progress = null,
                                extractedText = "",
                                blankPageCount = outcome.totalPages,
                                isScannedNoTextLayer = true,
                            )
                        }
                    }
                    is PdfToTxtOutcome.Failure -> {
                        _pdfToTxtState.update { it.copy(isExtracting = false, progress = null) }
                        _events.value = ConvertEvent.Error(outcome.reason)
                    }
                }
            } catch (_: CancellationException) {
                _pdfToTxtState.update { it.copy(isExtracting = false, progress = null) }
                _events.value = ConvertEvent.Cancelled
            }
        }
    }

    fun cancelExtractJob() {
        extractJob?.cancel()
        extractJob = null
        _pdfToTxtState.update { it.copy(isExtracting = false, progress = null) }
        _events.value = ConvertEvent.Cancelled
    }

    fun updateExtractedText(newText: String) {
        _pdfToTxtState.update { it.copy(extractedText = newText) }
    }

    fun updatePdfToTxtFileName(name: String) {
        _pdfToTxtState.update { it.copy(outputFileName = name) }
    }

    fun saveExtractedTxt(onSavedToDocuments: () -> Unit) {
        val state = _pdfToTxtState.value
        val content = state.extractedText.trim()
        if (content.isBlank()) {
            _events.value = ConvertEvent.Error(ConvertFailureReason.EMPTY_INPUT)
            return
        }
        val base = state.outputFileName.ifBlank {
            val srcName = state.source?.displayName ?: "Extracted_Text"
            "${convertEngine.sanitizeBaseName(srcName)}_text"
        }
        viewModelScope.launch {
            _pdfToTxtState.update { it.copy(isSaving = true) }
            val savedFile = convertEngine.saveTxtToMyDocuments(content, base)
            if (savedFile != null) {
                val uri = SafeFileShareHelper.getContentUri(appContext, savedFile)
                onSavedToDocuments()
                _pdfToTxtState.update {
                    it.copy(
                        isSaving = false,
                        savedResult = ConvertSavedResult(
                            displayName = savedFile.name,
                            fileSizeBytes = savedFile.length(),
                            viewerUri = uri,
                            shareFiles = listOf(savedFile),
                            mimeType = "text/plain",
                            isPdf = false,
                            isTxt = true,
                            createdCount = 1,
                        ),
                    )
                }
            } else {
                _pdfToTxtState.update { it.copy(isSaving = false) }
                _events.value = ConvertEvent.Error(
                    if (!convertEngine.hasEnoughStorage()) {
                        ConvertFailureReason.LOW_STORAGE
                    } else {
                        ConvertFailureReason.SAVE_FAILED
                    },
                )
            }
        }
    }

    fun buildOcrLaunchRequestForCurrentPdf(): OcrPdfLaunchRequest? {
        val source = _pdfToTxtState.value.source ?: return null
        if (!source.file.exists()) return null
        return OcrPdfLaunchRequest(
            pdfFile = source.file,
            displayName = source.displayName,
            sourceUri = source.sourceUri,
            linkedFileName = if (source.isFromMyDocuments) source.displayName else null,
        )
    }

    fun dismissPdfToTxtSavedResult() {
        _pdfToTxtState.update { it.copy(savedResult = null) }
    }

    fun updatePdfToTxtSavedFile(newFile: File) {
        val uri = runCatching { SafeFileShareHelper.getContentUri(appContext, newFile) }.getOrNull()
        _pdfToTxtState.update { state ->
            val current = state.savedResult ?: return@update state
            state.copy(
                savedResult = current.copy(
                    displayName = newFile.name,
                    fileSizeBytes = newFile.length(),
                    viewerUri = uri ?: current.viewerUri,
                    shareFiles = listOf(newFile),
                ),
            )
        }
    }

    // --- Text to PDF ---

    fun startFreshTextToPdf(preselectedTxtFile: File? = null) {
        generatePdfJob?.cancel()
        if (preselectedTxtFile != null) {
            _textToPdfState.value = TextToPdfUiState(
                outputFileName = convertEngine.sanitizeBaseName(preselectedTxtFile.name),
                isImportingTxt = true,
            )
            importTxtFromLocalFile(preselectedTxtFile)
        } else if (_textToPdfState.value.outputFileName.isBlank()) {
            _textToPdfState.update { it.copy(outputFileName = defaultTextPdfName()) }
        }
    }

    fun updateTextContent(newText: String) {
        _textToPdfState.update { it.copy(text = newText) }
    }

    fun clearTextContent() {
        _textToPdfState.update {
            it.copy(
                text = "",
                importedFileName = null,
                outputFileName = defaultTextPdfName(),
            )
        }
    }

    fun setFontSize(size: TextPdfFontSize) {
        _textToPdfState.update { it.copy(fontSize = size) }
    }

    fun setPageSize(size: TextPdfPageSize) {
        _textToPdfState.update { it.copy(pageSize = size) }
    }

    fun updateTextToPdfFileName(name: String) {
        _textToPdfState.update { it.copy(outputFileName = name) }
    }

    fun importTxtFromUri(uri: Uri) {
        viewModelScope.launch {
            _textToPdfState.update { it.copy(isImportingTxt = true) }
            val result = convertEngine.readTxtFromUri(uri)
            if (result != null) {
                val (fileName, content) = result
                _textToPdfState.update {
                    it.copy(
                        text = content,
                        importedFileName = fileName,
                        outputFileName = convertEngine.sanitizeBaseName(fileName),
                        isImportingTxt = false,
                    )
                }
            } else {
                _textToPdfState.update { it.copy(isImportingTxt = false) }
                _events.value = ConvertEvent.Error(ConvertFailureReason.READ_FAILED)
            }
        }
    }

    fun importTxtFromLocalFile(file: File) {
        viewModelScope.launch {
            _textToPdfState.update { it.copy(isImportingTxt = true) }
            val content = convertEngine.readTxtFromFile(file)
            if (content != null) {
                _textToPdfState.update {
                    it.copy(
                        text = content,
                        importedFileName = file.name,
                        outputFileName = convertEngine.sanitizeBaseName(file.name),
                        isImportingTxt = false,
                    )
                }
            } else {
                _textToPdfState.update { it.copy(isImportingTxt = false) }
                _events.value = ConvertEvent.Error(ConvertFailureReason.READ_FAILED)
            }
        }
    }

    fun executeTextToPdf(
        buildPageCountNote: (Int) -> String,
        onSavedToDocuments: () -> Unit,
    ) {
        val state = _textToPdfState.value
        if (state.text.isBlank()) {
            _events.value = ConvertEvent.Error(ConvertFailureReason.EMPTY_INPUT)
            return
        }
        val outName = state.outputFileName.ifBlank { defaultTextPdfName() }

        generatePdfJob?.cancel()
        generatePdfJob = viewModelScope.launch {
            _textToPdfState.update {
                it.copy(
                    isGenerating = true,
                    progress = ConvertProgress(1, 1),
                )
            }
            try {
                when (
                    val outcome = convertEngine.createPdfFromText(
                        rawText = state.text,
                        fontSize = state.fontSize,
                        pageSize = state.pageSize,
                        outputBaseName = outName,
                        onProgress = { cur, total ->
                            _textToPdfState.update { it.copy(progress = ConvertProgress(cur, total)) }
                        },
                    )
                ) {
                    is TextToPdfOutcome.Success -> {
                        val uri = SafeFileShareHelper.getContentUri(appContext, outcome.savedFile)
                        onSavedToDocuments()
                        _textToPdfState.update {
                            it.copy(
                                isGenerating = false,
                                progress = null,
                                savedResult = ConvertSavedResult(
                                    displayName = outcome.savedFile.name,
                                    fileSizeBytes = outcome.savedFile.length(),
                                    viewerUri = uri,
                                    shareFiles = listOf(outcome.savedFile),
                                    mimeType = "application/pdf",
                                    isPdf = true,
                                    createdCount = 1,
                                    subtitleNote = buildPageCountNote(outcome.pageCount),
                                ),
                            )
                        }
                    }
                    is TextToPdfOutcome.Failure -> {
                        _textToPdfState.update { it.copy(isGenerating = false, progress = null) }
                        _events.value = ConvertEvent.Error(outcome.reason)
                    }
                }
            } catch (_: CancellationException) {
                _textToPdfState.update { it.copy(isGenerating = false, progress = null) }
                _events.value = ConvertEvent.Cancelled
            }
        }
    }

    fun cancelTextToPdfJob() {
        generatePdfJob?.cancel()
        generatePdfJob = null
        _textToPdfState.update { it.copy(isGenerating = false, progress = null) }
        _events.value = ConvertEvent.Cancelled
    }

    fun dismissTextToPdfSavedResult() {
        _textToPdfState.update { it.copy(savedResult = null) }
    }

    fun updateTextToPdfSavedFile(newFile: File) {
        val uri = runCatching { SafeFileShareHelper.getContentUri(appContext, newFile) }.getOrNull()
        _textToPdfState.update { state ->
            val current = state.savedResult ?: return@update state
            state.copy(
                savedResult = current.copy(
                    displayName = newFile.name,
                    fileSizeBytes = newFile.length(),
                    viewerUri = uri ?: current.viewerUri,
                    shareFiles = listOf(newFile),
                ),
            )
        }
    }

    private fun cleanupPdfToTxtSource() {
        val prev = _pdfToTxtState.value.source
        if (prev != null && !prev.isFromMyDocuments) {
            manageEngine.deleteTempFiles(listOf(prev.file))
        }
    }

    private fun defaultTextPdfName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "Text_Document_$stamp"
    }

    private fun mapManageFailure(reason: ManageFailureReason): ConvertFailureReason = when (reason) {
        ManageFailureReason.CORRUPTED_FILE -> ConvertFailureReason.CORRUPTED_FILE
        ManageFailureReason.PASSWORD_PROTECTED,
        ManageFailureReason.ALREADY_PASSWORD_PROTECTED,
        ManageFailureReason.WRONG_PASSWORD,
        -> ConvertFailureReason.PASSWORD_PROTECTED
        ManageFailureReason.LOW_STORAGE -> ConvertFailureReason.LOW_STORAGE
        ManageFailureReason.SAVE_FAILED -> ConvertFailureReason.SAVE_FAILED
        else -> ConvertFailureReason.READ_FAILED
    }

    override fun onCleared() {
        extractJob?.cancel()
        generatePdfJob?.cancel()
        cleanupPdfToTxtSource()
        super.onCleared()
    }

    class Factory(private val appContext: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(PdfTextConvertViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return PdfTextConvertViewModel(appContext) as T
        }
    }
}
