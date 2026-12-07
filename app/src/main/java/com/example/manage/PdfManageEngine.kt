package com.example.manage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.example.core.SafeFileShareHelper
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Local-first, background-safe PDF manipulation engine for Stage 3a (Manage PDF):
 * Merge, Split, Rotate, Delete, Reorder, Extract, Lock, Unlock.
 *
 * Guarantees:
 * - Never overwrites original files; always outputs a new PDF in My Documents.
 * - Uses MemoryUsageSetting.setupTempFileOnly() to stay memory-safe on large PDFs.
 * - Uses SAF input streams and scoped app storage without broad storage permissions.
 */
class PdfManageEngine(private val appContext: Context) {

    companion object {
        private const val MAX_FILE_SIZE_BYTES = 250L * 1024L * 1024L
        private const val MIN_REQUIRED_FREE_BYTES = 8L * 1024L * 1024L
        private val pdfBoxInitialized = AtomicBoolean(false)
        private val encryptionCache = ConcurrentHashMap<String, Boolean>()

        fun isPdfFileEncryptedBlocking(file: File): Boolean {
            if (!file.exists() || !file.isFile || file.length() <= 0L) return false
            if (!file.extension.equals("pdf", ignoreCase = true)) return false
            val key = "${file.absolutePath}_${file.lastModified()}_${file.length()}"
            encryptionCache[key]?.let { return it }

            val encrypted = try {
                PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                    doc.isEncrypted
                }
            } catch (_: InvalidPasswordException) {
                true
            } catch (_: Exception) {
                false
            }
            encryptionCache[key] = encrypted
            return encrypted
        }

        fun invalidateEncryptionCache(file: File) {
            val prefix = file.absolutePath
            encryptionCache.keys
                .filter { it.startsWith(prefix) }
                .forEach { encryptionCache.remove(it) }
        }

        fun parsePageRanges(rawInput: String, totalPages: Int): List<IntRange>? {
            if (totalPages <= 0) return null
            val cleaned = rawInput.trim()
            if (cleaned.isEmpty()) return null
            val tokens = cleaned.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            if (tokens.isEmpty()) return null

            val ranges = mutableListOf<IntRange>()
            for (token in tokens) {
                if (token.contains("-")) {
                    val parts = token.split("-").map { it.trim() }
                    if (parts.size != 2) return null
                    val start = parts[0].toIntOrNull() ?: return null
                    val end = parts[1].toIntOrNull() ?: return null
                    if (start < 1 || end > totalPages || start > end) return null
                    ranges.add(start..end)
                } else {
                    val single = token.toIntOrNull() ?: return null
                    if (single < 1 || single > totalPages) return null
                    ranges.add(single..single)
                }
            }
            return ranges
        }
    }

    private val workDir: File
        get() = File(appContext.cacheDir, "manage_work").apply { mkdirs() }

    private val thumbnailRenderMutex = Mutex()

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

    suspend fun inspectPdfFromUri(uri: Uri): ManagePdfInspectionResult = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        val (displayName, reportedSize) = resolveUriMetadata(uri)
        if (reportedSize > MAX_FILE_SIZE_BYTES) {
            return@withContext ManagePdfInspectionResult.Failure(ManageFailureReason.LOW_STORAGE)
        }
        val expectedBytes = if (reportedSize > 0L) reportedSize + MIN_REQUIRED_FREE_BYTES else MIN_REQUIRED_FREE_BYTES
        if (!hasEnoughStorage(expectedBytes)) {
            return@withContext ManagePdfInspectionResult.Failure(ManageFailureReason.LOW_STORAGE)
        }

        val tempFile = File(workDir, "src_${UUID.randomUUID()}.pdf")
        val copiedBytes = try {
            copyUriToFile(uri, tempFile)
        } catch (_: IllegalStateException) {
            tempFile.delete()
            return@withContext ManagePdfInspectionResult.Failure(ManageFailureReason.LOW_STORAGE)
        } catch (_: OutOfMemoryError) {
            tempFile.delete()
            return@withContext ManagePdfInspectionResult.Failure(ManageFailureReason.LOW_STORAGE)
        } catch (_: SecurityException) {
            tempFile.delete()
            return@withContext ManagePdfInspectionResult.Failure(ManageFailureReason.READ_FAILED)
        } catch (_: IOException) {
            tempFile.delete()
            return@withContext ManagePdfInspectionResult.Failure(ManageFailureReason.READ_FAILED)
        }

        if (copiedBytes <= 0L || !hasValidPdfHeader(tempFile)) {
            tempFile.delete()
            return@withContext ManagePdfInspectionResult.Failure(ManageFailureReason.CORRUPTED_FILE)
        }

        inspectLocalFileInternal(
            file = tempFile,
            displayName = sanitizePdfName(displayName),
            isFromMyDocuments = false,
            sourceUri = uri,
            deleteOnCorrupt = true,
        )
    }

    suspend fun inspectLocalFile(file: File): ManagePdfInspectionResult = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (!file.exists() || !file.isFile || file.length() <= 0L) {
            return@withContext ManagePdfInspectionResult.Failure(ManageFailureReason.READ_FAILED)
        }
        if (!hasValidPdfHeader(file)) {
            return@withContext ManagePdfInspectionResult.Failure(ManageFailureReason.CORRUPTED_FILE)
        }
        inspectLocalFileInternal(
            file = file,
            displayName = file.name,
            isFromMyDocuments = true,
            sourceUri = runCatching { SafeFileShareHelper.getContentUri(appContext, file) }.getOrNull(),
            deleteOnCorrupt = false,
        )
    }

    private fun inspectLocalFileInternal(
        file: File,
        displayName: String,
        isFromMyDocuments: Boolean,
        sourceUri: Uri?,
        deleteOnCorrupt: Boolean,
    ): ManagePdfInspectionResult {
        return try {
            PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                val pageCount = doc.numberOfPages
                if (pageCount <= 0) {
                    if (deleteOnCorrupt) file.delete()
                    return ManagePdfInspectionResult.Failure(ManageFailureReason.CORRUPTED_FILE)
                }
                if (doc.isEncrypted) {
                    return ManagePdfInspectionResult.PasswordProtected(
                        file = file,
                        displayName = displayName,
                        sizeBytes = file.length(),
                    )
                }
                ManagePdfInspectionResult.Success(
                    ManagePdfSource(
                        id = UUID.randomUUID().toString(),
                        file = file,
                        displayName = displayName,
                        sizeBytes = file.length(),
                        pageCount = pageCount,
                        isFromMyDocuments = isFromMyDocuments,
                        sourceUri = sourceUri,
                    ),
                )
            }
        } catch (_: InvalidPasswordException) {
            ManagePdfInspectionResult.PasswordProtected(
                file = file,
                displayName = displayName,
                sizeBytes = file.length(),
            )
        } catch (_: OutOfMemoryError) {
            if (deleteOnCorrupt) file.delete()
            ManagePdfInspectionResult.Failure(ManageFailureReason.LOW_STORAGE)
        } catch (_: Exception) {
            if (deleteOnCorrupt) file.delete()
            ManagePdfInspectionResult.Failure(ManageFailureReason.CORRUPTED_FILE)
        }
    }

    suspend fun renderPageThumbnail(
        file: File,
        pageIndex: Int,
        targetWidthPx: Int = 240,
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (!file.exists() || pageIndex < 0) return@withContext null
        thumbnailRenderMutex.withLock {
            coroutineContext.ensureActive()
            try {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        if (pageIndex >= renderer.pageCount) return@use null
                        renderer.openPage(pageIndex).use { page ->
                            val pageW = max(1, page.width)
                            val pageH = max(1, page.height)
                            val aspect = pageH.toFloat() / pageW.toFloat()
                            val outW = targetWidthPx.coerceIn(100, 360)
                            val outH = max(1, (outW * aspect).roundToInt()).coerceIn(100, 540)
                            val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.RGB_565)
                            Canvas(bmp).drawColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bmp
                        }
                    }
                }
            } catch (_: OutOfMemoryError) {
                null
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun mergePdfs(
        sources: List<ManagePdfSource>,
        outputBaseName: String,
        onProgress: (Int, Int) -> Unit,
    ): ManageOperationResult = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (sources.size < 2) {
            return@withContext ManageOperationResult.Failure(ManageFailureReason.EMPTY_RESULT)
        }
        val totalSize = sources.sumOf { it.sizeBytes }
        if (!hasEnoughStorage(totalSize + MIN_REQUIRED_FREE_BYTES)) {
            return@withContext ManageOperationResult.Failure(ManageFailureReason.LOW_STORAGE)
        }

        val tempOut = File(workDir, "merge_tmp_${UUID.randomUUID()}.pdf")
        val finalOut = createUniqueOutputFile(outputBaseName)

        try {
            val merger = PDFMergerUtility()
            PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { destDoc ->
                sources.forEachIndexed { index, source ->
                    coroutineContext.ensureActive()
                    onProgress(index + 1, sources.size)
                    try {
                        PDDocument.load(source.file, MemoryUsageSetting.setupTempFileOnly()).use { srcDoc ->
                            if (srcDoc.isEncrypted) {
                                return@withContext ManageOperationResult.Failure(ManageFailureReason.PASSWORD_PROTECTED)
                            }
                            merger.appendDocument(destDoc, srcDoc)
                        }
                    } catch (_: InvalidPasswordException) {
                        return@withContext ManageOperationResult.Failure(ManageFailureReason.PASSWORD_PROTECTED)
                    }
                }
                if (destDoc.numberOfPages <= 0) {
                    return@withContext ManageOperationResult.Failure(ManageFailureReason.CORRUPTED_FILE)
                }
                destDoc.save(tempOut)
            }
            if (!moveOrCopyToOutput(tempOut, finalOut)) {
                return@withContext ManageOperationResult.Failure(ManageFailureReason.SAVE_FAILED)
            }
            ManageOperationResult.Success(finalOut)
        } catch (ce: kotlinx.coroutines.CancellationException) {
            tempOut.delete()
            finalOut.delete()
            throw ce
        } catch (_: OutOfMemoryError) {
            tempOut.delete()
            finalOut.delete()
            ManageOperationResult.Failure(ManageFailureReason.LOW_STORAGE)
        } catch (_: IOException) {
            tempOut.delete()
            finalOut.delete()
            if (!hasEnoughStorage()) {
                ManageOperationResult.Failure(ManageFailureReason.LOW_STORAGE)
            } else {
                ManageOperationResult.Failure(ManageFailureReason.SAVE_FAILED)
            }
        } catch (_: Exception) {
            tempOut.delete()
            finalOut.delete()
            ManageOperationResult.Failure(ManageFailureReason.CORRUPTED_FILE)
        } finally {
            tempOut.delete()
        }
    }

    suspend fun splitPdfByRanges(
        sourceFile: File,
        ranges: List<IntRange>,
        baseOutputName: String,
        onProgress: (Int, Int) -> Unit,
    ): ManageMultiOperationResult = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (ranges.isEmpty()) {
            return@withContext ManageMultiOperationResult.Failure(ManageFailureReason.INVALID_PAGE_RANGE)
        }
        if (!hasEnoughStorage(sourceFile.length() + MIN_REQUIRED_FREE_BYTES)) {
            return@withContext ManageMultiOperationResult.Failure(ManageFailureReason.LOW_STORAGE)
        }

        val createdFiles = mutableListOf<File>()
        try {
            PDDocument.load(sourceFile, MemoryUsageSetting.setupTempFileOnly()).use { srcDoc ->
                if (srcDoc.isEncrypted) {
                    return@withContext ManageMultiOperationResult.Failure(ManageFailureReason.PASSWORD_PROTECTED)
                }
                val totalPages = srcDoc.numberOfPages
                for (range in ranges) {
                    if (range.first < 1 || range.last > totalPages || range.first > range.last) {
                        return@withContext ManageMultiOperationResult.Failure(ManageFailureReason.INVALID_PAGE_RANGE)
                    }
                }

                ranges.forEachIndexed { idx, range ->
                    coroutineContext.ensureActive()
                    onProgress(idx + 1, ranges.size)
                    val suffix = if (range.first == range.last) {
                        "p${range.first}"
                    } else {
                        "p${range.first}-${range.last}"
                    }
                    val outFile = createUniqueOutputFile("${sanitizeBaseName(baseOutputName)}_$suffix")
                    val tempOut = File(workDir, "split_tmp_${UUID.randomUUID()}.pdf")
                    try {
                        PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { partDoc ->
                            for (pageNumber in range) {
                                coroutineContext.ensureActive()
                                partDoc.importPage(srcDoc.getPage(pageNumber - 1))
                            }
                            partDoc.save(tempOut)
                        }
                        if (!moveOrCopyToOutput(tempOut, outFile)) {
                            throw IOException("Failed to write split file")
                        }
                        createdFiles.add(outFile)
                    } finally {
                        tempOut.delete()
                    }
                }
            }
            ManageMultiOperationResult.Success(createdFiles)
        } catch (ce: kotlinx.coroutines.CancellationException) {
            createdFiles.forEach { it.delete() }
            throw ce
        } catch (_: InvalidPasswordException) {
            createdFiles.forEach { it.delete() }
            ManageMultiOperationResult.Failure(ManageFailureReason.PASSWORD_PROTECTED)
        } catch (_: OutOfMemoryError) {
            createdFiles.forEach { it.delete() }
            ManageMultiOperationResult.Failure(ManageFailureReason.LOW_STORAGE)
        } catch (_: IOException) {
            createdFiles.forEach { it.delete() }
            ManageMultiOperationResult.Failure(
                if (!hasEnoughStorage()) ManageFailureReason.LOW_STORAGE else ManageFailureReason.SAVE_FAILED,
            )
        } catch (_: Exception) {
            createdFiles.forEach { it.delete() }
            ManageMultiOperationResult.Failure(ManageFailureReason.CORRUPTED_FILE)
        }
    }

    suspend fun splitPdfIntoSinglePages(
        sourceFile: File,
        baseOutputName: String,
        onProgress: (Int, Int) -> Unit,
    ): ManageMultiOperationResult = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (!hasEnoughStorage(sourceFile.length() * 2L + MIN_REQUIRED_FREE_BYTES)) {
            return@withContext ManageMultiOperationResult.Failure(ManageFailureReason.LOW_STORAGE)
        }

        val createdFiles = mutableListOf<File>()
        try {
            PDDocument.load(sourceFile, MemoryUsageSetting.setupTempFileOnly()).use { srcDoc ->
                if (srcDoc.isEncrypted) {
                    return@withContext ManageMultiOperationResult.Failure(ManageFailureReason.PASSWORD_PROTECTED)
                }
                val totalPages = srcDoc.numberOfPages
                if (totalPages <= 0) {
                    return@withContext ManageMultiOperationResult.Failure(ManageFailureReason.CORRUPTED_FILE)
                }
                val cleanBase = sanitizeBaseName(baseOutputName)
                for (pageIndex in 0 until totalPages) {
                    coroutineContext.ensureActive()
                    onProgress(pageIndex + 1, totalPages)
                    val outFile = createUniqueOutputFile("${cleanBase}_page_${pageIndex + 1}")
                    val tempOut = File(workDir, "split_single_${UUID.randomUUID()}.pdf")
                    try {
                        PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { singleDoc ->
                            singleDoc.importPage(srcDoc.getPage(pageIndex))
                            singleDoc.save(tempOut)
                        }
                        if (!moveOrCopyToOutput(tempOut, outFile)) {
                            throw IOException("Failed to write single-page split")
                        }
                        createdFiles.add(outFile)
                    } finally {
                        tempOut.delete()
                    }
                }
            }
            ManageMultiOperationResult.Success(createdFiles)
        } catch (ce: kotlinx.coroutines.CancellationException) {
            createdFiles.forEach { it.delete() }
            throw ce
        } catch (_: InvalidPasswordException) {
            createdFiles.forEach { it.delete() }
            ManageMultiOperationResult.Failure(ManageFailureReason.PASSWORD_PROTECTED)
        } catch (_: OutOfMemoryError) {
            createdFiles.forEach { it.delete() }
            ManageMultiOperationResult.Failure(ManageFailureReason.LOW_STORAGE)
        } catch (_: IOException) {
            createdFiles.forEach { it.delete() }
            ManageMultiOperationResult.Failure(
                if (!hasEnoughStorage()) ManageFailureReason.LOW_STORAGE else ManageFailureReason.SAVE_FAILED,
            )
        } catch (_: Exception) {
            createdFiles.forEach { it.delete() }
            ManageMultiOperationResult.Failure(ManageFailureReason.CORRUPTED_FILE)
        }
    }

    suspend fun transformPdfPages(
        sourceFile: File,
        pageOps: List<PageTransformSpec>,
        outputBaseName: String,
        onProgress: (Int, Int) -> Unit,
    ): ManageOperationResult = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (pageOps.isEmpty()) {
            return@withContext ManageOperationResult.Failure(ManageFailureReason.EMPTY_RESULT)
        }
        if (!hasEnoughStorage(sourceFile.length() + MIN_REQUIRED_FREE_BYTES)) {
            return@withContext ManageOperationResult.Failure(ManageFailureReason.LOW_STORAGE)
        }

        val tempOut = File(workDir, "transform_tmp_${UUID.randomUUID()}.pdf")
        val finalOut = createUniqueOutputFile(outputBaseName)

        try {
            PDDocument.load(sourceFile, MemoryUsageSetting.setupTempFileOnly()).use { srcDoc ->
                if (srcDoc.isEncrypted) {
                    return@withContext ManageOperationResult.Failure(ManageFailureReason.PASSWORD_PROTECTED)
                }
                val totalPages = srcDoc.numberOfPages
                PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { destDoc ->
                    pageOps.forEachIndexed { idx, spec ->
                        coroutineContext.ensureActive()
                        onProgress(idx + 1, pageOps.size)
                        if (spec.originalPageIndex !in 0 until totalPages) {
                            return@withContext ManageOperationResult.Failure(ManageFailureReason.INVALID_PAGE_RANGE)
                        }
                        val imported = destDoc.importPage(srcDoc.getPage(spec.originalPageIndex))
                        if (spec.addedRotationDegrees != 0) {
                            val normalized = ((imported.rotation + spec.addedRotationDegrees) % 360 + 360) % 360
                            imported.rotation = normalized
                        }
                    }
                    destDoc.save(tempOut)
                }
            }
            if (!moveOrCopyToOutput(tempOut, finalOut)) {
                return@withContext ManageOperationResult.Failure(ManageFailureReason.SAVE_FAILED)
            }
            ManageOperationResult.Success(finalOut)
        } catch (ce: kotlinx.coroutines.CancellationException) {
            tempOut.delete()
            finalOut.delete()
            throw ce
        } catch (_: InvalidPasswordException) {
            tempOut.delete()
            finalOut.delete()
            ManageOperationResult.Failure(ManageFailureReason.PASSWORD_PROTECTED)
        } catch (_: OutOfMemoryError) {
            tempOut.delete()
            finalOut.delete()
            ManageOperationResult.Failure(ManageFailureReason.LOW_STORAGE)
        } catch (_: IOException) {
            tempOut.delete()
            finalOut.delete()
            ManageOperationResult.Failure(
                if (!hasEnoughStorage()) ManageFailureReason.LOW_STORAGE else ManageFailureReason.SAVE_FAILED,
            )
        } catch (_: Exception) {
            tempOut.delete()
            finalOut.delete()
            ManageOperationResult.Failure(ManageFailureReason.CORRUPTED_FILE)
        } finally {
            tempOut.delete()
        }
    }

    suspend fun lockPdf(
        sourceFile: File,
        password: String,
        outputBaseName: String,
    ): ManageOperationResult = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (password.isEmpty()) {
            return@withContext ManageOperationResult.Failure(ManageFailureReason.WRONG_PASSWORD)
        }
        if (!hasEnoughStorage(sourceFile.length() + MIN_REQUIRED_FREE_BYTES)) {
            return@withContext ManageOperationResult.Failure(ManageFailureReason.LOW_STORAGE)
        }
        if (!hasValidPdfHeader(sourceFile)) {
            return@withContext ManageOperationResult.Failure(ManageFailureReason.CORRUPTED_FILE)
        }

        val tempOut = File(workDir, "lock_tmp_${UUID.randomUUID()}.pdf")
        val finalOut = createUniqueOutputFile(outputBaseName)

        try {
            PDDocument.load(sourceFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                if (doc.isEncrypted) {
                    return@withContext ManageOperationResult.Failure(ManageFailureReason.PASSWORD_PROTECTED)
                }
                if (doc.numberOfPages <= 0) {
                    return@withContext ManageOperationResult.Failure(ManageFailureReason.CORRUPTED_FILE)
                }
                val permissions = AccessPermission()
                val policy = StandardProtectionPolicy(password, password, permissions).apply {
                    encryptionKeyLength = 128
                    isPreferAES = false
                }
                doc.protect(policy)
                doc.save(tempOut)
            }
            if (!moveOrCopyToOutput(tempOut, finalOut)) {
                return@withContext ManageOperationResult.Failure(ManageFailureReason.SAVE_FAILED)
            }
            invalidateEncryptionCache(finalOut)
            ManageOperationResult.Success(finalOut)
        } catch (_: InvalidPasswordException) {
            tempOut.delete()
            finalOut.delete()
            ManageOperationResult.Failure(ManageFailureReason.PASSWORD_PROTECTED)
        } catch (_: OutOfMemoryError) {
            tempOut.delete()
            finalOut.delete()
            ManageOperationResult.Failure(ManageFailureReason.LOW_STORAGE)
        } catch (_: IOException) {
            tempOut.delete()
            finalOut.delete()
            ManageOperationResult.Failure(
                if (!hasEnoughStorage()) ManageFailureReason.LOW_STORAGE else ManageFailureReason.SAVE_FAILED,
            )
        } catch (_: Exception) {
            tempOut.delete()
            finalOut.delete()
            ManageOperationResult.Failure(ManageFailureReason.CORRUPTED_FILE)
        } finally {
            tempOut.delete()
        }
    }

    suspend fun unlockPdf(
        sourceFile: File,
        password: String,
        outputBaseName: String,
    ): ManageOperationResult = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (password.isEmpty()) {
            return@withContext ManageOperationResult.Failure(ManageFailureReason.WRONG_PASSWORD)
        }
        if (!hasEnoughStorage(sourceFile.length() + MIN_REQUIRED_FREE_BYTES)) {
            return@withContext ManageOperationResult.Failure(ManageFailureReason.LOW_STORAGE)
        }
        if (!hasValidPdfHeader(sourceFile)) {
            return@withContext ManageOperationResult.Failure(ManageFailureReason.CORRUPTED_FILE)
        }

        val tempOut = File(workDir, "unlock_tmp_${UUID.randomUUID()}.pdf")
        val finalOut = createUniqueOutputFile(outputBaseName)

        try {
            PDDocument.load(sourceFile, password, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                if (doc.numberOfPages <= 0) {
                    return@withContext ManageOperationResult.Failure(ManageFailureReason.CORRUPTED_FILE)
                }
                doc.isAllSecurityToBeRemoved = true
                doc.save(tempOut)
            }
            if (!moveOrCopyToOutput(tempOut, finalOut)) {
                return@withContext ManageOperationResult.Failure(ManageFailureReason.SAVE_FAILED)
            }
            invalidateEncryptionCache(finalOut)
            ManageOperationResult.Success(finalOut)
        } catch (_: InvalidPasswordException) {
            tempOut.delete()
            finalOut.delete()
            ManageOperationResult.Failure(ManageFailureReason.WRONG_PASSWORD)
        } catch (_: OutOfMemoryError) {
            tempOut.delete()
            finalOut.delete()
            ManageOperationResult.Failure(ManageFailureReason.LOW_STORAGE)
        } catch (_: IOException) {
            tempOut.delete()
            finalOut.delete()
            ManageOperationResult.Failure(
                if (!hasEnoughStorage()) ManageFailureReason.LOW_STORAGE else ManageFailureReason.SAVE_FAILED,
            )
        } catch (_: Exception) {
            tempOut.delete()
            finalOut.delete()
            ManageOperationResult.Failure(ManageFailureReason.CORRUPTED_FILE)
        } finally {
            tempOut.delete()
        }
    }

    suspend fun copyUriToTempPdf(uri: Uri): Triple<File, String, Long>? = withContext(Dispatchers.IO) {
        val (displayName, reportedSize) = resolveUriMetadata(uri)
        if (reportedSize > MAX_FILE_SIZE_BYTES) return@withContext null
        val tempFile = File(workDir, "pick_${UUID.randomUUID()}.pdf")
        val copied = runCatching { copyUriToFile(uri, tempFile) }.getOrNull() ?: -1L
        if (copied <= 0L || !hasValidPdfHeader(tempFile)) {
            tempFile.delete()
            return@withContext null
        }
        Triple(tempFile, sanitizePdfName(displayName), copied)
    }

    fun deleteTempFiles(files: List<File>) {
        val workRoot = workDir.absolutePath
        files.forEach { file ->
            if (file.parentFile?.absolutePath == workRoot) {
                file.delete()
            }
        }
    }

    fun clearWorkDirBlocking() {
        runCatching { workDir.deleteRecursively() }
    }

    fun createUniqueOutputFile(requestedBaseName: String): File {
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

    private fun sanitizePdfName(raw: String): String {
        val cleaned = raw.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim('_').ifBlank { "document.pdf" }
        return if (cleaned.endsWith(".pdf", ignoreCase = true)) cleaned else "$cleaned.pdf"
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

    private fun resolveUriMetadata(uri: Uri): Pair<String, Long> {
        var name = "document.pdf"
        var size = -1L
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
}
