package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.SafeFileShareHelper
import com.example.manage.ManageFailureReason
import com.example.manage.ManageMultiOperationResult
import com.example.manage.ManageOperationResult
import com.example.manage.ManagePdfInspectionResult
import com.example.manage.PageTransformSpec
import com.example.manage.PdfManageEngine
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class PdfManageEngineUnitTest {

    private lateinit var context: Context
    private lateinit var engine: PdfManageEngine

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        PDFBoxResourceLoader.init(context)
        engine = PdfManageEngine(context)
        SafeFileShareHelper.getDocumentsDir(context).listFiles()?.forEach { it.delete() }
        engine.clearWorkDirBlocking()
    }

    private fun createSamplePdf(name: String, pageLabels: List<String>): File {
        val dir = File(context.cacheDir, "test_inputs").apply { mkdirs() }
        val file = File(dir, name)
        PDDocument().use { doc ->
            pageLabels.forEach { label ->
                val page = PDPage(PDRectangle.A4)
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA_BOLD, 14f)
                    cs.newLineAtOffset(50f, 700f)
                    cs.showText(label)
                    cs.endText()
                }
            }
            doc.save(file)
        }
        return file
    }

    @Test
    fun parsePageRanges_validAndInvalidCases() {
        val valid = PdfManageEngine.parsePageRanges("1-3, 5, 7-8", totalPages = 10)
        assertEquals(listOf(1..3, 5..5, 7..8), valid)

        assertNull(PdfManageEngine.parsePageRanges("", totalPages = 5))
        assertNull(PdfManageEngine.parsePageRanges("0-2", totalPages = 5))
        assertNull(PdfManageEngine.parsePageRanges("3-2", totalPages = 5))
        assertNull(PdfManageEngine.parsePageRanges("1-6", totalPages = 5))
        assertNull(PdfManageEngine.parsePageRanges("abc", totalPages = 5))
    }

    @Test
    fun mergePdfs_combinesPagesWithoutModifyingOriginals() = runTest {
        val f1 = createSamplePdf("a.pdf", listOf("DocA_P1", "DocA_P2"))
        val f2 = createSamplePdf("b.pdf", listOf("DocB_P1"))

        val s1 = (engine.inspectLocalFile(f1) as ManagePdfInspectionResult.Success).source
        val s2 = (engine.inspectLocalFile(f2) as ManagePdfInspectionResult.Success).source

        val res = engine.mergePdfs(listOf(s1, s2), "Merged_Test") { _, _ -> }
        assertTrue(res is ManageOperationResult.Success)
        val outFile = (res as ManageOperationResult.Success).savedFile
        assertTrue(outFile.exists())

        PDDocument.load(outFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
            assertEquals(3, doc.numberOfPages)
            val text = PDFTextStripper().getText(doc)
            assertTrue(text.contains("DocA_P1"))
            assertTrue(text.contains("DocB_P1"))
        }
        // Originals untouched
        assertEquals(2, (engine.inspectLocalFile(f1) as ManagePdfInspectionResult.Success).source.pageCount)
        assertEquals(1, (engine.inspectLocalFile(f2) as ManagePdfInspectionResult.Success).source.pageCount)
    }

    @Test
    fun splitPdf_byRangeAndSinglePages() = runTest {
        val src = createSamplePdf("split_src.pdf", listOf("P1", "P2", "P3", "P4"))

        val rangeRes = engine.splitPdfByRanges(src, listOf(1..2, 4..4), "SplitRange") { _, _ -> }
        assertTrue(rangeRes is ManageMultiOperationResult.Success)
        val rangeFiles = (rangeRes as ManageMultiOperationResult.Success).savedFiles
        assertEquals(2, rangeFiles.size)
        PDDocument.load(rangeFiles[0]).use { assertEquals(2, it.numberOfPages) }
        PDDocument.load(rangeFiles[1]).use { assertEquals(1, it.numberOfPages) }

        val singleRes = engine.splitPdfIntoSinglePages(src, "SplitSingle") { _, _ -> }
        assertTrue(singleRes is ManageMultiOperationResult.Success)
        val singleFiles = (singleRes as ManageMultiOperationResult.Success).savedFiles
        assertEquals(4, singleFiles.size)
        singleFiles.forEach { f ->
            PDDocument.load(f).use { assertEquals(1, it.numberOfPages) }
        }
    }

    @Test
    fun transformPdfPages_rotateDeleteReorderExtract() = runTest {
        val src = createSamplePdf("pages.pdf", listOf("One", "Two", "Three"))

        // Rotate page 0 by +90, keep page 2, drop page 1, reorder 2 before 0
        val ops = listOf(
            PageTransformSpec(originalPageIndex = 2, addedRotationDegrees = 0),
            PageTransformSpec(originalPageIndex = 0, addedRotationDegrees = 90),
        )
        val res = engine.transformPdfPages(src, ops, "Transformed") { _, _ -> }
        assertTrue(res is ManageOperationResult.Success)
        val outFile = (res as ManageOperationResult.Success).savedFile

        PDDocument.load(outFile).use { doc ->
            assertEquals(2, doc.numberOfPages)
            assertEquals(90, doc.getPage(1).rotation)
            val stripper = PDFTextStripper()
            stripper.startPage = 1
            stripper.endPage = 1
            val page1Text = stripper.getText(doc)
            assertTrue("Expected 'Three' in '$page1Text'", page1Text.contains("Three"))
            stripper.startPage = 2
            stripper.endPage = 2
            val page2Text = stripper.getText(doc).replace(Regex("\\s+"), "")
            assertTrue("Expected 'One' in '$page2Text'", page2Text.contains("One"))
        }
    }

    @Test
    fun lockAndUnlockPdf_enforcesCorrectPassword() = runTest {
        val src = createSamplePdf("secret.pdf", listOf("Confidential"))

        val lockRes = engine.lockPdf(src, "pass1234", "Locked_Secret")
        assertTrue(lockRes is ManageOperationResult.Success)
        val lockedFile = (lockRes as ManageOperationResult.Success).savedFile
        assertTrue(PdfManageEngine.isPdfFileEncryptedBlocking(lockedFile))

        // Inspecting locked file reports PasswordProtected
        val inspectLocked = engine.inspectLocalFile(lockedFile)
        assertTrue(inspectLocked is ManagePdfInspectionResult.PasswordProtected)

        // Wrong password must fail with WRONG_PASSWORD
        val wrongUnlock = engine.unlockPdf(lockedFile, "wrongpass", "Unlocked_Wrong")
        assertTrue(wrongUnlock is ManageOperationResult.Failure)
        assertEquals(ManageFailureReason.WRONG_PASSWORD, (wrongUnlock as ManageOperationResult.Failure).reason)

        // Correct password succeeds and creates a new unencrypted PDF
        val rightUnlock = engine.unlockPdf(lockedFile, "pass1234", "Unlocked_Ok")
        assertTrue(rightUnlock is ManageOperationResult.Success)
        val unlockedFile = (rightUnlock as ManageOperationResult.Success).savedFile
        assertFalse(PdfManageEngine.isPdfFileEncryptedBlocking(unlockedFile))
        assertTrue(PdfManageEngine.isPdfFileEncryptedBlocking(lockedFile)) // Original locked file untouched
    }

    @Test
    fun corruptedFile_returnsCorruptedFailure() = runTest {
        val badDir = File(context.cacheDir, "test_inputs").apply { mkdirs() }
        val badFile = File(badDir, "broken.pdf").apply { writeText("NOT A PDF") }
        val res = engine.inspectLocalFile(badFile)
        assertTrue(res is ManagePdfInspectionResult.Failure)
        assertEquals(ManageFailureReason.CORRUPTED_FILE, (res as ManagePdfInspectionResult.Failure).reason)
    }
}
