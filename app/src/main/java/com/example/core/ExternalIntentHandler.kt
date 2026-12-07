package com.example.core

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.IntentCompat
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class IncomingIntentError {
    UNREADABLE_FILE,
    UNSUPPORTED_TYPE,
    FILE_TOO_LARGE,
}

sealed interface IncomingIntentResolution {
    data object Ignored : IncomingIntentResolution

    data class OpenPdf(
        val uri: Uri,
        val extraPdfCount: Int = 0,
    ) : IncomingIntentResolution

    data class ChooseImageAction(
        val stagedImageUris: List<Uri>,
        val skippedCount: Int = 0,
    ) : IncomingIntentResolution

    data class Error(
        val reason: IncomingIntentError,
    ) : IncomingIntentResolution
}

/**
 * Safely inspects and stages incoming ACTION_VIEW, ACTION_SEND, and ACTION_SEND_MULTIPLE intents.
 * Uses only granted content:// / readable file:// URI streams — zero broad storage permissions,
 * and never modifies the original source file.
 */
object ExternalIntentHandler {

    const val MAX_PDF_SIZE_BYTES = 250L * 1024L * 1024L // 250 MB
    const val MAX_SINGLE_IMAGE_BYTES = 50L * 1024L * 1024L // 50 MB per image
    const val MAX_TOTAL_IMAGES_BYTES = 150L * 1024L * 1024L // 150 MB batch cap
    const val MAX_SHARED_IMAGES_COUNT = 50

    private const val STAGING_DIR_NAME = "incoming_share"

    fun isSupportedExternalIntent(intent: Intent?): Boolean {
        if (intent == null) return false
        if ((intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return false
        return when (intent.action) {
            Intent.ACTION_VIEW,
            Intent.ACTION_SEND,
            Intent.ACTION_SEND_MULTIPLE,
            -> true
            else -> false
        }
    }

    fun extractUris(intent: Intent): List<Uri> {
        val collected = LinkedHashSet<Uri>()

        when (intent.action) {
            Intent.ACTION_VIEW -> {
                intent.data?.let { collected.add(it) }
            }

            Intent.ACTION_SEND -> {
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?.let { collected.add(it) }
                intent.data?.let { collected.add(it) }
            }

            Intent.ACTION_SEND_MULTIPLE -> {
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?.forEach { uri -> if (uri != null) collected.add(uri) }
                intent.data?.let { collected.add(it) }
            }
        }

        val clipData = intent.clipData
        if (clipData != null) {
            for (i in 0 until clipData.itemCount) {
                clipData.getItemAt(i)?.uri?.let { collected.add(it) }
            }
        }

        return collected.toList()
    }

    suspend fun resolveIntent(
        context: Context,
        intent: Intent?,
    ): IncomingIntentResolution = withContext(Dispatchers.IO) {
        if (!isSupportedExternalIntent(intent) || intent == null) {
            return@withContext IncomingIntentResolution.Ignored
        }

        val uris = extractUris(intent)
        if (uris.isEmpty()) {
            return@withContext IncomingIntentResolution.Error(IncomingIntentError.UNREADABLE_FILE)
        }

        val intentMime = intent.type?.lowercase(Locale.US)?.trim().orEmpty()

        // Classify URIs into PDF vs Image vs Unsupported/Error
        val pdfUris = mutableListOf<Uri>()
        val imageUris = mutableListOf<Uri>()
        var unsupportedCount = 0
        var unreadableCount = 0
        var tooLargeCount = 0

        for (uri in uris) {
            when (classifyUri(context, uri, intentMime)) {
                UriClassification.PDF -> pdfUris.add(uri)
                UriClassification.IMAGE -> imageUris.add(uri)
                UriClassification.UNSUPPORTED -> unsupportedCount++
                UriClassification.UNREADABLE -> unreadableCount++
                UriClassification.TOO_LARGE -> tooLargeCount++
            }
        }

        // Priority 1: PDF via ACTION_VIEW or ACTION_SEND / ACTION_SEND_MULTIPLE
        if (pdfUris.isNotEmpty()) {
            val firstPdf = pdfUris.first()
            // Verify URI is within size limit & readable; actual PDF validation and password
            // handling happen directly in PdfViewerViewModel / PdfDocumentEngine.
            return@withContext IncomingIntentResolution.OpenPdf(
                uri = firstPdf,
                extraPdfCount = (pdfUris.size - 1).coerceAtLeast(0),
            )
        }

        // Priority 2: Images via ACTION_SEND / ACTION_SEND_MULTIPLE (or VIEW fallback)
        if (imageUris.isNotEmpty()) {
            return@withContext stageIncomingImages(
                context = context,
                imageUris = imageUris,
                initialSkipped = unsupportedCount + unreadableCount + tooLargeCount,
            )
        }

        // Nothing valid found — surface the most specific error reason
        val reason = when {
            tooLargeCount > 0 -> IncomingIntentError.FILE_TOO_LARGE
            unsupportedCount > 0 -> IncomingIntentError.UNSUPPORTED_TYPE
            else -> IncomingIntentError.UNREADABLE_FILE
        }
        IncomingIntentResolution.Error(reason)
    }

    private enum class UriClassification {
        PDF,
        IMAGE,
        UNSUPPORTED,
        UNREADABLE,
        TOO_LARGE,
    }

    private fun classifyUri(
        context: Context,
        uri: Uri,
        intentMime: String,
    ): UriClassification {
        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
        if (scheme != ContentResolver.SCHEME_CONTENT && scheme != ContentResolver.SCHEME_FILE) {
            return UriClassification.UNSUPPORTED
        }

        val resolvedMime = resolveMimeType(context, uri, intentMime)
        val fileName = resolveDisplayName(context, uri).lowercase(Locale.US)
        val reportedSize = resolveReportedSize(context, uri)

        val looksLikePdf = resolvedMime == "application/pdf" || fileName.endsWith(".pdf")
        val looksLikeImage = resolvedMime.startsWith("image/") || hasImageExtension(fileName)

        if (looksLikePdf) {
            if (reportedSize > MAX_PDF_SIZE_BYTES) {
                return UriClassification.TOO_LARGE
            }
            return UriClassification.PDF
        }

        if (looksLikeImage) {
            if (reportedSize > MAX_SINGLE_IMAGE_BYTES) {
                return UriClassification.TOO_LARGE
            }
            return UriClassification.IMAGE
        }

        // Fallback: peek header bytes for generic/missing MIME types (e.g. application/octet-stream)
        val header = try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val buf = ByteArray(1024)
                val read = stream.read(buf)
                if (read > 0) buf.copyOf(read) else ByteArray(0)
            } ?: return UriClassification.UNREADABLE
        } catch (_: SecurityException) {
            return UriClassification.UNREADABLE
        } catch (_: IOException) {
            return UriClassification.UNREADABLE
        } catch (_: Exception) {
            return UriClassification.UNREADABLE
        }

        if (header.isEmpty()) return UriClassification.UNREADABLE

        val headerAscii = String(header, Charsets.ISO_8859_1)
        if (headerAscii.contains("%PDF-")) {
            return if (reportedSize > MAX_PDF_SIZE_BYTES) {
                UriClassification.TOO_LARGE
            } else {
                UriClassification.PDF
            }
        }

        if (isSupportedImageHeader(header)) {
            return if (reportedSize > MAX_SINGLE_IMAGE_BYTES) {
                UriClassification.TOO_LARGE
            } else {
                UriClassification.IMAGE
            }
        }

        return UriClassification.UNSUPPORTED
    }

    private fun stageIncomingImages(
        context: Context,
        imageUris: List<Uri>,
        initialSkipped: Int,
    ): IncomingIntentResolution {
        val stagingDir = File(context.cacheDir, STAGING_DIR_NAME).apply { mkdirs() }
        // Clean previous staged shared images to keep cache lean
        stagingDir.listFiles()?.forEach { runCatching { it.delete() } }

        val stagedUris = mutableListOf<Uri>()
        var totalBytes = 0L
        var skipped = initialSkipped
        var sawTooLarge = false
        var sawUnsupported = false
        var sawUnreadable = false

        val cappedList = if (imageUris.size > MAX_SHARED_IMAGES_COUNT) {
            sawTooLarge = true
            skipped += (imageUris.size - MAX_SHARED_IMAGES_COUNT)
            imageUris.take(MAX_SHARED_IMAGES_COUNT)
        } else {
            imageUris
        }

        for (uri in cappedList) {
            val reportedSize = resolveReportedSize(context, uri)
            if (reportedSize > MAX_SINGLE_IMAGE_BYTES ||
                (reportedSize > 0L && totalBytes + reportedSize > MAX_TOTAL_IMAGES_BYTES)
            ) {
                sawTooLarge = true
                skipped++
                continue
            }

            val ext = resolveSafeImageExtension(context, uri)
            val targetFile = File(stagingDir, "shared_${UUID.randomUUID()}.$ext")
            val copiedBytes = try {
                copyUriWithLimit(
                    context = context,
                    uri = uri,
                    target = targetFile,
                    maxBytes = minOf(MAX_SINGLE_IMAGE_BYTES, MAX_TOTAL_IMAGES_BYTES - totalBytes),
                )
            } catch (_: FileTooLargeException) {
                targetFile.delete()
                sawTooLarge = true
                skipped++
                continue
            } catch (_: SecurityException) {
                targetFile.delete()
                sawUnreadable = true
                skipped++
                continue
            } catch (_: IOException) {
                targetFile.delete()
                sawUnreadable = true
                skipped++
                continue
            } catch (_: Exception) {
                targetFile.delete()
                sawUnreadable = true
                skipped++
                continue
            }

            if (copiedBytes <= 0L) {
                targetFile.delete()
                sawUnreadable = true
                skipped++
                continue
            }

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(targetFile.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                targetFile.delete()
                sawUnsupported = true
                skipped++
                continue
            }

            totalBytes += copiedBytes
            val contentUri = runCatching {
                SafeFileShareHelper.getContentUri(context, targetFile)
            }.getOrElse { Uri.fromFile(targetFile) }
            stagedUris.add(contentUri)
        }

        if (stagedUris.isEmpty()) {
            val reason = when {
                sawTooLarge -> IncomingIntentError.FILE_TOO_LARGE
                sawUnsupported -> IncomingIntentError.UNSUPPORTED_TYPE
                sawUnreadable -> IncomingIntentError.UNREADABLE_FILE
                else -> IncomingIntentError.UNREADABLE_FILE
            }
            return IncomingIntentResolution.Error(reason)
        }

        return IncomingIntentResolution.ChooseImageAction(
            stagedImageUris = stagedUris,
            skippedCount = skipped,
        )
    }

    private class FileTooLargeException : IOException("File exceeds maximum allowed size")

    private fun copyUriWithLimit(
        context: Context,
        uri: Uri,
        target: File,
        maxBytes: Long,
    ): Long {
        var total = 0L
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(target).use { output ->
                val buffer = ByteArray(128 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    total += read
                    if (total > maxBytes) {
                        throw FileTooLargeException()
                    }
                    output.write(buffer, 0, read)
                }
                output.flush()
            }
        } ?: throw IOException("Unable to open input stream")
        return total
    }

    private fun resolveMimeType(context: Context, uri: Uri, intentMime: String): String {
        val resolverType = runCatching { context.contentResolver.getType(uri) }
            .getOrNull()
            ?.lowercase(Locale.US)
            ?.trim()
            .orEmpty()
        if (resolverType.isNotBlank() && resolverType != "*/*" && resolverType != "application/octet-stream") {
            return resolverType
        }
        if (intentMime.isNotBlank() && intentMime != "*/*" && intentMime != "application/octet-stream") {
            return intentMime
        }
        return resolverType.ifBlank { intentMime }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        if (uri.scheme.equals(ContentResolver.SCHEME_FILE, ignoreCase = true)) {
            uri.path?.let { path ->
                val name = File(path).name
                if (name.isNotBlank()) return name
            }
        }
        val queried = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && !cursor.isNull(idx)) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull()
        if (!queried.isNullOrBlank()) return queried
        return uri.lastPathSegment?.substringAfterLast('/').orEmpty()
    }

    private fun resolveReportedSize(context: Context, uri: Uri): Long {
        if (uri.scheme.equals(ContentResolver.SCHEME_FILE, ignoreCase = true)) {
            uri.path?.let { path ->
                val file = File(path)
                if (file.exists() && file.isFile) return file.length()
            }
        }
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else -1L
                } else {
                    -1L
                }
            } ?: -1L
        }.getOrDefault(-1L)
    }

    private fun resolveSafeImageExtension(context: Context, uri: Uri): String {
        val mime = resolveMimeType(context, uri, "")
        return when (mime) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            "image/bmp" -> "bmp"
            "image/heic", "image/heif" -> "heic"
            else -> "jpg"
        }
    }

    private fun hasImageExtension(lowerFileName: String): Boolean {
        return lowerFileName.endsWith(".jpg") ||
            lowerFileName.endsWith(".jpeg") ||
            lowerFileName.endsWith(".png") ||
            lowerFileName.endsWith(".webp") ||
            lowerFileName.endsWith(".bmp") ||
            lowerFileName.endsWith(".heic") ||
            lowerFileName.endsWith(".heif") ||
            lowerFileName.endsWith(".gif")
    }

    private fun isSupportedImageHeader(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
        // JPEG: FF D8 FF
        if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()) {
            return true
        }
        // PNG: 89 50 4E 47
        if (bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        ) {
            return true
        }
        // GIF: 47 49 46 38
        if (bytes[0] == 0x47.toByte() && bytes[1] == 0x49.toByte() &&
            bytes[2] == 0x46.toByte() && bytes[3] == 0x38.toByte()
        ) {
            return true
        }
        // BMP: 42 4D
        if (bytes[0] == 0x42.toByte() && bytes[1] == 0x4D.toByte()) {
            return true
        }
        // WEBP: RIFF....WEBP
        if (bytes.size >= 12 &&
            bytes[0] == 0x52.toByte() && bytes[1] == 0x49.toByte() &&
            bytes[2] == 0x46.toByte() && bytes[3] == 0x46.toByte() &&
            bytes[8] == 0x57.toByte() && bytes[9] == 0x45.toByte() &&
            bytes[10] == 0x42.toByte() && bytes[11] == 0x50.toByte()
        ) {
            return true
        }
        // HEIC/HEIF: ....ftyp
        if (bytes.size >= 12 &&
            bytes[4] == 0x66.toByte() && bytes[5] == 0x74.toByte() &&
            bytes[6] == 0x79.toByte() && bytes[7] == 0x70.toByte()
        ) {
            val brand = String(bytes, 8, 4, Charsets.ISO_8859_1)
            if (brand in setOf("heic", "heix", "hevc", "hevx", "mif1", "msf1")) {
                return true
            }
        }
        return false
    }
}
