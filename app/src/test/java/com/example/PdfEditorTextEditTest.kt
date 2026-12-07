package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import com.example.editor.DetectedPageTextLine
import com.example.editor.DetectedTextSource
import com.example.editor.EditorDocumentSession
import com.example.editor.EditorExportOptions
import com.example.editor.EditorExportOutcome
import com.example.editor.EditorFontFamily
import com.example.editor.EditorWatermarkState
import com.example.editor.PageOcrLineRecognizer
import com.example.editor.PdfEditorDraftStore
import com.example.editor.PdfEditorExportEngine
import com.example.editor.PdfPageTextDetector
import com.example.editor.TextBoxObject
import com.example.viewer.PdfPageDimensions
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PdfEditorTextEditTest {

    private fun createSampleTextPdf(context: Context, name: String): File {
        PDFBoxResourceLoader.init(context)
        val file = File(context.cacheDir, name)
        PDDocument().use { doc ->
            val page = PDPage(PDRectangle.A4)
            doc.addPage(page)
            PDPageContentStream(doc, page).use { cs ->
                // Line 1 near top-left: bold 18pt Helvetica
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA_BOLD, 18f)
                cs.newLineAtOffset(72f, 740f)
                cs.showText("Smart Doc Invoice 2026")
                cs.endText()

                // Line 2 lower down: regular 12pt Courier
                cs.beginText()
                cs.setFont(PDType1Font.COURIER, 12f)
                cs.newLineAtOffset(72f, 640f)
                cs.showText("Total Amount: Rs 1250")
                cs.endText()
            }
            doc.save(file)
        }
        return file
    }

    @Test
    fun pdfPageTextDetector_detectsPdfTextLayer_fontStyle_andSampledColors() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val pdfFile = createSampleTextPdf(context, "edit_detect_layer.pdf")
            val detector = PdfPageTextDetector(
                appContext = context,
                ocrLineRecognizer = PageOcrLineRecognizer { _, _, _ -> emptyList() },
            )

            // Synthetic rendered page bitmap with warm cream paper background and royal-blue ink at the tapped line
            val creamBg = Color.rgb(248, 240, 218)
            val blueInk = Color.rgb(24, 66, 180)
            val bmpW = 600
            val bmpH = 840
            val pixels = IntArray(bmpW * bmpH) { creamBg }
            // Paint ink strokes inside the 18pt text box (baseline at y=102px on 840px page)
            // leaving surrounding paper margin as warm cream
            for (y in 90..102 step 3) {
                val rowOffset = y * bmpW
                for (x in 78..260) {
                    pixels[rowOffset + x] = blueInk
                    if (y + 1 < bmpH) pixels[(y + 1) * bmpW + x] = blueInk
                }
            }
            val pageBmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, bmpW, 0, 0, bmpW, bmpH)
            }

            val dims = PdfPageDimensions(widthPt = 595f, heightPt = 842f)
            // Tap directly on Line 1 ("Smart Doc Invoice 2026") at x ~ 0.25, y ~ (842 - 740)/842 = 0.121
            val hit = detector.detectTextAt(
                pdfFile = pdfFile,
                sessionRevision = 0,
                pageIndex = 0,
                pageDimensions = dims,
                normX = 0.25f,
                normY = 0.115f,
                renderPage = { _, _ -> pageBmp },
            )

            assertNotNull("Should detect existing text line under tap", hit)
            assertEquals("Smart Doc Invoice 2026", hit!!.text)
            assertEquals(DetectedTextSource.PDF_TEXT_LAYER, hit.source)
            assertEquals(EditorFontFamily.SANS, hit.fontFamily)
            assertTrue("Should detect bold font", hit.isBold)
            assertTrue("Font size should match ~18pt (was ${hit.fontSizePt})", abs(hit.fontSizePt - 18f) <= 2f)

            // Verify sampled background matches warm cream page colour closely
            assertTrue(
                "Sampled background should match warm cream (got #${Integer.toHexString(hit.backgroundColorArgb)})",
                abs(Color.red(hit.backgroundColorArgb) - Color.red(creamBg)) <= 16 &&
                    abs(Color.green(hit.backgroundColorArgb) - Color.green(creamBg)) <= 16 &&
                    abs(Color.blue(hit.backgroundColorArgb) - Color.blue(creamBg)) <= 16,
            )
            // Verify sampled ink colour matches blue ink closely
            assertTrue(
                "Sampled ink should match blue text (got #${Integer.toHexString(hit.textColorArgb)})",
                abs(Color.red(hit.textColorArgb) - Color.red(blueInk)) <= 20 &&
                    abs(Color.green(hit.textColorArgb) - Color.green(blueInk)) <= 20 &&
                    abs(Color.blue(hit.textColorArgb) - Color.blue(blueInk)) <= 20,
            )

            // Tap on blank space far from any text -> must return null so UI offers Add Text
            val emptyTap = detector.detectTextAt(
                pdfFile = pdfFile,
                sessionRevision = 0,
                pageIndex = 0,
                pageDimensions = dims,
                normX = 0.70f,
                normY = 0.78f,
                renderPage = { _, _ -> pageBmp },
            )
            assertNull("Tapping blank area must return null", emptyTap)

            pageBmp.recycle()
            pdfFile.delete()
        }
    }

    @Test
    fun pdfPageTextDetector_fallsBackToOcrForScannedHindiText() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            PDFBoxResourceLoader.init(context)
            // Create a PDF with NO text layer (simulating a scanned page)
            val scannedPdf = File(context.cacheDir, "scanned_hindi_page.pdf")
            PDDocument().use { doc ->
                doc.addPage(PDPage(PDRectangle.A4))
                doc.save(scannedPdf)
            }

            val fakeOcrRecognizer = PageOcrLineRecognizer { _, _, _ ->
                listOf(
                    DetectedPageTextLine(
                        left = 0.12f,
                        top = 0.28f,
                        right = 0.62f,
                        bottom = 0.34f,
                        text = "नमस्ते भारत 2026",
                        fontSizePt = 16f,
                        source = DetectedTextSource.ON_DEVICE_OCR,
                    ),
                )
            }
            val detector = PdfPageTextDetector(context, fakeOcrRecognizer)

            val pageBmp = Bitmap.createBitmap(500, 700, Bitmap.Config.ARGB_8888).apply {
                Canvas(this).drawColor(Color.WHITE)
            }
            val dims = PdfPageDimensions(widthPt = 595f, heightPt = 842f)

            val hit = detector.detectTextAt(
                pdfFile = scannedPdf,
                sessionRevision = 0,
                pageIndex = 0,
                pageDimensions = dims,
                normX = 0.30f,
                normY = 0.31f,
                renderPage = { _, _ -> pageBmp },
            )

            assertNotNull("Scanned Hindi text should be detected via OCR fallback", hit)
            assertEquals("नमस्ते भारत 2026", hit!!.text)
            assertEquals(DetectedTextSource.ON_DEVICE_OCR, hit.source)
            assertEquals(16f, hit.fontSizePt, 0.5f)

            pageBmp.recycle()
            scannedPdf.delete()
        }
    }

    @Test
    fun pdfEditorExportEngine_exportsCoverAndReplaceHindiAndEnglishOverlay() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val sourcePdf = createSampleTextPdf(context, "export_overlay_src.pdf")
            val draftStore = PdfEditorDraftStore(context)
            val exportEngine = PdfEditorExportEngine(context, draftStore)

            val session = EditorDocumentSession(
                draftId = "test_overlay_draft",
                sourceKey = "test:overlay",
                sourceDisplayName = "export_overlay_src.pdf",
                workingPdfFile = sourcePdf,
                fileSizeBytes = sourcePdf.length(),
                pageCount = 1,
                pageDimensions = listOf(PdfPageDimensions(595f, 842f)),
            )

            val hindiOverlay = TextBoxObject(
                pageIndex = 0,
                x = 0.11f,
                y = 0.10f,
                width = 0.45f,
                height = 0.045f,
                text = "स्मार्ट डॉक बिल 2026",
                fontFamily = EditorFontFamily.SANS,
                fontSizePt = 18f,
                textColorArgb = Color.rgb(24, 66, 180),
                backgroundColorArgb = Color.rgb(248, 240, 218),
                isBold = true,
                isOverlayCover = true,
            )

            val outcome = exportEngine.exportEditedPdf(
                session = session,
                objects = listOf(hindiOverlay),
                outputBaseName = "test_overlay_hindi_out",
                watermark = EditorWatermarkState(),
                exportOptions = EditorExportOptions(),
                saveToDocuments = false,
                onProgress = { _, _ -> },
            )

            assertTrue("Overlay export with Hindi text should succeed", outcome is EditorExportOutcome.Success)
            val savedFile = (outcome as EditorExportOutcome.Success).savedFile
            assertTrue("Exported PDF must exist and be non-empty", savedFile.exists() && savedFile.length() > 100L)

            // Verify exported PDF loads cleanly with PDFBox (original text stays underneath honestly)
            PDDocument.load(savedFile).use { doc ->
                assertEquals(1, doc.numberOfPages)
            }

            savedFile.delete()
            sourcePdf.delete()
        }
    }
}
