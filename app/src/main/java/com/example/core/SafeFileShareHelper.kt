package com.example.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class StorageUsageInfo(
    val documentsBytes: Long = 0L,
    val documentsCount: Int = 0,
    val trashBytes: Long = 0L,
    val trashCount: Int = 0,
    val aiDataBytes: Long = 0L,
    val aiChatFilesCount: Int = 0,
    val cacheBytes: Long = 0L,
) {
    val totalBytes: Long get() = documentsBytes + trashBytes + aiDataBytes + cacheBytes
}

/**
 * Privacy-first file sharing, mail attachment, and internal storage helper.
 * Uses scoped FileProvider content URIs rather than broad external storage permissions.
 */
object SafeFileShareHelper {

    fun getFileProviderAuthority(context: Context): String {
        return "${context.packageName}.fileprovider"
    }

    fun getContentUri(context: Context, file: File): Uri {
        return FileProvider.getUriForFile(
            context,
            getFileProviderAuthority(context),
            file,
        )
    }

    fun createShareIntent(
        context: Context,
        file: File,
        mimeType: String,
        chooserTitle: String,
    ): Intent {
        val uri = getContentUri(context, file)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun createEmailIntent(
        context: Context,
        file: File,
        mimeType: String,
        subject: String,
        chooserTitle: String,
    ): Intent {
        val uri = getContentUri(context, file)
        val emailIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(emailIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun createFeedbackEmailIntent(
        recipientEmail: String,
        subject: String,
        body: String,
        chooserTitle: String,
    ): Intent {
        val mailtoUri = Uri.parse(
            "mailto:${Uri.encode(recipientEmail)}" +
                "?subject=${Uri.encode(subject)}" +
                "&body=${Uri.encode(body)}",
        )
        val emailIntent = Intent(Intent.ACTION_SENDTO, mailtoUri).apply {
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        return Intent.createChooser(emailIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun createMultiEmailIntent(
        context: Context,
        files: List<File>,
        mimeType: String,
        subject: String,
        chooserTitle: String,
    ): Intent {
        if (files.size <= 1 && files.isNotEmpty()) {
            return createEmailIntent(context, files.first(), mimeType, subject, chooserTitle)
        }
        val uris = ArrayList(files.map { getContentUri(context, it) })
        val emailIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = mimeType
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(emailIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun createMultiShareIntent(
        context: Context,
        files: List<File>,
        mimeType: String,
        chooserTitle: String,
    ): Intent {
        if (files.size <= 1 && files.isNotEmpty()) {
            return createShareIntent(context, files.first(), mimeType, chooserTitle)
        }
        val uris = ArrayList(files.map { getContentUri(context, it) })
        val sendIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = mimeType
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun createSharePlainTextIntent(
        text: String,
        subject: String,
        chooserTitle: String,
    ): Intent {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        return Intent.createChooser(sendIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun createViewFileIntent(
        context: Context,
        file: File,
        mimeType: String,
        chooserTitle: String,
    ): Intent {
        val uri = getContentUri(context, file)
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(viewIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun getDocumentsDir(context: Context): File {
        return File(context.filesDir, "documents").apply { mkdirs() }
    }

    fun getTrashDir(context: Context): File {
        return File(context.filesDir, "trash").apply { mkdirs() }
    }

    fun isAiSummaryDocumentName(fileName: String): Boolean {
        val lower = fileName.lowercase(Locale.US)
        return lower.contains("_ai_summary_") ||
            lower.contains("_ai_key_points") ||
            lower.contains("_ai_chapters")
    }

    fun computeStorageUsage(context: Context): StorageUsageInfo {
        val docsDir = File(context.filesDir, "documents")
        val ocrDir = File(context.filesDir, "ocr_store")
        val signaturesDir = File(context.filesDir, "saved_signatures")
        val draftsDir = File(context.filesDir, "editor_drafts")
        val trashDir = File(context.filesDir, "trash")
        val aiHistoryDir = File(context.filesDir, "ai_chat_history")

        val docFiles = docsDir.listFiles()?.filter { it.isFile && it.length() > 0L }.orEmpty()
        val docsBytes = calculateDirectorySize(docsDir) +
            calculateDirectorySize(ocrDir) +
            calculateDirectorySize(signaturesDir) +
            calculateDirectorySize(draftsDir)

        val trashFiles = trashDir.listFiles()?.filter { it.isFile }.orEmpty()
        val trashBytes = calculateDirectorySize(trashDir)

        val aiChatFiles = aiHistoryDir.listFiles()?.filter { it.isFile && it.extension.equals("json", ignoreCase = true) }.orEmpty()
        val aiDataBytes = calculateDirectorySize(aiHistoryDir)

        val cacheBytes = calculateClearableCacheSize(context.cacheDir)
        return StorageUsageInfo(
            documentsBytes = docsBytes,
            documentsCount = docFiles.size,
            trashBytes = trashBytes,
            trashCount = trashFiles.size,
            aiDataBytes = aiDataBytes,
            aiChatFilesCount = aiChatFiles.size,
            cacheBytes = cacheBytes,
        )
    }

    fun clearAppCache(context: Context): Boolean {
        DocumentThumbnailLoader.evictAll()
        val cacheDir = context.cacheDir ?: return false
        if (!cacheDir.exists()) {
            cacheDir.mkdirs()
            return false
        }
        var deletedAny = false
        cacheDir.listFiles()?.forEach { child ->
            if (!isProtectedSystemCacheEntry(child) && child.deleteRecursively()) {
                deletedAny = true
            }
        }
        return deletedAny
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    fun formatDateTime(timestampMs: Long, locale: Locale = Locale.getDefault()): Pair<String, String> {
        val date = Date(timestampMs.coerceAtLeast(0L))
        val dateText = SimpleDateFormat("dd MMMM yyyy", locale).format(date)
        val timeText = SimpleDateFormat("hh:mm a", locale).format(date)
        return dateText to timeText
    }

    private fun isProtectedSystemCacheEntry(file: File): Boolean {
        val name = file.name.lowercase(Locale.US)
        return name == "webview" ||
            name == "code_cache" ||
            name.startsWith("org.chromium") ||
            name.startsWith("chromium") ||
            name.startsWith("com.google.android.gms") ||
            name.startsWith("com.google.mlkit")
    }

    private fun calculateClearableCacheSize(cacheDir: File?): Long {
        if (cacheDir == null || !cacheDir.exists()) return 0L
        return cacheDir.listFiles()
            ?.filterNot { isProtectedSystemCacheEntry(it) }
            ?.sumOf { calculateDirectorySize(it) }
            ?: 0L
    }

    private fun calculateDirectorySize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return dir.listFiles()?.sumOf { calculateDirectorySize(it) } ?: 0L
    }
}
