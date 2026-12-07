package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.SafeFileShareHelper
import com.example.editor.CommentNoteObject
import com.example.editor.EditorExportOptions
import com.example.editor.EditorFontFamily
import com.example.editor.EditorMarkupType
import com.example.editor.EditorPageCropRect
import com.example.editor.EditorPageMarginPreset
import com.example.editor.EditorPageOrientation
import com.example.editor.EditorPageSizePreset
import com.example.editor.EditorShapeType
import com.example.editor.EditorStampPreset
import com.example.editor.EditorTab
import com.example.editor.EditorTextAlign
import com.example.editor.EditorTool
import com.example.editor.EditorToolStyle
import com.example.editor.EditorWatermarkState
import com.example.editor.NormalizedPoint
import com.example.editor.PdfEditorObject
import com.example.editor.PdfEditorUiState
import com.example.editor.TextBoxObject
import com.example.signature.SavedSignature
import com.example.signature.SignatureStroke
import com.example.signature.TypedSignatureStyle
import com.example.tools.HeaderFooterConfig
import com.example.tools.PageNumberConfig
import com.example.ui.MyDocumentFileItem
import com.example.ui.components.RenameFileDialog
import com.example.ui.components.SmartDocLoadingDialog
import com.example.ui.theme.LocalSmartDocColors
import com.example.ui.theme.ToolEditBlue
import java.io.File
import java.util.Locale
import kotlin.math.max

@Composable
fun PdfEditorScreen(
    uiState: PdfEditorUiState,
    myDocuments: List<MyDocumentFileItem>,
    onBack: () -> Unit,
    onPickPdfFromDevice: () -> Unit,
    onPickLocalPdf: (File) -> Unit,
    onPickGalleryImage: () -> Unit,
    onResumeDraft: () -> Unit,
    onDiscardRecoverableDraft: () -> Unit,
    onKeepDraftAndExit: () -> Unit,
    onDiscardActiveDraftAndExit: () -> Unit,
    onSelectTab: (EditorTab) -> Unit,
    onSelectTool: (EditorTool) -> Unit,
    onGoToPage: (Int) -> Unit,
    onZoomScaleChange: (Float) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSelectObject: (String?) -> Unit,
    onOpenAddTextDialog: (Float, Float, Boolean) -> Unit,
    onTapEditExistingText: (Float, Float) -> Unit = { _, _ -> },
    onDismissNoTextFound: () -> Unit = {},
    onOfferAddTextFromNoText: () -> Unit = {},
    onOpenEditTextDialog: (String) -> Unit,
    onDismissTextDialog: () -> Unit,
    onConfirmTextDialog: (String, EditorFontFamily, Float, Int, Int, Boolean, Boolean, EditorTextAlign) -> Unit,
    onOpenAddCommentDialog: (Float, Float) -> Unit,
    onOpenViewCommentDialog: (String) -> Unit,
    onDismissCommentDialog: () -> Unit,
    onConfirmCommentDialog: (String, Int) -> Unit,
    onSetNotesListOpen: (Boolean) -> Unit,
    onAddShape: (EditorShapeType, Float, Float, Float, Float) -> Unit,
    onAddMarkup: (EditorMarkupType, Float, Float, Float, Float) -> Unit,
    onAddFreehandStroke: (List<NormalizedPoint>) -> Unit,
    onStartLiveGesture: () -> Unit,
    onFinishLiveGesture: () -> Unit,
    onEraseAtLive: (Float, Float) -> Unit,
    onMoveObjectLive: (String, Float, Float) -> Unit,
    onResizeObjectLive: (String, Float, Float) -> Unit,
    onRotateImageLive: (String, Float) -> Unit,
    onRotateSelectedImageBy: (Float) -> Unit,
    onUpdateStyle: ((EditorToolStyle) -> EditorToolStyle) -> Unit,
    onApplyStyleToSelected: ((PdfEditorObject) -> PdfEditorObject) -> Unit,
    onDeleteSelectedObject: () -> Unit,
    onDeleteObjectById: (String) -> Unit,
    onOpenPreview: () -> Unit,
    onClosePreview: () -> Unit,
    onOutputFileNameChange: (String) -> Unit,
    onSaveAsNewPdf: () -> Unit,
    onCancelExport: () -> Unit,
    onOpenSavedInViewer: () -> Unit,
    onMailSaved: () -> Unit,
    onShareSaved: () -> Unit,
    onRenameSaved: (File, String, (Boolean, File?) -> Unit) -> Unit,
    onDismissSavedResult: () -> Unit,
    // Stage 4b: Sign tab callbacks
    pickedSignImageUri: Uri?,
    onPickSignImage: () -> Unit,
    onClearPickedSignImage: () -> Unit,
    onPickWatermarkImage: () -> Unit,
    onPlaceSavedSignature: (SavedSignature) -> Unit,
    onPlaceDrawnSignature: (List<SignatureStroke>, Float, Float, Boolean, String) -> Unit,
    onPlaceTypedSignature: (String, TypedSignatureStyle, Int, Boolean, String) -> Unit,
    onPlaceImageSignature: (Uri, Boolean, Int, Boolean, String) -> Unit,
    onAddDateTimeStamp: (String, Int, Boolean) -> Unit,
    onAddStamp: (String, EditorStampPreset, Int) -> Unit,
    onApplyWatermark: (EditorWatermarkState) -> Unit,
    onClearWatermark: () -> Unit,
    loadSavedSignatureBitmap: suspend (String) -> Bitmap?,
    previewTypedSignature: suspend (String, TypedSignatureStyle, Int) -> Bitmap?,
    previewImageSignature: suspend (Uri, Boolean, Int) -> Bitmap?,
    // Stage 4b: Page tab callbacks
    onRotateCurrentPage: (Int) -> Unit,
    onCropCurrentPage: (EditorPageCropRect) -> Unit,
    onApplyPageLayoutAndStyle: (
        EditorPageSizePreset,
        Float,
        Float,
        EditorPageOrientation,
        EditorPageMarginPreset,
        Int,
        Boolean,
    ) -> Unit,
    onAddBlankPage: () -> Unit,
    onPickGalleryPage: () -> Unit,
    onDuplicatePage: (Int) -> Unit,
    onDeletePage: (Int) -> Unit,
    onReorderPages: (List<Int>) -> Unit,
    onExtractPages: (List<Int>, String) -> Unit,
    onApplyPageNumbers: (PageNumberConfig) -> Unit = {},
    onClearPageNumbers: () -> Unit = {},
    onApplyHeaderFooter: (HeaderFooterConfig) -> Unit = {},
    onClearHeaderFooter: () -> Unit = {},
    // Stage 4b: Export tab callbacks
    onUpdateExportOptions: ((EditorExportOptions) -> EditorExportOptions) -> Unit,
    onExportShare: () -> Unit,
    onExportPrint: () -> Unit,
    renderPage: suspend (Int, Int) -> Bitmap?,
    loadObjectImage: suspend (String) -> Bitmap?,
) {
    val extended = LocalSmartDocColors.current
    var showPickMyDocsSheet by remember { mutableStateOf(false) }
    var showGoToPageDialog by remember { mutableStateOf(false) }
    var showExitConfirmDialog by remember { mutableStateOf(false) }
    var showRenameSavedDialog by remember { mutableStateOf(false) }

    // Stage 4b modal states
    var showSignPickerDialog by remember { mutableStateOf(false) }
    var showDateTimeDialog by remember { mutableStateOf(false) }
    var showStampDialog by remember { mutableStateOf(false) }
    var showWatermarkDialog by remember { mutableStateOf(false) }
    var showPageNumbersDialog by remember { mutableStateOf(false) }
    var showHeaderFooterDialog by remember { mutableStateOf(false) }
    var showPageCropDialog by remember { mutableStateOf(false) }
    var showPageResizeDialog by remember { mutableStateOf(false) }
    var showPageMarginsBgDialog by remember { mutableStateOf(false) }
    var showPageReorderDialog by remember { mutableStateOf(false) }
    var showPageExtractDialog by remember { mutableStateOf(false) }
    var showPageDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showExportOptionsDialog by remember { mutableStateOf(false) }

    fun handleBackAction() {
        when {
            uiState.isPreviewOpen -> onClosePreview()
            uiState.session != null && uiState.hasUnsavedChanges -> showExitConfirmDialog = true
            else -> onBack()
        }
    }

    BackHandler(onBack = ::handleBackAction)

    val session = uiState.session
    if (session == null) {
        // Picker entry screen (from More Tools) + Recoverable Autosave Draft card
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .testTag("editor_picker_screen"),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .background(extended.headerGradientBrush),
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Stage3cToolTopBar(
                    title = stringResource(R.string.feature_edit_pdf_title),
                    backTestTag = "editor_picker_back_button",
                    onBack = onBack,
                )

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
                                text = stringResource(R.string.viewer_loading),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        // Recoverable autosaved draft card if an edit session was interrupted
                        val draft = uiState.recoverableDraft
                        if (draft != null) {
                            val (dateStr, timeStr) = remember(draft.updatedAtMs) {
                                SafeFileShareHelper.formatDateTime(draft.updatedAtMs, Locale.getDefault())
                            }
                            Card(
                                modifier = Modifier
                                    .padding(horizontal = 20.dp)
                                    .widthIn(max = 460.dp)
                                    .fillMaxWidth()
                                    .testTag("editor_picker_recover_card"),
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.History,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            text = stringResource(R.string.editor_recover_draft_title),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                    Text(
                                        text = stringResource(
                                            R.string.editor_recover_draft_body,
                                            draft.displayName,
                                            draft.objectCount,
                                            "$dateStr $timeStr",
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        OutlinedButton(
                                            onClick = onDiscardRecoverableDraft,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .defaultMinSize(minHeight = 44.dp),
                                        ) {
                                            Text(stringResource(R.string.editor_recover_discard))
                                        }
                                        Button(
                                            onClick = onResumeDraft,
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = Color.White,
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .defaultMinSize(minHeight = 44.dp)
                                                .testTag("editor_picker_resume_button"),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.editor_recover_resume),
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                        }

                        ManageEmptyPickCard(
                            icon = Icons.Filled.EditNote,
                            iconTint = ToolEditBlue,
                            title = stringResource(R.string.editor_empty_title),
                            body = stringResource(R.string.editor_empty_body),
                            isImporting = uiState.isLoadingDocument,
                            onPickFromDevice = onPickPdfFromDevice,
                            onPickFromMyDocs = { showPickMyDocsSheet = true },
                            testTagPrefix = "editor_empty",
                        )
                    }
                }
            }
        }
    } else {
        // Active PDF Editor Workspace
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .testTag("pdf_editor_workspace"),
        ) {
            PdfEditorTopBar(
                documentTitle = session.sourceDisplayName,
                canUndo = uiState.canUndo,
                canRedo = uiState.canRedo,
                hasAutosavedDraft = uiState.lastAutosaveMs != null && uiState.hasUnsavedChanges,
                onBack = ::handleBackAction,
                onUndo = onUndo,
                onRedo = onRedo,
                onPreviewSave = onOpenPreview,
            )

            PdfEditorPageAndZoomStrip(
                currentPage = uiState.currentPage,
                pageCount = session.pageCount,
                zoomScale = uiState.zoomScale,
                onPrevPage = { onGoToPage(uiState.currentPage - 1) },
                onNextPage = { onGoToPage(uiState.currentPage + 1) },
                onOpenGoToPage = { showGoToPageDialog = true },
                onZoomOut = { onZoomScaleChange((uiState.zoomScale - 0.5f).coerceAtLeast(1f)) },
                onZoomIn = { onZoomScaleChange((uiState.zoomScale + 0.5f).coerceAtMost(3.5f)) },
                onResetZoom = { onZoomScaleChange(1f) },
            )

            PdfEditorPageCanvas(
                session = session,
                sessionRevision = uiState.sessionRevision,
                currentPage = uiState.currentPage,
                zoomScale = uiState.zoomScale,
                activeTool = uiState.activeTool,
                style = uiState.style,
                pageObjects = uiState.currentPageObjects,
                watermark = uiState.watermark,
                pageNumbers = uiState.pageNumbers,
                headerFooter = uiState.headerFooter,
                selectedObjectId = uiState.selectedObjectId,
                isInteractive = true,
                onZoomScaleChange = onZoomScaleChange,
                onSelectObject = onSelectObject,
                onTapPlaceText = onOpenAddTextDialog,
                onTapEditExistingText = onTapEditExistingText,
                onEditTextObject = onOpenEditTextDialog,
                onTapPlaceComment = onOpenAddCommentDialog,
                onOpenComment = onOpenViewCommentDialog,
                onAddShape = onAddShape,
                onAddMarkup = onAddMarkup,
                onAddFreehandStroke = onAddFreehandStroke,
                onStartLiveGesture = onStartLiveGesture,
                onFinishLiveGesture = onFinishLiveGesture,
                onEraseAtLive = onEraseAtLive,
                onMoveObjectLive = onMoveObjectLive,
                onResizeObjectLive = onResizeObjectLive,
                onRotateImageLive = onRotateImageLive,
                onDeleteObject = onDeleteObjectById,
                renderPage = renderPage,
                loadObjectImage = loadObjectImage,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )

            PdfEditorBottomDock(
                session = session,
                currentPage = uiState.currentPage,
                activeTab = uiState.activeTab,
                activeTool = uiState.activeTool,
                style = uiState.style,
                watermark = uiState.watermark,
                pageNumbers = uiState.pageNumbers,
                headerFooter = uiState.headerFooter,
                exportOptions = uiState.exportOptions,
                selectedObject = uiState.selectedObject,
                pageCommentsCount = uiState.currentPageComments.size,
                isDetectingText = uiState.isDetectingText,
                onSelectTab = onSelectTab,
                onSelectTool = onSelectTool,
                onAddImageClick = onPickGalleryImage,
                onQuickPlaceTextHere = { isOverlay -> onOpenAddTextDialog(0.18f, 0.28f, isOverlay) },
                onOpenNotesList = { onSetNotesListOpen(true) },
                onUpdateStyle = onUpdateStyle,
                onApplyStyleToSelected = onApplyStyleToSelected,
                onEditSelectedObject = {
                    when (val sel = uiState.selectedObject) {
                        is TextBoxObject -> onOpenEditTextDialog(sel.id)
                        is CommentNoteObject -> onOpenViewCommentDialog(sel.id)
                        else -> Unit
                    }
                },
                onRotateSelectedImageBy = onRotateSelectedImageBy,
                onDeleteSelected = onDeleteSelectedObject,
                onPageCropClick = { showPageCropDialog = true },
                onPageRotateLeftClick = { onRotateCurrentPage(-90) },
                onPageRotateRightClick = { onRotateCurrentPage(90) },
                onPageResizeClick = { showPageResizeDialog = true },
                onPageMarginsClick = { showPageMarginsBgDialog = true },
                onPageBackgroundClick = { showPageMarginsBgDialog = true },
                onPageAddBlankClick = onAddBlankPage,
                onPageAddFromGalleryClick = onPickGalleryPage,
                onPageDuplicateClick = { onDuplicatePage(uiState.currentPage) },
                onPageDeleteClick = { showPageDeleteConfirmDialog = true },
                onPageReorderClick = { showPageReorderDialog = true },
                onPageExtractClick = { showPageExtractDialog = true },
                onPageOpenWatermarkDialog = { showWatermarkDialog = true },
                onPageOpenPageNumbersDialog = { showPageNumbersDialog = true },
                onPageOpenHeaderFooterDialog = { showHeaderFooterDialog = true },
                onSignOpenSignaturePicker = { showSignPickerDialog = true },
                onSignOpenDateTimeDialog = { showDateTimeDialog = true },
                onSignOpenStampDialog = { showStampDialog = true },
                onSignOpenWatermarkDialog = { showWatermarkDialog = true },
                onSignClearWatermark = onClearWatermark,
                onExportSaveAsNewPdf = onSaveAsNewPdf,
                onExportPreview = onOpenPreview,
                onExportOpenOptions = { showExportOptionsDialog = true },
                onExportShare = onExportShare,
                onExportPrint = onExportPrint,
            )
        }
    }

    // Pick local PDF from My Documents sheet
    if (showPickMyDocsSheet) {
        PickFromMyDocsPdfSheet(
            myDocuments = myDocuments,
            onlyLocked = false,
            onSelectPdf = { doc -> onPickLocalPdf(doc.file) },
            onDismiss = { showPickMyDocsSheet = false },
        )
    }

    // Recover draft prompt when opening a file that has an autosaved draft
    if (session != null && uiState.recoverableDraft != null) {
        EditorRecoverDraftDialog(
            draft = uiState.recoverableDraft,
            onResume = onResumeDraft,
            onDiscard = onDiscardRecoverableDraft,
        )
    }

    // Add / Edit Text or Edit Text Overlay dialog
    uiState.pendingTextDialog?.let { req ->
        EditorTextObjectDialog(
            request = req,
            onConfirm = onConfirmTextDialog,
            onDelete = req.existingObjectId?.let { id -> { onDeleteObjectById(id) } },
            onDismiss = onDismissTextDialog,
        )
    }

    // Prompt when Edit Text tap finds no text under finger -> offer Add Text instead
    if (uiState.pendingNoTextFoundAt != null) {
        EditorNoTextFoundDialog(
            onAddTextInstead = onOfferAddTextFromNoText,
            onDismiss = onDismissNoTextFound,
        )
    }

    // Add / View / Edit / Delete Comment dialog
    uiState.pendingCommentDialog?.let { req ->
        EditorCommentDialog(
            request = req,
            onConfirm = onConfirmCommentDialog,
            onDelete = req.existingCommentId?.let { id -> { onDeleteObjectById(id) } },
            onDismiss = onDismissCommentDialog,
        )
    }

    // All comments / notes sheet
    if (uiState.isNotesListOpen) {
        val allComments = remember(uiState.objects) {
            uiState.objects.filterIsInstance<CommentNoteObject>().sortedBy { it.pageIndex }
        }
        EditorNotesListSheet(
            allComments = allComments,
            onSelectComment = { comment ->
                onGoToPage(comment.pageIndex)
                onOpenViewCommentDialog(comment.id)
            },
            onDeleteComment = onDeleteObjectById,
            onDismiss = { onSetNotesListOpen(false) },
        )
    }

    // Go-to-Page dialog (reuses existing Viewer GoToPageDialog)
    if (showGoToPageDialog && session != null) {
        GoToPageDialog(
            currentPage = uiState.currentPage,
            pageCount = session.pageCount,
            onJumpToPage = { page ->
                showGoToPageDialog = false
                onGoToPage(page)
            },
            onDismiss = { showGoToPageDialog = false },
        )
    }

    // Exit confirmation dialog with Autosave recovery option
    if (showExitConfirmDialog) {
        EditorExitConfirmDialog(
            onKeepDraftAndExit = {
                showExitConfirmDialog = false
                onKeepDraftAndExit()
                onBack()
            },
            onDiscardAndExit = {
                showExitConfirmDialog = false
                onDiscardActiveDraftAndExit()
                onBack()
            },
            onStay = { showExitConfirmDialog = false },
        )
    }

    // Preview & Save as new PDF dialog
    if (uiState.isPreviewOpen && session != null) {
        EditorPreviewAndSaveDialog(
            session = session,
            sessionRevision = uiState.sessionRevision,
            initialPage = uiState.currentPage,
            allObjects = uiState.objects,
            watermark = uiState.watermark,
            pageNumbers = uiState.pageNumbers,
            headerFooter = uiState.headerFooter,
            outputFileName = uiState.outputFileName,
            onOutputFileNameChange = onOutputFileNameChange,
            onSaveNewPdf = onSaveAsNewPdf,
            onDismiss = onClosePreview,
            renderPage = renderPage,
            loadObjectImage = loadObjectImage,
        )
    }

    // Stage 4b: Sign Tab Dialogs
    if (showSignPickerDialog && session != null) {
        EditorSignaturePickerDialog(
            savedSignatures = uiState.savedSignatures,
            pickedImageUri = pickedSignImageUri,
            loadSavedSignatureBitmap = loadSavedSignatureBitmap,
            previewTypedSignature = previewTypedSignature,
            previewImageSignature = previewImageSignature,
            onPickImageForSignature = onPickSignImage,
            onClearPickedImage = onClearPickedSignImage,
            onPlaceSavedSignature = onPlaceSavedSignature,
            onPlaceDrawnSignature = onPlaceDrawnSignature,
            onPlaceTypedSignature = onPlaceTypedSignature,
            onPlaceImageSignature = onPlaceImageSignature,
            onDismiss = { showSignPickerDialog = false },
        )
    }

    if (showDateTimeDialog && session != null) {
        EditorDateTimeStampDialog(
            onAddDateTime = onAddDateTimeStamp,
            onDismiss = { showDateTimeDialog = false },
        )
    }

    if (showStampDialog && session != null) {
        EditorStampDialog(
            onAddStamp = onAddStamp,
            onDismiss = { showStampDialog = false },
        )
    }

    if (showWatermarkDialog && session != null) {
        EditorWatermarkDialog(
            watermark = uiState.watermark,
            currentPage = uiState.currentPage,
            loadObjectImage = loadObjectImage,
            onPickWatermarkImage = onPickWatermarkImage,
            onApplyWatermark = onApplyWatermark,
            onRemoveWatermark = onClearWatermark,
            onDismiss = { showWatermarkDialog = false },
        )
    }

    if (showPageNumbersDialog && session != null) {
        EditorPageNumbersDialog(
            state = uiState.pageNumbers,
            onApply = onApplyPageNumbers,
            onRemove = onClearPageNumbers,
            onDismiss = { showPageNumbersDialog = false },
        )
    }

    if (showHeaderFooterDialog && session != null) {
        EditorHeaderFooterDialog(
            state = uiState.headerFooter,
            onApply = onApplyHeaderFooter,
            onRemove = onClearHeaderFooter,
            onDismiss = { showHeaderFooterDialog = false },
        )
    }

    // Stage 4b: Page Tab Dialogs
    if (showPageCropDialog && session != null) {
        EditorPageCropDialog(
            session = session,
            pageIndex = uiState.currentPage,
            sessionRevision = uiState.sessionRevision,
            renderPage = renderPage,
            onApplyCrop = { rect ->
                showPageCropDialog = false
                onCropCurrentPage(rect)
            },
            onDismiss = { showPageCropDialog = false },
        )
    }

    if (showPageResizeDialog && session != null) {
        val dims = session.pageDimensions.getOrNull(uiState.currentPage)
        val initialOrient = if ((dims?.widthPt ?: 595f) > (dims?.heightPt ?: 842f)) {
            EditorPageOrientation.LANDSCAPE
        } else {
            EditorPageOrientation.PORTRAIT
        }
        EditorPageResizeDialog(
            initialOrientation = initialOrient,
            onApply = { sizePreset, customW, customH, orientation, applyAll ->
                showPageResizeDialog = false
                onApplyPageLayoutAndStyle(
                    sizePreset,
                    customW,
                    customH,
                    orientation,
                    EditorPageMarginPreset.NONE,
                    android.graphics.Color.WHITE,
                    applyAll,
                )
            },
            onDismiss = { showPageResizeDialog = false },
        )
    }

    if (showPageMarginsBgDialog && session != null) {
        val dims = session.pageDimensions.getOrNull(uiState.currentPage)
        val initialOrient = if ((dims?.widthPt ?: 595f) > (dims?.heightPt ?: 842f)) {
            EditorPageOrientation.LANDSCAPE
        } else {
            EditorPageOrientation.PORTRAIT
        }
        EditorPageMarginsBgDialog(
            initialOrientation = initialOrient,
            onApply = { marginPreset, bgColor, orientation, applyAll ->
                showPageMarginsBgDialog = false
                onApplyPageLayoutAndStyle(
                    EditorPageSizePreset.KEEP_CURRENT,
                    210f,
                    297f,
                    orientation,
                    marginPreset,
                    bgColor,
                    applyAll,
                )
            },
            onDismiss = { showPageMarginsBgDialog = false },
        )
    }

    if (showPageReorderDialog && session != null) {
        EditorPageReorderDialog(
            session = session,
            sessionRevision = uiState.sessionRevision,
            renderPage = renderPage,
            onApplyReorder = { newOrder ->
                showPageReorderDialog = false
                onReorderPages(newOrder)
            },
            onDuplicatePage = onDuplicatePage,
            onDeletePage = onDeletePage,
            onDismiss = { showPageReorderDialog = false },
        )
    }

    if (showPageExtractDialog && session != null) {
        EditorExtractPagesDialog(
            session = session,
            currentPage = uiState.currentPage,
            sessionRevision = uiState.sessionRevision,
            defaultBaseName = uiState.outputFileName.ifBlank { session.sourceDisplayName.substringBeforeLast('.') },
            renderPage = renderPage,
            onExtract = { pages, outName ->
                showPageExtractDialog = false
                onExtractPages(pages, outName)
            },
            onDismiss = { showPageExtractDialog = false },
        )
    }

    if (showPageDeleteConfirmDialog && session != null) {
        EditorDeletePageConfirmDialog(
            pageNumberOneBased = uiState.currentPage + 1,
            onConfirm = {
                showPageDeleteConfirmDialog = false
                onDeletePage(uiState.currentPage)
            },
            onDismiss = { showPageDeleteConfirmDialog = false },
        )
    }

    // Stage 4b: Export Options Dialog
    if (showExportOptionsDialog && session != null) {
        EditorExportSheetDialog(
            outputFileName = uiState.outputFileName,
            exportOptions = uiState.exportOptions,
            onOutputFileNameChange = onOutputFileNameChange,
            onUpdateOptions = onUpdateExportOptions,
            onPreview = onOpenPreview,
            onSaveAsNewPdf = onSaveAsNewPdf,
            onShare = onExportShare,
            onPrint = onExportPrint,
            onDismiss = { showExportOptionsDialog = false },
        )
    }

    // Background page operation loading indicator
    if (uiState.isPageOpInProgress) {
        SmartDocLoadingDialog(
            message = stringResource(R.string.editor_page_op_processing),
            onCancel = null,
        )
    }

    // Background export progress dialog
    uiState.progress?.let { prog ->
        SmartDocLoadingDialog(
            message = stringResource(
                R.string.editor_saving_progress,
                prog.currentPage,
                max(1, prog.totalPages),
            ),
            onCancel = onCancelExport,
        )
    }

    // Existing "PDF File Created Successfully!" screen
    val saved = uiState.savedResult
    if (saved != null) {
        PdfCreatedSuccessScreenDialog(
            displayName = saved.displayName,
            file = saved.savedFile,
            isPdf = true,
            lastModifiedMs = saved.lastModifiedMs,
            subtitleNote = stringResource(
                R.string.editor_saved_success_note,
                saved.totalObjectsCount,
                max(1, saved.editedPagesCount),
            ),
            canOpen = true,
            canRename = true,
            onOpen = onOpenSavedInViewer,
            onMail = onMailSaved,
            onShare = onShareSaved,
            onRenameClick = { showRenameSavedDialog = true },
            onDismiss = {
                onDismissSavedResult()
                onBack()
            },
        )
    }

    if (showRenameSavedDialog && saved != null) {
        RenameFileDialog(
            currentName = saved.displayName,
            onConfirm = { newBase ->
                showRenameSavedDialog = false
                onRenameSaved(saved.savedFile, newBase) { _, _ -> }
            },
            onDismiss = { showRenameSavedDialog = false },
        )
    }
}
