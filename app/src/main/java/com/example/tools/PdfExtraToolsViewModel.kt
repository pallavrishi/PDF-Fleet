package com.example.tools

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.convert.PdfImageFormat
import com.example.core.SafeFileShareHelper
import com.example.manage.ManageFailureReason
import com.example.manage.ManagePdfInspectionResult
import com.example.manage.ManagePdfSource
import com.example.manage.PdfManageEngine
import com.example.ocr.OcrLanguage
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExtractImagesUiState(
    val source: ManagePdfSource? = null,
    val outputBaseName: String = "",
    val isImporting: Boolean = false,
    val isProcessing: Boolean = false,
    val noImagesFoundNotice: Boolean = false,
    val progress: Stage3cProgress? = null,
    val savedResult: Stage3cSavedResult? = null,
)

data class LongImageUiState(
    val source: ManagePdfSource? = null,
    val startPage: Int = 1,
    val endPage: Int = 1,
    val format: PdfImageFormat = PdfImageFormat.JPG,
    val outputFileName: String = "",
    val isImporting: Boolean = false,
    val isProcessing: Boolean = false,
    val progress: Stage3cProgress? = null,
    val savedResult: Stage3cSavedResult? = null,
) {
    val selectedPageCount: Int
        get() = if (source == null) 0 else (endPage - startPage + 1).coerceAtLeast(0)

    val exceedsSafeLimit: Boolean
        get() = selectedPageCount > LONG_IMAGE_MAX_PAGES

    val sourceExceedsSafeLimit: Boolean
        get() = (source?.pageCount ?: 0) > LONG_IMAGE_MAX_PAGES
}

data class PrintPdfUiState(
    val source: ManagePdfSource? = null,
    val isImporting: Boolean = false,
)

data class PdfToOfficeUiState(
    val target: OfficeConversionTarget = OfficeConversionTarget.WORD_DOCX,
    val source: ManagePdfSource? = null,
    val useOcrIfScanned: Boolean = true,
    val ocrLanguage: OcrLanguage = OcrLanguage.AUTO_BOTH,
    val outputFileName: String = "",
    val isImporting: Boolean = false,
    val isProcessing: Boolean = false,
    val progress: Stage3cProgress? = null,
    val savedResult: Stage3cSavedResult? = null,
)

class PdfExtraToolsViewModel(
    private val appContext: Context,
) : ViewModel() {

    private val manageEngine = PdfManageEngine(appContext)
    private val extractEngine = PdfExtractAndLongImageEngine(appContext)
    private val officeEngine = PdfToOfficeEngine(appContext)

    private val _extractImagesState = MutableStateFlow(ExtractImagesUiState())
    val extractImagesState: StateFlow<ExtractImagesUiState> = _extractImagesState.asStateFlow()

    private val _longImageState = MutableStateFlow(LongImageUiState())
    val longImageState: StateFlow<LongImageUiState> = _longImageState.asStateFlow()

    private val _printPdfState = MutableStateFlow(PrintPdfUiState())
    val printPdfState: StateFlow<PrintPdfUiState> = _printPdfState.asStateFlow()

    private val _officeState = MutableStateFlow(PdfToOfficeUiState())
    val officeState: StateFlow<PdfToOfficeUiState> = _officeState.asStateFlow()

    private val _events = MutableStateFlow<Stage3cEvent?>(null)
    val events: StateFlow<Stage3cEvent?> = _events.asStateFlow()

    private var activeJob: Job? = null

    fun consumeEvent() {
        _events.value = null
    }

    // ==================== EXTRACT IMAGES ====================

    fun startFreshExtractImages(localFile: File?) {
        activeJob?.cancel()
        cleanupSource(_extractImagesState.value.source)
        _extractImagesState.value = ExtractImagesUiState()
        if (localFile != null) {
            setExtractImagesSourceLocal(localFile)
        }
    }

    fun setExtractImagesSourceUri(uri: Uri) {
        activeJob?.cancel()
        viewModelScope.launch {
            _extractImagesState.update { it.copy(isImporting = true, noImagesFoundNotice = false) }
            handleExtractInspection(manageEngine.inspectPdfFromUri(uri))
        }
    }

    fun setExtractImagesSourceLocal(file: File) {
        activeJob?.cancel()
        viewModelScope.launch {
            _extractImagesState.update { it.copy(isImporting = true, noImagesFoundNotice = false) }
            handleExtractInspection(manageEngine.inspectLocalFile(file))
        }
    }

    private fun handleExtractInspection(res: ManagePdfInspectionResult) {
        when (res) {
            is ManagePdfInspectionResult.Success -> {
                cleanupSource(_extractImagesState.value.source)
                val base = extractEngine.sanitizeBaseName(res.source.displayName)
                _extractImagesState.update {
                    it.copy(
                        source = res.source,
                        outputBaseName = "${base}_extracted",
                        isImporting = false,
                        noImagesFoundNotice = false,
                    )
                }
            }
            is ManagePdfInspectionResult.PasswordProtected -> {
                deleteTempIfExternal(res.file)
                _extractImagesState.update { it.copy(isImporting = false) }
                _events.value = Stage3cEvent.Error(Stage3cFailureReason.PASSWORD_PROTECTED)
            }
            is ManagePdfInspectionResult.Failure -> {
                _extractImagesState.update { it.copy(isImporting = false) }
                _events.value = Stage3cEvent.Error(mapManageFailure(res.reason))
            }
        }
    }

    fun updateExtractImagesBaseName(name: String) {
        _extractImagesState.update { it.copy(outputBaseName = name) }
    }

    fun executeExtractImages(
        buildSubtitleNote: (Int) -> String,
        onSavedToDocuments: () -> Unit,
    ) {
        val state = _extractImagesState.value
        val source = state.source ?: return
        val baseName = state.outputBaseName.ifBlank {
            "${extractEngine.sanitizeBaseName(source.displayName)}_extracted"
        }

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _extractImagesState.update {
                it.copy(
                    isProcessing = true,
                    noImagesFoundNotice = false,
                    progress = Stage3cProgress(1, source.pageCount.coerceAtLeast(1)),
                )
            }
            try {
                when (
                    val outcome = extractEngine.extractEmbeddedImages(
                        sourceFile = source.file,
                        outputBaseName = baseName,
                        onProgress = { cur, tot ->
                            _extractImagesState.update { it.copy(progress = Stage3cProgress(cur, tot)) }
                        },
                    )
                ) {
                    is ExtractImagesOutcome.Success -> {
                        val first = outcome.savedFiles.first()
                        val uri = SafeFileShareHelper.getContentUri(appContext, first)
                        val mime = if (outcome.savedFiles.size == 1 && first.extension.equals("png", true)) {
                            "image/png"
                        } else if (outcome.savedFiles.size == 1) {
                            "image/jpeg"
                        } else {
                            "image/*"
                        }
                        onSavedToDocuments()
                        _extractImagesState.update {
                            it.copy(
                                isProcessing = false,
                                progress = null,
                                savedResult = Stage3cSavedResult(
                                    displayName = first.name,
                                    fileSizeBytes = outcome.savedFiles.sumOf { f -> f.length() },
                                    viewerUri = uri,
                                    shareFiles = outcome.savedFiles,
                                    mimeType = mime,
                                    isImage = true,
                                    createdCount = outcome.savedFiles.size,
                                    subtitleNote = buildSubtitleNote(outcome.savedFiles.size),
                                ),
                            )
                        }
                    }
                    is ExtractImagesOutcome.NoImagesFound -> {
                        _extractImagesState.update {
                            it.copy(
                                isProcessing = false,
                                progress = null,
                                noImagesFoundNotice = true,
                            )
                        }
                    }
                    is ExtractImagesOutcome.Failure -> {
                        _extractImagesState.update { it.copy(isProcessing = false, progress = null) }
                        _events.value = Stage3cEvent.Error(outcome.reason)
                    }
                }
            } catch (_: CancellationException) {
                _extractImagesState.update { it.copy(isProcessing = false, progress = null) }
                _events.value = Stage3cEvent.Cancelled
            }
        }
    }

    fun dismissExtractImagesSaved() {
        _extractImagesState.update { it.copy(savedResult = null) }
    }

    fun updateExtractImagesSavedFile(newFile: File) {
        val uri = runCatching { SafeFileShareHelper.getContentUri(appContext, newFile) }.getOrNull()
        _extractImagesState.update { state ->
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

    // ==================== SHARE AS LONG IMAGE ====================

    fun startFreshLongImage(localFile: File?) {
        activeJob?.cancel()
        cleanupSource(_longImageState.value.source)
        _longImageState.value = LongImageUiState()
        if (localFile != null) {
            setLongImageSourceLocal(localFile)
        }
    }

    fun setLongImageSourceUri(uri: Uri) {
        activeJob?.cancel()
        viewModelScope.launch {
            _longImageState.update { it.copy(isImporting = true) }
            handleLongImageInspection(manageEngine.inspectPdfFromUri(uri))
        }
    }

    fun setLongImageSourceLocal(file: File) {
        activeJob?.cancel()
        viewModelScope.launch {
            _longImageState.update { it.copy(isImporting = true) }
            handleLongImageInspection(manageEngine.inspectLocalFile(file))
        }
    }

    private fun handleLongImageInspection(res: ManagePdfInspectionResult) {
        when (res) {
            is ManagePdfInspectionResult.Success -> {
                cleanupSource(_longImageState.value.source)
                val base = extractEngine.sanitizeBaseName(res.source.displayName)
                val safeEnd = res.source.pageCount.coerceAtMost(LONG_IMAGE_MAX_PAGES)
                _longImageState.update {
                    it.copy(
                        source = res.source,
                        startPage = 1,
                        endPage = safeEnd,
                        outputFileName = "${base}_long",
                        isImporting = false,
                    )
                }
            }
            is ManagePdfInspectionResult.PasswordProtected -> {
                deleteTempIfExternal(res.file)
                _longImageState.update { it.copy(isImporting = false) }
                _events.value = Stage3cEvent.Error(Stage3cFailureReason.PASSWORD_PROTECTED)
            }
            is ManagePdfInspectionResult.Failure -> {
                _longImageState.update { it.copy(isImporting = false) }
                _events.value = Stage3cEvent.Error(mapManageFailure(res.reason))
            }
        }
    }

    fun setLongImageRange(startPage: Int, endPage: Int) {
        val total = _longImageState.value.source?.pageCount ?: 1
        val safeStart = startPage.coerceIn(1, total)
        val safeEnd = endPage.coerceIn(safeStart, total)
        _longImageState.update { it.copy(startPage = safeStart, endPage = safeEnd) }
    }

    fun setLongImageFormat(format: PdfImageFormat) {
        _longImageState.update { it.copy(format = format) }
    }

    fun updateLongImageFileName(name: String) {
        _longImageState.update { it.copy(outputFileName = name) }
    }

    fun executeLongImage(
        buildSubtitleNote: (Int) -> String,
        onSavedToDocuments: () -> Unit,
    ) {
        val state = _longImageState.value
        val source = state.source ?: return
        if (state.exceedsSafeLimit) {
            _events.value = Stage3cEvent.Error(Stage3cFailureReason.PAGE_LIMIT_EXCEEDED)
            return
        }
        val outName = state.outputFileName.ifBlank {
            "${extractEngine.sanitizeBaseName(source.displayName)}_long"
        }

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _longImageState.update {
                it.copy(
                    isProcessing = true,
                    progress = Stage3cProgress(1, state.selectedPageCount.coerceAtLeast(1)),
                )
            }
            try {
                when (
                    val outcome = extractEngine.createLongImage(
                        sourceFile = source.file,
                        startPageOneBased = state.startPage,
                        endPageOneBased = state.endPage,
                        format = state.format,
                        outputBaseName = outName,
                        onProgress = { cur, tot ->
                            _longImageState.update { it.copy(progress = Stage3cProgress(cur, tot)) }
                        },
                    )
                ) {
                    is LongImageOutcome.Success -> {
                        val uri = SafeFileShareHelper.getContentUri(appContext, outcome.savedFile)
                        onSavedToDocuments()
                        _longImageState.update {
                            it.copy(
                                isProcessing = false,
                                progress = null,
                                savedResult = Stage3cSavedResult(
                                    displayName = outcome.savedFile.name,
                                    fileSizeBytes = outcome.savedFile.length(),
                                    viewerUri = uri,
                                    shareFiles = listOf(outcome.savedFile),
                                    mimeType = state.format.mimeType,
                                    isImage = true,
                                    createdCount = 1,
                                    subtitleNote = buildSubtitleNote(outcome.stitchedPages),
                                ),
                            )
                        }
                    }
                    is LongImageOutcome.Failure -> {
                        _longImageState.update { it.copy(isProcessing = false, progress = null) }
                        _events.value = Stage3cEvent.Error(outcome.reason)
                    }
                }
            } catch (_: CancellationException) {
                _longImageState.update { it.copy(isProcessing = false, progress = null) }
                _events.value = Stage3cEvent.Cancelled
            }
        }
    }

    fun dismissLongImageSaved() {
        _longImageState.update { it.copy(savedResult = null) }
    }

    fun updateLongImageSavedFile(newFile: File) {
        val uri = runCatching { SafeFileShareHelper.getContentUri(appContext, newFile) }.getOrNull()
        _longImageState.update { state ->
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

    // ==================== PRINT PDF ====================

    fun startFreshPrintPdf(localFile: File?) {
        cleanupSource(_printPdfState.value.source)
        _printPdfState.value = PrintPdfUiState()
        if (localFile != null) {
            setPrintSourceLocal(localFile)
        }
    }

    fun setPrintSourceUri(uri: Uri) {
        viewModelScope.launch {
            _printPdfState.update { it.copy(isImporting = true) }
            handlePrintInspection(manageEngine.inspectPdfFromUri(uri))
        }
    }

    fun setPrintSourceLocal(file: File) {
        viewModelScope.launch {
            _printPdfState.update { it.copy(isImporting = true) }
            handlePrintInspection(manageEngine.inspectLocalFile(file))
        }
    }

    private fun handlePrintInspection(res: ManagePdfInspectionResult) {
        when (res) {
            is ManagePdfInspectionResult.Success -> {
                cleanupSource(_printPdfState.value.source)
                _printPdfState.update {
                    it.copy(source = res.source, isImporting = false)
                }
            }
            is ManagePdfInspectionResult.PasswordProtected -> {
                deleteTempIfExternal(res.file)
                _printPdfState.update { it.copy(isImporting = false) }
                _events.value = Stage3cEvent.Error(Stage3cFailureReason.PASSWORD_PROTECTED)
            }
            is ManagePdfInspectionResult.Failure -> {
                _printPdfState.update { it.copy(isImporting = false) }
                _events.value = Stage3cEvent.Error(mapManageFailure(res.reason))
            }
        }
    }

    // ==================== BASIC OFFICE CONVERSIONS ====================

    fun startFreshOfficeConvert(target: OfficeConversionTarget, localFile: File?) {
        activeJob?.cancel()
        cleanupSource(_officeState.value.source)
        _officeState.value = PdfToOfficeUiState(target = target)
        if (localFile != null) {
            setOfficeSourceLocal(localFile)
        }
    }

    fun setOfficeTarget(target: OfficeConversionTarget) {
        _officeState.update { state ->
            if (state.target == target) return@update state
            val updatedName = state.source?.let { src ->
                "${officeEngine.sanitizeBaseName(src.displayName)}_${target.suffix}"
            } ?: state.outputFileName
            state.copy(
                target = target,
                outputFileName = updatedName,
            )
        }
    }

    fun setOfficeSourceUri(uri: Uri) {
        activeJob?.cancel()
        viewModelScope.launch {
            _officeState.update { it.copy(isImporting = true) }
            handleOfficeInspection(manageEngine.inspectPdfFromUri(uri))
        }
    }

    fun setOfficeSourceLocal(file: File) {
        activeJob?.cancel()
        viewModelScope.launch {
            _officeState.update { it.copy(isImporting = true) }
            handleOfficeInspection(manageEngine.inspectLocalFile(file))
        }
    }

    private fun handleOfficeInspection(res: ManagePdfInspectionResult) {
        when (res) {
            is ManagePdfInspectionResult.Success -> {
                cleanupSource(_officeState.value.source)
                val base = officeEngine.sanitizeBaseName(res.source.displayName)
                val suffix = _officeState.value.target.suffix
                _officeState.update {
                    it.copy(
                        source = res.source,
                        outputFileName = "${base}_$suffix",
                        isImporting = false,
                    )
                }
            }
            is ManagePdfInspectionResult.PasswordProtected -> {
                deleteTempIfExternal(res.file)
                _officeState.update { it.copy(isImporting = false) }
                _events.value = Stage3cEvent.Error(Stage3cFailureReason.PASSWORD_PROTECTED)
            }
            is ManagePdfInspectionResult.Failure -> {
                _officeState.update { it.copy(isImporting = false) }
                _events.value = Stage3cEvent.Error(mapManageFailure(res.reason))
            }
        }
    }

    fun setUseOcrIfScanned(enabled: Boolean) {
        _officeState.update { it.copy(useOcrIfScanned = enabled) }
    }

    fun setOcrLanguage(language: OcrLanguage) {
        _officeState.update { it.copy(ocrLanguage = language) }
    }

    fun updateOfficeFileName(name: String) {
        _officeState.update { it.copy(outputFileName = name) }
    }

    fun executeOfficeConvert(
        pageLabelPrefix: String,
        buildSubtitleNote: (pages: Int, usedOcr: Boolean) -> String,
        onSavedToDocuments: () -> Unit,
    ) {
        val state = _officeState.value
        val source = state.source ?: return
        val outName = state.outputFileName.ifBlank {
            "${officeEngine.sanitizeBaseName(source.displayName)}_${state.target.suffix}"
        }

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _officeState.update {
                it.copy(
                    isProcessing = true,
                    progress = Stage3cProgress(1, source.pageCount.coerceAtLeast(1), isOcrPhase = false),
                )
            }
            try {
                when (
                    val outcome = officeEngine.convertPdfToOffice(
                        sourceFile = source.file,
                        target = state.target,
                        useOcrIfScanned = state.useOcrIfScanned,
                        ocrLanguage = state.ocrLanguage,
                        pageLabelPrefix = pageLabelPrefix,
                        outputBaseName = outName,
                        onProgress = { cur, tot, isOcr ->
                            _officeState.update {
                                it.copy(progress = Stage3cProgress(cur, tot, isOcrPhase = isOcr))
                            }
                        },
                    )
                ) {
                    is OfficeConvertOutcome.Success -> {
                        val uri = SafeFileShareHelper.getContentUri(appContext, outcome.savedFile)
                        onSavedToDocuments()
                        _officeState.update {
                            it.copy(
                                isProcessing = false,
                                progress = null,
                                savedResult = Stage3cSavedResult(
                                    displayName = outcome.savedFile.name,
                                    fileSizeBytes = outcome.savedFile.length(),
                                    viewerUri = uri,
                                    shareFiles = listOf(outcome.savedFile),
                                    mimeType = state.target.mimeType,
                                    isOffice = true,
                                    officeTarget = state.target,
                                    createdCount = 1,
                                    subtitleNote = buildSubtitleNote(outcome.pageCount, outcome.usedOcr),
                                ),
                            )
                        }
                    }
                    is OfficeConvertOutcome.Failure -> {
                        _officeState.update { it.copy(isProcessing = false, progress = null) }
                        _events.value = Stage3cEvent.Error(outcome.reason)
                    }
                }
            } catch (_: CancellationException) {
                _officeState.update { it.copy(isProcessing = false, progress = null) }
                _events.value = Stage3cEvent.Cancelled
            }
        }
    }

    fun dismissOfficeSaved() {
        _officeState.update { it.copy(savedResult = null) }
    }

    fun updateOfficeSavedFile(newFile: File) {
        val uri = runCatching { SafeFileShareHelper.getContentUri(appContext, newFile) }.getOrNull()
        _officeState.update { state ->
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

    fun cancelActiveJob() {
        activeJob?.cancel()
        activeJob = null
        _extractImagesState.update { it.copy(isProcessing = false, progress = null) }
        _longImageState.update { it.copy(isProcessing = false, progress = null) }
        _officeState.update { it.copy(isProcessing = false, progress = null) }
        _events.value = Stage3cEvent.Cancelled
    }

    private fun cleanupSource(source: ManagePdfSource?) {
        if (source != null && !source.isFromMyDocuments) {
            manageEngine.deleteTempFiles(listOf(source.file))
        }
    }

    private fun deleteTempIfExternal(file: File) {
        if (!file.absolutePath.startsWith(SafeFileShareHelper.getDocumentsDir(appContext).absolutePath)) {
            file.delete()
        }
    }

    private fun mapManageFailure(reason: ManageFailureReason): Stage3cFailureReason = when (reason) {
        ManageFailureReason.CORRUPTED_FILE -> Stage3cFailureReason.CORRUPTED_FILE
        ManageFailureReason.PASSWORD_PROTECTED,
        ManageFailureReason.ALREADY_PASSWORD_PROTECTED,
        ManageFailureReason.WRONG_PASSWORD,
        -> Stage3cFailureReason.PASSWORD_PROTECTED
        ManageFailureReason.LOW_STORAGE -> Stage3cFailureReason.LOW_STORAGE
        ManageFailureReason.SAVE_FAILED -> Stage3cFailureReason.SAVE_FAILED
        else -> Stage3cFailureReason.READ_FAILED
    }

    override fun onCleared() {
        activeJob?.cancel()
        cleanupSource(_extractImagesState.value.source)
        cleanupSource(_longImageState.value.source)
        cleanupSource(_printPdfState.value.source)
        cleanupSource(_officeState.value.source)
        officeEngine.close()
        super.onCleared()
    }

    class Factory(private val appContext: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(PdfExtraToolsViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return PdfExtraToolsViewModel(appContext) as T
        }
    }
}
