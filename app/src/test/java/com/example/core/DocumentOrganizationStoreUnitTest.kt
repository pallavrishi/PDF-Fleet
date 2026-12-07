package com.example.core

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DocumentOrganizationStoreUnitTest {

    private lateinit var context: Context
    private lateinit var store: DocumentOrganizationStore

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        SafeFileShareHelper.getDocumentsDir(context).listFiles()?.forEach { it.delete() }
        SafeFileShareHelper.getTrashDir(context).listFiles()?.forEach { it.delete() }
        File(context.filesDir, "doc_organization.json").delete()
        store = DocumentOrganizationStore(context)
    }

    @Test
    fun folders_createRenameMoveDelete_keepsFilesSafe() = runBlocking {
        val docsDir = SafeFileShareHelper.getDocumentsDir(context)
        val file = File(docsDir, "report.pdf").apply { writeText("%PDF-1.4 sample content") }

        val created = store.createFolder("Invoices").getOrThrow()
        assertEquals("Invoices", created.name)
        // Duplicate folder name (case-insensitive) should fail
        assertTrue(store.createFolder("invoices").isFailure)

        assertTrue(store.moveFileToFolder(file.name, created.id))
        assertEquals(created.id, store.loadState().fileFolderMap[file.name])

        assertTrue(store.renameFolder(created.id, "Tax 2026").isSuccess)
        assertEquals("Tax 2026", store.loadState().folders.first().name)

        // Deleting folder unassigns files but NEVER deletes the actual file on disk
        assertTrue(store.deleteFolder(created.id))
        assertTrue(file.exists())
        assertNull(store.loadState().fileFolderMap[file.name])
    }

    @Test
    fun tags_andReadingPosition_persistAcrossRenames() = runBlocking {
        val fileName = "book.pdf"
        assertTrue(store.setFileTags(fileName, listOf("Study", "Important")))
        val key = store.documentReadingKeyForName(fileName)
        store.saveReadingPosition(key, pageIndex = 14, totalPages = 120)

        val pos = store.getReadingPosition(key)
        assertNotNull(pos)
        assertEquals(14, pos!!.pageIndex)
        assertEquals(120, pos.totalPages)

        store.onFileRenamed(fileName, "book_final.pdf")
        val state = store.loadState()
        assertEquals(listOf("Study", "Important"), state.fileTagsMap["book_final.pdf"])
        val renamedPos = store.getReadingPosition(store.documentReadingKeyForName("book_final.pdf"))
        assertEquals(14, renamedPos?.pageIndex)
    }

    @Test
    fun trash_moveRestoreWithoutOverwriting_andPermanentDelete() = runBlocking {
        val docsDir = SafeFileShareHelper.getDocumentsDir(context)
        val original = File(docsDir, "notes.txt").apply { writeText("Original notes v1") }

        val trashed = store.moveFileToTrash(original)
        assertNotNull(trashed)
        assertFalse(original.exists())
        assertEquals(1, store.loadState().trashedItems.size)

        // Create a new file with the same name so restore must NOT overwrite it
        val newerFile = File(docsDir, "notes.txt").apply { writeText("Newer file v2") }
        val restored = store.restoreFromTrash(trashed!!.trashId)
        assertNotNull(restored)
        assertTrue(restored!!.exists())
        assertNotEquals(newerFile.name, restored.name)
        assertEquals("Newer file v2", newerFile.readText())
        assertEquals("Original notes v1", restored.readText())
        assertTrue(store.loadState().trashedItems.isEmpty())

        // Move restored file to trash again and permanently delete it
        val trashedAgain = store.moveFileToTrash(restored)!!
        assertTrue(store.deletePermanentlyFromTrash(trashedAgain.trashId))
        assertTrue(store.loadState().trashedItems.isEmpty())
    }

    @Test
    fun duplicateDetection_findsIdenticalByteContentOnly() = runBlocking {
        val docsDir = SafeFileShareHelper.getDocumentsDir(context)
        val a = File(docsDir, "a.pdf").apply { writeText("IDENTICAL_BYTES_123456") }
        val b = File(docsDir, "b.pdf").apply { writeText("IDENTICAL_BYTES_123456") }
        val c = File(docsDir, "c.pdf").apply { writeText("DIFFERENT_BYTES_123456") }

        val groups = store.detectDuplicateGroups(listOf(a, b, c))
        assertEquals(1, groups.size)
        assertEquals(listOf("a.pdf", "b.pdf"), groups.first().fileNames.sorted())
    }
}
