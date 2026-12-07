package com.example.editor

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.core.SafeFileShareHelper
import com.example.signature.SavedSignature
import com.example.signature.SignatureRepository
import com.example.signature.SignatureSaveOutcome
import com.example.signature.SignatureSourceType
import com.example.signature.SignatureStroke
import com.example.signature.TypedSignatureStyle
import com.example.tools.HeaderFooterConfig
import com.example.tools.PageNumberConfig
import com.example.tools.WatermarkType
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class PdfEditorViewModel(
    private val appContext: Context,
) : ViewModel() {

    companion object {
        private const val MAX_UNDO_STEPS = 40
        private const val AUTOSAVE_DEBOUNCE_MS = 450L
    }

    private val draftStore = PdfEditorDraftStore(appContext)
    private val engine = PdfEditorExportEngine(appContext, draftStore)
    private val pageEngine = EditorPageTransformEngine(appContext)
    private val signatureRepository = SignatureRepository(appContext)
    private val textDetector = PdfPageTextDetector(appContext)

    private val _uiState = MutableStateFlow(PdfEditorUiState())
    val uiState: StateFlow<PdfEditorUiState> = _uiState.asStateFlow()

    private val _events = MutableStateFlow<EditorEvent?>(null)
    val events: StateFlow<EditorEvent?> = _events.asStateFlow()

    private val undoStack = ArrayDeque<List<PdfEditorObject>>()
    private val redoStack = ArrayDeque<List<PdfEditorObject>>()
    private var openJob: Job? = null
    private var exportJob: Job? = null
    private var pageOpJob: Job? = null
    private var autosaveJob: Job? = null
    private var textDetectJob: Job? = null
    private var liveGestureCheckpointTaken = false

    fun consumeEvent() {
        _events.value = null
    }

    fun openEntryPicker() {
        openJob?.cancel()
        exportJob?.cancel()
        autosaveJob?.cancel()
        textDetectJob?.cancel()
        clearHistory()
        viewModelScope.launch {
            textDetector.clearCache()
            engine.closeSession()
            val draft = draftStore.findRecoverableDraft(sourceKey = null)
            _uiState.value = PdfEditorUiState(recoverableDraft = draft)
        }
    }

    fun openLocalFile(
        file: File,
        displayNameOverride: String? = null,
        initialPage: Int = 0,
    ) {
        openJob?.cancel()
        exportJob?.cancel()
        autosaveJob?.cancel()
        textDetectJob?.cancel()
        clearHistory()

        _uiState.value = PdfEditorUiState(isLoadingDocument = true)
        openJob = viewModelScope.launch {
            textDetector.clearCache()
            val sourceKey = "file:${file.name}:${file.length()}"
            val matchingDraft = draftStore.findRecoverableDraft(sourceKey)
            when (val outcome = engine.openFromLocalFile(file, displayNameOverride)) {
                is EditorOpenOutcome.Success -> {
                    val session = outcome.session
                    val safePage = initialPage.coerceIn(0, (session.pageCount - 1).coerceAtLeast(0))
                    val savedSigs = signatureRepository.loadSignatures()
                    _uiState.value = PdfEditorUiState(
                        session = session,
                        currentPage = safePage,
                        savedSignatures = savedSigs,
                        outputFileName = buildDefaultOutputName(session.sourceDisplayName),
                        recoverableDraft = matchingDraft,
                    )
                }

                is EditorOpenOutcome.Failure -> {
                    _uiState.value = PdfEditorUiState(isLoadingDocument = false)
                    _events.value = EditorEvent.Error(outcome.reason)
                }
            }
        }
    }

    fun openFromUri(uri: Uri) {
        openJob?.cancel()
        exportJob?.cancel()
        autosaveJob?.cancel()
        textDetectJob?.cancel()
        clearHistory()

        _uiState.value = PdfEditorUiState(isLoadingDocument = true)
        openJob = viewModelScope.launch {
            textDetector.clearCache()
            when (val outcome = engine.openFromUri(uri)) {
                is EditorOpenOutcome.Success -> {
                    val session = outcome.session
                    val matchingDraft = draftStore.findRecoverableDraft(session.sourceKey)
                        ?.takeIf { it.draftId != session.draftId }
                    val savedSigs = signatureRepository.loadSignatures()
                    _uiState.value = PdfEditorUiState(
                        session = session,
                        currentPage = 0,
                        savedSignatures = savedSigs,
                        outputFileName = buildDefaultOutputName(session.sourceDisplayName),
                        recoverableDraft = matchingDraft,
                    )
                }

                is EditorOpenOutcome.Failure -> {
                    _uiState.value = PdfEditorUiState(isLoadingDocument = false)
                    _events.value = EditorEvent.Error(outcome.reason)
                }
            }
        }
    }

    fun refreshSavedSignatures() {
        viewModelScope.launch {
            val sigs = signatureRepository.loadSignatures()
            _uiState.update { it.copy(savedSignatures = sigs) }
        }
    }

    fun resumeRecoverableDraft() {
        val summary = _uiState.value.recoverableDraft ?: return
        openJob?.cancel()
        autosaveJob?.cancel()
        clearHistory()
        _uiState.update { it.copy(isLoadingDocument = true, recoverableDraft = null) }

        openJob = viewModelScope.launch {
            val loaded = draftStore.loadDraft(summary.draftId)
            if (loaded == null) {
                draftStore.deleteDraft(summary.draftId)
                _uiState.update { it.copy(isLoadingDocument = false) }
                _events.value = EditorEvent.Error(EditorFailureReason.READ_FAILED)
                return@launch
            }
            when (val outcome = engine.openExistingDraft(loaded)) {
                is EditorOpenOutcome.Success -> {
                    val session = outcome.session
                    val safePage = loaded.currentPage.coerceIn(0, (session.pageCount - 1).coerceAtLeast(0))
                    val savedSigs = signatureRepository.loadSignatures()
                    _uiState.value = PdfEditorUiState(
                        session = session,
                        currentPage = safePage,
                        objects = loaded.objects,
                        watermark = loaded.watermark,
                        pageNumbers = loaded.pageNumbers,
                        headerFooter = loaded.headerFooter,
                        savedSignatures = savedSigs,
                        hasPageStructuralChanges = loaded.hasPageStructuralChanges,
                        hasUnsavedChanges = loaded.objects.isNotEmpty() ||
                            loaded.watermark.enabled ||
                            loaded.pageNumbers.enabled ||
                            loaded.headerFooter.hasActiveContent ||
                            loaded.hasPageStructuralChanges,
                        lastAutosaveMs = loaded.updatedAtMs,
                        outputFileName = buildDefaultOutputName(session.sourceDisplayName),
                        recoverableDraft = null,
                    )
                    _events.value = EditorEvent.DraftRecovered
                }

                is EditorOpenOutcome.Failure -> {
                    _uiState.update { it.copy(isLoadingDocument = false) }
                    _events.value = EditorEvent.Error(outcome.reason)
                }
            }
        }
    }

    fun discardRecoverableDraft() {
        val summary = _uiState.value.recoverableDraft ?: return
        _uiState.update { it.copy(recoverableDraft = null) }
        viewModelScope.launch {
            draftStore.deleteDraft(summary.draftId)
        }
    }

    fun discardActiveDraftAndClose() {
        val draftId = _uiState.value.session?.draftId
        autosaveJob?.cancel()
        exportJob?.cancel()
        pageOpJob?.cancel()
        clearHistory()
        viewModelScope.launch {
            engine.closeSession()
            if (draftId != null) {
                draftStore.deleteDraft(draftId)
            }
        }
        _uiState.value = PdfEditorUiState()
    }

    fun keepDraftAndFlush() {
        val state = _uiState.value
        val session = state.session ?: return
        autosaveJob?.cancel()
        if (state.objects.isEmpty() &&
            !state.watermark.enabled &&
            !state.pageNumbers.enabled &&
            !state.headerFooter.hasActiveContent &&
            !state.hasPageStructuralChanges
        ) {
            viewModelScope.launch { draftStore.deleteDraft(session.draftId) }
            return
        }
        viewModelScope.launch {
            val savedAt = draftStore.saveDraft(
                session = session,
                currentPage = state.currentPage,
                objects = state.objects,
                watermark = state.watermark,
                pageNumbers = state.pageNumbers,
                headerFooter = state.headerFooter,
                hasPageStructuralChanges = state.hasPageStructuralChanges,
            )
            _uiState.update { it.copy(lastAutosaveMs = savedAt) }
        }
    }

    fun selectTab(tab: EditorTab) {
        if (tab == EditorTab.SIGN) {
            refreshSavedSignatures()
        }
        _uiState.update { state ->
            val nextTool = when (tab) {
                EditorTab.EDIT -> if (isAnnotateOnlyTool(state.activeTool)) EditorTool.SELECT else state.activeTool
                EditorTab.ANNOTATE -> if (isEditOnlyTool(state.activeTool)) EditorTool.HIGHLIGHT else state.activeTool
                else -> EditorTool.SELECT
            }
            state.copy(
                activeTab = tab,
                activeTool = nextTool,
                selectedObjectId = if (nextTool == EditorTool.SELECT) state.selectedObjectId else null,
            )
        }
    }

    fun selectTool(tool: EditorTool) {
        _uiState.update { state ->
            state.copy(
                activeTool = tool,
                selectedObjectId = if (tool == EditorTool.SELECT) state.selectedObjectId else null,
            )
        }
    }

    fun goToPage(pageIndex: Int) {
        val session = _uiState.value.session ?: return
        val clamped = pageIndex.coerceIn(0, (session.pageCount - 1).coerceAtLeast(0))
        if (clamped == _uiState.value.currentPage) return
        _uiState.update {
            it.copy(
                currentPage = clamped,
                selectedObjectId = null,
            )
        }
        scheduleAutosave()
    }

    fun updateZoomScale(scale: Float) {
        val clamped = scale.coerceIn(1f, 3.5f)
        _uiState.update { it.copy(zoomScale = clamped) }
    }

    fun updateStyle(transform: (EditorToolStyle) -> EditorToolStyle) {
        _uiState.update { state ->
            val updatedStyle = transform(state.style)
            state.copy(style = updatedStyle)
        }
    }

    fun selectObject(id: String?) {
        _uiState.update { state ->
            val selected = id?.let { target -> state.objects.firstOrNull { it.id == target } }
            val syncedStyle = when (selected) {
                is TextBoxObject -> state.style.copy(
                    fontFamily = selected.fontFamily,
                    fontSizePt = selected.fontSizePt,
                    textColorArgb = selected.textColorArgb,
                    isBold = selected.isBold,
                    isItalic = selected.isItalic,
                    textAlign = selected.alignment,
                    textBackgroundArgb = if (!selected.isOverlayCover) selected.backgroundColorArgb else state.style.textBackgroundArgb,
                    overlayCoverColorArgb = if (selected.isOverlayCover) selected.backgroundColorArgb else state.style.overlayCoverColorArgb,
                )

                is ShapeObject -> state.style.copy(
                    shapeColorArgb = selected.colorArgb,
                    shapeStrokePt = selected.strokeWidthPt,
                )

                is MarkupObject -> state.style.copy(
                    markupColorArgb = selected.colorArgb,
                )

                is FreehandStrokeObject -> state.style.copy(
                    penColorArgb = selected.colorArgb,
                    penSizePt = selected.strokeWidthPt,
                )

                else -> state.style
            }
            state.copy(
                selectedObjectId = id,
                style = syncedStyle,
            )
        }
    }

    fun openAddTextDialog(normX: Float, normY: Float, isOverlayCover: Boolean) {
        val state = _uiState.value
        val style = state.style
        _uiState.update {
            it.copy(
                pendingNoTextFoundAt = null,
                pendingTextDialog = PendingTextDialogRequest(
                    existingObjectId = null,
                    isOverlayCover = isOverlayCover,
                    pageIndex = state.currentPage,
                    normX = normX.coerceIn(0.02f, 0.85f),
                    normY = normY.coerceIn(0.02f, 0.88f),
                    initialText = "",
                    fontFamily = style.fontFamily,
                    fontSizePt = style.fontSizePt,
                    textColorArgb = style.textColorArgb,
                    backgroundColorArgb = if (isOverlayCover) {
                        style.overlayCoverColorArgb
                    } else {
                        style.textBackgroundArgb
                    },
                    isBold = style.isBold,
                    isItalic = style.isItalic,
                    alignment = style.textAlign,
                ),
            )
        }
    }

    /**
     * Handles a tap on the PDF page while Edit Text (overlay mode) is active:
     * 1. If the tap hits an already-placed text overlay object, reopens it for editing.
     * 2. Otherwise inspects the PDF text layer (and falls back to on-device OCR for scanned
     *    pages / image-rendered Hindi text), samples the page background & text colour,
     *    and opens the text editor pre-filled with the original text and matched style.
     * 3. If no text is found at the tap point, prompts the user and offers "Add Text" instead.
     */
    fun handleEditTextTap(normX: Float, normY: Float) {
        val state = _uiState.value
        val session = state.session ?: return
        val pageIndex = state.currentPage

        // 1. If tapping an already-created TextBoxObject on this page, edit it directly.
        val existingHit = state.objects
            .filterIsInstance<TextBoxObject>()
            .lastOrNull { obj ->
                obj.pageIndex == pageIndex &&
                    normX in obj.x..(obj.x + obj.width) &&
                    normY in obj.y..(obj.y + obj.height)
            }
        if (existingHit != null) {
            openEditExistingTextDialog(existingHit.id)
            return
        }

        textDetectJob?.cancel()
        _uiState.update {
            it.copy(
                isDetectingText = true,
                pendingNoTextFoundAt = null,
            )
        }

        val revision = state.sessionRevision
        val pageDims = session.pageDimensions.getOrNull(pageIndex)
        val pageW = pageDims?.widthPt ?: 595f
        val pageH = pageDims?.heightPt ?: 842f

        textDetectJob = viewModelScope.launch {
            try {
                val hit = textDetector.detectTextAt(
                    pdfFile = session.workingPdfFile,
                    sessionRevision = revision,
                    pageIndex = pageIndex,
                    pageDimensions = pageDims,
                    normX = normX,
                    normY = normY,
                    renderPage = { pIdx, widthPx -> engine.renderPage(pIdx, widthPx) },
                )

                // Ignore stale result if document/page changed while detecting
                val latest = _uiState.value
                if (latest.session?.draftId != session.draftId || latest.currentPage != pageIndex) {
                    _uiState.update { it.copy(isDetectingText = false) }
                    return@launch
                }

                if (hit == null) {
                    _uiState.update {
                        it.copy(
                            isDetectingText = false,
                            pendingNoTextFoundAt = NormalizedPoint(
                                x = normX.coerceIn(0.02f, 0.90f),
                                y = normY.coerceIn(0.02f, 0.90f),
                            ),
                        )
                    }
                    return@launch
                }

                // Pad the detected bounding box slightly so the background-coloured cover
                // completely hides original glyphs, ascenders, descenders, and Hindi matras.
                val padX = max(0.008f, 3f / pageW)
                val padTop = max(0.004f, 2f / pageH)
                val padBottom = max(0.005f, 3f / pageH)
                val coverX = (hit.left - padX).coerceIn(0f, 0.92f)
                val coverY = (hit.top - padTop).coerceIn(0f, 0.94f)
                val coverW = (hit.right - hit.left + padX * 2f).coerceIn(0.08f, (1f - coverX).coerceAtLeast(0.08f))
                val coverH = (hit.bottom - hit.top + padTop + padBottom).coerceIn(0.024f, (1f - coverY).coerceAtLeast(0.024f))

                _uiState.update {
                    it.copy(
                        isDetectingText = false,
                        pendingNoTextFoundAt = null,
                        pendingTextDialog = PendingTextDialogRequest(
                            existingObjectId = null,
                            isOverlayCover = true,
                            pageIndex = pageIndex,
                            normX = coverX,
                            normY = coverY,
                            initialWidth = coverW,
                            initialHeight = coverH,
                            detectedSource = hit.source,
                            initialText = hit.text,
                            fontFamily = hit.fontFamily,
                            fontSizePt = hit.fontSizePt.coerceIn(8f, 48f),
                            textColorArgb = hit.textColorArgb,
                            backgroundColorArgb = hit.backgroundColorArgb,
                            isBold = hit.isBold,
                            isItalic = hit.isItalic,
                            alignment = EditorTextAlign.LEFT,
                        ),
                    )
                }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(isDetectingText = false) }
            } catch (_: Throwable) {
                _uiState.update {
                    it.copy(
                        isDetectingText = false,
                        pendingNoTextFoundAt = NormalizedPoint(
                            x = normX.coerceIn(0.02f, 0.90f),
                            y = normY.coerceIn(0.02f, 0.90f),
                        ),
                    )
                }
            }
        }
    }

    fun dismissNoTextFoundPrompt() {
        _uiState.update { it.copy(pendingNoTextFoundAt = null) }
    }

    fun convertNoTextPromptToAddText() {
        val point = _uiState.value.pendingNoTextFoundAt ?: return
        _uiState.update {
            it.copy(
                activeTool = EditorTool.ADD_TEXT,
                pendingNoTextFoundAt = null,
            )
        }
        openAddTextDialog(point.x, point.y, isOverlayCover = false)
    }

    fun openEditExistingTextDialog(objectId: String) {
        val obj = _uiState.value.objects.firstOrNull { it.id == objectId } as? TextBoxObject ?: return
        _uiState.update {
            it.copy(
                pendingTextDialog = PendingTextDialogRequest(
                    existingObjectId = obj.id,
                    isOverlayCover = obj.isOverlayCover,
                    pageIndex = obj.pageIndex,
                    normX = obj.x,
                    normY = obj.y,
                    initialWidth = obj.width,
                    initialHeight = obj.height,
                    initialText = obj.text,
                    fontFamily = obj.fontFamily,
                    fontSizePt = obj.fontSizePt,
                    textColorArgb = obj.textColorArgb,
                    backgroundColorArgb = obj.backgroundColorArgb,
                    isBold = obj.isBold,
                    isItalic = obj.isItalic,
                    alignment = obj.alignment,
                ),
            )
        }
    }

    fun dismissTextDialog() {
        _uiState.update { it.copy(pendingTextDialog = null) }
    }

    fun confirmTextDialog(
        text: String,
        fontFamily: EditorFontFamily,
        fontSizePt: Float,
        textColorArgb: Int,
        backgroundColorArgb: Int,
        isBold: Boolean,
        isItalic: Boolean,
        alignment: EditorTextAlign,
    ) {
        val req = _uiState.value.pendingTextDialog ?: return
        val trimmed = text.trimEnd()
        if (trimmed.isBlank()) {
            dismissTextDialog()
            return
        }

        val pageDims = _uiState.value.session?.pageDimensions?.getOrNull(req.pageIndex)
        val pageW = pageDims?.widthPt ?: 595f
        val pageH = pageDims?.heightPt ?: 842f

        val lines = trimmed.split("\n")
        val hasDevanagari = trimmed.any { it in '\u0900'..'\u097F' }
        val charFactor = if (hasDevanagari) 0.66f else 0.60f
        val lineFactor = if (hasDevanagari) 1.52f else 1.38f
        val padW = if (req.initialWidth != null) 12f else 24f
        val padH = if (req.initialHeight != null) 8f else 16f

        val longestChars = lines.maxOfOrNull { it.length } ?: 10
        val estW = ((longestChars * fontSizePt * charFactor + padW) / pageW)
            .coerceIn(if (req.initialWidth != null) 0.08f else 0.18f, 0.94f)
        val estH = ((lines.size * fontSizePt * lineFactor + padH) / pageH)
            .coerceIn(if (req.initialHeight != null) 0.024f else 0.05f, 0.65f)

        val safeBg = if (req.isOverlayCover && android.graphics.Color.alpha(backgroundColorArgb) == 0) {
            0xFFFFFFFF.toInt()
        } else {
            backgroundColorArgb
        }

        commitMutation(
            nextStyle = _uiState.value.style.copy(
                fontFamily = fontFamily,
                fontSizePt = fontSizePt,
                textColorArgb = textColorArgb,
                isBold = isBold,
                isItalic = isItalic,
                textAlign = alignment,
                textBackgroundArgb = if (!req.isOverlayCover) safeBg else _uiState.value.style.textBackgroundArgb,
                overlayCoverColorArgb = if (req.isOverlayCover) safeBg else _uiState.value.style.overlayCoverColorArgb,
            ),
            selectIdAfter = req.existingObjectId,
            switchToSelect = true,
            clearDialogs = true,
        ) { current ->
            if (req.existingObjectId != null) {
                current.map { obj ->
                    if (obj.id == req.existingObjectId && obj is TextBoxObject) {
                        val maxW = (1f - obj.x).coerceAtLeast(0.08f)
                        val maxH = (1f - obj.y).coerceAtLeast(0.024f)
                        obj.copy(
                            text = trimmed,
                            fontFamily = fontFamily,
                            fontSizePt = fontSizePt,
                            textColorArgb = textColorArgb,
                            backgroundColorArgb = safeBg,
                            isBold = isBold,
                            isItalic = isItalic,
                            alignment = alignment,
                            width = max(obj.width, estW.coerceAtMost(maxW)).coerceAtMost(maxW),
                            height = max(obj.height, estH.coerceAtMost(maxH)).coerceAtMost(maxH),
                        )
                    } else {
                        obj
                    }
                }
            } else if (req.isOverlayCover && req.initialWidth != null && req.initialHeight != null) {
                // Anchor directly over the detected original text and guarantee the cover rectangle
                // is at least as large as the original text bounding box (even if edited text is shorter).
                val safeX = req.normX.coerceIn(0f, 0.92f)
                val safeY = req.normY.coerceIn(0f, 0.94f)
                val availW = (1f - safeX).coerceAtLeast(0.08f)
                val availH = (1f - safeY).coerceAtLeast(0.024f)
                val coverW = max(req.initialWidth, estW).coerceIn(req.initialWidth.coerceAtMost(availW), availW)
                val coverH = max(req.initialHeight, estH).coerceIn(req.initialHeight.coerceAtMost(availH), availH)
                val newObj = TextBoxObject(
                    id = UUID.randomUUID().toString(),
                    pageIndex = req.pageIndex,
                    x = safeX,
                    y = safeY,
                    width = coverW,
                    height = coverH,
                    text = trimmed,
                    fontFamily = fontFamily,
                    fontSizePt = fontSizePt,
                    textColorArgb = textColorArgb,
                    isBold = isBold,
                    isItalic = isItalic,
                    alignment = alignment,
                    backgroundColorArgb = safeBg,
                    isOverlayCover = true,
                )
                current + newObj
            } else {
                val clampedW = estW.coerceAtMost(0.82f)
                val clampedH = estH.coerceAtMost(0.55f)
                val safeX = req.normX.coerceIn(0.02f, (0.98f - clampedW).coerceAtLeast(0.02f))
                val safeY = req.normY.coerceIn(0.02f, (0.98f - clampedH).coerceAtLeast(0.02f))
                val newObj = TextBoxObject(
                    id = UUID.randomUUID().toString(),
                    pageIndex = req.pageIndex,
                    x = safeX,
                    y = safeY,
                    width = clampedW,
                    height = clampedH,
                    text = trimmed,
                    fontFamily = fontFamily,
                    fontSizePt = fontSizePt,
                    textColorArgb = textColorArgb,
                    isBold = isBold,
                    isItalic = isItalic,
                    alignment = alignment,
                    backgroundColorArgb = safeBg,
                    isOverlayCover = req.isOverlayCover,
                )
                current + newObj
            }
        }
    }

    fun applyStyleToSelectedObject(transform: (PdfEditorObject) -> PdfEditorObject) {
        val selectedId = _uiState.value.selectedObjectId ?: return
        commitMutation(selectIdAfter = selectedId) { current ->
            current.map { if (it.id == selectedId) transform(it) else it }
        }
    }

    fun addImageFromGalleryUri(uri: Uri) {
        val state = _uiState.value
        val session = state.session ?: return
        viewModelScope.launch {
            val imported = draftStore.importGalleryImageForDraft(session.draftId, uri)
            if (imported == null) {
                _events.value = EditorEvent.Error(EditorFailureReason.IMAGE_READ_FAILED)
                return@launch
            }
            val (fileName, imgAspect) = imported
            val pageAspect = session.pageDimensions.getOrNull(state.currentPage)?.aspectRatio ?: 0.707f
            val normW = 0.38f
            val normH = ((normW * pageAspect) / imgAspect).coerceIn(0.08f, 0.55f)
            val adjW = if (normH >= 0.55f) ((normH * imgAspect) / pageAspect).coerceIn(0.12f, 0.72f) else normW

            val newObj = ImageObject(
                id = UUID.randomUUID().toString(),
                pageIndex = state.currentPage,
                x = (0.5f - adjW / 2f).coerceIn(0.04f, 0.9f),
                y = (0.45f - normH / 2f).coerceIn(0.04f, 0.85f),
                width = adjW,
                height = normH,
                rotationDeg = 0f,
                imageFileName = fileName,
            )

            commitMutation(
                selectIdAfter = newObj.id,
                switchToSelect = true,
            ) { current -> current + newObj }
        }
    }

    fun addShape(
        shapeType: EditorShapeType,
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
    ) {
        val state = _uiState.value
        val dx = abs(endX - startX)
        val dy = abs(endY - startY)
        val finalEndX: Float
        val finalEndY: Float
        if (dx < 0.025f && dy < 0.025f) {
            // Single tap -> drop default clean shape centered near tap
            finalEndX = (startX + 0.24f).coerceAtMost(0.95f)
            finalEndY = when (shapeType) {
                EditorShapeType.LINE, EditorShapeType.ARROW -> startY
                else -> (startY + 0.14f).coerceAtMost(0.95f)
            }
        } else {
            finalEndX = endX.coerceIn(0.01f, 0.99f)
            finalEndY = endY.coerceIn(0.01f, 0.99f)
        }

        val newShape = ShapeObject(
            id = UUID.randomUUID().toString(),
            pageIndex = state.currentPage,
            shapeType = shapeType,
            startX = startX.coerceIn(0.01f, 0.99f),
            startY = startY.coerceIn(0.01f, 0.99f),
            endX = finalEndX,
            endY = finalEndY,
            colorArgb = state.style.shapeColorArgb,
            strokeWidthPt = state.style.shapeStrokePt,
        )
        commitMutation(
            selectIdAfter = newShape.id,
            switchToSelect = true,
        ) { current -> current + newShape }
    }

    fun addMarkup(
        markupType: EditorMarkupType,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
    ) {
        val state = _uiState.value
        val bounds = computeMarkupNormalizedBounds(markupType, x1, y1, x2, y2)
        val newMarkup = MarkupObject(
            id = UUID.randomUUID().toString(),
            pageIndex = state.currentPage,
            markupType = markupType,
            x = bounds.left,
            y = bounds.top,
            width = (bounds.right - bounds.left).coerceAtLeast(0.03f),
            height = (bounds.bottom - bounds.top).coerceAtLeast(0.02f),
            colorArgb = state.style.markupColorArgb,
        )
        commitMutation(selectIdAfter = newMarkup.id) { current -> current + newMarkup }
    }

    fun addFreehandStroke(points: List<NormalizedPoint>) {
        if (points.size < 2) return
        val state = _uiState.value
        val simplified = simplifyStrokePoints(points)
        if (simplified.size < 2) return
        val stroke = FreehandStrokeObject(
            id = UUID.randomUUID().toString(),
            pageIndex = state.currentPage,
            points = simplified,
            colorArgb = state.style.penColorArgb,
            strokeWidthPt = state.style.penSizePt,
        )
        commitMutation(selectIdAfter = null) { current -> current + stroke }
    }

    fun startLiveGesture() {
        liveGestureCheckpointTaken = false
    }

    private fun ensureLiveGestureCheckpoint() {
        if (!liveGestureCheckpointTaken) {
            pushUndoSnapshot(_uiState.value.objects)
            liveGestureCheckpointTaken = true
        }
    }

    fun finishLiveGesture() {
        if (liveGestureCheckpointTaken) {
            liveGestureCheckpointTaken = false
            _uiState.update {
                it.copy(
                    canUndo = undoStack.isNotEmpty(),
                    canRedo = redoStack.isNotEmpty(),
                    hasUnsavedChanges = true,
                )
            }
            scheduleAutosave()
        }
    }

    fun eraseStrokesAtLive(normX: Float, normY: Float, hitRadiusNorm: Float = 0.032f) {
        val state = _uiState.value
        val pageIdx = state.currentPage
        val hitIds = state.objects
            .filterIsInstance<FreehandStrokeObject>()
            .filter { it.pageIndex == pageIdx && isPointNearStroke(normX, normY, it, hitRadiusNorm) }
            .map { it.id }
            .toSet()

        if (hitIds.isEmpty()) return
        ensureLiveGestureCheckpoint()
        _uiState.update { s ->
            s.copy(
                objects = s.objects.filterNot { hitIds.contains(it.id) },
                selectedObjectId = if (s.selectedObjectId in hitIds) null else s.selectedObjectId,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                hasUnsavedChanges = true,
            )
        }
    }

    fun moveObjectLive(objectId: String, dx: Float, dy: Float) {
        if (dx == 0f && dy == 0f) return
        ensureLiveGestureCheckpoint()
        _uiState.update { state ->
            state.copy(
                objects = state.objects.map { obj ->
                    if (obj.id != objectId) return@map obj
                    when (obj) {
                        is TextBoxObject -> obj.copy(
                            x = (obj.x + dx).coerceIn(0f, (1f - obj.width).coerceAtLeast(0f)),
                            y = (obj.y + dy).coerceIn(0f, (1f - obj.height).coerceAtLeast(0f)),
                        )

                        is ImageObject -> obj.copy(
                            x = (obj.x + dx).coerceIn(0f, (1f - obj.width).coerceAtLeast(0f)),
                            y = (obj.y + dy).coerceIn(0f, (1f - obj.height).coerceAtLeast(0f)),
                        )

                        is StampObject -> obj.copy(
                            x = (obj.x + dx).coerceIn(0f, (1f - obj.width).coerceAtLeast(0f)),
                            y = (obj.y + dy).coerceIn(0f, (1f - obj.height).coerceAtLeast(0f)),
                        )

                        is ShapeObject -> {
                            val minDx = -obj.minX
                            val maxDx = (1f - obj.maxX).coerceAtLeast(minDx)
                            val minDy = -obj.minY
                            val maxDy = (1f - obj.maxY).coerceAtLeast(minDy)
                            val cdx = dx.coerceIn(minDx, maxDx)
                            val cdy = dy.coerceIn(minDy, maxDy)
                            obj.copy(
                                startX = obj.startX + cdx,
                                startY = obj.startY + cdy,
                                endX = obj.endX + cdx,
                                endY = obj.endY + cdy,
                            )
                        }

                        is MarkupObject -> obj.copy(
                            x = (obj.x + dx).coerceIn(0f, (1f - obj.width).coerceAtLeast(0f)),
                            y = (obj.y + dy).coerceIn(0f, (1f - obj.height).coerceAtLeast(0f)),
                        )

                        is FreehandStrokeObject -> {
                            val b = obj.bounds()
                            val minDx = -b.left
                            val maxDx = (1f - b.right).coerceAtLeast(minDx)
                            val minDy = -b.top
                            val maxDy = (1f - b.bottom).coerceAtLeast(minDy)
                            val cdx = dx.coerceIn(minDx, maxDx)
                            val cdy = dy.coerceIn(minDy, maxDy)
                            obj.copy(
                                points = obj.points.map { NormalizedPoint(it.x + cdx, it.y + cdy) },
                            )
                        }

                        is CommentNoteObject -> obj.copy(
                            x = (obj.x + dx).coerceIn(0.03f, 0.97f),
                            y = (obj.y + dy).coerceIn(0.03f, 0.97f),
                        )
                    }
                },
            )
        }
    }

    fun resizeObjectLive(objectId: String, dw: Float, dh: Float) {
        if (dw == 0f && dh == 0f) return
        ensureLiveGestureCheckpoint()
        _uiState.update { state ->
            state.copy(
                objects = state.objects.map { obj ->
                    if (obj.id != objectId) return@map obj
                    when (obj) {
                        is TextBoxObject -> obj.copy(
                            width = (obj.width + dw).coerceIn(0.08f, (1f - obj.x).coerceAtLeast(0.08f)),
                            height = (obj.height + dh).coerceIn(0.035f, (1f - obj.y).coerceAtLeast(0.035f)),
                        )

                        is ImageObject -> obj.copy(
                            width = (obj.width + dw).coerceIn(0.06f, (1f - obj.x).coerceAtLeast(0.06f)),
                            height = (obj.height + dh).coerceIn(0.05f, (1f - obj.y).coerceAtLeast(0.05f)),
                        )

                        is StampObject -> obj.copy(
                            width = (obj.width + dw).coerceIn(0.12f, (1f - obj.x).coerceAtLeast(0.12f)),
                            height = (obj.height + dh).coerceIn(0.045f, (1f - obj.y).coerceAtLeast(0.045f)),
                        )

                        is ShapeObject -> obj.copy(
                            endX = (obj.endX + dw).coerceIn(0.01f, 0.99f),
                            endY = (obj.endY + dh).coerceIn(0.01f, 0.99f),
                        )

                        is MarkupObject -> obj.copy(
                            width = (obj.width + dw).coerceIn(0.04f, (1f - obj.x).coerceAtLeast(0.04f)),
                            height = (obj.height + dh).coerceIn(0.018f, (1f - obj.y).coerceAtLeast(0.018f)),
                        )

                        else -> obj
                    }
                },
            )
        }
    }

    fun rotateImageLive(objectId: String, newRotationDeg: Float) {
        ensureLiveGestureCheckpoint()
        val normalized = ((newRotationDeg % 360f) + 360f) % 360f
        _uiState.update { state ->
            state.copy(
                objects = state.objects.map { obj ->
                    when {
                        obj.id == objectId && obj is ImageObject -> obj.copy(rotationDeg = normalized)
                        obj.id == objectId && obj is StampObject -> obj.copy(rotationDeg = normalized)
                        else -> obj
                    }
                },
            )
        }
    }

    fun rotateSelectedImageBy(deltaDeg: Float) {
        val selected = _uiState.value.selectedObject ?: return
        when (selected) {
            is ImageObject -> {
                val nextDeg = ((selected.rotationDeg + deltaDeg) % 360f + 360f) % 360f
                commitMutation(selectIdAfter = selected.id) { current ->
                    current.map { if (it.id == selected.id && it is ImageObject) it.copy(rotationDeg = nextDeg) else it }
                }
            }
            is StampObject -> {
                val nextDeg = ((selected.rotationDeg + deltaDeg) % 360f + 360f) % 360f
                commitMutation(selectIdAfter = selected.id) { current ->
                    current.map { if (it.id == selected.id && it is StampObject) it.copy(rotationDeg = nextDeg) else it }
                }
            }
            else -> Unit
        }
    }

    fun openAddCommentDialog(normX: Float, normY: Float) {
        val state = _uiState.value
        _uiState.update {
            it.copy(
                pendingCommentDialog = PendingCommentDialogRequest(
                    existingCommentId = null,
                    pageIndex = state.currentPage,
                    normX = normX.coerceIn(0.04f, 0.96f),
                    normY = normY.coerceIn(0.04f, 0.96f),
                    initialText = "",
                    colorArgb = state.style.commentColorArgb,
                ),
            )
        }
    }

    fun openViewCommentDialog(commentId: String) {
        val comment = _uiState.value.objects.firstOrNull { it.id == commentId } as? CommentNoteObject ?: return
        _uiState.update {
            it.copy(
                selectedObjectId = comment.id,
                pendingCommentDialog = PendingCommentDialogRequest(
                    existingCommentId = comment.id,
                    pageIndex = comment.pageIndex,
                    normX = comment.x,
                    normY = comment.y,
                    initialText = comment.text,
                    colorArgb = comment.colorArgb,
                    createdAtMs = comment.createdAtMs,
                ),
            )
        }
    }

    fun dismissCommentDialog() {
        _uiState.update { it.copy(pendingCommentDialog = null) }
    }

    fun confirmCommentDialog(text: String, colorArgb: Int) {
        val req = _uiState.value.pendingCommentDialog ?: return
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            dismissCommentDialog()
            return
        }
        val targetId = req.existingCommentId ?: UUID.randomUUID().toString()
        commitMutation(
            nextStyle = _uiState.value.style.copy(commentColorArgb = colorArgb),
            selectIdAfter = targetId,
            clearDialogs = true,
        ) { current ->
            if (req.existingCommentId != null) {
                current.map { obj ->
                    if (obj.id == req.existingCommentId && obj is CommentNoteObject) {
                        obj.copy(text = trimmed, colorArgb = colorArgb)
                    } else {
                        obj
                    }
                }
            } else {
                current + CommentNoteObject(
                    id = targetId,
                    pageIndex = req.pageIndex,
                    x = req.normX,
                    y = req.normY,
                    text = trimmed,
                    colorArgb = colorArgb,
                    createdAtMs = System.currentTimeMillis(),
                )
            }
        }
    }

    fun setNotesListOpen(open: Boolean) {
        _uiState.update { it.copy(isNotesListOpen = open) }
    }

    fun deleteSelectedObject() {
        val id = _uiState.value.selectedObjectId ?: return
        deleteObjectById(id)
    }

    fun deleteObjectById(id: String) {
        commitMutation(
            selectIdAfter = null,
            clearDialogs = true,
        ) { current ->
            current.filterNot { it.id == id }
        }
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        val current = _uiState.value.objects
        redoStack.addLast(current)
        _uiState.update {
            it.copy(
                objects = prev,
                selectedObjectId = null,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                hasUnsavedChanges = prev.isNotEmpty(),
            )
        }
        scheduleAutosave()
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        val current = _uiState.value.objects
        undoStack.addLast(current)
        _uiState.update {
            it.copy(
                objects = next,
                selectedObjectId = null,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                hasUnsavedChanges = next.isNotEmpty(),
            )
        }
        scheduleAutosave()
    }

    fun openPreview() {
        keepDraftAndFlush()
        _uiState.update { it.copy(isPreviewOpen = true, selectedObjectId = null) }
    }

    fun closePreview() {
        _uiState.update { it.copy(isPreviewOpen = false) }
    }

    fun updateOutputFileName(name: String) {
        _uiState.update { it.copy(outputFileName = name) }
    }

    // ==================== STAGE 4b: SIGN TAB ====================

    fun placeSavedSignature(signature: SavedSignature) {
        val state = _uiState.value
        val session = state.session ?: return
        viewModelScope.launch {
            val sigFile = signatureRepository.resolveSignatureFile(signature.fileName)
            val copied = draftStore.copyFileToDraftImages(session.draftId, sigFile, prefix = "sig")
            if (copied == null) {
                _events.value = EditorEvent.Error(EditorFailureReason.IMAGE_READ_FAILED)
                return@launch
            }
            placeSignatureAssetOnCurrentPage(copied.first, copied.second)
        }
    }

    fun placeDrawnSignature(
        strokes: List<SignatureStroke>,
        canvasW: Float,
        canvasH: Float,
        saveToLibrary: Boolean,
        name: String,
    ) {
        val state = _uiState.value
        val session = state.session ?: return
        viewModelScope.launch {
            val bmp = signatureRepository.renderDrawnSignatureBitmap(strokes, canvasW, canvasH)
            if (bmp == null) {
                _events.value = EditorEvent.Error(EditorFailureReason.IMAGE_READ_FAILED)
                return@launch
            }
            val imported = draftStore.importBitmapForDraft(session.draftId, bmp, prefix = "sig")
            if (saveToLibrary) {
                val res = signatureRepository.persistBitmapSignature(bmp, SignatureSourceType.DRAW, name)
                if (res is SignatureSaveOutcome.Success) {
                    _uiState.update { it.copy(savedSignatures = signatureRepository.loadSignatures()) }
                }
            } else {
                if (!bmp.isRecycled) bmp.recycle()
            }
            if (imported != null) {
                placeSignatureAssetOnCurrentPage(imported.first, imported.second)
            } else {
                _events.value = EditorEvent.Error(EditorFailureReason.SAVE_FAILED)
            }
        }
    }

    fun placeTypedSignature(
        text: String,
        style: TypedSignatureStyle,
        colorArgb: Int,
        saveToLibrary: Boolean,
        name: String,
    ) {
        val state = _uiState.value
        val session = state.session ?: return
        viewModelScope.launch {
            val bmp = signatureRepository.renderTypedSignatureBitmap(text, style, colorArgb)
            if (bmp == null) {
                _events.value = EditorEvent.Error(EditorFailureReason.IMAGE_READ_FAILED)
                return@launch
            }
            val imported = draftStore.importBitmapForDraft(session.draftId, bmp, prefix = "sig")
            if (saveToLibrary) {
                val res = signatureRepository.persistBitmapSignature(
                    bmp,
                    SignatureSourceType.TYPE,
                    name.ifBlank { text.trim().take(24) },
                )
                if (res is SignatureSaveOutcome.Success) {
                    _uiState.update { it.copy(savedSignatures = signatureRepository.loadSignatures()) }
                }
            } else {
                if (!bmp.isRecycled) bmp.recycle()
            }
            if (imported != null) {
                placeSignatureAssetOnCurrentPage(imported.first, imported.second)
            } else {
                _events.value = EditorEvent.Error(EditorFailureReason.SAVE_FAILED)
            }
        }
    }

    fun placeImageSignature(
        uri: Uri,
        removeBackground: Boolean,
        threshold: Int,
        saveToLibrary: Boolean,
        name: String,
    ) {
        val state = _uiState.value
        val session = state.session ?: return
        viewModelScope.launch {
            val bmp = signatureRepository.renderImageSignatureBitmap(uri, removeBackground, threshold)
            if (bmp == null) {
                _events.value = EditorEvent.Error(EditorFailureReason.IMAGE_READ_FAILED)
                return@launch
            }
            val imported = draftStore.importBitmapForDraft(session.draftId, bmp, prefix = "sig")
            if (saveToLibrary) {
                val res = signatureRepository.persistBitmapSignature(bmp, SignatureSourceType.IMAGE, name)
                if (res is SignatureSaveOutcome.Success) {
                    _uiState.update { it.copy(savedSignatures = signatureRepository.loadSignatures()) }
                }
            } else {
                if (!bmp.isRecycled) bmp.recycle()
            }
            if (imported != null) {
                placeSignatureAssetOnCurrentPage(imported.first, imported.second)
            } else {
                _events.value = EditorEvent.Error(EditorFailureReason.SAVE_FAILED)
            }
        }
    }

    private fun placeSignatureAssetOnCurrentPage(fileName: String, aspect: Float) {
        val state = _uiState.value
        val session = state.session ?: return
        val pageAspect = session.pageDimensions.getOrNull(state.currentPage)?.aspectRatio ?: 0.707f
        val normW = 0.34f
        val normH = ((normW * pageAspect) / aspect).coerceIn(0.055f, 0.24f)
        val adjW = if (normH >= 0.24f) ((normH * aspect) / pageAspect).coerceIn(0.12f, 0.58f) else normW

        val sigObj = ImageObject(
            id = UUID.randomUUID().toString(),
            pageIndex = state.currentPage,
            x = (0.5f - adjW / 2f).coerceIn(0.05f, 0.9f),
            y = (0.72f - normH / 2f).coerceIn(0.05f, 0.9f),
            width = adjW,
            height = normH,
            rotationDeg = 0f,
            imageFileName = fileName,
            isSignature = true,
        )
        commitMutation(selectIdAfter = sigObj.id, switchToSelect = true) { current -> current + sigObj }
    }

    suspend fun loadSavedSignatureBitmap(fileName: String): Bitmap? {
        return signatureRepository.loadSignatureBitmap(fileName)
    }

    suspend fun previewTypedSignature(text: String, style: TypedSignatureStyle, colorArgb: Int): Bitmap? {
        return signatureRepository.renderTypedSignatureBitmap(text, style, colorArgb)
    }

    suspend fun previewImageSignature(uri: Uri, removeBg: Boolean, threshold: Int): Bitmap? {
        return signatureRepository.renderImageSignatureBitmap(uri, removeBg, threshold)
    }

    fun addDateTimeStamp(formattedText: String, colorArgb: Int, showBorder: Boolean) {
        val clean = formattedText.trim()
        if (clean.isEmpty()) return
        val state = _uiState.value
        val obj = StampObject(
            id = UUID.randomUUID().toString(),
            pageIndex = state.currentPage,
            x = 0.56f,
            y = 0.80f,
            width = 0.34f,
            height = 0.058f,
            rotationDeg = 0f,
            text = clean,
            preset = EditorStampPreset.DATE_TIME,
            colorArgb = colorArgb,
            showBorder = showBorder,
        )
        commitMutation(selectIdAfter = obj.id, switchToSelect = true) { current -> current + obj }
    }

    fun addStamp(text: String, preset: EditorStampPreset, colorArgb: Int) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val state = _uiState.value
        val obj = StampObject(
            id = UUID.randomUUID().toString(),
            pageIndex = state.currentPage,
            x = 0.28f,
            y = 0.36f,
            width = 0.40f,
            height = 0.092f,
            rotationDeg = if (preset == EditorStampPreset.DATE_TIME) 0f else -10f,
            text = clean,
            preset = preset,
            colorArgb = colorArgb,
            showBorder = true,
        )
        commitMutation(selectIdAfter = obj.id, switchToSelect = true) { current -> current + obj }
    }

    fun updateWatermark(transform: (EditorWatermarkState) -> EditorWatermarkState) {
        _uiState.update { state ->
            val updated = transform(state.watermark)
            state.copy(
                watermark = updated,
                hasUnsavedChanges = state.objects.isNotEmpty() ||
                    updated.enabled ||
                    state.pageNumbers.enabled ||
                    state.headerFooter.hasActiveContent ||
                    state.hasPageStructuralChanges,
            )
        }
        scheduleAutosave()
    }

    fun setWatermarkImageFromUri(uri: Uri) {
        val session = _uiState.value.session ?: return
        viewModelScope.launch {
            val imported = draftStore.importGalleryImageForDraft(session.draftId, uri)
            if (imported == null) {
                _events.value = EditorEvent.Error(EditorFailureReason.IMAGE_READ_FAILED)
                return@launch
            }
            updateWatermark {
                it.copy(
                    enabled = true,
                    type = WatermarkType.IMAGE,
                    imageFileName = imported.first,
                )
            }
        }
    }

    fun clearWatermark() {
        updateWatermark { it.copy(enabled = false) }
    }

    fun applyPageNumbers(config: PageNumberConfig) {
        _uiState.update { state ->
            val updated = EditorPageNumbersState(enabled = true, config = config)
            state.copy(
                pageNumbers = updated,
                hasUnsavedChanges = true,
            )
        }
        _events.value = EditorEvent.PageOperationDone(R.string.editor_page_numbers_applied_done)
        scheduleAutosave()
    }

    fun clearPageNumbers() {
        _uiState.update { state ->
            state.copy(
                pageNumbers = state.pageNumbers.copy(enabled = false),
                hasUnsavedChanges = state.objects.isNotEmpty() ||
                    state.watermark.enabled ||
                    state.headerFooter.hasActiveContent ||
                    state.hasPageStructuralChanges,
            )
        }
        _events.value = EditorEvent.PageOperationDone(R.string.editor_page_numbers_removed_done)
        scheduleAutosave()
    }

    fun applyHeaderFooter(config: HeaderFooterConfig) {
        val hasContent = config.headerText.isNotBlank() || config.footerText.isNotBlank()
        _uiState.update { state ->
            val updated = EditorHeaderFooterState(enabled = hasContent, config = config)
            state.copy(
                headerFooter = updated,
                hasUnsavedChanges = if (hasContent) {
                    true
                } else {
                    state.objects.isNotEmpty() ||
                        state.watermark.enabled ||
                        state.pageNumbers.enabled ||
                        state.hasPageStructuralChanges
                },
            )
        }
        _events.value = EditorEvent.PageOperationDone(
            if (hasContent) R.string.editor_header_footer_applied_done
            else R.string.editor_header_footer_removed_done,
        )
        scheduleAutosave()
    }

    fun clearHeaderFooter() {
        _uiState.update { state ->
            state.copy(
                headerFooter = state.headerFooter.copy(enabled = false),
                hasUnsavedChanges = state.objects.isNotEmpty() ||
                    state.watermark.enabled ||
                    state.pageNumbers.enabled ||
                    state.hasPageStructuralChanges,
            )
        }
        _events.value = EditorEvent.PageOperationDone(R.string.editor_header_footer_removed_done)
        scheduleAutosave()
    }

    // ==================== STAGE 4b: PAGE TAB ====================

    fun rotateCurrentPage(deltaDegrees: Int) {
        val state = _uiState.value
        val session = state.session ?: return
        val targetPage = state.currentPage
        runPageOperation(R.string.editor_page_rotated_done) {
            when (val res = pageEngine.rotatePage(session.workingPdfFile, targetPage, deltaDegrees)) {
                is PageTransformOutcome.Success -> reloadAfterPageMutation(
                    session = session,
                    newCurrentPage = targetPage,
                    transformObjects = { objs -> objs },
                )
                is PageTransformOutcome.Failure -> res.reason
            }
        }
    }

    fun cropCurrentPage(cropRect: EditorPageCropRect) {
        if (cropRect.isFull) return
        val state = _uiState.value
        val session = state.session ?: return
        val targetPage = state.currentPage
        runPageOperation(R.string.editor_page_cropped_done) {
            when (val res = pageEngine.cropPage(session.workingPdfFile, targetPage, cropRect)) {
                is PageTransformOutcome.Success -> reloadAfterPageMutation(
                    session = session,
                    newCurrentPage = targetPage,
                    transformObjects = { objs -> objs },
                )
                is PageTransformOutcome.Failure -> res.reason
            }
        }
    }

    fun applyPageLayoutAndStyle(
        sizePreset: EditorPageSizePreset,
        customWidthMm: Float,
        customHeightMm: Float,
        orientation: EditorPageOrientation,
        marginPreset: EditorPageMarginPreset,
        backgroundColorArgb: Int,
        applyToAllPages: Boolean,
    ) {
        val state = _uiState.value
        val session = state.session ?: return
        val targetIndices = if (applyToAllPages) {
            (0 until session.pageCount).toSet()
        } else {
            setOf(state.currentPage)
        }
        runPageOperation(R.string.editor_page_layout_updated_done) {
            when (
                val res = pageEngine.applyResizeMarginsAndBackground(
                    workingFile = session.workingPdfFile,
                    targetIndices = targetIndices,
                    sizePreset = sizePreset,
                    customWidthMm = customWidthMm,
                    customHeightMm = customHeightMm,
                    orientation = orientation,
                    marginPreset = marginPreset,
                    backgroundColorArgb = backgroundColorArgb,
                    onProgress = { _, _ -> },
                )
            ) {
                is PageTransformOutcome.Success -> reloadAfterPageMutation(
                    session = session,
                    newCurrentPage = state.currentPage,
                    transformObjects = { objs -> objs },
                )
                is PageTransformOutcome.Failure -> res.reason
            }
        }
    }

    fun addBlankPageAfterCurrent(backgroundColorArgb: Int = android.graphics.Color.WHITE) {
        val state = _uiState.value
        val session = state.session ?: return
        val cur = state.currentPage
        val dims = session.pageDimensions.getOrNull(cur)
        val w = dims?.widthPt ?: 595f
        val h = dims?.heightPt ?: 842f
        runPageOperation(R.string.editor_page_blank_added_done) {
            when (val res = pageEngine.addBlankPage(session.workingPdfFile, cur, w, h, backgroundColorArgb)) {
                is PageTransformOutcome.Success -> reloadAfterPageMutation(
                    session = session,
                    newCurrentPage = cur + 1,
                    transformObjects = { objs ->
                        objs.map { obj ->
                            if (obj.pageIndex > cur) remapObjectPageIndex(obj, obj.pageIndex + 1) else obj
                        }
                    },
                )
                is PageTransformOutcome.Failure -> res.reason
            }
        }
    }

    fun addPageFromGalleryUri(uri: Uri) {
        val state = _uiState.value
        val session = state.session ?: return
        val cur = state.currentPage
        runPageOperation(R.string.editor_page_gallery_added_done) {
            when (val res = pageEngine.addPageFromGalleryUri(session.workingPdfFile, cur, uri)) {
                is PageTransformOutcome.Success -> reloadAfterPageMutation(
                    session = session,
                    newCurrentPage = cur + 1,
                    transformObjects = { objs ->
                        objs.map { obj ->
                            if (obj.pageIndex > cur) remapObjectPageIndex(obj, obj.pageIndex + 1) else obj
                        }
                    },
                )
                is PageTransformOutcome.Failure -> res.reason
            }
        }
    }

    fun duplicatePage(pageIndex: Int) {
        val session = _uiState.value.session ?: return
        runPageOperation(R.string.editor_page_duplicated_done) {
            when (val res = pageEngine.duplicatePage(session.workingPdfFile, pageIndex)) {
                is PageTransformOutcome.Success -> reloadAfterPageMutation(
                    session = session,
                    newCurrentPage = pageIndex + 1,
                    transformObjects = { objs ->
                        val shifted = objs.map { obj ->
                            if (obj.pageIndex > pageIndex) remapObjectPageIndex(obj, obj.pageIndex + 1) else obj
                        }
                        val clones = objs
                            .filter { it.pageIndex == pageIndex }
                            .map { cloneObjectForPage(it, pageIndex + 1) }
                        shifted + clones
                    },
                )
                is PageTransformOutcome.Failure -> res.reason
            }
        }
    }

    fun deletePage(pageIndex: Int) {
        val session = _uiState.value.session ?: return
        if (session.pageCount <= 1) {
            _events.value = EditorEvent.Error(EditorFailureReason.CANNOT_DELETE_LAST_PAGE)
            return
        }
        runPageOperation(R.string.editor_page_deleted_done) {
            when (val res = pageEngine.deletePage(session.workingPdfFile, pageIndex)) {
                is PageTransformOutcome.Success -> reloadAfterPageMutation(
                    session = session,
                    newCurrentPage = pageIndex.coerceAtMost(res.newPageCount - 1),
                    transformObjects = { objs ->
                        objs.mapNotNull { obj ->
                            when {
                                obj.pageIndex == pageIndex -> null
                                obj.pageIndex > pageIndex -> remapObjectPageIndex(obj, obj.pageIndex - 1)
                                else -> obj
                            }
                        }
                    },
                )
                is PageTransformOutcome.Failure -> res.reason
            }
        }
    }

    fun reorderPages(newOrderOldIndices: List<Int>) {
        val state = _uiState.value
        val session = state.session ?: return
        val oldToNew = newOrderOldIndices.withIndex().associate { (newIdx, oldIdx) -> oldIdx to newIdx }
        val nextCurrent = oldToNew[state.currentPage] ?: 0
        runPageOperation(R.string.editor_page_reordered_done) {
            when (val res = pageEngine.reorderPages(session.workingPdfFile, newOrderOldIndices)) {
                is PageTransformOutcome.Success -> reloadAfterPageMutation(
                    session = session,
                    newCurrentPage = nextCurrent,
                    transformObjects = { objs ->
                        objs.mapNotNull { obj ->
                            val mapped = oldToNew[obj.pageIndex] ?: return@mapNotNull null
                            remapObjectPageIndex(obj, mapped)
                        }
                    },
                )
                is PageTransformOutcome.Failure -> res.reason
            }
        }
    }

    fun extractSelectedPages(
        selectedPageIndices: List<Int>,
        outputBaseName: String,
        onSavedToDocuments: () -> Unit,
    ) {
        val state = _uiState.value
        val session = state.session ?: return
        val sorted = selectedPageIndices.distinct().sorted().filter { it in 0 until session.pageCount }
        if (sorted.isEmpty()) {
            _events.value = EditorEvent.Error(EditorFailureReason.INVALID_PAGE_SELECTION)
            return
        }
        exportJob?.cancel()
        _uiState.update { it.copy(progress = EditorProgress(0, sorted.size)) }
        exportJob = viewModelScope.launch {
            try {
                // Export current edits + watermark onto a temp PDF first so extracted pages keep all edits
                val fullExport = engine.exportEditedPdf(
                    session = session,
                    objects = state.objects,
                    outputBaseName = "extract_tmp_${System.currentTimeMillis()}",
                    watermark = state.watermark,
                    pageNumbers = state.pageNumbers,
                    headerFooter = state.headerFooter,
                    pageWord = appContext.getString(R.string.ocr_page_header_word),
                    ofWord = appContext.getString(R.string.page_numbers_of_word),
                    exportOptions = EditorExportOptions(flattenAnnotations = state.exportOptions.flattenAnnotations),
                    saveToDocuments = false,
                    onProgress = { cur, total ->
                        _uiState.update { it.copy(progress = EditorProgress(cur, total)) }
                    },
                )
                when (fullExport) {
                    is EditorExportOutcome.Success -> {
                        val extracted = try {
                            pageEngine.extractSubsetToNewPdf(
                                exportedFullPdf = fullExport.savedFile,
                                selectedPageIndices = sorted,
                                outputBaseName = outputBaseName.ifBlank { "${state.outputFileName}_extracted" },
                            )
                        } finally {
                            fullExport.savedFile.delete()
                        }
                        _uiState.update { it.copy(progress = null) }
                        if (extracted != null) {
                            onSavedToDocuments()
                            _events.value = EditorEvent.ExtractedPdfSaved(extracted, sorted.size)
                        } else {
                            _events.value = EditorEvent.Error(EditorFailureReason.SAVE_FAILED)
                        }
                    }
                    is EditorExportOutcome.Failure -> {
                        _uiState.update { it.copy(progress = null) }
                        _events.value = EditorEvent.Error(fullExport.reason)
                    }
                }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(progress = null) }
                _events.value = EditorEvent.Cancelled
            }
        }
    }

    private fun runPageOperation(
        successMessageRes: Int,
        block: suspend () -> EditorFailureReason?,
    ) {
        pageOpJob?.cancel()
        _uiState.update { it.copy(isPageOpInProgress = true, selectedObjectId = null) }
        pageOpJob = viewModelScope.launch {
            try {
                val failure = block()
                _uiState.update { it.copy(isPageOpInProgress = false) }
                if (failure != null) {
                    _events.value = EditorEvent.Error(failure)
                } else {
                    _events.value = EditorEvent.PageOperationDone(successMessageRes)
                }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(isPageOpInProgress = false) }
            }
        }
    }

    private suspend fun reloadAfterPageMutation(
        session: EditorDocumentSession,
        newCurrentPage: Int,
        transformObjects: (List<PdfEditorObject>) -> List<PdfEditorObject>,
    ): EditorFailureReason? {
        return when (val reloaded = engine.reloadWorkingFile(session)) {
            is EditorOpenOutcome.Success -> {
                textDetector.clearCache()
                clearHistory()
                val nextSession = reloaded.session
                val safePage = newCurrentPage.coerceIn(0, (nextSession.pageCount - 1).coerceAtLeast(0))
                _uiState.update { state ->
                    val updatedObjs = transformObjects(state.objects)
                    state.copy(
                        session = nextSession,
                        sessionRevision = state.sessionRevision + 1,
                        currentPage = safePage,
                        objects = updatedObjs,
                        selectedObjectId = null,
                        canUndo = false,
                        canRedo = false,
                        hasPageStructuralChanges = true,
                        hasUnsavedChanges = true,
                    )
                }
                scheduleAutosave()
                null
            }
            is EditorOpenOutcome.Failure -> reloaded.reason
        }
    }

    private fun remapObjectPageIndex(obj: PdfEditorObject, newPageIndex: Int): PdfEditorObject = when (obj) {
        is TextBoxObject -> obj.copy(pageIndex = newPageIndex)
        is ImageObject -> obj.copy(pageIndex = newPageIndex)
        is StampObject -> obj.copy(pageIndex = newPageIndex)
        is ShapeObject -> obj.copy(pageIndex = newPageIndex)
        is MarkupObject -> obj.copy(pageIndex = newPageIndex)
        is FreehandStrokeObject -> obj.copy(pageIndex = newPageIndex)
        is CommentNoteObject -> obj.copy(pageIndex = newPageIndex)
    }

    private fun cloneObjectForPage(obj: PdfEditorObject, newPageIndex: Int): PdfEditorObject {
        val newId = UUID.randomUUID().toString()
        return when (obj) {
            is TextBoxObject -> obj.copy(id = newId, pageIndex = newPageIndex)
            is ImageObject -> obj.copy(id = newId, pageIndex = newPageIndex)
            is StampObject -> obj.copy(id = newId, pageIndex = newPageIndex)
            is ShapeObject -> obj.copy(id = newId, pageIndex = newPageIndex)
            is MarkupObject -> obj.copy(id = newId, pageIndex = newPageIndex)
            is FreehandStrokeObject -> obj.copy(id = newId, pageIndex = newPageIndex)
            is CommentNoteObject -> obj.copy(id = newId, pageIndex = newPageIndex)
        }
    }

    // ==================== STAGE 4b: EXPORT TAB ====================

    fun updateExportOptions(transform: (EditorExportOptions) -> EditorExportOptions) {
        _uiState.update { it.copy(exportOptions = transform(it.exportOptions)) }
    }

    fun saveAsNewPdf(onSavedToDocuments: () -> Unit) {
        val state = _uiState.value
        val session = state.session ?: return
        if (state.exportOptions.passwordProtectEnabled && state.exportOptions.password.isBlank()) {
            _events.value = EditorEvent.Error(EditorFailureReason.EMPTY_PASSWORD)
            return
        }
        exportJob?.cancel()
        _uiState.update {
            it.copy(
                isPreviewOpen = false,
                progress = EditorProgress(currentPage = 0, totalPages = session.pageCount),
            )
        }

        exportJob = viewModelScope.launch {
            try {
                val baseName = state.outputFileName.ifBlank {
                    buildDefaultOutputName(session.sourceDisplayName)
                }
                val outcome = engine.exportEditedPdf(
                    session = session,
                    objects = state.objects,
                    outputBaseName = baseName,
                    watermark = state.watermark,
                    pageNumbers = state.pageNumbers,
                    headerFooter = state.headerFooter,
                    pageWord = appContext.getString(R.string.ocr_page_header_word),
                    ofWord = appContext.getString(R.string.page_numbers_of_word),
                    exportOptions = state.exportOptions,
                    saveToDocuments = true,
                    onProgress = { cur, total ->
                        _uiState.update {
                            it.copy(progress = EditorProgress(currentPage = cur, totalPages = total))
                        }
                    },
                )
                when (outcome) {
                    is EditorExportOutcome.Success -> {
                        draftStore.deleteDraft(session.draftId)
                        onSavedToDocuments()
                        val uri = SafeFileShareHelper.getContentUri(appContext, outcome.savedFile)
                        _uiState.update {
                            it.copy(
                                progress = null,
                                hasUnsavedChanges = false,
                                hasPageStructuralChanges = false,
                                savedResult = EditorSavedResult(
                                    savedFile = outcome.savedFile,
                                    viewerUri = uri,
                                    displayName = outcome.savedFile.name,
                                    sizeBytes = outcome.savedFile.length(),
                                    lastModifiedMs = outcome.savedFile.lastModified(),
                                    editedPagesCount = outcome.editedPagesCount,
                                    totalObjectsCount = outcome.totalObjectsCount,
                                ),
                            )
                        }
                    }

                    is EditorExportOutcome.Failure -> {
                        _uiState.update { it.copy(progress = null) }
                        _events.value = EditorEvent.Error(outcome.reason)
                    }
                }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(progress = null) }
                _events.value = EditorEvent.Cancelled
            }
        }
    }

    fun exportForImmediateShareOrPrint(forPrint: Boolean) {
        val state = _uiState.value
        val session = state.session ?: return
        if (state.exportOptions.passwordProtectEnabled && state.exportOptions.password.isBlank()) {
            _events.value = EditorEvent.Error(EditorFailureReason.EMPTY_PASSWORD)
            return
        }
        exportJob?.cancel()
        _uiState.update {
            it.copy(progress = EditorProgress(currentPage = 0, totalPages = session.pageCount))
        }
        exportJob = viewModelScope.launch {
            try {
                val baseName = state.outputFileName.ifBlank {
                    buildDefaultOutputName(session.sourceDisplayName)
                }
                // Note: Android's print service needs an unencrypted PDF to render via PdfRenderer;
                // password protection applies on Save/Share.
                val opts = if (forPrint) {
                    state.exportOptions.copy(passwordProtectEnabled = false, password = "")
                } else {
                    state.exportOptions
                }
                when (
                    val outcome = engine.exportEditedPdf(
                        session = session,
                        objects = state.objects,
                        outputBaseName = baseName,
                        watermark = state.watermark,
                        pageNumbers = state.pageNumbers,
                        headerFooter = state.headerFooter,
                        pageWord = appContext.getString(R.string.ocr_page_header_word),
                        ofWord = appContext.getString(R.string.page_numbers_of_word),
                        exportOptions = opts,
                        saveToDocuments = false,
                        onProgress = { cur, total ->
                            _uiState.update {
                                it.copy(progress = EditorProgress(currentPage = cur, totalPages = total))
                            }
                        },
                    )
                ) {
                    is EditorExportOutcome.Success -> {
                        _uiState.update { it.copy(progress = null) }
                        if (forPrint) {
                            _events.value = EditorEvent.ReadyToPrintExport(
                                file = outcome.savedFile,
                                displayName = outcome.savedFile.name,
                                pageCount = session.pageCount,
                            )
                        } else {
                            _events.value = EditorEvent.ReadyToShareExport(outcome.savedFile)
                        }
                    }
                    is EditorExportOutcome.Failure -> {
                        _uiState.update { it.copy(progress = null) }
                        _events.value = EditorEvent.Error(outcome.reason)
                    }
                }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(progress = null) }
                _events.value = EditorEvent.Cancelled
            }
        }
    }

    fun cancelExport() {
        exportJob?.cancel()
        exportJob = null
        _uiState.update { it.copy(progress = null) }
    }

    fun updateSavedFileAfterRename(renamed: File) {
        _uiState.update { state ->
            val current = state.savedResult ?: return@update state
            state.copy(
                savedResult = current.copy(
                    savedFile = renamed,
                    viewerUri = SafeFileShareHelper.getContentUri(appContext, renamed),
                    displayName = renamed.name,
                    sizeBytes = renamed.length(),
                    lastModifiedMs = renamed.lastModified(),
                ),
            )
        }
    }

    fun dismissSavedResult() {
        _uiState.update { it.copy(savedResult = null) }
    }

    suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): Bitmap? {
        return engine.renderPage(pageIndex, targetWidthPx)
    }

    suspend fun loadObjectImage(imageFileName: String): Bitmap? {
        val draftId = _uiState.value.session?.draftId ?: return null
        return engine.loadObjectImageBitmap(draftId, imageFileName)
    }

    private fun commitMutation(
        nextStyle: EditorToolStyle? = null,
        selectIdAfter: String? = _uiState.value.selectedObjectId,
        switchToSelect: Boolean = false,
        clearDialogs: Boolean = false,
        transform: (List<PdfEditorObject>) -> List<PdfEditorObject>,
    ) {
        val current = _uiState.value.objects
        val updated = transform(current)
        pushUndoSnapshot(current)

        val resolvedSelection = if (selectIdAfter != null) {
            selectIdAfter
        } else if (switchToSelect && updated.size > current.size) {
            updated.lastOrNull()?.id
        } else {
            null
        }

        _uiState.update { state ->
            state.copy(
                objects = updated,
                style = nextStyle ?: state.style,
                selectedObjectId = resolvedSelection,
                activeTool = if (switchToSelect) EditorTool.SELECT else state.activeTool,
                pendingTextDialog = if (clearDialogs) null else state.pendingTextDialog,
                pendingCommentDialog = if (clearDialogs) null else state.pendingCommentDialog,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                hasUnsavedChanges = updated.isNotEmpty(),
            )
        }
        scheduleAutosave()
    }

    private fun pushUndoSnapshot(snapshot: List<PdfEditorObject>) {
        if (undoStack.size >= MAX_UNDO_STEPS) {
            undoStack.removeFirst()
        }
        undoStack.addLast(snapshot)
        redoStack.clear()
    }

    private fun clearHistory() {
        undoStack.clear()
        redoStack.clear()
        liveGestureCheckpointTaken = false
    }

    private fun scheduleAutosave() {
        val session = _uiState.value.session ?: return
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(AUTOSAVE_DEBOUNCE_MS)
            val snap = _uiState.value
            if (snap.session?.draftId != session.draftId) return@launch
            if (snap.objects.isEmpty() &&
                !snap.watermark.enabled &&
                !snap.pageNumbers.enabled &&
                !snap.headerFooter.hasActiveContent &&
                !snap.hasPageStructuralChanges
            ) {
                draftStore.deleteDraft(session.draftId)
                _uiState.update { it.copy(lastAutosaveMs = null) }
            } else {
                val ts = draftStore.saveDraft(
                    session = session,
                    currentPage = snap.currentPage,
                    objects = snap.objects,
                    watermark = snap.watermark,
                    pageNumbers = snap.pageNumbers,
                    headerFooter = snap.headerFooter,
                    hasPageStructuralChanges = snap.hasPageStructuralChanges,
                )
                _uiState.update { it.copy(lastAutosaveMs = ts) }
            }
        }
    }

    private fun simplifyStrokePoints(raw: List<NormalizedPoint>): List<NormalizedPoint> {
        if (raw.size <= 2) return raw
        val out = ArrayList<NormalizedPoint>(raw.size)
        var last = raw.first()
        out.add(last)
        for (i in 1 until raw.size - 1) {
            val pt = raw[i]
            if (hypot((pt.x - last.x).toDouble(), (pt.y - last.y).toDouble()) >= 0.0035) {
                out.add(pt)
                last = pt
            }
        }
        out.add(raw.last())
        return out
    }

    private fun isPointNearStroke(
        px: Float,
        py: Float,
        stroke: FreehandStrokeObject,
        radius: Float,
    ): Boolean {
        val b = stroke.bounds()
        if (px < b.left - radius || px > b.right + radius || py < b.top - radius || py > b.bottom + radius) {
            return false
        }
        val pts = stroke.points
        for (i in 0 until pts.size - 1) {
            if (distanceToSegment(px, py, pts[i].x, pts[i].y, pts[i + 1].x, pts[i + 1].y) <= radius) {
                return true
            }
        }
        return pts.any { hypot((px - it.x).toDouble(), (py - it.y).toDouble()) <= radius }
    }

    private fun distanceToSegment(
        px: Float,
        py: Float,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
    ): Float {
        val dx = x2 - x1
        val dy = y2 - y1
        val lenSq = dx * dx + dy * dy
        if (lenSq <= 1e-7f) return hypot((px - x1).toDouble(), (py - y1).toDouble()).toFloat()
        val t = (((px - x1) * dx + (py - y1) * dy) / lenSq).coerceIn(0f, 1f)
        val projX = x1 + t * dx
        val projY = y1 + t * dy
        return hypot((px - projX).toDouble(), (py - projY).toDouble()).toFloat()
    }

    private fun isEditOnlyTool(tool: EditorTool): Boolean = when (tool) {
        EditorTool.ADD_TEXT,
        EditorTool.EDIT_TEXT_OVERLAY,
        EditorTool.ADD_IMAGE,
        EditorTool.SHAPE_ARROW,
        EditorTool.SHAPE_RECT,
        EditorTool.SHAPE_CIRCLE,
        EditorTool.SHAPE_LINE,
        -> true

        else -> false
    }

    private fun isAnnotateOnlyTool(tool: EditorTool): Boolean = when (tool) {
        EditorTool.HIGHLIGHT,
        EditorTool.UNDERLINE,
        EditorTool.STRIKETHROUGH,
        EditorTool.DRAW,
        EditorTool.ERASER,
        EditorTool.COMMENT,
        -> true

        else -> false
    }

    private fun buildDefaultOutputName(sourceDisplayName: String): String {
        val base = sourceDisplayName
            .replace(Regex("\\.pdf$", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifBlank { "SmartDoc" }
        return "${base}_edited"
    }

    override fun onCleared() {
        super.onCleared()
        openJob?.cancel()
        exportJob?.cancel()
        pageOpJob?.cancel()
        autosaveJob?.cancel()
        textDetectJob?.cancel()
        textDetector.close()
        engine.closeBlocking()
    }

    class Factory(private val appContext: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(PdfEditorViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return PdfEditorViewModel(appContext) as T
        }
    }
}
