package com.example.ocr

import android.content.Context
import android.net.Uri
import com.example.core.SafeFileShareHelper
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local on-device store for OCR text extracted from scanned pages, gallery images,
 * and image-only PDFs.
 *
 * Important: OCR text is stored separately as UTF-8 JSON sidecar data in app-private
 * storage (`filesDir/ocr_store`) and optionally exported as `.txt` in `filesDir/documents/`.
 * Original PDF files are NOT modified with an embedded text layer.
 */
class OcrDocumentStore(private val appContext: Context) {

    private val storeDir: File
        get() = File(appContext.filesDir, "ocr_store").apply { mkdirs() }

    fun documentKeyForMyDocumentFile(file: File): String = "doc_file:${file.name}"

    fun documentKeyForUri(uri: Uri): String = "doc_uri:$uri"

    fun documentKeyForBatchName(name: String): String = "doc_batch:${sanitizeBaseName(name)}"

    private fun recordFileForKey(documentKey: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(documentKey.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(32)
        return File(storeDir, "ocr_$digest.json")
    }

    suspend fun saveRecord(record: SavedOcrRecord): Boolean = withContext(Dispatchers.IO) {
        saveRecordBlocking(record)
    }

    fun saveRecordBlocking(record: SavedOcrRecord): Boolean {
        return runCatching {
            val root = JSONObject().apply {
                put("documentKey", record.documentKey)
                put("documentName", record.documentName)
                put("linkedFileName", record.linkedFileName ?: JSONObject.NULL)
                put("sourceUriString", record.sourceUriString ?: JSONObject.NULL)
                put("language", record.language.name)
                put("updatedAtMs", record.updatedAtMs)
                put("isEmbeddedInPdf", false)
                val pagesArr = JSONArray()
                record.pages.forEach { page ->
                    pagesArr.put(
                        JSONObject().apply {
                            put("pageNumber", page.pageNumber)
                            put("text", page.text)
                            put("isBlurryWarning", page.isBlurryWarning)
                            put("blurScore", page.blurScore)
                            put("hasError", page.hasError)
                        },
                    )
                }
                put("pages", pagesArr)
            }
            val target = recordFileForKey(record.documentKey)
            val tmp = File(storeDir, "${target.name}.tmp")
            tmp.writeText(root.toString(2), Charsets.UTF_8)
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            true
        }.getOrDefault(false)
    }

    suspend fun loadRecord(documentKey: String): SavedOcrRecord? = withContext(Dispatchers.IO) {
        loadRecordBlocking(documentKey)
    }

    fun loadRecordBlocking(documentKey: String): SavedOcrRecord? {
        val file = recordFileForKey(documentKey)
        if (!file.exists()) return null
        return parseRecordFile(file)
    }

    suspend fun loadRecordForMyDocument(file: File): SavedOcrRecord? = withContext(Dispatchers.IO) {
        loadRecordForMyDocumentBlocking(file)
    }

    fun loadRecordForMyDocumentBlocking(file: File): SavedOcrRecord? {
        val direct = loadRecordBlocking(documentKeyForMyDocumentFile(file))
        if (direct != null) return direct
        // Fallback scan by linkedFileName
        return listAllRecordsBlocking().firstOrNull {
            it.linkedFileName.equals(file.name, ignoreCase = true)
        }
    }

    fun hasOcrForMyDocumentBlocking(file: File): Boolean {
        if (recordFileForKey(documentKeyForMyDocumentFile(file)).exists()) return true
        return loadRecordForMyDocumentBlocking(file) != null
    }

    fun listAllRecordsBlocking(): List<SavedOcrRecord> {
        val files = storeDir.listFiles { f -> f.isFile && f.extension == "json" }.orEmpty()
        return files.mapNotNull(::parseRecordFile).sortedByDescending { it.updatedAtMs }
    }

    private fun parseRecordFile(file: File): SavedOcrRecord? {
        return runCatching {
            val obj = JSONObject(file.readText(Charsets.UTF_8))
            val pagesArr = obj.optJSONArray("pages") ?: JSONArray()
            val pages = buildList {
                for (i in 0 until pagesArr.length()) {
                    val p = pagesArr.optJSONObject(i) ?: continue
                    add(
                        OcrPageResult(
                            pageNumber = p.optInt("pageNumber", i + 1),
                            text = p.optString("text", ""),
                            isBlurryWarning = p.optBoolean("isBlurryWarning", false),
                            blurScore = p.optDouble("blurScore", 100.0),
                            hasError = p.optBoolean("hasError", false),
                        ),
                    )
                }
            }
            val langName = obj.optString("language", OcrLanguage.AUTO_BOTH.name)
            val language = runCatching { OcrLanguage.valueOf(langName) }
                .getOrDefault(OcrLanguage.AUTO_BOTH)

            SavedOcrRecord(
                documentKey = obj.getString("documentKey"),
                documentName = obj.optString("documentName", "Document"),
                linkedFileName = obj.optString("linkedFileName", "").ifBlank { null },
                sourceUriString = obj.optString("sourceUriString", "").ifBlank { null },
                language = language,
                updatedAtMs = obj.optLong("updatedAtMs", file.lastModified()),
                pages = pages,
                isEmbeddedInPdf = obj.optBoolean("isEmbeddedInPdf", false),
            )
        }.getOrNull()
    }

    suspend fun saveAsTxtInMyDocuments(
        requestedBaseName: String,
        combinedText: String,
    ): File? = withContext(Dispatchers.IO) {
        val docsDir = SafeFileShareHelper.getDocumentsDir(appContext)
        val stem = sanitizeBaseName(requestedBaseName)
        val target = resolveUniqueFile(docsDir, stem, "txt")
        runCatching {
            target.writeText(combinedText, Charsets.UTF_8)
            if (target.exists() && target.length() > 0L) target else null
        }.getOrNull()
    }

    suspend fun saveAsTxtToSafUri(
        destinationUri: Uri,
        combinedText: String,
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            appContext.contentResolver.openOutputStream(destinationUri)?.use { os ->
                os.write(combinedText.toByteArray(Charsets.UTF_8))
                os.flush()
                true
            } ?: false
        }.getOrDefault(false)
    }

    suspend fun prepareShareableTxtFile(
        requestedBaseName: String,
        combinedText: String,
    ): File? = withContext(Dispatchers.IO) {
        val shareDir = File(appContext.cacheDir, "shared_exports").apply { mkdirs() }
        val file = File(shareDir, "${sanitizeBaseName(requestedBaseName)}.txt")
        runCatching {
            file.writeText(combinedText, Charsets.UTF_8)
            if (file.exists() && file.length() > 0L) file else null
        }.getOrNull()
    }

    fun formatCombinedText(
        pages: List<OcrPageResult>,
        pageHeaderPrefix: String = "Page",
    ): String {
        if (pages.isEmpty()) return ""
        if (pages.size == 1) return pages.first().text.trim()
        return pages.joinToString("\n\n") { page ->
            val body = page.text.trim()
            "--- $pageHeaderPrefix ${page.pageNumber} ---\n$body"
        }
    }

    fun sanitizeBaseName(rawName: String): String {
        return rawName.trim()
            .removeSuffix(".txt")
            .removeSuffix(".TXT")
            .removeSuffix(".pdf")
            .removeSuffix(".PDF")
            .removeSuffix(".jpg")
            .removeSuffix(".JPG")
            .removeSuffix(".jpeg")
            .removeSuffix(".JPEG")
            .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
            .trim()
            .ifBlank { "SmartDoc_OCR" }
    }

    private fun resolveUniqueFile(dir: File, stem: String, ext: String): File {
        var candidate = File(dir, "$stem.$ext")
        var suffix = 1
        while (candidate.exists()) {
            candidate = File(dir, "$stem ($suffix).$ext")
            suffix++
        }
        return candidate
    }
}
