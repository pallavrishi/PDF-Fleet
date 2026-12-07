package com.example.viewer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.LruCache
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class PdfPageDimensions(
    val widthPt: Float,
    val heightPt: Float,
) {
    val aspectRatio: Float
        get() = if (heightPt > 0f) (widthPt / heightPt).coerceIn(0.35f, 3.0f) else 0.707f
}

data class PdfDocumentMetadata(
    val sourceUri: Uri,
    val displayName: String,
    val fileSizeBytes: Long,
    val pageCount: Int,
    val pageDimensions: List<PdfPageDimensions>,
    val isPasswordProtected: Boolean,
)

data class PdfSearchMatch(
    val pageIndex: Int,
    val snippet: String,
)

sealed interface PdfOpenOutcome {
    data class Success(val metadata: PdfDocumentMetadata) : PdfOpenOutcome
    data class PasswordRequired(
        val displayName: String,
        val wrongPasswordAttempt: Boolean,
    ) : PdfOpenOutcome

    data class Failure(val reason: PdfOpenFailureReason) : PdfOpenOutcome
}

enum class PdfOpenFailureReason {
    UNSUPPORTED_FILE,
    CORRUPTED_FILE,
    TOO_LARGE,
    READ_FAILED,
}

sealed interface PdfSearchOutcome {
    data class Results(val matches: List<PdfSearchMatch>) : PdfSearchOutcome
    data object NoTextLayer : PdfSearchOutcome
    data object EmptyQuery : PdfSearchOutcome
}

/**
 * Thread-safe PDF session manager for Stage 1:
 * - SAF streaming copy to scoped app cache (zero broad permissions)
 * - PDFBox-Android password verification/decryption and lazy text search
 * - Native PdfRenderer lazy bitmap rendering with bounded LruCache
 */
class PdfDocumentEngine(private val appContext: Context) {

    companion object {
        private const val MAX_FILE_SIZE_BYTES = 250L * 1024L * 1024L // 250 MB safety cap
        private const val PAGE_CACHE_MAX_BYTES = 24 * 1024 * 1024 // 24 MB
        private const val THUMB_CACHE_MAX_BYTES = 6 * 1024 * 1024 // 6 MB
        private const val MAX_RENDER_WIDTH_PX = 2200
        private const val MIN_RENDER_WIDTH_PX = 360
        private val pdfBoxInitialized = AtomicBoolean(false)
    }

    private val renderMutex = Mutex()
    private val textMutex = Mutex()

    private var originalSessionFile: File? = null
    private var renderSessionFile: File? = null
    private var pendingSourceUri: Uri? = null
    private var pendingDisplayName: String = "document.pdf"
    private var pendingFileSize: Long = 0L

    private var parcelFileDescriptor: ParcelFileDescriptor? = null
    private var pdfRenderer: PdfRenderer? = null
    private var pdDocument: PDDocument? = null

    private val extractedPageText = object : LruCache<Int, String>(2 * 1024 * 1024) {
        override fun sizeOf(key: Int, value: String): Int = (value.length * 2).coerceAtLeast(16)
    }
    private var hasCheckedAllTextPages = false
    private var documentHasAnyTextLayer = false

    private val pageBitmapCache = object : LruCache<String, Bitmap>(PAGE_CACHE_MAX_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount.coerceAtLeast(1)
    }

    private val thumbBitmapCache = object : LruCache<Int, Bitmap>(THUMB_CACHE_MAX_BYTES) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.allocationByteCount
    }

    private fun ensurePdfBoxInitialized() {
        if (pdfBoxInitialized.compareAndSet(false, true)) {
            PDFBoxResourceLoader.init(appContext)
        }
    }

    suspend fun openDocument(uri: Uri): PdfOpenOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        closeSessionInternal()

        val resolved = resolveUriMetadata(uri)
        val displayName = resolved.first
        val reportedSize = resolved.second

        if (reportedSize > MAX_FILE_SIZE_BYTES) {
            return@withContext PdfOpenOutcome.Failure(PdfOpenFailureReason.TOO_LARGE)
        }

        val exportDir = File(appContext.cacheDir, "shared_exports").apply { mkdirs() }
        // Clean previous session PDFs in shared_exports so cache stays lean
        exportDir.listFiles()?.forEach { it.delete() }

        val sanitizedFileName = sanitizePdfFileName(displayName)
        val localFile = File(exportDir, sanitizedFileName)

        val copiedSize = try {
            copyUriToFile(uri, localFile)
        } catch (_: OutOfMemoryError) {
            localFile.delete()
            return@withContext PdfOpenOutcome.Failure(PdfOpenFailureReason.TOO_LARGE)
        } catch (_: IllegalStateException) {
            localFile.delete()
            return@withContext PdfOpenOutcome.Failure(PdfOpenFailureReason.TOO_LARGE)
        } catch (_: SecurityException) {
            localFile.delete()
            return@withContext PdfOpenOutcome.Failure(PdfOpenFailureReason.READ_FAILED)
        } catch (_: IOException) {
            localFile.delete()
            return@withContext PdfOpenOutcome.Failure(PdfOpenFailureReason.READ_FAILED)
        }

        if (copiedSize <= 0L) {
            localFile.delete()
            return@withContext PdfOpenOutcome.Failure(PdfOpenFailureReason.CORRUPTED_FILE)
        }

        if (!hasValidPdfHeader(localFile)) {
            localFile.delete()
            return@withContext PdfOpenOutcome.Failure(PdfOpenFailureReason.UNSUPPORTED_FILE)
        }

        originalSessionFile = localFile
        pendingSourceUri = uri
        pendingDisplayName = displayName
        pendingFileSize = copiedSize

        openLocalFileWithPassword(password = "", isRetry = false)
    }

    suspend fun unlockPendingDocument(password: String): PdfOpenOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (originalSessionFile?.exists() != true || pendingSourceUri == null) {
            return@withContext PdfOpenOutcome.Failure(PdfOpenFailureReason.READ_FAILED)
        }
        openLocalFileWithPassword(password = password, isRetry = true)
    }

    private suspend fun openLocalFileWithPassword(
        password: String,
        isRetry: Boolean,
    ): PdfOpenOutcome {
        val sourceFile = originalSessionFile
            ?: return PdfOpenOutcome.Failure(PdfOpenFailureReason.READ_FAILED)
        val sourceUri = pendingSourceUri
            ?: return PdfOpenOutcome.Failure(PdfOpenFailureReason.READ_FAILED)

        val loadedDoc = try {
            PDDocument.load(sourceFile, password, MemoryUsageSetting.setupTempFileOnly())
        } catch (_: InvalidPasswordException) {
            return PdfOpenOutcome.PasswordRequired(
                displayName = pendingDisplayName,
                wrongPasswordAttempt = isRetry,
            )
        } catch (_: OutOfMemoryError) {
            closeSessionInternal()
            return PdfOpenOutcome.Failure(PdfOpenFailureReason.TOO_LARGE)
        } catch (_: Exception) {
            closeSessionInternal()
            return PdfOpenOutcome.Failure(PdfOpenFailureReason.CORRUPTED_FILE)
        }

        val wasEncrypted = loadedDoc.isEncrypted
        val pageCount = loadedDoc.numberOfPages
        if (pageCount <= 0) {
            runCatching { loadedDoc.close() }
            closeSessionInternal()
            return PdfOpenOutcome.Failure(PdfOpenFailureReason.CORRUPTED_FILE)
        }

        val pageDimensions = buildList(pageCount) {
            for (i in 0 until pageCount) {
                val page = loadedDoc.getPage(i)
                val box = page.cropBox ?: page.mediaBox
                val rotation = ((page.rotation % 360) + 360) % 360
                val rawW = box?.width ?: 595f
                val rawH = box?.height ?: 842f
                if (rotation == 90 || rotation == 270) {
                    add(PdfPageDimensions(widthPt = rawH, heightPt = rawW))
                } else {
                    add(PdfPageDimensions(widthPt = rawW, heightPt = rawH))
                }
            }
        }

        // Prepare renderable file for native PdfRenderer (handles encrypted PDFs across API 24-36)
        val fileForRenderer: File = if (wasEncrypted) {
            try {
                val renderDir = File(appContext.cacheDir, "viewer_render").apply { mkdirs() }
                renderDir.listFiles()?.forEach { it.delete() }
                val decryptedTemp = File(renderDir, "render_session.pdf")
                loadedDoc.isAllSecurityToBeRemoved = true
                loadedDoc.save(decryptedTemp)
                renderSessionFile = decryptedTemp
                decryptedTemp
            } catch (_: Exception) {
                runCatching { loadedDoc.close() }
                closeSessionInternal()
                return PdfOpenOutcome.Failure(PdfOpenFailureReason.CORRUPTED_FILE)
            }
        } else {
            sourceFile
        }

        return try {
            val pfd = ParcelFileDescriptor.open(fileForRenderer, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(pfd)
            if (renderer.pageCount <= 0) {
                renderer.close()
                pfd.close()
                runCatching { loadedDoc.close() }
                closeSessionInternal()
                return PdfOpenOutcome.Failure(PdfOpenFailureReason.CORRUPTED_FILE)
            }

            renderMutex.withLock {
                parcelFileDescriptor = pfd
                pdfRenderer = renderer
            }
            textMutex.withLock {
                pdDocument = loadedDoc
                extractedPageText.evictAll()
                hasCheckedAllTextPages = false
                documentHasAnyTextLayer = false
            }

            PdfOpenOutcome.Success(
                PdfDocumentMetadata(
                    sourceUri = sourceUri,
                    displayName = pendingDisplayName,
                    fileSizeBytes = pendingFileSize,
                    pageCount = renderer.pageCount,
                    pageDimensions = if (pageDimensions.size == renderer.pageCount) {
                        pageDimensions
                    } else {
                        List(renderer.pageCount) { PdfPageDimensions(595f, 842f) }
                    },
                    isPasswordProtected = wasEncrypted,
                ),
            )
        } catch (_: SecurityException) {
            runCatching { loadedDoc.close() }
            PdfOpenOutcome.PasswordRequired(
                displayName = pendingDisplayName,
                wrongPasswordAttempt = isRetry,
            )
        } catch (_: OutOfMemoryError) {
            runCatching { loadedDoc.close() }
            closeSessionInternal()
            PdfOpenOutcome.Failure(PdfOpenFailureReason.TOO_LARGE)
        } catch (_: Exception) {
            runCatching { loadedDoc.close() }
            closeSessionInternal()
            PdfOpenOutcome.Failure(PdfOpenFailureReason.CORRUPTED_FILE)
        }
    }

    suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): Bitmap? = withContext(Dispatchers.IO) {
        val clampedWidth = targetWidthPx.coerceIn(MIN_RENDER_WIDTH_PX, MAX_RENDER_WIDTH_PX)
        val bucketWidth = ((clampedWidth + 127) / 128) * 128
        val cacheKey = "${pageIndex}_$bucketWidth"
        pageBitmapCache.get(cacheKey)?.let { cached ->
            if (!cached.isRecycled) return@withContext cached
        }

        renderMutex.withLock {
            coroutineContext.ensureActive()
            pageBitmapCache.get(cacheKey)?.let { cached ->
                if (!cached.isRecycled) return@withLock cached
            }
            val renderer = pdfRenderer ?: return@withLock null
            if (pageIndex !in 0 until renderer.pageCount) return@withLock null

            try {
                renderer.openPage(pageIndex).use { page ->
                    val pageW = max(1, page.width)
                    val pageH = max(1, page.height)
                    val aspect = pageH.toFloat() / pageW.toFloat()
                    var bmpWidth = bucketWidth
                    var bmpHeight = max(1, (bmpWidth * aspect).roundToInt()).coerceAtMost(3600)
                    val maxPixels = 4_500_000L
                    val area = bmpWidth.toLong() * bmpHeight.toLong()
                    if (area > maxPixels) {
                        val scale = kotlin.math.sqrt(maxPixels.toDouble() / area.toDouble())
                        bmpWidth = max(MIN_RENDER_WIDTH_PX, (bmpWidth * scale).roundToInt())
                        bmpHeight = max(1, (bmpHeight * scale).roundToInt())
                    }

                    val bitmap = try {
                        Bitmap.createBitmap(bmpWidth, bmpHeight, Bitmap.Config.ARGB_8888)
                    } catch (_: OutOfMemoryError) {
                        pageBitmapCache.evictAll()
                        Bitmap.createBitmap(
                            max(MIN_RENDER_WIDTH_PX, bmpWidth / 2),
                            max(1, bmpHeight / 2),
                            Bitmap.Config.RGB_565,
                        )
                    }
                    Canvas(bitmap).drawColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    pageBitmapCache.put(cacheKey, bitmap)
                    bitmap
                }
            } catch (_: OutOfMemoryError) {
                pageBitmapCache.evictAll()
                thumbBitmapCache.evictAll()
                null
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun renderThumbnail(pageIndex: Int, widthPx: Int = 240): Bitmap? = withContext(Dispatchers.IO) {
        thumbBitmapCache.get(pageIndex)?.let { cached ->
            if (!cached.isRecycled) return@withContext cached
        }

        renderMutex.withLock {
            coroutineContext.ensureActive()
            thumbBitmapCache.get(pageIndex)?.let { cached ->
                if (!cached.isRecycled) return@withLock cached
            }
            val renderer = pdfRenderer ?: return@withLock null
            if (pageIndex !in 0 until renderer.pageCount) return@withLock null

            try {
                renderer.openPage(pageIndex).use { page ->
                    val pageW = max(1, page.width)
                    val pageH = max(1, page.height)
                    val aspect = pageH.toFloat() / pageW.toFloat()
                    val bmpWidth = widthPx.coerceIn(120, 320)
                    val bmpHeight = max(1, (bmpWidth * aspect).roundToInt()).coerceAtMost(600)

                    val bitmap = Bitmap.createBitmap(bmpWidth, bmpHeight, Bitmap.Config.RGB_565)
                    Canvas(bitmap).drawColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    thumbBitmapCache.put(pageIndex, bitmap)
                    bitmap
                }
            } catch (_: OutOfMemoryError) {
                thumbBitmapCache.evictAll()
                null
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun searchText(
        rawQuery: String,
        onProgress: (scannedPages: Int, totalPages: Int) -> Unit,
    ): PdfSearchOutcome = withContext(Dispatchers.IO) {
        val query = rawQuery.trim()
        if (query.isEmpty()) return@withContext PdfSearchOutcome.EmptyQuery

        val matches = mutableListOf<PdfSearchMatch>()

        textMutex.withLock {
            val doc = pdDocument ?: return@withLock PdfSearchOutcome.Results(emptyList())
            val totalPages = doc.numberOfPages
            val stripper = PDFTextStripper()

            var anyTextFound = documentHasAnyTextLayer

            for (pageIdx in 0 until totalPages) {
                coroutineContext.ensureActive()
                val text = extractedPageText.get(pageIdx) ?: run {
                    stripper.startPage = pageIdx + 1
                    stripper.endPage = pageIdx + 1
                    val extracted = runCatching { stripper.getText(doc) }.getOrDefault("")
                    extractedPageText.put(pageIdx, extracted)
                    extracted
                }

                if (text.isNotBlank()) {
                    anyTextFound = true
                    var startIndex = 0
                    while (true) {
                        val foundAt = text.indexOf(query, startIndex = startIndex, ignoreCase = true)
                        if (foundAt < 0) break
                        matches.add(
                            PdfSearchMatch(
                                pageIndex = pageIdx,
                                snippet = buildSnippet(text, foundAt, query.length),
                            ),
                        )
                        startIndex = foundAt + max(1, query.length)
                    }
                }

                if (pageIdx % 5 == 0 || pageIdx == totalPages - 1) {
                    onProgress(pageIdx + 1, totalPages)
                }
            }

            documentHasAnyTextLayer = anyTextFound
            hasCheckedAllTextPages = true

            if (!anyTextFound) {
                PdfSearchOutcome.NoTextLayer
            } else {
                PdfSearchOutcome.Results(matches)
            }
        }
    }

    suspend fun saveCopyToUri(destinationUri: Uri): Boolean = withContext(Dispatchers.IO) {
        val source = originalSessionFile ?: return@withContext false
        if (!source.exists()) return@withContext false
        try {
            appContext.contentResolver.openOutputStream(destinationUri)?.use { output ->
                FileInputStream(source).use { input ->
                    val buffer = ByteArray(128 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            } ?: return@withContext false
            true
        } catch (_: Exception) {
            false
        }
    }

    fun getShareableFile(): File? = originalSessionFile?.takeIf { it.exists() }

    fun getPrintableFile(): File? {
        return renderSessionFile?.takeIf { it.exists() }
            ?: originalSessionFile?.takeIf { it.exists() }
    }

    suspend fun closeSession() = withContext(Dispatchers.IO) {
        closeSessionInternal()
    }

    fun closeBlocking() {
        runCatching { pdfRenderer?.close() }
        pdfRenderer = null
        runCatching { parcelFileDescriptor?.close() }
        parcelFileDescriptor = null
        runCatching { pdDocument?.close() }
        pdDocument = null
        pageBitmapCache.evictAll()
        thumbBitmapCache.evictAll()
        extractedPageText.evictAll()
        runCatching { renderSessionFile?.delete() }
        renderSessionFile = null
    }

    private suspend fun closeSessionInternal() {
        renderMutex.withLock {
            runCatching { pdfRenderer?.close() }
            pdfRenderer = null
            runCatching { parcelFileDescriptor?.close() }
            parcelFileDescriptor = null
            pageBitmapCache.evictAll()
            thumbBitmapCache.evictAll()
        }
        textMutex.withLock {
            runCatching { pdDocument?.close() }
            pdDocument = null
            extractedPageText.evictAll()
            hasCheckedAllTextPages = false
            documentHasAnyTextLayer = false
        }
        runCatching { renderSessionFile?.delete() }
        renderSessionFile = null
    }

    private fun resolveUriMetadata(uri: Uri): Pair<String, Long> {
        var name = "document.pdf"
        var size = -1L
        if (uri.scheme.equals("file", ignoreCase = true)) {
            uri.path?.let { path ->
                val file = File(path)
                if (file.name.isNotBlank()) name = file.name
                if (file.exists() && file.isFile) size = file.length()
            }
            return name to size
        }
        runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        val queried = cursor.getString(nameIdx)
                        if (!queried.isNullOrBlank()) name = queried
                    }
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx)
                    }
                }
            }
        }
        if (name == "document.pdf") {
            val fallback = uri.lastPathSegment?.substringAfterLast('/')?.trim()
            if (!fallback.isNullOrBlank()) {
                name = fallback
            }
        }
        return name to size
    }

    private fun copyUriToFile(uri: Uri, target: File): Long {
        var totalBytes = 0L
        appContext.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(target).use { output ->
                val buffer = ByteArray(256 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    totalBytes += read
                    if (totalBytes > MAX_FILE_SIZE_BYTES) {
                        throw IllegalStateException("File exceeds maximum supported size")
                    }
                    output.write(buffer, 0, read)
                }
                output.flush()
            }
        } ?: throw IOException("Unable to open input stream")
        return totalBytes
    }

    private fun hasValidPdfHeader(file: File): Boolean {
        val headerBytes = ByteArray(1024)
        val read = runCatching {
            FileInputStream(file).use { it.read(headerBytes) }
        }.getOrDefault(-1)
        if (read < 5) return false
        val header = String(headerBytes, 0, read, Charsets.ISO_8859_1)
        return header.contains("%PDF-")
    }

    private fun sanitizePdfFileName(name: String): String {
        val cleaned = name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trim('_')
            .ifBlank { "document.pdf" }
        return if (cleaned.endsWith(".pdf", ignoreCase = true)) cleaned else "$cleaned.pdf"
    }

    private fun buildSnippet(text: String, matchStart: Int, matchLen: Int): String {
        val normalized = text.replace(Regex("\\s+"), " ")
        // Fallback index in normalized text if whitespace shifted
        val safeStart = matchStart.coerceIn(0, max(0, normalized.length - 1))
        val from = max(0, safeStart - 32)
        val to = min(normalized.length, safeStart + matchLen + 48)
        val prefix = if (from > 0) "…" else ""
        val suffix = if (to < normalized.length) "…" else ""
        return "$prefix${normalized.substring(from, to).trim()}$suffix"
    }
}
