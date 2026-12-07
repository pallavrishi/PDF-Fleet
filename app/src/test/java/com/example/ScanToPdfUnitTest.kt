package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.scanner.DocumentEdgeDetector
import com.example.scanner.EdgeDetectionOutput
import com.example.scanner.ScanFilter
import com.example.scanner.ScanPoint
import com.example.scanner.ScanPrepareResult
import com.example.scanner.ScanBuildPdfResult
import com.example.scanner.ScanExportJpegResult
import com.example.scanner.ScanProcessingEngine
import com.example.scanner.ScanQuad
import com.example.scanner.ScanStabilityTracker
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowStatFs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ScanToPdfUnitTest {

    @Test
    fun scanQuad_rotatesClockwiseAndCounterClockwise_inversely() {
        val quad = ScanQuad(
            topLeft = ScanPoint(0.15f, 0.20f),
            topRight = ScanPoint(0.85f, 0.25f),
            bottomRight = ScanPoint(0.80f, 0.90f),
            bottomLeft = ScanPoint(0.10f, 0.85f),
        )
        val roundTrip = quad.rotatedClockwise90().rotatedCounterClockwise90()
        assertEquals(quad.topLeft.x, roundTrip.topLeft.x, 0.001f)
        assertEquals(quad.topLeft.y, roundTrip.topLeft.y, 0.001f)
        assertEquals(quad.bottomRight.x, roundTrip.bottomRight.x, 0.001f)
        assertEquals(quad.bottomRight.y, roundTrip.bottomRight.y, 0.001f)
    }

    @Test
    fun documentEdgeDetector_detectsHighContrastSheet_andRejectsBlankFrame() {
        val w = 160
        val h = 160
        val sheetGray = IntArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            if (x in 28..132 && y in 24..136) 240 else 25
        }
        val detected = DocumentEdgeDetector.detectDocumentQuadFromLuma(
            yPlane = ByteArray(w * h) { i -> sheetGray[i].toByte() },
            planeWidth = w,
            planeHeight = h,
            rowStride = w,
            pixelStride = 1,
            rotationDegrees = 0,
        )
        assertNotNull("Expected rectangular document quad to be detected", detected)
        val quad = detected!!.quad
        assertTrue(abs(quad.topLeft.x - 28f / w) < 0.08f)
        assertTrue(abs(quad.topLeft.y - 24f / h) < 0.08f)
        assertTrue(abs(quad.bottomRight.x - 132f / w) < 0.08f)
        assertTrue(abs(quad.bottomRight.y - 136f / h) < 0.08f)

        val blankLuma = ByteArray(w * h) { 120.toByte() }
        val blankResult = DocumentEdgeDetector.detectDocumentQuadFromLuma(
            yPlane = blankLuma,
            planeWidth = w,
            planeHeight = h,
            rowStride = w,
            pixelStride = 1,
            rotationDegrees = 0,
        )
        assertNull("Blank uniform frame should not trigger document detection", blankResult)
    }

    @Test
    fun stabilityTracker_requiresConsecutiveStableFrames() {
        val tracker = ScanStabilityTracker(requiredStableFrames = 3)
        val stableQuad = ScanQuad(
            topLeft = ScanPoint(0.15f, 0.15f),
            topRight = ScanPoint(0.85f, 0.15f),
            bottomRight = ScanPoint(0.85f, 0.85f),
            bottomLeft = ScanPoint(0.15f, 0.85f),
        )
        val det1 = tracker.update(EdgeDetectionOutput(stableQuad, 0.9f))
        assertFalse(det1.isReadyToCapture)
        val det2 = tracker.update(EdgeDetectionOutput(stableQuad, 0.9f))
        assertFalse(det2.isReadyToCapture)
        val det3 = tracker.update(EdgeDetectionOutput(stableQuad, 0.9f))
        assertTrue(det3.isReadyToCapture)

        // Two misses reset stability
        tracker.update(null)
        val afterMiss = tracker.update(null)
        assertFalse(afterMiss.isReadyToCapture)
        assertNull(afterMiss.quad)
    }

    @Test
    fun engine_appliesWarpFilters_andExportsPdfAndJpeg() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val engine = ScanProcessingEngine(context)
        val previewDir = File(context.cacheDir, "scan_preview").apply { mkdirs() }
        val docsDir = File(context.filesDir, "documents").apply { mkdirs() }
        listOf(
            context.cacheDir.absolutePath,
            engine.getScanSessionDir().absolutePath,
            previewDir.absolutePath,
            docsDir.absolutePath,
        ).forEach { dirPath ->
            ShadowStatFs.registerStats(dirPath, 65536, 65536, 65536)
        }

        val rawFile = File(engine.getScanSessionDir(), "test_scan_input.jpg")
        val srcBitmap = Bitmap.createBitmap(320, 440, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(srcBitmap)
        canvas.drawColor(Color.DKGRAY)
        val paperPaint = android.graphics.Paint().apply { color = Color.WHITE }
        canvas.drawRect(36f, 44f, 284f, 396f, paperPaint)
        val inkPaint = android.graphics.Paint().apply { color = Color.rgb(10, 10, 10) }
        canvas.drawRect(70f, 100f, 250f, 130f, inkPaint)

        FileOutputStream(rawFile).use { fos ->
            srcBitmap.compress(Bitmap.CompressFormat.JPEG, 95, fos)
        }
        srcBitmap.recycle()

        val prepare = engine.prepareCapturedFile(
            file = rawFile,
            pageNumber = 1,
            runAutoEdgeDetection = true,
            defaultFilter = ScanFilter.COLOUR,
        )
        assertTrue("Expected Success but got $prepare", prepare is ScanPrepareResult.Success)
        val page = (prepare as ScanPrepareResult.Success).item

        // Verify Grayscale and B&W filters render cleanly
        val bwPage = page.copy(filter = ScanFilter.BLACK_WHITE, version = 1)
        val bwBitmap = engine.renderProcessedBitmap(bwPage, 400)
        assertNotNull(bwBitmap)
        assertTrue(bwBitmap!!.width > 0 && bwBitmap.height > 0)
        bwBitmap.recycle()

        val grayPage = page.copy(filter = ScanFilter.GRAYSCALE, version = 2)
        val grayBitmap = engine.renderProcessedBitmap(grayPage, 400)
        assertNotNull(grayBitmap)
        grayBitmap!!.recycle()

        // Verify PDF build + My Documents save
        val pdfResult = engine.buildPdf(listOf(bwPage), bwPage.signature) { _, _ -> }
        assertTrue(pdfResult is ScanBuildPdfResult.Success)
        val artifact = (pdfResult as ScanBuildPdfResult.Success).artifact
        assertEquals(1, artifact.pageCount)
        assertTrue(artifact.file.exists() && artifact.fileSizeBytes > 0L)

        val savedPdf = engine.savePdfToMyDocuments(artifact, "UnitTest_Scan")
        assertNotNull(savedPdf)
        assertTrue(savedPdf!!.exists() && savedPdf.extension == "pdf")

        // Verify JPEG export to My Documents
        val jpegResult = engine.exportJpegsToMyDocuments(listOf(grayPage), "UnitTest_Scan_Img") { _, _ -> }
        assertTrue(jpegResult is ScanExportJpegResult.Success)
        val savedJpegs = (jpegResult as ScanExportJpegResult.Success).savedFiles
        assertEquals(1, savedJpegs.size)
        assertTrue(savedJpegs.first().exists() && savedJpegs.first().extension == "jpg")

        savedPdf.delete()
        savedJpegs.forEach { it.delete() }
        engine.clearAllSessionFilesBlocking()
    }
}
