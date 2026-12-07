package com.example.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.AppLanguage
import com.example.core.AppThemeMode
import com.example.core.DocumentFolder
import com.example.core.DocumentOrganizationState
import com.example.core.DocumentOrganizationStore
import com.example.core.DocumentThumbnailLoader
import com.example.core.DuplicateFileGroup
import com.example.core.SafeFileShareHelper
import com.example.core.StorageUsageInfo
import com.example.core.TrashedDocumentItem
import com.example.core.UserPreferences
import com.example.core.UserPreferencesRepository
import com.example.ocr.OcrDocumentStore
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class DocumentsFilter {
    ALL,
    RECENT,
    FOLDERS,
    FAVORITES,
    TRASH,
}

enum class FileCategoryFilter {
    ALL,
    EXTRACTED_TEXT,
    SCANNED_DOCUMENTS,
    IMAGE_TO_PDF,
    ID_CARDS,
    MERGED_PDF,
    SPLIT_PDF,
    EDITED_PDF,
    AI_SUMMARIES,
    SIGNATURES,
    LOCK_PDF,
}

enum class FileSortOption {
    NEW_TO_OLD,
    OLD_TO_NEW,
    NAME,
    FILE_SIZE,
}

enum class FilesMediaTab {
    ALL,
    PDF,
    JPEG,
    TXT,
    OFFICE,
}

data class MyDocumentFileItem(
    val file: File,
    val displayName: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val isPdf: Boolean,
    val isTxt: Boolean = false,
    val isJpeg: Boolean = false,
    val isDocx: Boolean = false,
    val isXlsx: Boolean = false,
    val isPptx: Boolean = false,
    val hasSavedOcr: Boolean = false,
    val isFavourite: Boolean = false,
    val isLocked: Boolean = false,
    val contentUri: Uri,
    val folderId: String? = null,
    val folderName: String? = null,
    val tags: List<String> = emptyList(),
    val lastReadPageIndex: Int? = null,
    val totalReadPages: Int? = null,
) {
    val isOffice: Boolean
        get() = isDocx || isXlsx || isPptx

    val fileTypeLabel: String
        get() {
            val ext = file.extension.uppercase(Locale.US)
            return when {
                ext.isNotBlank() -> ext
                isPdf -> "PDF"
                isTxt -> "TXT"
                isDocx -> "DOCX"
                isXlsx -> "XLSX"
                isPptx -> "PPTX"
                isJpeg -> "JPG"
                else -> "FILE"
            }
        }

    val matchesCategory: Set<FileCategoryFilter>
        get() = buildSet {
            add(FileCategoryFilter.ALL)
            val lower = displayName.lowercase(Locale.US)
            if (isTxt || hasSavedOcr || lower.contains("ocr") || lower.contains("text")) {
                add(FileCategoryFilter.EXTRACTED_TEXT)
            }
            if (lower.contains("scan")) {
                add(FileCategoryFilter.SCANNED_DOCUMENTS)
            }
            if (lower.contains("gallery") || lower.contains("image") || lower.contains("smartdoc_")) {
                add(FileCategoryFilter.IMAGE_TO_PDF)
            }
            if (lower.contains("id_card") || lower.contains("idcard")) {
                add(FileCategoryFilter.ID_CARDS)
            }
            if (lower.contains("merge")) {
                add(FileCategoryFilter.MERGED_PDF)
            }
            if (lower.contains("split")) {
                add(FileCategoryFilter.SPLIT_PDF)
            }
            if (lower.contains("edit") || lower.contains("redact") || lower.contains("filled") || lower.contains("annotated")) {
                add(FileCategoryFilter.EDITED_PDF)
            }
            if (SafeFileShareHelper.isAiSummaryDocumentName(displayName) || lower.contains("summary")) {
                add(FileCategoryFilter.AI_SUMMARIES)
            }
            if (lower.contains("sign")) {
                add(FileCategoryFilter.SIGNATURES)
            }
            if (isLocked || lower.contains("lock")) {
                add(FileCategoryFilter.LOCK_PDF)
            }
        }
}

data class SmartDocUiState(
    val preferences: UserPreferences = UserPreferences(),
    val storageUsage: StorageUsageInfo = StorageUsageInfo(),
    val selectedDocumentsFilter: DocumentsFilter = DocumentsFilter.ALL,
    val filesCategoryFilter: FileCategoryFilter = FileCategoryFilter.ALL,
    val filesSortOption: FileSortOption = FileSortOption.NEW_TO_OLD,
    val isFilesGridView: Boolean = false,
    val myDocuments: List<MyDocumentFileItem> = emptyList(),
    val folders: List<DocumentFolder> = emptyList(),
    val allTags: List<String> = emptyList(),
    val trashedDocuments: List<TrashedDocumentItem> = emptyList(),
    val duplicateGroups: List<DuplicateFileGroup> = emptyList(),
    val isScanningDuplicates: Boolean = false,
)

class SmartDocViewModel(
    private val appContext: Context,
    private val preferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    private val organizationStore = DocumentOrganizationStore(appContext)
    private val ocrStore = OcrDocumentStore(appContext)

    private val storageUsageFlow = MutableStateFlow(StorageUsageInfo())
    private val selectedDocumentsFilterFlow = MutableStateFlow(DocumentsFilter.ALL)
    private val filesCategoryFilterFlow = MutableStateFlow(FileCategoryFilter.ALL)
    private val filesSortOptionFlow = MutableStateFlow(FileSortOption.NEW_TO_OLD)
    private val isFilesGridViewFlow = MutableStateFlow(false)
    private val rawDocumentsFlow = MutableStateFlow<List<MyDocumentFileItem>>(emptyList())
    private val organizationFlow = MutableStateFlow(DocumentOrganizationState())
    private val duplicatesFlow = MutableStateFlow<List<DuplicateFileGroup>>(emptyList())
    private val isScanningDuplicatesFlow = MutableStateFlow(false)

    private val filePrefsFlow = combine(
        selectedDocumentsFilterFlow,
        filesCategoryFilterFlow,
        filesSortOptionFlow,
        isFilesGridViewFlow,
    ) { legacyFilter, categoryFilter, sortOption, isGrid ->
        FileViewConfig(legacyFilter, categoryFilter, sortOption, isGrid)
    }

    private val orgAndDuplicatesFlow = combine(
        organizationFlow,
        duplicatesFlow,
        isScanningDuplicatesFlow,
    ) { org, dups, scanning ->
        OrgBundle(org, dups, scanning)
    }

    val uiState: StateFlow<SmartDocUiState> = combine(
        preferencesRepository.userPreferencesFlow,
        storageUsageFlow,
        filePrefsFlow,
        rawDocumentsFlow,
        orgAndDuplicatesFlow,
    ) { prefs, storage, config, docs, orgBundle ->
        val favs = prefs.favouriteFileNames
        val org = orgBundle.org
        val folderNamesById = org.folders.associate { it.id to it.name }
        val decorated = docs.map { item ->
            val fId = org.fileFolderMap[item.displayName]
            val readingPos = org.readingPositions[organizationStore.documentReadingKeyForName(item.displayName)]
            item.copy(
                isFavourite = favs.contains(item.displayName),
                folderId = fId,
                folderName = fId?.let { folderNamesById[it] },
                tags = org.fileTagsMap[item.displayName].orEmpty(),
                lastReadPageIndex = readingPos?.pageIndex,
                totalReadPages = readingPos?.totalPages,
            )
        }
        SmartDocUiState(
            preferences = prefs,
            storageUsage = storage,
            selectedDocumentsFilter = config.legacyFilter,
            filesCategoryFilter = config.categoryFilter,
            filesSortOption = config.sortOption,
            isFilesGridView = config.isGrid,
            myDocuments = decorated,
            folders = org.folders,
            allTags = org.allTags,
            trashedDocuments = org.trashedItems,
            duplicateGroups = orgBundle.duplicates,
            isScanningDuplicates = orgBundle.isScanningDuplicates,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SmartDocUiState(),
    )

    init {
        refreshStorageUsage()
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            preferencesRepository.setLanguage(language)
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            preferencesRepository.setThemeMode(mode)
        }
    }

    fun setDarkTheme(isDark: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setDarkTheme(isDark)
        }
    }

    fun setRequireCloudAiConsent(requireConsent: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setRequireCloudAiConsent(requireConsent)
        }
    }

    fun setCloudAiConsentGranted(granted: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setCloudAiConsentGranted(granted)
        }
    }

    fun selectDocumentsFilter(filter: DocumentsFilter) {
        selectedDocumentsFilterFlow.value = filter
    }

    fun setFilesCategoryFilter(filter: FileCategoryFilter) {
        filesCategoryFilterFlow.value = filter
    }

    fun setFilesSortOption(option: FileSortOption) {
        filesSortOptionFlow.value = option
    }

    fun toggleFilesGridView() {
        isFilesGridViewFlow.value = !isFilesGridViewFlow.value
    }

    fun toggleFavourite(fileName: String, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val isAdded = preferencesRepository.toggleFavourite(fileName)
            onResult(isAdded)
        }
    }

    // ==================== FOLDERS & TAGS ====================

    fun createFolder(name: String, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            val result = organizationStore.createFolder(name)
            if (result.isSuccess) {
                organizationFlow.value = organizationStore.loadState()
                onResult(true, result.getOrNull()?.name)
            } else {
                onResult(false, result.exceptionOrNull()?.message)
            }
        }
    }

    fun renameFolder(folderId: String, newName: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val result = organizationStore.renameFolder(folderId, newName)
            if (result.isSuccess) {
                organizationFlow.value = organizationStore.loadState()
                onResult(true)
            } else {
                onResult(false)
            }
        }
    }

    fun deleteFolder(folderId: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = organizationStore.deleteFolder(folderId)
            if (ok) {
                organizationFlow.value = organizationStore.loadState()
            }
            onResult(ok)
        }
    }

    fun moveDocumentToFolder(fileName: String, folderId: String?, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = organizationStore.moveFileToFolder(fileName, folderId)
            if (ok) {
                organizationFlow.value = organizationStore.loadState()
            }
            onResult(ok)
        }
    }

    fun setDocumentTags(fileName: String, tags: List<String>, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ok = organizationStore.setFileTags(fileName, tags)
            if (ok) {
                organizationFlow.value = organizationStore.loadState()
            }
            onResult(ok)
        }
    }

    // ==================== RENAME & TRASH ====================

    fun renameDocument(
        file: File,
        requestedBaseName: String,
        onResult: (Boolean, File?) -> Unit,
    ) {
        viewModelScope.launch {
            val sanitized = requestedBaseName
                .trim()
                .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                .trim('.')
            if (sanitized.isBlank() || !file.exists()) {
                onResult(false, null)
                return@launch
            }

            val ext = file.extension
            val targetName = if (ext.isNotBlank() && !sanitized.endsWith(".$ext", ignoreCase = true)) {
                "$sanitized.$ext"
            } else {
                sanitized
            }

            if (targetName == file.name) {
                onResult(true, file)
                return@launch
            }

            val oldName = file.name
            val renamedFile = withContext(Dispatchers.IO) {
                val parent = file.parentFile ?: SafeFileShareHelper.getDocumentsDir(appContext)
                val dest = File(parent, targetName)
                if (dest.exists()) return@withContext null
                val ok = file.renameTo(dest)
                if (ok) {
                    DocumentThumbnailLoader.invalidate(file)
                    dest
                } else {
                    null
                }
            }

            if (renamedFile != null) {
                preferencesRepository.replaceFavouriteFileName(oldName, renamedFile.name)
                organizationStore.onFileRenamed(oldName, renamedFile.name)
                refreshStorageUsage()
                onResult(true, renamedFile)
            } else {
                onResult(false, null)
            }
        }
    }

    /**
     * Moves a document to Trash first (reversible via restoreFromTrash).
     */
    fun deleteDocument(
        file: File,
        onResult: (Boolean) -> Unit,
    ) {
        viewModelScope.launch {
            val fileName = file.name
            val trashed = organizationStore.moveFileToTrash(file)
            val moved = trashed != null
            if (moved) {
                preferencesRepository.removeFavourite(fileName)
                refreshStorageUsage()
            }
            onResult(moved)
        }
    }

    fun restoreTrashedDocument(trashId: String, onResult: (File?) -> Unit) {
        viewModelScope.launch {
            val restored = organizationStore.restoreFromTrash(trashId)
            if (restored != null) {
                refreshStorageUsage()
            }
            onResult(restored)
        }
    }

    fun deleteTrashedDocumentPermanently(trashId: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val deleted = organizationStore.deletePermanentlyFromTrash(trashId)
            if (deleted) {
                refreshStorageUsage()
            }
            onResult(deleted)
        }
    }

    fun emptyTrash(onResult: (Int) -> Unit) {
        viewModelScope.launch {
            val removedCount = organizationStore.emptyTrash()
            refreshStorageUsage()
            onResult(removedCount)
        }
    }

    // ==================== DUPLICATES & STORAGE ====================

    fun scanForDuplicates(onComplete: ((Int) -> Unit)? = null) {
        viewModelScope.launch {
            isScanningDuplicatesFlow.value = true
            val groups = withContext(Dispatchers.IO) {
                val files = SafeFileShareHelper.getDocumentsDir(appContext)
                    .listFiles()
                    ?.filter { it.isFile && it.length() > 0L }
                    .orEmpty()
                organizationStore.detectDuplicateGroups(files)
            }
            duplicatesFlow.value = groups
            isScanningDuplicatesFlow.value = false
            onComplete?.invoke(groups.size)
        }
    }

    fun refreshStorageUsage() {
        viewModelScope.launch {
            val (usage, docs, org, dups) = withContext(Dispatchers.IO) {
                val u = SafeFileShareHelper.computeStorageUsage(appContext)
                val list = loadMyDocumentsInternal()
                val orgState = organizationStore.loadStateBlocking()
                val duplicateGroups = organizationStore.detectDuplicateGroups(list.map { it.file })
                RefreshSnapshot(u, list, orgState, duplicateGroups)
            }
            storageUsageFlow.value = usage
            rawDocumentsFlow.value = docs
            organizationFlow.value = org
            duplicatesFlow.value = dups
        }
    }

    fun clearAppCache(onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            val hadCache = withContext(Dispatchers.IO) {
                val cleared = SafeFileShareHelper.clearAppCache(appContext)
                storageUsageFlow.value = SafeFileShareHelper.computeStorageUsage(appContext)
                rawDocumentsFlow.value = loadMyDocumentsInternal()
                cleared
            }
            onComplete(hadCache)
        }
    }

    private fun loadMyDocumentsInternal(): List<MyDocumentFileItem> {
        val dir = SafeFileShareHelper.getDocumentsDir(appContext)
        val files = dir.listFiles()?.filter { it.isFile && it.length() > 0L }.orEmpty()
        return files
            .sortedByDescending { it.lastModified() }
            .mapNotNull { file ->
                val uri = runCatching { SafeFileShareHelper.getContentUri(appContext, file) }.getOrNull()
                    ?: return@mapNotNull null
                val ext = file.extension.lowercase(Locale.US)
                val isPdf = ext == "pdf"
                val isTxt = ext == "txt"
                val isJpeg = ext == "jpg" || ext == "jpeg" || ext == "png" || ext == "webp"
                val isDocx = ext == "docx"
                val isXlsx = ext == "xlsx"
                val isPptx = ext == "pptx"
                val hasOcr = !isTxt && !isDocx && !isXlsx && !isPptx && ocrStore.hasOcrForMyDocumentBlocking(file)
                val isLocked = isPdf && com.example.manage.PdfManageEngine.isPdfFileEncryptedBlocking(file)
                MyDocumentFileItem(
                    file = file,
                    displayName = file.name,
                    sizeBytes = file.length(),
                    lastModifiedMs = file.lastModified(),
                    isPdf = isPdf,
                    isTxt = isTxt,
                    isJpeg = isJpeg,
                    isDocx = isDocx,
                    isXlsx = isXlsx,
                    isPptx = isPptx,
                    hasSavedOcr = hasOcr,
                    isLocked = isLocked,
                    contentUri = uri,
                )
            }
    }

    private data class FileViewConfig(
        val legacyFilter: DocumentsFilter,
        val categoryFilter: FileCategoryFilter,
        val sortOption: FileSortOption,
        val isGrid: Boolean,
    )

    private data class OrgBundle(
        val org: DocumentOrganizationState,
        val duplicates: List<DuplicateFileGroup>,
        val isScanningDuplicates: Boolean,
    )

    private data class RefreshSnapshot(
        val usage: StorageUsageInfo,
        val docs: List<MyDocumentFileItem>,
        val org: DocumentOrganizationState,
        val duplicates: List<DuplicateFileGroup>,
    )

    class Factory(
        private val appContext: Context,
        private val preferencesRepository: UserPreferencesRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(SmartDocViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return SmartDocViewModel(appContext, preferencesRepository) as T
        }
    }
}
