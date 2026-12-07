package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import com.example.core.SafeFileShareHelper
import com.example.ocr.OcrBatchOutcome
import com.example.ocr.OcrDocumentStore
import com.example.ocr.OcrEngine
import com.example.ocr.OcrFailureReason
import com.example.ocr.OcrLanguage
import com.example.ocr.OcrModelUnavailableException
import com.example.ocr.OcrPageResult
import com.example.ocr.SavedOcrRecord
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class OcrUnitTest {

    @Test
    fun ocrDocumentStore_savesAndLoadsHindiEnglishSidecarAndTxt() {
        runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = OcrDocumentStore(context)

        val docsDir = SafeFileShareHelper.getDocumentsDir(context)
        val dummyPdf = File(docsDir, "test_receipt_ocr.pdf").apply {
            writeBytes(byteArrayOf(0x25, 0x50, 0x44, 0x46))
        }

        val record = SavedOcrRecord(
            documentKey = store.documentKeyForMyDocumentFile(dummyPdf),
            documentName = dummyPdf.name,
            linkedFileName = dummyPdf.name,
            language = OcrLanguage.AUTO_BOTH,
            pages = listOf(
                OcrPageResult(pageNumber = 1, text = "नमस्ते भारत\nSmart Doc Invoice #102"),
                OcrPageResult(pageNumber = 2, text = "कुल राशि: ₹1,250\nTotal Paid"),
            ),
            isEmbeddedInPdf = false,
        )

        assertTrue("Sidecar JSON should save", store.saveRecord(record))
        assertTrue("My Documents lookup should detect OCR", store.hasOcrForMyDocumentBlocking(dummyPdf))

        val loaded = store.loadRecordForMyDocument(dummyPdf)
        assertNotNull("Loaded record should not be null", loaded)
        assertEquals(2, loaded!!.pages.size)
        assertEquals("नमस्ते भारत\nSmart Doc Invoice #102", loaded.pages[0].text)
        assertEquals(OcrLanguage.AUTO_BOTH, loaded.language)
        assertFalse("OCR must honestly report isEmbeddedInPdf=false", loaded.isEmbeddedInPdf)

        val combined = store.formatCombinedText(loaded.pages, "Page")
        assertTrue(combined.contains("--- Page 1 ---"))
        assertTrue(combined.contains("नमस्ते भारत"))
        assertTrue(combined.contains("--- Page 2 ---"))

        val txtFile = store.saveAsTxtInMyDocuments("test_receipt_ocr.pdf", combined)
        assertNotNull("TXT file should be exported in My Documents", txtFile)
        assertTrue(txtFile!!.name.endsWith(".txt"))
        val readBack = txtFile.readText(Charsets.UTF_8)
        assertEquals(combined, readBack)

        dummyPdf.delete()
        txtFile.delete()
        }
    }

    @Test
    fun ocrEngine_detectsSharpVsBlurryBitmap() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = OcrEngine(context) { _, _ -> "" }

        // Crisp high-contrast synthetic document bitmap (sharp black text-like stripes on white)
        val sharpBmp = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
        val sharpCanvas = Canvas(sharpBmp)
        sharpCanvas.drawColor(Color.WHITE)
        val sharpPaint = Paint().apply {
            color = Color.BLACK
            strokeWidth = 3f
        }
        for (y in 20..180 step 14) {
            sharpCanvas.drawLine(16f, y.toFloat(), 184f, y.toFloat(), sharpPaint)
        }
        val sharpRes = engine.analyzeSharpness(sharpBmp)
        assertFalse("Sharp document should not trigger blurry warning (var=${sharpRes.sharpnessVariance})", sharpRes.isBlurry)
        sharpBmp.recycle()

        // Smooth low-frequency gradient (simulating out-of-focus blur with non-zero contrast)
        val blurryBmp = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(200 * 200)
        for (y in 0 until 200) {
            val luma = (80 + (y * 120) / 199).coerceIn(0, 255)
            val argb = Color.rgb(luma, luma, luma)
            for (x in 0 until 200) {
                pixels[y * 200 + x] = argb
            }
        }
        blurryBmp.setPixels(pixels, 0, 200, 0, 0, 200, 200)
        val blurRes = engine.analyzeSharpness(blurryBmp)
        assertTrue("Smooth out-of-focus gradient should trigger blurry warning (var=${blurRes.sharpnessVariance})", blurRes.isBlurry)
        blurryBmp.recycle()
    }

    @Test
    fun ocrEngine_handlesSuccessNoTextAndModelUnavailable() {
        runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val imgFile = File(context.cacheDir, "ocr_test_sharp.png")
        val bmp = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888).apply {
            val c = Canvas(this)
            c.drawColor(Color.WHITE)
            val p = Paint().apply { color = Color.BLACK; strokeWidth = 4f }
            for (y in 20..140 step 16) c.drawLine(12f, y.toFloat(), 148f, y.toFloat(), p)
        }
        FileOutputStream(imgFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()

        // 1. Success with Hindi + English text
        var progressCalled = false
        val okEngine = OcrEngine(context) { _, lang ->
            assertEquals(OcrLanguage.HINDI, lang)
            "हिंदी परीक्षण 2026"
        }
        val okOutcome = okEngine.runOcrOnImageFile(imgFile, OcrLanguage.HINDI) { cur, total ->
            if (cur == 1 && total == 1) progressCalled = true
        }
        assertTrue("Progress callback should run", progressCalled)
        assertTrue("Should succeed", okOutcome is OcrBatchOutcome.Success)
        assertEquals("हिंदी परीक्षण 2026", (okOutcome as OcrBatchOutcome.Success).pages.first().text)

        // 2. No text found on sharp image
        val emptyEngine = OcrEngine(context) { _, _ -> "   " }
        val emptyOutcome = emptyEngine.runOcrOnImageFile(imgFile, OcrLanguage.ENGLISH) { _, _ -> }
        assertTrue(emptyOutcome is OcrBatchOutcome.Failure)
        assertEquals(OcrFailureReason.NO_TEXT_FOUND, (emptyOutcome as OcrBatchOutcome.Failure).reason)

        // 3. Model unavailable exception maps cleanly
        val brokenEngine = OcrEngine(context) { _, _ -> throw OcrModelUnavailableException() }
        val brokenOutcome = brokenEngine.runOcrOnImageFile(imgFile, OcrLanguage.AUTO_BOTH) { _, _ -> }
        assertTrue(brokenOutcome is OcrBatchOutcome.Failure)
        assertEquals(OcrFailureReason.MODEL_UNAVAILABLE, (brokenOutcome as OcrBatchOutcome.Failure).reason)

        imgFile.delete()
        }
    }

    @Test
    fun ocrEngine_stagesGalleryUrisOnce_andSupportsRerunAfterSourceRemoved() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val sourceImg = File(context.cacheDir, "gallery_pick_once.png")
            val bmp = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888).apply {
                Canvas(this).drawColor(Color.WHITE)
            }
            FileOutputStream(sourceImg).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bmp.recycle()

            val uri = android.net.Uri.fromFile(sourceImg)
            val engine = OcrEngine(context) { decoded, lang ->
                assertEquals(Bitmap.Config.ARGB_8888, decoded.config)
                assertTrue(decoded.width >= 32 && decoded.height >= 32)
                if (lang == OcrLanguage.HINDI) "नमस्ते स्मार्ट डॉक" else "Hello Smart Doc"
            }

            // Stage once from gallery URI
            val stageResult = engine.stageGalleryUris(listOf(uri))
            assertTrue("Gallery URI should stage cleanly", stageResult is com.example.ocr.OcrStageResult.Success)
            val stagedFiles = (stageResult as com.example.ocr.OcrStageResult.Success).stagedFiles
            assertEquals(1, stagedFiles.size)

            // Simulate temporary Photo Picker URI becoming unavailable before rerun/language switch
            assertTrue(sourceImg.delete())

            val enOutcome = engine.runOcrOnImageFiles(stagedFiles, OcrLanguage.ENGLISH) { _, _ -> }
            assertTrue(enOutcome is OcrBatchOutcome.Success)
            assertEquals("Hello Smart Doc", (enOutcome as OcrBatchOutcome.Success).pages.first().text)

            val hiOutcome = engine.runOcrOnImageFiles(stagedFiles, OcrLanguage.HINDI) { _, _ -> }
            assertTrue(hiOutcome is OcrBatchOutcome.Success)
            assertEquals("नमस्ते स्मार्ट डॉक", (hiOutcome as OcrBatchOutcome.Success).pages.first().text)

            engine.cleanupStagedFiles(stagedFiles)
            assertFalse("Cleanup should delete staged cache file", stagedFiles.first().exists())
        }
    }

    @Test
    fun ocrEngine_normalizesTinyBitmapToMlKitMinimumSize() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val tinyFile = File(context.cacheDir, "tiny_16x12.png")
            val tinyBmp = Bitmap.createBitmap(16, 12, Bitmap.Config.ARGB_8888).apply {
                Canvas(this).drawColor(Color.WHITE)
            }
            FileOutputStream(tinyFile).use { tinyBmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            tinyBmp.recycle()

            var observedW = 0
            var observedH = 0
            val engine = OcrEngine(context) { bitmap, _ ->
                observedW = bitmap.width
                observedH = bitmap.height
                "Tiny OK"
            }
            val outcome = engine.runOcrOnImageFile(tinyFile, OcrLanguage.ENGLISH) { _, _ -> }
            assertTrue(outcome is OcrBatchOutcome.Success)
            assertTrue("Width must be padded to >= 32px for ML Kit (was $observedW)", observedW >= 32)
            assertTrue("Height must be padded to >= 32px for ML Kit (was $observedH)", observedH >= 32)
            tinyFile.delete()
        }
    }

    @Test
    fun ocrEngine_reportsSpecificFailureReasonsInsteadOfGenericError() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val engine = OcrEngine(context) { _, _ -> "Text" }

            // 1. Missing file -> FILE_NOT_FOUND
            val missing = File(context.cacheDir, "does_not_exist_ocr.png")
            val missingOut = engine.runOcrOnImageFile(missing, OcrLanguage.AUTO_BOTH) { _, _ -> }
            assertEquals(OcrFailureReason.FILE_NOT_FOUND, (missingOut as OcrBatchOutcome.Failure).reason)

            // 2. Plain text / non-image file -> UNSUPPORTED_FORMAT
            val notImage = File(context.cacheDir, "plain_text_not_image.bin").apply {
                writeText("This is plain text, not an image.")
            }
            val unsupportedOut = engine.runOcrOnImageFile(notImage, OcrLanguage.AUTO_BOTH) { _, _ -> }
            assertEquals(OcrFailureReason.UNSUPPORTED_FORMAT, (unsupportedOut as OcrBatchOutcome.Failure).reason)
            notImage.delete()

            // 3. Truncated PNG header -> CORRUPTED_FILE
            val brokenPng = File(context.cacheDir, "broken_header.png").apply {
                writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x01))
            }
            val corruptOut = engine.runOcrOnImageFile(brokenPng, OcrLanguage.AUTO_BOTH) { _, _ -> }
            assertEquals(OcrFailureReason.CORRUPTED_FILE, (corruptOut as OcrBatchOutcome.Failure).reason)
            brokenPng.delete()

            // 4. Non-PDF passed to PDF OCR -> UNSUPPORTED_FORMAT
            val fakePdf = File(context.cacheDir, "not_a_pdf.pdf").apply {
                writeText("hello world")
            }
            val pdfUnsupported = engine.runOcrOnPdfFile(fakePdf, OcrLanguage.AUTO_BOTH) { _, _ -> }
            assertEquals(OcrFailureReason.UNSUPPORTED_FORMAT, (pdfUnsupported as OcrBatchOutcome.Failure).reason)
            fakePdf.delete()

            // 5. Missing scanned page -> FILE_NOT_FOUND (not NO_TEXT_FOUND)
            val scanEngine = com.example.scanner.ScanProcessingEngine(context)
            val missingScanItem = com.example.scanner.ScannedPageItem(
                id = "scan-missing",
                rawFile = File(context.cacheDir, "missing_scan_page.jpg"),
                displayName = "Missing Scan",
                rawWidth = 180,
                rawHeight = 180,
                exifRotationDegrees = 0,
                exifFlipHorizontal = false,
            )
            val scanMissingOut = engine.runOcrOnScannedPages(
                pages = listOf(missingScanItem),
                scanEngine = scanEngine,
                language = OcrLanguage.AUTO_BOTH,
            ) { _, _ -> }
            assertEquals(OcrFailureReason.FILE_NOT_FOUND, (scanMissingOut as OcrBatchOutcome.Failure).reason)

            // 6. Valid scanned page -> Success
            val validScanFile = File(context.cacheDir, "valid_scan_page.jpg")
            val scanBmp = Bitmap.createBitmap(180, 180, Bitmap.Config.ARGB_8888).apply {
                val c = Canvas(this)
                c.drawColor(Color.WHITE)
                val p = Paint().apply { color = Color.BLACK; strokeWidth = 4f }
                for (y in 20..160 step 18) c.drawLine(14f, y.toFloat(), 166f, y.toFloat(), p)
            }
            FileOutputStream(validScanFile).use { scanBmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            scanBmp.recycle()

            val validScanItem = com.example.scanner.ScannedPageItem(
                id = "scan-valid",
                rawFile = validScanFile,
                displayName = "Valid Scan",
                rawWidth = 180,
                rawHeight = 180,
                exifRotationDegrees = 0,
                exifFlipHorizontal = false,
            )
            val scanOk = engine.runOcrOnScannedPages(
                pages = listOf(validScanItem),
                scanEngine = scanEngine,
                language = OcrLanguage.AUTO_BOTH,
            ) { _, _ -> }
            assertTrue("Scanned page OCR should succeed", scanOk is OcrBatchOutcome.Success)
            assertEquals("Text", (scanOk as OcrBatchOutcome.Success).pages.first().text)
            validScanFile.delete()
        }
    }

    @Test
    fun ocrEngine_reportsPermissionLostWhenContentProviderThrowsSecurityException() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val authority = "com.example.test.expiredpicker"
            val expiredProvider = object : android.content.ContentProvider() {
                override fun onCreate(): Boolean = true
                override fun query(
                    uri: android.net.Uri,
                    projection: Array<out String>?,
                    selection: String?,
                    selectionArgs: Array<out String>?,
                    sortOrder: String?,
                ): android.database.Cursor? = null

                override fun getType(uri: android.net.Uri): String {
                    throw SecurityException("Permission Denial: temporary photo picker grant expired")
                }

                override fun insert(uri: android.net.Uri, values: android.content.ContentValues?): android.net.Uri? = null
                override fun delete(uri: android.net.Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
                override fun update(
                    uri: android.net.Uri,
                    values: android.content.ContentValues?,
                    selection: String?,
                    selectionArgs: Array<out String>?,
                ): Int = 0
            }
            org.robolectric.shadows.ShadowContentResolver.registerProviderInternal(authority, expiredProvider)

            val engine = OcrEngine(context) { _, _ -> "Text" }
            val pickedUri = android.net.Uri.parse("content://$authority/media/42")
            val outcome = engine.runOcrOnGalleryUris(listOf(pickedUri), OcrLanguage.AUTO_BOTH) { _, _ -> }
            assertTrue(outcome is OcrBatchOutcome.Failure)
            assertEquals(OcrFailureReason.PERMISSION_LOST, (outcome as OcrBatchOutcome.Failure).reason)
        }
    }
}
