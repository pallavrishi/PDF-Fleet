package com.example.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.tools.HeaderFooterConfig
import com.example.tools.HorizontalAlignmentOption
import com.example.tools.PageNumberConfig
import com.example.tools.PageNumberFormat
import com.example.tools.PageNumberPosition
import com.example.tools.StampFontSize
import com.example.tools.WatermarkColorPreset
import com.example.tools.WatermarkImageScale
import com.example.tools.WatermarkPosition
import com.example.tools.WatermarkType
import org.json.JSONArray
import org.json.JSONObject

data class LoadedEditorDraft(
    val draftId: String,
    val sourceKey: String,
    val displayName: String,
    val workingPdfFile: File,
    val currentPage: Int,
    val updatedAtMs: Long,
    val objects: List<PdfEditorObject>,
    val watermark: EditorWatermarkState = EditorWatermarkState(),
    val pageNumbers: EditorPageNumbersState = EditorPageNumbersState(),
    val headerFooter: EditorHeaderFooterState = EditorHeaderFooterState(),
    val hasPageStructuralChanges: Boolean = false,
)

/**
 * Local-first autosave store for PDF Editor drafts.
 * Stores draft JSON + working source PDF copy + imported image assets in app-private storage
 * (`filesDir/editor_drafts/<draftId>/`) so interrupted edits can be recovered cleanly offline.
 */
class PdfEditorDraftStore(private val appContext: Context) {

    companion object {
        private const val DRAFTS_ROOT = "editor_drafts"
        private const val DRAFT_JSON_NAME = "draft.json"
        private const val SOURCE_PDF_NAME = "source.pdf"
        private const val IMAGES_DIR_NAME = "images"
        private const val MAX_STORED_DRAFTS = 6
        private const val MAX_IMPORTED_IMAGE_DIM = 1400
    }

    private val draftsRoot: File
        get() = File(appContext.filesDir, DRAFTS_ROOT).apply { mkdirs() }

    fun getDraftDir(draftId: String): File = File(draftsRoot, draftId).apply { mkdirs() }

    fun getDraftImagesDir(draftId: String): File = File(getDraftDir(draftId), IMAGES_DIR_NAME).apply { mkdirs() }

    fun getDraftSourcePdfFile(draftId: String): File = File(getDraftDir(draftId), SOURCE_PDF_NAME)

    fun resolveImageFile(draftId: String, imageFileName: String): File {
        return File(getDraftImagesDir(draftId), imageFileName)
    }

    suspend fun importGalleryImageForDraft(
        draftId: String,
        sourceUri: Uri,
    ): Pair<String, Float>? = withContext(Dispatchers.IO) {
        try {
            val finalBitmap = com.example.core.SafeImageDecoder.decodeDownscaledUri(
                context = appContext,
                uri = sourceUri,
                maxDimPx = MAX_IMPORTED_IMAGE_DIM,
            ) ?: return@withContext null

            val aspect = if (finalBitmap.height > 0) {
                (finalBitmap.width.toFloat() / finalBitmap.height.toFloat()).coerceIn(0.25f, 4f)
            } else {
                1f
            }

            val fileName = "img_${UUID.randomUUID()}.png"
            val outFile = resolveImageFile(draftId, fileName)
            try {
                FileOutputStream(outFile).use { out ->
                    finalBitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
                    out.flush()
                }
            } finally {
                if (!finalBitmap.isRecycled) finalBitmap.recycle()
            }

            if (outFile.exists() && outFile.length() > 0L) {
                fileName to aspect
            } else {
                outFile.delete()
                null
            }
        } catch (_: OutOfMemoryError) {
            System.gc()
            null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun importBitmapForDraft(
        draftId: String,
        bitmap: Bitmap,
        prefix: String = "sig",
    ): Pair<String, Float>? = withContext(Dispatchers.IO) {
        try {
            val aspect = if (bitmap.height > 0) {
                (bitmap.width.toFloat() / bitmap.height.toFloat()).coerceIn(0.25f, 6f)
            } else {
                2.5f
            }
            val fileName = "${prefix}_${UUID.randomUUID()}.png"
            val outFile = resolveImageFile(draftId, fileName)
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
                fos.flush()
            }
            if (outFile.exists() && outFile.length() > 0L) {
                fileName to aspect
            } else {
                outFile.delete()
                null
            }
        } catch (_: OutOfMemoryError) {
            System.gc()
            null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun copyFileToDraftImages(
        draftId: String,
        sourceFile: File,
        prefix: String = "sig",
    ): Pair<String, Float>? = withContext(Dispatchers.IO) {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) return@withContext null
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(sourceFile.absolutePath, bounds)
            val aspect = if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                (bounds.outWidth.toFloat() / bounds.outHeight.toFloat()).coerceIn(0.25f, 6f)
            } else {
                2.5f
            }
            val fileName = "${prefix}_${UUID.randomUUID()}.png"
            val outFile = resolveImageFile(draftId, fileName)
            sourceFile.copyTo(outFile, overwrite = true)
            if (outFile.exists() && outFile.length() > 0L) fileName to aspect else null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun saveDraft(
        session: EditorDocumentSession,
        currentPage: Int,
        objects: List<PdfEditorObject>,
        watermark: EditorWatermarkState = EditorWatermarkState(),
        pageNumbers: EditorPageNumbersState = EditorPageNumbersState(),
        headerFooter: EditorHeaderFooterState = EditorHeaderFooterState(),
        hasPageStructuralChanges: Boolean = false,
    ): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val draftDir = getDraftDir(session.draftId)
        val jsonFile = File(draftDir, DRAFT_JSON_NAME)
        val tempFile = File(draftDir, "$DRAFT_JSON_NAME.tmp")

        val root = JSONObject().apply {
            put("version", 3)
            put("draftId", session.draftId)
            put("sourceKey", session.sourceKey)
            put("displayName", session.sourceDisplayName)
            put("currentPage", currentPage)
            put("updatedAtMs", now)
            put("hasPageStructuralChanges", hasPageStructuralChanges)
            put("objects", serializeObjects(objects))
            put("watermark", serializeWatermark(watermark))
            put("pageNumbers", serializePageNumbers(pageNumbers))
            put("headerFooter", serializeHeaderFooter(headerFooter))
        }

        tempFile.writeText(root.toString(), Charsets.UTF_8)
        if (!tempFile.renameTo(jsonFile)) {
            tempFile.copyTo(jsonFile, overwrite = true)
            tempFile.delete()
        }

        pruneOldDrafts(keepDraftId = session.draftId)
        now
    }

    suspend fun findRecoverableDraft(sourceKey: String? = null): EditorDraftSummary? = withContext(Dispatchers.IO) {
        val candidates = listDraftSummariesInternal()
        if (sourceKey != null) {
            candidates.firstOrNull { it.sourceKey == sourceKey && it.objectCount > 0 }
        } else {
            candidates.firstOrNull { it.objectCount > 0 }
        }
    }

    suspend fun loadDraft(draftId: String): LoadedEditorDraft? = withContext(Dispatchers.IO) {
        val draftDir = File(draftsRoot, draftId)
        val jsonFile = File(draftDir, DRAFT_JSON_NAME)
        val pdfFile = File(draftDir, SOURCE_PDF_NAME)
        if (!jsonFile.exists() || !pdfFile.exists() || pdfFile.length() <= 0L) return@withContext null

        runCatching {
            val root = JSONObject(jsonFile.readText(Charsets.UTF_8))
            val objects = deserializeObjects(root.optJSONArray("objects") ?: JSONArray())
            val watermark = root.optJSONObject("watermark")?.let(::deserializeWatermark) ?: EditorWatermarkState()
            val pageNumbers = root.optJSONObject("pageNumbers")?.let(::deserializePageNumbers) ?: EditorPageNumbersState()
            val headerFooter = root.optJSONObject("headerFooter")?.let(::deserializeHeaderFooter) ?: EditorHeaderFooterState()
            val hasPageChanges = root.optBoolean("hasPageStructuralChanges", false)
            LoadedEditorDraft(
                draftId = root.optString("draftId", draftId),
                sourceKey = root.optString("sourceKey", ""),
                displayName = root.optString("displayName", "document.pdf"),
                workingPdfFile = pdfFile,
                currentPage = root.optInt("currentPage", 0).coerceAtLeast(0),
                updatedAtMs = root.optLong("updatedAtMs", jsonFile.lastModified()),
                objects = objects,
                watermark = watermark,
                pageNumbers = pageNumbers,
                headerFooter = headerFooter,
                hasPageStructuralChanges = hasPageChanges,
            )
        }.getOrNull()
    }

    suspend fun deleteDraft(draftId: String) = withContext(Dispatchers.IO) {
        runCatching {
            File(draftsRoot, draftId).deleteRecursively()
        }
    }

    private fun listDraftSummariesInternal(): List<EditorDraftSummary> {
        val dirs = draftsRoot.listFiles()?.filter { it.isDirectory } ?: return emptyList()
        return dirs.mapNotNull { dir ->
            val jsonFile = File(dir, DRAFT_JSON_NAME)
            val pdfFile = File(dir, SOURCE_PDF_NAME)
            if (!jsonFile.exists() || !pdfFile.exists() || pdfFile.length() <= 0L) return@mapNotNull null
            runCatching {
                val root = JSONObject(jsonFile.readText(Charsets.UTF_8))
                val objs = root.optJSONArray("objects")
                val wmEnabled = root.optJSONObject("watermark")?.optBoolean("enabled", false) ?: false
                val pnEnabled = root.optJSONObject("pageNumbers")?.optBoolean("enabled", false) ?: false
                val hfEnabled = root.optJSONObject("headerFooter")?.optBoolean("enabled", false) ?: false
                val pageChanged = root.optBoolean("hasPageStructuralChanges", false)
                val count = (objs?.length() ?: 0) +
                    (if (wmEnabled) 1 else 0) +
                    (if (pnEnabled) 1 else 0) +
                    (if (hfEnabled) 1 else 0) +
                    (if (pageChanged) 1 else 0)
                EditorDraftSummary(
                    draftId = root.optString("draftId", dir.name),
                    sourceKey = root.optString("sourceKey", ""),
                    displayName = root.optString("displayName", "document.pdf"),
                    updatedAtMs = root.optLong("updatedAtMs", jsonFile.lastModified()),
                    objectCount = count,
                    currentPage = root.optInt("currentPage", 0).coerceAtLeast(0),
                )
            }.getOrNull()
        }.sortedByDescending { it.updatedAtMs }
    }

    private fun pruneOldDrafts(keepDraftId: String) {
        val summaries = listDraftSummariesInternal()
        if (summaries.size <= MAX_STORED_DRAFTS) return
        summaries.drop(MAX_STORED_DRAFTS).forEach { old ->
            if (old.draftId != keepDraftId) {
                runCatching { File(draftsRoot, old.draftId).deleteRecursively() }
            }
        }
    }

    private fun serializeObjects(objects: List<PdfEditorObject>): JSONArray {
        val arr = JSONArray()
        for (obj in objects) {
            val item = JSONObject()
            item.put("id", obj.id)
            item.put("pageIndex", obj.pageIndex)
            when (obj) {
                is TextBoxObject -> {
                    item.put("type", "text")
                    item.put("x", obj.x.toDouble())
                    item.put("y", obj.y.toDouble())
                    item.put("width", obj.width.toDouble())
                    item.put("height", obj.height.toDouble())
                    item.put("text", obj.text)
                    item.put("fontFamily", obj.fontFamily.name)
                    item.put("fontSizePt", obj.fontSizePt.toDouble())
                    item.put("textColorArgb", obj.textColorArgb)
                    item.put("isBold", obj.isBold)
                    item.put("isItalic", obj.isItalic)
                    item.put("alignment", obj.alignment.name)
                    item.put("backgroundColorArgb", obj.backgroundColorArgb)
                    item.put("isOverlayCover", obj.isOverlayCover)
                }

                is ImageObject -> {
                    item.put("type", "image")
                    item.put("x", obj.x.toDouble())
                    item.put("y", obj.y.toDouble())
                    item.put("width", obj.width.toDouble())
                    item.put("height", obj.height.toDouble())
                    item.put("rotationDeg", obj.rotationDeg.toDouble())
                    item.put("imageFileName", obj.imageFileName)
                    item.put("isSignature", obj.isSignature)
                }

                is StampObject -> {
                    item.put("type", "stamp")
                    item.put("x", obj.x.toDouble())
                    item.put("y", obj.y.toDouble())
                    item.put("width", obj.width.toDouble())
                    item.put("height", obj.height.toDouble())
                    item.put("rotationDeg", obj.rotationDeg.toDouble())
                    item.put("text", obj.text)
                    item.put("preset", obj.preset.name)
                    item.put("colorArgb", obj.colorArgb)
                    item.put("showBorder", obj.showBorder)
                }

                is ShapeObject -> {
                    item.put("type", "shape")
                    item.put("shapeType", obj.shapeType.name)
                    item.put("startX", obj.startX.toDouble())
                    item.put("startY", obj.startY.toDouble())
                    item.put("endX", obj.endX.toDouble())
                    item.put("endY", obj.endY.toDouble())
                    item.put("colorArgb", obj.colorArgb)
                    item.put("strokeWidthPt", obj.strokeWidthPt.toDouble())
                }

                is MarkupObject -> {
                    item.put("type", "markup")
                    item.put("markupType", obj.markupType.name)
                    item.put("x", obj.x.toDouble())
                    item.put("y", obj.y.toDouble())
                    item.put("width", obj.width.toDouble())
                    item.put("height", obj.height.toDouble())
                    item.put("colorArgb", obj.colorArgb)
                }

                is FreehandStrokeObject -> {
                    item.put("type", "stroke")
                    item.put("colorArgb", obj.colorArgb)
                    item.put("strokeWidthPt", obj.strokeWidthPt.toDouble())
                    val pts = JSONArray()
                    obj.points.forEach { pt ->
                        pts.put(JSONArray().put(pt.x.toDouble()).put(pt.y.toDouble()))
                    }
                    item.put("points", pts)
                }

                is CommentNoteObject -> {
                    item.put("type", "comment")
                    item.put("x", obj.x.toDouble())
                    item.put("y", obj.y.toDouble())
                    item.put("text", obj.text)
                    item.put("colorArgb", obj.colorArgb)
                    item.put("createdAtMs", obj.createdAtMs)
                }
            }
            arr.put(item)
        }
        return arr
    }

    private fun deserializeObjects(arr: JSONArray): List<PdfEditorObject> {
        val result = mutableListOf<PdfEditorObject>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val id = item.optString("id", UUID.randomUUID().toString())
            val pageIndex = item.optInt("pageIndex", 0).coerceAtLeast(0)
            when (item.optString("type")) {
                "text" -> {
                    result.add(
                        TextBoxObject(
                            id = id,
                            pageIndex = pageIndex,
                            x = item.optDouble("x", 0.1).toFloat(),
                            y = item.optDouble("y", 0.1).toFloat(),
                            width = item.optDouble("width", 0.35).toFloat().coerceAtLeast(0.06f),
                            height = item.optDouble("height", 0.08).toFloat().coerceAtLeast(0.03f),
                            text = item.optString("text", ""),
                            fontFamily = runCatching {
                                EditorFontFamily.valueOf(item.optString("fontFamily", "SANS"))
                            }.getOrDefault(EditorFontFamily.SANS),
                            fontSizePt = item.optDouble("fontSizePt", 16.0).toFloat().coerceIn(8f, 56f),
                            textColorArgb = item.optInt("textColorArgb", 0xFF111827.toInt()),
                            isBold = item.optBoolean("isBold", false),
                            isItalic = item.optBoolean("isItalic", false),
                            alignment = runCatching {
                                EditorTextAlign.valueOf(item.optString("alignment", "LEFT"))
                            }.getOrDefault(EditorTextAlign.LEFT),
                            backgroundColorArgb = item.optInt("backgroundColorArgb", 0x00000000),
                            isOverlayCover = item.optBoolean("isOverlayCover", false),
                        ),
                    )
                }

                "image" -> {
                    val fileName = item.optString("imageFileName", "")
                    if (fileName.isNotBlank()) {
                        result.add(
                            ImageObject(
                                id = id,
                                pageIndex = pageIndex,
                                x = item.optDouble("x", 0.2).toFloat(),
                                y = item.optDouble("y", 0.2).toFloat(),
                                width = item.optDouble("width", 0.3).toFloat().coerceAtLeast(0.05f),
                                height = item.optDouble("height", 0.25).toFloat().coerceAtLeast(0.05f),
                                rotationDeg = item.optDouble("rotationDeg", 0.0).toFloat(),
                                imageFileName = fileName,
                                isSignature = item.optBoolean("isSignature", false),
                            ),
                        )
                    }
                }

                "stamp" -> {
                    result.add(
                        StampObject(
                            id = id,
                            pageIndex = pageIndex,
                            x = item.optDouble("x", 0.25).toFloat(),
                            y = item.optDouble("y", 0.25).toFloat(),
                            width = item.optDouble("width", 0.34).toFloat().coerceAtLeast(0.10f),
                            height = item.optDouble("height", 0.09).toFloat().coerceAtLeast(0.04f),
                            rotationDeg = item.optDouble("rotationDeg", -10.0).toFloat(),
                            text = item.optString("text", "APPROVED"),
                            preset = runCatching {
                                EditorStampPreset.valueOf(item.optString("preset", "APPROVED"))
                            }.getOrDefault(EditorStampPreset.APPROVED),
                            colorArgb = item.optInt("colorArgb", EditorStampPreset.APPROVED.defaultColorArgb),
                            showBorder = item.optBoolean("showBorder", true),
                        ),
                    )
                }

                "shape" -> {
                    result.add(
                        ShapeObject(
                            id = id,
                            pageIndex = pageIndex,
                            shapeType = runCatching {
                                EditorShapeType.valueOf(item.optString("shapeType", "RECTANGLE"))
                            }.getOrDefault(EditorShapeType.RECTANGLE),
                            startX = item.optDouble("startX", 0.2).toFloat(),
                            startY = item.optDouble("startY", 0.2).toFloat(),
                            endX = item.optDouble("endX", 0.5).toFloat(),
                            endY = item.optDouble("endY", 0.35).toFloat(),
                            colorArgb = item.optInt("colorArgb", 0xFF00BF63.toInt()),
                            strokeWidthPt = item.optDouble("strokeWidthPt", 3.0).toFloat().coerceIn(1f, 16f),
                        ),
                    )
                }

                "markup" -> {
                    result.add(
                        MarkupObject(
                            id = id,
                            pageIndex = pageIndex,
                            markupType = runCatching {
                                EditorMarkupType.valueOf(item.optString("markupType", "HIGHLIGHT"))
                            }.getOrDefault(EditorMarkupType.HIGHLIGHT),
                            x = item.optDouble("x", 0.15).toFloat(),
                            y = item.optDouble("y", 0.2).toFloat(),
                            width = item.optDouble("width", 0.4).toFloat().coerceAtLeast(0.03f),
                            height = item.optDouble("height", 0.04).toFloat().coerceAtLeast(0.015f),
                            colorArgb = item.optInt("colorArgb", 0xFFFFEB3B.toInt()),
                        ),
                    )
                }

                "stroke" -> {
                    val ptsArr = item.optJSONArray("points") ?: JSONArray()
                    val pts = buildList(ptsArr.length()) {
                        for (j in 0 until ptsArr.length()) {
                            val pair = ptsArr.optJSONArray(j) ?: continue
                            if (pair.length() >= 2) {
                                add(
                                    NormalizedPoint(
                                        x = pair.optDouble(0, 0.0).toFloat(),
                                        y = pair.optDouble(1, 0.0).toFloat(),
                                    ),
                                )
                            }
                        }
                    }
                    if (pts.size >= 2) {
                        result.add(
                            FreehandStrokeObject(
                                id = id,
                                pageIndex = pageIndex,
                                points = pts,
                                colorArgb = item.optInt("colorArgb", 0xFFEF4444.toInt()),
                                strokeWidthPt = item.optDouble("strokeWidthPt", 3.0).toFloat().coerceIn(1f, 18f),
                            ),
                        )
                    }
                }

                "comment" -> {
                    result.add(
                        CommentNoteObject(
                            id = id,
                            pageIndex = pageIndex,
                            x = item.optDouble("x", 0.5).toFloat(),
                            y = item.optDouble("y", 0.3).toFloat(),
                            text = item.optString("text", ""),
                            colorArgb = item.optInt("colorArgb", 0xFFF59E0B.toInt()),
                            createdAtMs = item.optLong("createdAtMs", System.currentTimeMillis()),
                        ),
                    )
                }
            }
        }
        return result
    }

    private fun serializeWatermark(wm: EditorWatermarkState): JSONObject {
        return JSONObject().apply {
            put("enabled", wm.enabled)
            put("type", wm.type.name)
            put("text", wm.text)
            put("fontSizePt", wm.fontSizePt.toDouble())
            put("colorPreset", wm.colorPreset.name)
            put("opacity", wm.opacity.toDouble())
            put("position", wm.position.name)
            if (wm.imageFileName != null) put("imageFileName", wm.imageFileName)
            put("imageScale", wm.imageScale.name)
            put("applyToAllPages", wm.applyToAllPages)
            if (wm.targetPageIndex != null) put("targetPageIndex", wm.targetPageIndex)
        }
    }

    private fun deserializeWatermark(obj: JSONObject): EditorWatermarkState {
        return EditorWatermarkState(
            enabled = obj.optBoolean("enabled", false),
            type = runCatching { WatermarkType.valueOf(obj.optString("type", "TEXT")) }
                .getOrDefault(WatermarkType.TEXT),
            text = obj.optString("text", "CONFIDENTIAL"),
            fontSizePt = obj.optDouble("fontSizePt", 36.0).toFloat().coerceIn(14f, 84f),
            colorPreset = runCatching { WatermarkColorPreset.valueOf(obj.optString("colorPreset", "GRAY")) }
                .getOrDefault(WatermarkColorPreset.GRAY),
            opacity = obj.optDouble("opacity", 0.28).toFloat().coerceIn(0.08f, 0.85f),
            position = runCatching { WatermarkPosition.valueOf(obj.optString("position", "CENTER_DIAGONAL")) }
                .getOrDefault(WatermarkPosition.CENTER_DIAGONAL),
            imageFileName = obj.optString("imageFileName", "").takeIf { it.isNotBlank() },
            imageScale = runCatching { WatermarkImageScale.valueOf(obj.optString("imageScale", "MEDIUM")) }
                .getOrDefault(WatermarkImageScale.MEDIUM),
            applyToAllPages = obj.optBoolean("applyToAllPages", true),
            targetPageIndex = if (obj.has("targetPageIndex")) obj.optInt("targetPageIndex") else null,
        )
    }

    private fun serializePageNumbers(pn: EditorPageNumbersState): JSONObject {
        return JSONObject().apply {
            put("enabled", pn.enabled)
            put("position", pn.config.position.name)
            put("startNumber", pn.config.startNumber)
            put("format", pn.config.format.name)
            put("fontSize", pn.config.fontSize.name)
        }
    }

    private fun deserializePageNumbers(obj: JSONObject): EditorPageNumbersState {
        return EditorPageNumbersState(
            enabled = obj.optBoolean("enabled", false),
            config = PageNumberConfig(
                position = runCatching { PageNumberPosition.valueOf(obj.optString("position", "BOTTOM_CENTER")) }
                    .getOrDefault(PageNumberPosition.BOTTOM_CENTER),
                startNumber = obj.optInt("startNumber", 1).coerceAtLeast(1),
                format = runCatching { PageNumberFormat.valueOf(obj.optString("format", "PAGE_N_OF_TOTAL")) }
                    .getOrDefault(PageNumberFormat.PAGE_N_OF_TOTAL),
                fontSize = runCatching { StampFontSize.valueOf(obj.optString("fontSize", "NORMAL")) }
                    .getOrDefault(StampFontSize.NORMAL),
            ),
        )
    }

    private fun serializeHeaderFooter(hf: EditorHeaderFooterState): JSONObject {
        return JSONObject().apply {
            put("enabled", hf.enabled)
            put("headerText", hf.config.headerText)
            put("footerText", hf.config.footerText)
            put("headerAlignment", hf.config.headerAlignment.name)
            put("footerAlignment", hf.config.footerAlignment.name)
            put("fontSize", hf.config.fontSize.name)
            put("colorPreset", hf.config.colorPreset.name)
        }
    }

    private fun deserializeHeaderFooter(obj: JSONObject): EditorHeaderFooterState {
        return EditorHeaderFooterState(
            enabled = obj.optBoolean("enabled", false),
            config = HeaderFooterConfig(
                headerText = obj.optString("headerText", ""),
                footerText = obj.optString("footerText", ""),
                headerAlignment = runCatching { HorizontalAlignmentOption.valueOf(obj.optString("headerAlignment", "CENTER")) }
                    .getOrDefault(HorizontalAlignmentOption.CENTER),
                footerAlignment = runCatching { HorizontalAlignmentOption.valueOf(obj.optString("footerAlignment", "CENTER")) }
                    .getOrDefault(HorizontalAlignmentOption.CENTER),
                fontSize = runCatching { StampFontSize.valueOf(obj.optString("fontSize", "NORMAL")) }
                    .getOrDefault(StampFontSize.NORMAL),
                colorPreset = runCatching { WatermarkColorPreset.valueOf(obj.optString("colorPreset", "GRAY")) }
                    .getOrDefault(WatermarkColorPreset.GRAY),
            ),
        )
    }
}
