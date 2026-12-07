package com.example.core

import android.content.Context
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class DocumentFolder(
    val id: String,
    val name: String,
    val createdAtMs: Long,
)

data class TrashedDocumentItem(
    val trashId: String,
    val trashFileName: String,
    val originalDisplayName: String,
    val originalFolderId: String?,
    val deletedAtMs: Long,
    val sizeBytes: Long,
    val file: File,
) {
    val extension: String
        get() = originalDisplayName.substringAfterLast('.', "").lowercase()
}

data class ReadingPosition(
    val pageIndex: Int,
    val totalPages: Int,
    val updatedAtMs: Long,
)

data class DuplicateFileGroup(
    val sha256: String,
    val sizeBytes: Long,
    val fileNames: List<String>,
)

data class DocumentOrganizationState(
    val folders: List<DocumentFolder> = emptyList(),
    val fileFolderMap: Map<String, String> = emptyMap(), // fileName -> folderId
    val fileTagsMap: Map<String, List<String>> = emptyMap(), // fileName -> ordered unique tags
    val trashedItems: List<TrashedDocumentItem> = emptyList(),
    val readingPositions: Map<String, ReadingPosition> = emptyMap(), // key -> ReadingPosition
) {
    val allTags: List<String>
        get() = fileTagsMap.values.flatten().distinct().sortedBy { it.lowercase() }
}

/**
 * Local-only persistence for Stage 7 My Documents organization:
 * - Folders (create, rename, delete, move files)
 * - Document tags (add, remove, filter)
 * - Trash / Recently Deleted (move to trash, restore without overwriting, permanent delete, empty trash)
 * - Last reading position per document
 * - Duplicate file detection (size pre-filter + streaming SHA-256)
 *
 * Stored atomically inside app-private filesDir (`doc_organization.json` and `filesDir/trash/`).
 */
class DocumentOrganizationStore(private val appContext: Context) {

    companion object {
        private const val META_FILE_NAME = "doc_organization.json"
        private const val MAX_READING_POSITIONS = 250
        private val lock = Any()
    }

    private val metaFile: File
        get() = File(appContext.filesDir, META_FILE_NAME)

    private val trashDir: File
        get() = SafeFileShareHelper.getTrashDir(appContext)

    private val docsDir: File
        get() = SafeFileShareHelper.getDocumentsDir(appContext)

    fun loadStateBlocking(): DocumentOrganizationState = synchronized(lock) {
        readStateLocked()
    }

    suspend fun loadState(): DocumentOrganizationState = withContext(Dispatchers.IO) {
        synchronized(lock) { readStateLocked() }
    }

    suspend fun createFolder(rawName: String): Result<DocumentFolder> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val cleaned = sanitizeFolderName(rawName)
            if (cleaned.isBlank()) {
                return@synchronized Result.failure(IllegalArgumentException("Empty folder name"))
            }
            val current = readStateLocked()
            if (current.folders.any { it.name.equals(cleaned, ignoreCase = true) }) {
                return@synchronized Result.failure(IllegalStateException("Folder already exists"))
            }
            val folder = DocumentFolder(
                id = UUID.randomUUID().toString(),
                name = cleaned,
                createdAtMs = System.currentTimeMillis(),
            )
            val updated = current.copy(folders = current.folders + folder)
            writeStateLocked(updated)
            Result.success(folder)
        }
    }

    suspend fun renameFolder(folderId: String, rawNewName: String): Result<DocumentFolder> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val cleaned = sanitizeFolderName(rawNewName)
            if (cleaned.isBlank()) {
                return@synchronized Result.failure(IllegalArgumentException("Empty folder name"))
            }
            val current = readStateLocked()
            val target = current.folders.firstOrNull { it.id == folderId }
                ?: return@synchronized Result.failure(NoSuchElementException("Folder not found"))
            if (current.folders.any { it.id != folderId && it.name.equals(cleaned, ignoreCase = true) }) {
                return@synchronized Result.failure(IllegalStateException("Folder already exists"))
            }
            val renamed = target.copy(name = cleaned)
            val updated = current.copy(
                folders = current.folders.map { if (it.id == folderId) renamed else it },
            )
            writeStateLocked(updated)
            Result.success(renamed)
        }
    }

    /**
     * Deletes a folder safely: files inside are unassigned back to All Files (never lost).
     */
    suspend fun deleteFolder(folderId: String): Boolean = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val current = readStateLocked()
            if (current.folders.none { it.id == folderId }) return@synchronized false
            val updatedFolders = current.folders.filterNot { it.id == folderId }
            val updatedFileMap = current.fileFolderMap.filterValues { it != folderId }
            val updated = current.copy(
                folders = updatedFolders,
                fileFolderMap = updatedFileMap,
            )
            writeStateLocked(updated)
            true
        }
    }

    suspend fun moveFileToFolder(fileName: String, folderId: String?): Boolean = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val current = readStateLocked()
            if (folderId != null && current.folders.none { it.id == folderId }) {
                return@synchronized false
            }
            val mutable = current.fileFolderMap.toMutableMap()
            if (folderId == null) {
                mutable.remove(fileName)
            } else {
                mutable[fileName] = folderId
            }
            writeStateLocked(current.copy(fileFolderMap = mutable))
            true
        }
    }

    suspend fun setFileTags(fileName: String, tags: List<String>): Boolean = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val cleaned = tags
                .map { sanitizeTag(it) }
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase() }
                .take(12)
            val current = readStateLocked()
            val mutable = current.fileTagsMap.toMutableMap()
            if (cleaned.isEmpty()) {
                mutable.remove(fileName)
            } else {
                mutable[fileName] = cleaned
            }
            writeStateLocked(current.copy(fileTagsMap = mutable))
            true
        }
    }

    suspend fun addTagToFile(fileName: String, rawTag: String): Boolean = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val cleaned = sanitizeTag(rawTag)
            if (cleaned.isBlank()) return@synchronized false
            val current = readStateLocked()
            val existing = current.fileTagsMap[fileName].orEmpty()
            if (existing.any { it.equals(cleaned, ignoreCase = true) }) {
                return@synchronized true
            }
            val mutable = current.fileTagsMap.toMutableMap()
            mutable[fileName] = (existing + cleaned).take(12)
            writeStateLocked(current.copy(fileTagsMap = mutable))
            true
        }
    }

    suspend fun removeTagFromFile(fileName: String, tag: String): Boolean = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val current = readStateLocked()
            val existing = current.fileTagsMap[fileName].orEmpty()
            val next = existing.filterNot { it.equals(tag, ignoreCase = true) }
            val mutable = current.fileTagsMap.toMutableMap()
            if (next.isEmpty()) {
                mutable.remove(fileName)
            } else {
                mutable[fileName] = next
            }
            writeStateLocked(current.copy(fileTagsMap = mutable))
            true
        }
    }

    suspend fun onFileRenamed(oldFileName: String, newFileName: String) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val current = readStateLocked()
            val nextFolders = current.fileFolderMap.toMutableMap()
            nextFolders.remove(oldFileName)?.let { nextFolders[newFileName] = it }

            val nextTags = current.fileTagsMap.toMutableMap()
            nextTags.remove(oldFileName)?.let { nextTags[newFileName] = it }

            val nextPositions = current.readingPositions.toMutableMap()
            val oldKey = documentReadingKeyForName(oldFileName)
            val newKey = documentReadingKeyForName(newFileName)
            nextPositions.remove(oldKey)?.let { nextPositions[newKey] = it }

            writeStateLocked(
                current.copy(
                    fileFolderMap = nextFolders,
                    fileTagsMap = nextTags,
                    readingPositions = nextPositions,
                ),
            )
        }
    }

    /**
     * Moves a file from `filesDir/documents/` into `filesDir/trash/` so it can be restored later.
     */
    suspend fun moveFileToTrash(file: File): TrashedDocumentItem? = withContext(Dispatchers.IO) {
        synchronized(lock) {
            if (!file.exists() || !file.isFile) return@synchronized null
            val originalName = file.name
            val trashId = UUID.randomUUID().toString().take(12)
            val safeTrashName = "${trashId}_${originalName.replace(Regex("[^a-zA-Z0-9._-]"), "_")}"
            val dest = File(trashDir, safeTrashName)
            val sizeBytes = file.length()

            val moved = runCatching {
                if (file.renameTo(dest)) {
                    true
                } else {
                    file.copyTo(dest, overwrite = true)
                    file.delete()
                }
            }.getOrDefault(false)

            if (!moved || !dest.exists()) {
                runCatching { dest.delete() }
                return@synchronized null
            }

            DocumentThumbnailLoader.invalidate(file)

            val current = readStateLocked()
            val originalFolderId = current.fileFolderMap[originalName]
            val nextFolders = current.fileFolderMap.toMutableMap().apply { remove(originalName) }

            val trashed = TrashedDocumentItem(
                trashId = trashId,
                trashFileName = safeTrashName,
                originalDisplayName = originalName,
                originalFolderId = originalFolderId,
                deletedAtMs = System.currentTimeMillis(),
                sizeBytes = sizeBytes,
                file = dest,
            )
            val nextTrashed = listOf(trashed) + current.trashedItems.filterNot { it.trashId == trashId }
            writeStateLocked(
                current.copy(
                    fileFolderMap = nextFolders,
                    trashedItems = nextTrashed,
                ),
            )
            trashed
        }
    }

    /**
     * Restores a trashed document back into `filesDir/documents/` without overwriting any existing file.
     */
    suspend fun restoreFromTrash(trashId: String): File? = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val current = readStateLocked()
            val item = current.trashedItems.firstOrNull { it.trashId == trashId }
                ?: return@synchronized null
            if (!item.file.exists()) {
                writeStateLocked(
                    current.copy(trashedItems = current.trashedItems.filterNot { it.trashId == trashId }),
                )
                return@synchronized null
            }

            val restoredFile = resolveNonCollidingDocumentFile(item.originalDisplayName)
            val restored = runCatching {
                if (item.file.renameTo(restoredFile)) {
                    true
                } else {
                    item.file.copyTo(restoredFile, overwrite = false)
                    item.file.delete()
                }
            }.getOrDefault(false)

            if (!restored || !restoredFile.exists()) {
                return@synchronized null
            }

            val nextFolderMap = current.fileFolderMap.toMutableMap()
            val folderId = item.originalFolderId
            if (folderId != null && current.folders.any { it.id == folderId }) {
                nextFolderMap[restoredFile.name] = folderId
            }

            // If name changed due to collision, carry over tags if any existed under original name
            val nextTagsMap = current.fileTagsMap.toMutableMap()
            if (restoredFile.name != item.originalDisplayName) {
                nextTagsMap[item.originalDisplayName]?.let { tags ->
                    nextTagsMap[restoredFile.name] = tags
                }
            }

            writeStateLocked(
                current.copy(
                    fileFolderMap = nextFolderMap,
                    fileTagsMap = nextTagsMap,
                    trashedItems = current.trashedItems.filterNot { it.trashId == trashId },
                ),
            )
            restoredFile
        }
    }

    suspend fun deletePermanentlyFromTrash(trashId: String): Boolean = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val current = readStateLocked()
            val item = current.trashedItems.firstOrNull { it.trashId == trashId }
                ?: return@synchronized false
            runCatching {
                if (item.file.exists()) {
                    DocumentThumbnailLoader.invalidate(item.file)
                    item.file.delete()
                }
            }
            val nextTags = current.fileTagsMap.toMutableMap()
            // Remove orphan tags only if no active file with that name exists
            if (!File(docsDir, item.originalDisplayName).exists()) {
                nextTags.remove(item.originalDisplayName)
            }
            val nextPositions = current.readingPositions.toMutableMap()
            if (!File(docsDir, item.originalDisplayName).exists()) {
                nextPositions.remove(documentReadingKeyForName(item.originalDisplayName))
            }
            writeStateLocked(
                current.copy(
                    fileTagsMap = nextTags,
                    readingPositions = nextPositions,
                    trashedItems = current.trashedItems.filterNot { it.trashId == trashId },
                ),
            )
            true
        }
    }

    suspend fun emptyTrash(): Int = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val current = readStateLocked()
            var removedCount = 0
            current.trashedItems.forEach { item ->
                if (item.file.exists()) {
                    DocumentThumbnailLoader.invalidate(item.file)
                    if (item.file.delete()) removedCount++
                } else {
                    removedCount++
                }
            }
            // Also clean any orphan files in trashDir
            trashDir.listFiles()?.forEach { orphan ->
                if (orphan.delete()) {
                    if (removedCount == 0) removedCount++
                }
            }
            writeStateLocked(current.copy(trashedItems = emptyList()))
            removedCount
        }
    }

    // ==================== READING POSITION ====================

    fun documentReadingKeyForName(displayName: String): String = "doc:${displayName.trim().lowercase()}"

    fun saveReadingPositionBlocking(
        docKey: String,
        pageIndex: Int,
        totalPages: Int,
    ) {
        synchronized(lock) {
            if (docKey.isBlank() || totalPages <= 1) return@synchronized
            val clampedPage = pageIndex.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
            val current = readStateLocked()
            val next = current.readingPositions.toMutableMap()
            next[docKey] = ReadingPosition(
                pageIndex = clampedPage,
                totalPages = totalPages,
                updatedAtMs = System.currentTimeMillis(),
            )
            // Bound map size to keep metadata compact
            val bounded = if (next.size > MAX_READING_POSITIONS) {
                next.entries
                    .sortedByDescending { it.value.updatedAtMs }
                    .take(MAX_READING_POSITIONS)
                    .associate { it.key to it.value }
            } else {
                next
            }
            writeStateLocked(current.copy(readingPositions = bounded))
        }
    }

    suspend fun saveReadingPosition(
        docKey: String,
        pageIndex: Int,
        totalPages: Int,
    ) = withContext(Dispatchers.IO) {
        saveReadingPositionBlocking(docKey, pageIndex, totalPages)
    }

    suspend fun getReadingPosition(vararg candidateKeys: String): ReadingPosition? = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val current = readStateLocked()
            candidateKeys
                .filter { it.isNotBlank() }
                .firstNotNullOfOrNull { key -> current.readingPositions[key] }
        }
    }

    // ==================== DUPLICATE DETECTION ====================

    /**
     * Finds exact duplicate files inside `filesDir/documents/` using a memory-safe two-pass check:
     * 1. Group files by exact byte length (skip unique sizes immediately).
     * 2. Stream SHA-256 hash using a small 64 KB buffer (never loads full files into RAM).
     */
    suspend fun detectDuplicateGroups(files: List<File>): List<DuplicateFileGroup> = withContext(Dispatchers.IO) {
        val bySize = files
            .filter { it.exists() && it.isFile && it.length() > 0L }
            .groupBy { it.length() }
            .filterValues { it.size >= 2 }

        if (bySize.isEmpty()) return@withContext emptyList()

        val result = mutableListOf<DuplicateFileGroup>()
        for ((sizeBytes, sameSizeFiles) in bySize) {
            val byHash = mutableMapOf<String, MutableList<File>>()
            for (file in sameSizeFiles) {
                val hash = computeSha256Streaming(file) ?: continue
                byHash.getOrPut(hash) { mutableListOf() }.add(file)
            }
            for ((hash, dupFiles) in byHash) {
                if (dupFiles.size >= 2) {
                    val ordered = dupFiles.sortedBy { it.lastModified() }
                    result.add(
                        DuplicateFileGroup(
                            sha256 = hash,
                            sizeBytes = sizeBytes,
                            fileNames = ordered.map { it.name },
                        ),
                    )
                }
            }
        }
        result.sortedByDescending { it.sizeBytes * (it.fileNames.size - 1) }
    }

    private fun computeSha256Streaming(file: File): String? {
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(64 * 1024)
            FileInputStream(file).use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }

    private fun resolveNonCollidingDocumentFile(originalName: String): File {
        val candidate = File(docsDir, originalName)
        if (!candidate.exists()) return candidate
        val dotIdx = originalName.lastIndexOf('.')
        val base = if (dotIdx > 0) originalName.substring(0, dotIdx) else originalName
        val ext = if (dotIdx > 0) originalName.substring(dotIdx) else ""
        var counter = 1
        while (true) {
            val next = File(docsDir, "$base ($counter)$ext")
            if (!next.exists()) return next
            counter++
        }
    }

    private fun sanitizeFolderName(raw: String): String {
        return raw.trim()
            .replace(Regex("[\\\\/:*?\"<>|]"), " ")
            .replace(Regex("\\s+"), " ")
            .take(40)
            .trim()
    }

    private fun sanitizeTag(raw: String): String {
        return raw.trim()
            .removePrefix("#")
            .replace(Regex("\\s+"), " ")
            .take(24)
            .trim()
    }

    private fun readStateLocked(): DocumentOrganizationState {
        val file = metaFile
        if (!file.exists()) return DocumentOrganizationState()
        return runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))

            val folders = buildList {
                val arr = root.optJSONArray("folders")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optString("id", "").trim()
                        val name = obj.optString("name", "").trim()
                        if (id.isNotBlank() && name.isNotBlank()) {
                            add(
                                DocumentFolder(
                                    id = id,
                                    name = name,
                                    createdAtMs = obj.optLong("createdAtMs", 0L),
                                ),
                            )
                        }
                    }
                }
            }

            val folderIds = folders.map { it.id }.toSet()
            val fileFolderMap = buildMap {
                val obj = root.optJSONObject("fileFolders")
                if (obj != null) {
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val fileName = keys.next()
                        val folderId = obj.optString(fileName, "")
                        if (fileName.isNotBlank() && folderIds.contains(folderId)) {
                            put(fileName, folderId)
                        }
                    }
                }
            }

            val fileTagsMap = buildMap {
                val obj = root.optJSONObject("fileTags")
                if (obj != null) {
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val fileName = keys.next()
                        val arr = obj.optJSONArray(fileName) ?: continue
                        val tags = buildList {
                            for (i in 0 until arr.length()) {
                                val t = arr.optString(i, "").trim()
                                if (t.isNotBlank()) add(t)
                            }
                        }
                        if (fileName.isNotBlank() && tags.isNotEmpty()) {
                            put(fileName, tags)
                        }
                    }
                }
            }

            val trashedItems = buildList {
                val arr = root.optJSONArray("trash")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val trashId = obj.optString("trashId", "")
                        val trashFileName = obj.optString("trashFileName", "")
                        val origName = obj.optString("originalDisplayName", "")
                        if (trashId.isBlank() || trashFileName.isBlank() || origName.isBlank()) continue
                        val trashFile = File(trashDir, trashFileName)
                        if (!trashFile.exists()) continue
                        add(
                            TrashedDocumentItem(
                                trashId = trashId,
                                trashFileName = trashFileName,
                                originalDisplayName = origName,
                                originalFolderId = obj.optString("originalFolderId", "").ifBlank { null },
                                deletedAtMs = obj.optLong("deletedAtMs", trashFile.lastModified()),
                                sizeBytes = obj.optLong("sizeBytes", trashFile.length()),
                                file = trashFile,
                            ),
                        )
                    }
                }
            }.sortedByDescending { it.deletedAtMs }

            val readingPositions = buildMap {
                val obj = root.optJSONObject("readingPositions")
                if (obj != null) {
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val docKey = keys.next()
                        val posObj = obj.optJSONObject(docKey) ?: continue
                        val pageIdx = posObj.optInt("pageIndex", 0)
                        val totalPages = posObj.optInt("totalPages", 0)
                        val updatedAt = posObj.optLong("updatedAtMs", 0L)
                        if (docKey.isNotBlank() && totalPages > 1) {
                            put(docKey, ReadingPosition(pageIdx, totalPages, updatedAt))
                        }
                    }
                }
            }

            DocumentOrganizationState(
                folders = folders,
                fileFolderMap = fileFolderMap,
                fileTagsMap = fileTagsMap,
                trashedItems = trashedItems,
                readingPositions = readingPositions,
            )
        }.getOrDefault(DocumentOrganizationState())
    }

    private fun writeStateLocked(state: DocumentOrganizationState) {
        runCatching {
            val root = JSONObject()

            val foldersArr = JSONArray()
            state.folders.forEach { folder ->
                foldersArr.put(
                    JSONObject().apply {
                        put("id", folder.id)
                        put("name", folder.name)
                        put("createdAtMs", folder.createdAtMs)
                    },
                )
            }
            root.put("folders", foldersArr)

            val fileFoldersObj = JSONObject()
            state.fileFolderMap.forEach { (fileName, folderId) ->
                fileFoldersObj.put(fileName, folderId)
            }
            root.put("fileFolders", fileFoldersObj)

            val fileTagsObj = JSONObject()
            state.fileTagsMap.forEach { (fileName, tags) ->
                val arr = JSONArray()
                tags.forEach { arr.put(it) }
                fileTagsObj.put(fileName, arr)
            }
            root.put("fileTags", fileTagsObj)

            val trashArr = JSONArray()
            state.trashedItems.forEach { item ->
                trashArr.put(
                    JSONObject().apply {
                        put("trashId", item.trashId)
                        put("trashFileName", item.trashFileName)
                        put("originalDisplayName", item.originalDisplayName)
                        put("originalFolderId", item.originalFolderId ?: "")
                        put("deletedAtMs", item.deletedAtMs)
                        put("sizeBytes", item.sizeBytes)
                    },
                )
            }
            root.put("trash", trashArr)

            val positionsObj = JSONObject()
            state.readingPositions.forEach { (key, pos) ->
                positionsObj.put(
                    key,
                    JSONObject().apply {
                        put("pageIndex", pos.pageIndex)
                        put("totalPages", pos.totalPages)
                        put("updatedAtMs", pos.updatedAtMs)
                    },
                )
            }
            root.put("readingPositions", positionsObj)

            val target = metaFile
            val tmp = File(appContext.filesDir, "$META_FILE_NAME.tmp")
            tmp.writeText(root.toString(2), Charsets.UTF_8)
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        }
    }
}
