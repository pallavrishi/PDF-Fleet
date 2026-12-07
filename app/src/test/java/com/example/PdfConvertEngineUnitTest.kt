package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import com.example.convert.CompressOutcome
import com.example.convert.CompressionLevel
import com.example.convert.ConvertFailureReason
import com.example.convert.PdfConvertEngine
import com.example.convert.PdfToTxtOutcome
import com.example.convert.TextPdfFontSize
import com.example.convert.TextPdfPageSize
import com.example.convert.TextToPdfOutcome
import com.example.core.SafeFileShareHelper
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PdfConvertEngineUnitTest {

    private lateinit var context: Context
    private lateinit var engine: PdfConvertEngine

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        PDFBoxResourceLoader.init(context)
        engine = PdfConvertEngine(context)
        SafeFileShareHelper.getDocumentsDir(context).listFiles()?.forEach { it.delete() }
    }

    private fun createTextPdf(name: String, pages: List<String>, password: String? = null): File {
        val dir = File(context.cacheDir, "convert_test_inputs").apply { mkdirs() }
        val file = File(dir, name)
        PDDocument().use { doc ->
            pages.forEach { content ->
                val page = PDPage(PDRectangle.A4)
                doc.addPage(page)
                if (content.isNotEmpty()) {
                    PDPageContentStream(doc, page).use { cs ->
                        cs.beginText()
                        cs.setFont(PDType1Font.HELVETICA, 12f)
                        cs.newLineAtOffset(50f, 750f)
                        cs.showText(content)
                        cs.endText()
                    }
                }
            }
            if (!password.isNullOrEmpty()) {
                val policy = StandardProtectionPolicy(password, password, AccessPermission())
                policy.encryptionKeyLength = 128
                doc.protect(policy)
            }
            doc.save(file)
        }
        return file
    }

    private fun createHeavyImagePdf(name: String): File {
        val dir = File(context.cacheDir, "convert_test_inputs").apply { mkdirs() }
        val file = File(dir, name)
        val bmp = Bitmap.createBitmap(1600, 1200, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint()
        for (y in 0 until 1200 step 40) {
            paint.color = Color.rgb((y * 3) % 255, (y * 5) % 255, (y * 7) % 255)
            canvas.drawRect(0f, y.toFloat(), 1600f, (y + 40).toFloat(), paint)
        }
        PDDocument().use { doc ->
            val page = PDPage(PDRectangle.A4)
            doc.addPage(page)
            val img = LosslessFactory.createFromImage(doc, bmp)
            PDPageContentStream(doc, page).use { cs ->
                cs.drawImage(img, 20f, 100f, 550f, 412f)
            }
            doc.save(file)
        }
        bmp.recycle()
        return file
    }

    @Test
    fun computeCompressionStats_isHonestWhenNotReduced() {
        val reduced = PdfConvertEngine.computeCompressionStats(100_000L, 40_000L, imagesOptimizedCount = 2)
        assertTrue(reduced.wasReduced)
        assertEquals(60_000L, reduced.savedBytes)
        assertEquals(60, reduced.savedPercent)

        val same = PdfConvertEngine.computeCompressionStats(50_000L, 50_000L)
        assertFalse(same.wasReduced)
        assertEquals(0L, same.savedBytes)
        assertEquals(0, same.savedPercent)

        val bigger = PdfConvertEngine.computeCompressionStats(50_000L, 62_000L)
        assertFalse(bigger.wasReduced)
        assertEquals(0L, bigger.savedBytes)
        assertEquals(0, bigger.savedPercent)
    }

    @Test
    fun compressPdf_reducesImageHeavyPdf_andLeavesOriginalUntouched() = runTest {
        val src = createHeavyImagePdf("heavy_photo.pdf")
        val originalSize = src.length()
        assertTrue("Expected large lossless image PDF", originalSize > 20_000L)

        val outcome = engine.compressPdf(
            sourceFile = src,
            level = CompressionLevel.HIGH,
            outputBaseName = "heavy_photo_compressed",
            onProgress = { _, _ -> },
        )

        assertTrue("Expected Reduced outcome, got $outcome", outcome is CompressOutcome.Reduced)
        val reduced = outcome as CompressOutcome.Reduced
        assertTrue(reduced.savedFile.exists())
        assertNotEquals(src.absolutePath, reduced.savedFile.absolutePath)
        assertTrue(reduced.stats.wasReduced)
        assertTrue(reduced.stats.savedPercent > 0)
        assertTrue(reduced.savedFile.length() < originalSize)
        assertEquals(originalSize, src.length())
    }

    @Test
    fun compressPdf_tinyTextPdf_honestlyReportsNotReducible() = runTest {
        val src = createTextPdf("tiny_note.pdf", listOf("Hello Smart Doc"))
        val originalSize = src.length()

        val outcome = engine.compressPdf(
            sourceFile = src,
            level = CompressionLevel.LOW,
            outputBaseName = "tiny_note_compressed",
            onProgress = { _, _ -> },
        )

        // Either honestly NotReducible, or genuinely smaller if PDFBox stripped bytes
        when (outcome) {
            is CompressOutcome.NotReducible -> {
                assertFalse(outcome.stats.wasReduced)
                assertEquals(0, outcome.stats.savedPercent)
            }
            is CompressOutcome.Reduced -> {
                assertTrue(outcome.savedFile.length() < originalSize)
            }
            is CompressOutcome.Failure -> {
                throw AssertionError("Unexpected failure on valid tiny PDF: ${outcome.reason}")
            }
        }
        assertEquals(originalSize, src.length())
    }

    @Test
    fun extractTextFromPdf_readsTextLayerAndDetectsScannedPdf() = runTest {
        val textPdf = createTextPdf(
            "selectable.pdf",
            listOf("Smart Doc Stage 3b report", "Second page text layer"),
        )
        val okOutcome = engine.extractTextFromPdf(
            sourceFile = textPdf,
            pageHeaderPrefix = "Page",
            onProgress = { _, _ -> },
        )
        assertTrue("Expected Success, got $okOutcome", okOutcome is PdfToTxtOutcome.Success)
        val success = okOutcome as PdfToTxtOutcome.Success
        assertEquals(2, success.totalPages)
        assertEquals(0, success.blankPageCount)
        assertTrue(success.combinedText.contains("Smart Doc Stage 3b report"))
        assertTrue(success.combinedText.contains("Second page text layer"))

        // Scanned / no-text-layer PDF
        val blankPdf = createTextPdf("scanned_no_text.pdf", listOf("", ""))
        val scannedOutcome = engine.extractTextFromPdf(
            sourceFile = blankPdf,
            pageHeaderPrefix = "Page",
            onProgress = { _, _ -> },
        )
        assertTrue("Expected ScannedNoTextLayer, got $scannedOutcome", scannedOutcome is PdfToTxtOutcome.ScannedNoTextLayer)
        assertEquals(2, (scannedOutcome as PdfToTxtOutcome.ScannedNoTextLayer).totalPages)
    }

    @Test
    fun createPdfFromText_supportsEnglishAndHindiDevanagari_forA4AndLetter() = runTest {
        val bilingualText = """
            Smart Doc — Stage 3b Verification
            हिंदी दस्तावेज़ परीक्षण: नमस्ते भारत!
            संयुक्ताक्षर परीक्षण: क्षत्रिय, ज्ञान, त्रिशूल, विद्यालय, राष्ट्र, धन्यवाद।
            Numbers & Punctuation: 1234567890 — (A4 & Letter).
        """.trimIndent()

        val a4Outcome = engine.createPdfFromText(
            rawText = bilingualText,
            fontSize = TextPdfFontSize.MEDIUM,
            pageSize = TextPdfPageSize.A4,
            outputBaseName = "bilingual_doc",
            onProgress = { _, _ -> },
        )
        assertTrue("Expected A4 Success, got $a4Outcome", a4Outcome is TextToPdfOutcome.Success)
        val a4Saved = a4Outcome as TextToPdfOutcome.Success
        assertTrue(a4Saved.savedFile.exists())
        assertTrue(a4Saved.savedFile.length() > 500L)
        assertTrue(a4Saved.pageCount >= 1)

        PDDocument.load(a4Saved.savedFile).use { doc ->
            assertEquals(a4Saved.pageCount, doc.numberOfPages)
            val box = doc.getPage(0).mediaBox
            assertTrue("Expected A4 width ~595, got ${box.width}", abs(box.width - 595f) < 5f)
            assertTrue("Expected A4 height ~842, got ${box.height}", abs(box.height - 842f) < 5f)
        }

        // Saving with the same base name must NOT overwrite the previous file
        val letterOutcome = engine.createPdfFromText(
            rawText = bilingualText,
            fontSize = TextPdfFontSize.LARGE,
            pageSize = TextPdfPageSize.LETTER,
            outputBaseName = "bilingual_doc",
            onProgress = { _, _ -> },
        )
        assertTrue("Expected Letter Success, got $letterOutcome", letterOutcome is TextToPdfOutcome.Success)
        val letterSaved = letterOutcome as TextToPdfOutcome.Success
        assertNotEquals(a4Saved.savedFile.name, letterSaved.savedFile.name)
        assertTrue(a4Saved.savedFile.exists())
        assertTrue(letterSaved.savedFile.exists())

        PDDocument.load(letterSaved.savedFile).use { doc ->
            val box = doc.getPage(0).mediaBox
            assertTrue("Expected Letter width ~612, got ${box.width}", abs(box.width - 612f) < 5f)
            assertTrue("Expected Letter height ~792, got ${box.height}", abs(box.height - 792f) < 5f)
        }
    }

    @Test
    fun passwordProtectedAndCorruptedFiles_returnClearFailureReasons() = runTest {
        val lockedPdf = createTextPdf("locked.pdf", listOf("Secret"), password = "mypassword")
        val badDir = File(context.cacheDir, "convert_test_inputs").apply { mkdirs() }
        val corruptPdf = File(badDir, "corrupt.pdf").apply { writeText("NOT_A_VALID_PDF") }

        val compLocked = engine.compressPdf(lockedPdf, CompressionLevel.BALANCED, "out_locked") { _, _ -> }
        assertTrue(compLocked is CompressOutcome.Failure)
        assertEquals(ConvertFailureReason.PASSWORD_PROTECTED, (compLocked as CompressOutcome.Failure).reason)

        val compCorrupt = engine.compressPdf(corruptPdf, CompressionLevel.BALANCED, "out_corrupt") { _, _ -> }
        assertTrue(compCorrupt is CompressOutcome.Failure)
        assertEquals(ConvertFailureReason.CORRUPTED_FILE, (compCorrupt as CompressOutcome.Failure).reason)

        val txtLocked = engine.extractTextFromPdf(lockedPdf, "Page") { _, _ -> }
        assertTrue(txtLocked is PdfToTxtOutcome.Failure)
        assertEquals(ConvertFailureReason.PASSWORD_PROTECTED, (txtLocked as PdfToTxtOutcome.Failure).reason)

        val txtCorrupt = engine.extractTextFromPdf(corruptPdf, "Page") { _, _ -> }
        assertTrue(txtCorrupt is PdfToTxtOutcome.Failure)
        assertEquals(ConvertFailureReason.CORRUPTED_FILE, (txtCorrupt as PdfToTxtOutcome.Failure).reason)
    }
}
