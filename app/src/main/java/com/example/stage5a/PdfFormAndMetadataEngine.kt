package com.example.stage5a

import android.content.Context
import com.example.R
import com.example.core.SafeFileShareHelper
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSString
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionGoTo
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDNamedDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDChoice
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDComboBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDListBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTerminalField
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Local-first PDFBox engine handling:
 * - PDF Form Filler (detect & fill text, checkbox, radio, dropdown AcroForm fields)
 * - Bookmarks & Table of Contents (inspect, edit, reorder, rebuild PDDocumentOutline)
 * - Metadata Editor (inspect & update Title, Author, Subject, Keywords)
 *
 * Never overwrites the original file; always outputs a brand-new PDF in My Documents.
 */
class PdfFormAndMetadataEngine(private val appContext: Context) {

    companion object {
        private const val MIN_REQUIRED_FREE_BYTES = 8L * 1024L * 1024L
        private val pdfBoxInitialized = AtomicBoolean(false)
    }

    private val workDir: File
        get() = File(appContext.cacheDir, "stage5a_form_meta").apply { mkdirs() }

    private fun ensurePdfBoxInitialized() {
        if (pdfBoxInitialized.compareAndSet(false, true)) {
            PDFBoxResourceLoader.init(appContext)
        }
    }

    fun hasEnoughStorage(estimatedBytes: Long = MIN_REQUIRED_FREE_BYTES): Boolean {
        val required = max(MIN_REQUIRED_FREE_BYTES, estimatedBytes)
        val docsSpace = SafeFileShareHelper.getDocumentsDir(appContext).usableSpace
        val cacheSpace = appContext.cacheDir.usableSpace
        return docsSpace >= required && cacheSpace >= MIN_REQUIRED_FREE_BYTES
    }

    // ==================== 1. PDF FORM FILLER ====================

    suspend fun inspectFormFields(sourceFile: File): FormInspectionOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (!sourceFile.exists() || !sourceFile.canRead()) {
            return@withContext FormInspectionOutcome.Failure(Stage5aFailureReason.READ_FAILED)
        }

        try {
            val fields = mutableListOf<PdfFormFieldItem>()
            PDDocument.load(sourceFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                if (doc.isEncrypted) {
                    return@withContext FormInspectionOutcome.Failure(Stage5aFailureReason.PASSWORD_PROTECTED)
                }
                val acroForm = doc.documentCatalog?.acroForm
                if (acroForm != null) {
                    val pageIndexByCosObj = HashMap<Any, Int>(doc.numberOfPages)
                    for (idx in 0 until doc.numberOfPages) {
                        pageIndexByCosObj[doc.getPage(idx).cosObject] = idx
                    }

                    for (field in acroForm.fieldTree) {
                        coroutineContext.ensureActive()
                        if (field !is PDTerminalField) continue

                        val fqName = field.fullyQualifiedName?.takeIf { it.isNotBlank() } ?: continue
                        val displayLabel = field.alternateFieldName?.takeIf { it.isNotBlank() }
                            ?: field.partialName?.takeIf { it.isNotBlank() }
                            ?: fqName
                        val pageIdx = resolveFieldPageIndex(field, doc, pageIndexByCosObj)
                        val readOnly = field.isReadOnly

                        when (field) {
                            is PDTextField -> {
                                fields.add(
                                    PdfFormFieldItem(
                                        fullyQualifiedName = fqName,
                                        displayLabel = displayLabel,
                                        type = FormFieldType.TEXT,
                                        pageIndex = pageIdx,
                                        textValue = field.value.orEmpty(),
                                        isMultiline = field.isMultiline,
                                        isReadOnly = readOnly,
                                    ),
                                )
                            }

                            is PDCheckBox -> {
                                fields.add(
                                    PdfFormFieldItem(
                                        fullyQualifiedName = fqName,
                                        displayLabel = displayLabel,
                                        type = FormFieldType.CHECKBOX,
                                        pageIndex = pageIdx,
                                        isChecked = runCatching { field.isChecked }.getOrDefault(false),
                                        isReadOnly = readOnly,
                                    ),
                                )
                            }

                            is PDRadioButton -> {
                                val rawExportValues = runCatching { field.onValues.toList() }
                                    .getOrDefault(emptyList())
                                    .ifEmpty {
                                        runCatching { field.exportValues ?: emptyList() }.getOrDefault(emptyList())
                                    }
                                    .filter { it.isNotBlank() && !it.equals("Off", ignoreCase = true) }
                                    .distinct()

                                if (rawExportValues.isNotEmpty()) {
                                    val currentVal = runCatching { field.value.orEmpty() }.getOrDefault("")
                                    val normalizedCurrent = if (currentVal.equals("Off", ignoreCase = true)) "" else currentVal
                                    fields.add(
                                        PdfFormFieldItem(
                                            fullyQualifiedName = fqName,
                                            displayLabel = displayLabel,
                                            type = FormFieldType.RADIO,
                                            pageIndex = pageIdx,
                                            selectedOption = normalizedCurrent,
                                            options = rawExportValues.map { FormFieldOption(it, it) },
                                            isReadOnly = readOnly,
                                        ),
                                    )
                                }
                            }

                            is PDComboBox, is PDListBox -> {
                                val choice = field as PDChoice
                                val exportOpts = runCatching { choice.optionsExportValues ?: emptyList() }
                                    .getOrDefault(emptyList())
                                val displayOpts = runCatching { choice.optionsDisplayValues ?: emptyList() }
                                    .getOrDefault(emptyList())
                                val fallbackOpts = runCatching { choice.options ?: emptyList() }
                                    .getOrDefault(emptyList())

                                val effectiveExport = if (exportOpts.isNotEmpty()) exportOpts else fallbackOpts
                                val options = effectiveExport.mapIndexed { idx, exp ->
                                    val disp = displayOpts.getOrNull(idx)?.takeIf { it.isNotBlank() } ?: exp
                                    FormFieldOption(exportValue = exp, displayLabel = disp)
                                }
                                val currentSelected = runCatching { choice.value?.firstOrNull().orEmpty() }
                                    .getOrDefault("")

                                fields.add(
                                    PdfFormFieldItem(
                                        fullyQualifiedName = fqName,
                                        displayLabel = displayLabel,
                                        type = FormFieldType.DROPDOWN,
                                        pageIndex = pageIdx,
                                        selectedOption = currentSelected,
                                        options = options,
                                        isReadOnly = readOnly,
                                    ),
                                )
                            }
                        }
                    }
                }
            }

            // Sort by page index (putting unknown page last) while preserving field order within each page
            val sorted = fields.sortedWith(
                compareBy<PdfFormFieldItem> { if (it.pageIndex >= 0) it.pageIndex else Int.MAX_VALUE },
            )
            FormInspectionOutcome.Success(sorted)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: InvalidPasswordException) {
            FormInspectionOutcome.Failure(Stage5aFailureReason.PASSWORD_PROTECTED)
        } catch (_: OutOfMemoryError) {
            FormInspectionOutcome.Failure(Stage5aFailureReason.OUT_OF_MEMORY)
        } catch (_: Exception) {
            FormInspectionOutcome.Failure(Stage5aFailureReason.CORRUPTED_FILE)
        }
    }

    suspend fun saveFilledForm(
        sourceFile: File,
        fields: List<PdfFormFieldItem>,
        flattenForm: Boolean,
        outputBaseName: String,
        onProgress: (Int, Int) -> Unit,
    ): FormSaveOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (!sourceFile.exists() || !sourceFile.canRead()) {
            return@withContext FormSaveOutcome.Failure(Stage5aFailureReason.READ_FAILED)
        }
        if (!hasEnoughStorage(sourceFile.length() * 2L + MIN_REQUIRED_FREE_BYTES)) {
            return@withContext FormSaveOutcome.Failure(Stage5aFailureReason.LOW_STORAGE)
        }

        val tempOut = File(workDir, "form_${UUID.randomUUID()}.pdf")
        try {
            var updatedCount = 0
            val totalSteps = max(1, fields.size + 1)

            PDDocument.load(sourceFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                if (doc.isEncrypted) {
                    return@withContext FormSaveOutcome.Failure(Stage5aFailureReason.PASSWORD_PROTECTED)
                }
                val acroForm = doc.documentCatalog?.acroForm
                    ?: return@withContext FormSaveOutcome.Failure(Stage5aFailureReason.INVALID_INPUT)

                var unicodeFontName: COSName? = null

                fields.forEachIndexed { idx, item ->
                    coroutineContext.ensureActive()
                    onProgress(idx + 1, totalSteps)
                    if (item.isReadOnly) return@forEachIndexed

                    val pdfField = acroForm.getField(item.fullyQualifiedName) ?: return@forEachIndexed
                    when (item.type) {
                        FormFieldType.TEXT -> {
                            val tf = pdfField as? PDTextField ?: return@forEachIndexed
                            val valueToWrite = item.textValue
                            val setOk = runCatching {
                                tf.setValue(valueToWrite)
                                true
                            }.getOrDefault(false)

                            if (!setOk && valueToWrite.isNotEmpty()) {
                                // Fallback: register bundled Noto Sans Devanagari Unicode font for non-WinAnsi text
                                val fontResName = unicodeFontName ?: runCatching {
                                    val resources = acroForm.defaultResources ?: PDResources().also {
                                        acroForm.defaultResources = it
                                    }
                                    val font = appContext.resources.openRawResource(R.font.noto_sans_devanagari).use { stream ->
                                        PDType0Font.load(doc, stream, false)
                                    }
                                    resources.add(font)
                                }.getOrNull().also { unicodeFontName = it }

                                if (fontResName != null) {
                                    runCatching {
                                        tf.defaultAppearance = "/${fontResName.name} 11 Tf 0 g"
                                        tf.setValue(valueToWrite)
                                    }.onFailure {
                                        // Store raw COS string value even if appearance stream fails
                                        tf.cosObject.setItem(COSName.V, COSString(valueToWrite))
                                    }
                                } else {
                                    tf.cosObject.setItem(COSName.V, COSString(valueToWrite))
                                }
                            }
                            updatedCount++
                        }

                        FormFieldType.CHECKBOX -> {
                            val cb = pdfField as? PDCheckBox ?: return@forEachIndexed
                            runCatching {
                                if (item.isChecked) cb.check() else cb.unCheck()
                            }
                            updatedCount++
                        }

                        FormFieldType.RADIO -> {
                            val rb = pdfField as? PDRadioButton ?: return@forEachIndexed
                            runCatching {
                                if (item.selectedOption.isBlank()) {
                                    rb.setValue("Off")
                                } else {
                                    rb.setValue(item.selectedOption)
                                }
                            }
                            updatedCount++
                        }

                        FormFieldType.DROPDOWN -> {
                            val choice = pdfField as? PDChoice ?: return@forEachIndexed
                            runCatching {
                                if (item.selectedOption.isBlank()) {
                                    choice.setValue(emptyList<String>())
                                } else {
                                    choice.setValue(item.selectedOption)
                                }
                            }
                            updatedCount++
                        }
                    }
                }

                onProgress(totalSteps, totalSteps)
                if (flattenForm) {
                    runCatching { acroForm.flatten() }
                } else {
                    acroForm.needAppearances = true
                    runCatching { acroForm.refreshAppearances() }
                }

                doc.save(tempOut)
            }

            val finalOut = createUniqueOutputFile(outputBaseName)
            if (!moveOrCopyToOutput(tempOut, finalOut)) {
                return@withContext FormSaveOutcome.Failure(Stage5aFailureReason.SAVE_FAILED)
            }
            FormSaveOutcome.Success(savedFile = finalOut, updatedCount = updatedCount)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: InvalidPasswordException) {
            FormSaveOutcome.Failure(Stage5aFailureReason.PASSWORD_PROTECTED)
        } catch (_: OutOfMemoryError) {
            FormSaveOutcome.Failure(Stage5aFailureReason.OUT_OF_MEMORY)
        } catch (_: IOException) {
            FormSaveOutcome.Failure(
                if (!hasEnoughStorage()) Stage5aFailureReason.LOW_STORAGE else Stage5aFailureReason.SAVE_FAILED,
            )
        } catch (_: Exception) {
            FormSaveOutcome.Failure(Stage5aFailureReason.CORRUPTED_FILE)
        } finally {
            tempOut.delete()
        }
    }

    private fun resolveFieldPageIndex(
        field: PDTerminalField,
        doc: PDDocument,
        pageIndexByCosObj: Map<Any, Int>,
    ): Int {
        val widget = field.widgets?.firstOrNull() ?: return -1
        val page = widget.page
        if (page != null) {
            pageIndexByCosObj[page.cosObject]?.let { return it }
            val idx = doc.pages.indexOf(page)
            if (idx >= 0) return idx
        }
        return -1
    }

    // ==================== 2. BOOKMARKS & TOC ====================

    suspend fun inspectBookmarks(sourceFile: File): BookmarksInspectionOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (!sourceFile.exists() || !sourceFile.canRead()) {
            return@withContext BookmarksInspectionOutcome.Failure(Stage5aFailureReason.READ_FAILED)
        }

        try {
            val bookmarks = mutableListOf<PdfBookmarkItem>()
            PDDocument.load(sourceFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                if (doc.isEncrypted) {
                    return@withContext BookmarksInspectionOutcome.Failure(Stage5aFailureReason.PASSWORD_PROTECTED)
                }
                val pageCount = doc.numberOfPages
                val outline = doc.documentCatalog?.documentOutline
                if (outline != null && pageCount > 0) {
                    collectOutlineItems(
                        doc = doc,
                        firstChild = outline.firstChild,
                        level = 0,
                        pageCount = pageCount,
                        out = bookmarks,
                    )
                }
            }
            BookmarksInspectionOutcome.Success(bookmarks)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: InvalidPasswordException) {
            BookmarksInspectionOutcome.Failure(Stage5aFailureReason.PASSWORD_PROTECTED)
        } catch (_: OutOfMemoryError) {
            BookmarksInspectionOutcome.Failure(Stage5aFailureReason.OUT_OF_MEMORY)
        } catch (_: Exception) {
            BookmarksInspectionOutcome.Failure(Stage5aFailureReason.CORRUPTED_FILE)
        }
    }

    private fun collectOutlineItems(
        doc: PDDocument,
        firstChild: PDOutlineItem?,
        level: Int,
        pageCount: Int,
        out: MutableList<PdfBookmarkItem>,
    ) {
        var current = firstChild
        var guard = 0
        while (current != null && guard < 2000) {
            guard++
            val title = current.title?.trim().orEmpty().ifEmpty { "Bookmark" }
            val pageIndex = resolveOutlinePageIndex(doc, current).coerceIn(0, max(0, pageCount - 1))
            out.add(
                PdfBookmarkItem(
                    title = title,
                    pageIndex = pageIndex,
                    level = level.coerceIn(0, 1),
                ),
            )
            if (current.firstChild != null) {
                collectOutlineItems(doc, current.firstChild, level + 1, pageCount, out)
            }
            current = current.nextSibling
        }
    }

    private fun resolveOutlinePageIndex(doc: PDDocument, item: PDOutlineItem): Int {
        runCatching {
            val foundPage: PDPage? = item.findDestinationPage(doc)
            if (foundPage != null) {
                val idx = doc.pages.indexOf(foundPage)
                if (idx >= 0) return idx
            }
        }
        val dest: PDDestination? = runCatching { item.destination }.getOrNull()
            ?: runCatching { (item.action as? PDActionGoTo)?.destination }.getOrNull()

        return resolveDestinationPageIndex(doc, dest)
    }

    private fun resolveDestinationPageIndex(doc: PDDocument, dest: PDDestination?): Int {
        if (dest == null) return 0
        return when (dest) {
            is PDPageDestination -> {
                val page = dest.page
                if (page != null) {
                    doc.pages.indexOf(page).takeIf { it >= 0 } ?: 0
                } else {
                    val pageNum = dest.pageNumber
                    if (pageNum >= 0) pageNum else 0
                }
            }
            is PDNamedDestination -> {
                val resolved = runCatching { doc.documentCatalog.findNamedDestinationPage(dest) }.getOrNull()
                if (resolved != null) resolveDestinationPageIndex(doc, resolved) else 0
            }
            else -> 0
        }
    }

    suspend fun saveBookmarks(
        sourceFile: File,
        bookmarks: List<PdfBookmarkItem>,
        outputBaseName: String,
        onProgress: (Int, Int) -> Unit,
    ): BookmarksSaveOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (!sourceFile.exists() || !sourceFile.canRead()) {
            return@withContext BookmarksSaveOutcome.Failure(Stage5aFailureReason.READ_FAILED)
        }
        if (!hasEnoughStorage(sourceFile.length() * 2L + MIN_REQUIRED_FREE_BYTES)) {
            return@withContext BookmarksSaveOutcome.Failure(Stage5aFailureReason.LOW_STORAGE)
        }

        val tempOut = File(workDir, "bookmarks_${UUID.randomUUID()}.pdf")
        try {
            val totalSteps = max(1, bookmarks.size + 1)
            PDDocument.load(sourceFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                if (doc.isEncrypted) {
                    return@withContext BookmarksSaveOutcome.Failure(Stage5aFailureReason.PASSWORD_PROTECTED)
                }
                val pageCount = doc.numberOfPages
                if (pageCount <= 0) {
                    return@withContext BookmarksSaveOutcome.Failure(Stage5aFailureReason.CORRUPTED_FILE)
                }

                if (bookmarks.isEmpty()) {
                    doc.documentCatalog.documentOutline = null
                } else {
                    val outline = PDDocumentOutline()
                    doc.documentCatalog.documentOutline = outline

                    var lastTopLevelItem: PDOutlineItem? = null

                    bookmarks.forEachIndexed { idx, bm ->
                        coroutineContext.ensureActive()
                        onProgress(idx + 1, totalSteps)

                        val safePage = bm.pageIndex.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
                        val dest = PDPageFitDestination().apply {
                            page = doc.getPage(safePage)
                        }
                        val outlineItem = PDOutlineItem().apply {
                            title = bm.title.trim().ifEmpty { "Page ${safePage + 1}" }
                            destination = dest
                        }

                        if (bm.level > 0 && lastTopLevelItem != null) {
                            lastTopLevelItem?.addLast(outlineItem)
                        } else {
                            outline.addLast(outlineItem)
                            lastTopLevelItem = outlineItem
                        }
                    }
                    outline.openNode()
                }

                onProgress(totalSteps, totalSteps)
                doc.save(tempOut)
            }

            val finalOut = createUniqueOutputFile(outputBaseName)
            if (!moveOrCopyToOutput(tempOut, finalOut)) {
                return@withContext BookmarksSaveOutcome.Failure(Stage5aFailureReason.SAVE_FAILED)
            }
            BookmarksSaveOutcome.Success(savedFile = finalOut, bookmarkCount = bookmarks.size)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: InvalidPasswordException) {
            BookmarksSaveOutcome.Failure(Stage5aFailureReason.PASSWORD_PROTECTED)
        } catch (_: OutOfMemoryError) {
            BookmarksSaveOutcome.Failure(Stage5aFailureReason.OUT_OF_MEMORY)
        } catch (_: IOException) {
            BookmarksSaveOutcome.Failure(
                if (!hasEnoughStorage()) Stage5aFailureReason.LOW_STORAGE else Stage5aFailureReason.SAVE_FAILED,
            )
        } catch (_: Exception) {
            BookmarksSaveOutcome.Failure(Stage5aFailureReason.CORRUPTED_FILE)
        } finally {
            tempOut.delete()
        }
    }

    // ==================== 3. METADATA EDITOR ====================

    suspend fun inspectMetadata(sourceFile: File): MetadataInspectionOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (!sourceFile.exists() || !sourceFile.canRead()) {
            return@withContext MetadataInspectionOutcome.Failure(Stage5aFailureReason.READ_FAILED)
        }

        try {
            val info = PDDocument.load(sourceFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                if (doc.isEncrypted) {
                    return@withContext MetadataInspectionOutcome.Failure(Stage5aFailureReason.PASSWORD_PROTECTED)
                }
                val docInfo = doc.documentInformation
                PdfMetadataInfo(
                    title = docInfo?.title.orEmpty(),
                    author = docInfo?.author.orEmpty(),
                    subject = docInfo?.subject.orEmpty(),
                    keywords = docInfo?.keywords.orEmpty(),
                    creator = docInfo?.creator.orEmpty(),
                    producer = docInfo?.producer.orEmpty(),
                )
            }
            MetadataInspectionOutcome.Success(info)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: InvalidPasswordException) {
            MetadataInspectionOutcome.Failure(Stage5aFailureReason.PASSWORD_PROTECTED)
        } catch (_: OutOfMemoryError) {
            MetadataInspectionOutcome.Failure(Stage5aFailureReason.OUT_OF_MEMORY)
        } catch (_: Exception) {
            MetadataInspectionOutcome.Failure(Stage5aFailureReason.CORRUPTED_FILE)
        }
    }

    suspend fun saveMetadata(
        sourceFile: File,
        metadata: PdfMetadataInfo,
        outputBaseName: String,
        onProgress: (Int, Int) -> Unit,
    ): MetadataSaveOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (!sourceFile.exists() || !sourceFile.canRead()) {
            return@withContext MetadataSaveOutcome.Failure(Stage5aFailureReason.READ_FAILED)
        }
        if (!hasEnoughStorage(sourceFile.length() * 2L + MIN_REQUIRED_FREE_BYTES)) {
            return@withContext MetadataSaveOutcome.Failure(Stage5aFailureReason.LOW_STORAGE)
        }

        val tempOut = File(workDir, "meta_${UUID.randomUUID()}.pdf")
        try {
            onProgress(1, 2)
            PDDocument.load(sourceFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                if (doc.isEncrypted) {
                    return@withContext MetadataSaveOutcome.Failure(Stage5aFailureReason.PASSWORD_PROTECTED)
                }
                val info = doc.documentInformation
                info.title = metadata.title.trim().ifEmpty { null }
                info.author = metadata.author.trim().ifEmpty { null }
                info.subject = metadata.subject.trim().ifEmpty { null }
                info.keywords = metadata.keywords.trim().ifEmpty { null }
                doc.documentInformation = info

                // Remove stale XMP catalog stream so readers reflect the edited Info dictionary
                runCatching { doc.documentCatalog.metadata = null }

                onProgress(2, 2)
                doc.save(tempOut)
            }

            val finalOut = createUniqueOutputFile(outputBaseName)
            if (!moveOrCopyToOutput(tempOut, finalOut)) {
                return@withContext MetadataSaveOutcome.Failure(Stage5aFailureReason.SAVE_FAILED)
            }
            MetadataSaveOutcome.Success(finalOut)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: InvalidPasswordException) {
            MetadataSaveOutcome.Failure(Stage5aFailureReason.PASSWORD_PROTECTED)
        } catch (_: OutOfMemoryError) {
            MetadataSaveOutcome.Failure(Stage5aFailureReason.OUT_OF_MEMORY)
        } catch (_: IOException) {
            MetadataSaveOutcome.Failure(
                if (!hasEnoughStorage()) Stage5aFailureReason.LOW_STORAGE else Stage5aFailureReason.SAVE_FAILED,
            )
        } catch (_: Exception) {
            MetadataSaveOutcome.Failure(Stage5aFailureReason.CORRUPTED_FILE)
        } finally {
            tempOut.delete()
        }
    }

    // ==================== FILE HELPERS ====================

    private fun createUniqueOutputFile(requestedBaseName: String): File {
        val docsDir = SafeFileShareHelper.getDocumentsDir(appContext)
        val cleanBase = sanitizeBaseName(requestedBaseName)
        var candidate = File(docsDir, "$cleanBase.pdf")
        var counter = 1
        while (candidate.exists()) {
            candidate = File(docsDir, "${cleanBase}_$counter.pdf")
            counter++
        }
        return candidate
    }

    fun sanitizeBaseName(raw: String): String {
        val stripped = raw.trim().removeSuffix(".pdf").removeSuffix(".PDF")
        val cleaned = stripped.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim('_', '.')
        return cleaned.ifBlank { "SmartDoc_${System.currentTimeMillis()}" }
    }

    private fun moveOrCopyToOutput(temp: File, dest: File): Boolean {
        if (!temp.exists() || temp.length() <= 0L) return false
        if (temp.renameTo(dest)) return true
        return try {
            FileInputStream(temp).use { input ->
                FileOutputStream(dest).use { output ->
                    val buffer = ByteArray(128 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            }
            temp.delete()
            dest.exists() && dest.length() > 0L
        } catch (_: Exception) {
            dest.delete()
            false
        }
    }
}
