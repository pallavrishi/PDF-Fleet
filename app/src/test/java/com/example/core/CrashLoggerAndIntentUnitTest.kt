package com.example.core

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class CrashLoggerAndIntentUnitTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        LocalCrashLogger.clearAllCrashLogs(context)
        LocalCrashLogger.setCurrentRoute(null)
    }

    @Test
    fun crashLogger_recordsMetadataRouteStackTrace_andKeepsLastFive() {
        LocalCrashLogger.setCurrentRoute("pdf_viewer")

        for (i in 1..7) {
            LocalCrashLogger.recordCrash(
                context = context,
                thread = Thread.currentThread(),
                throwable = IllegalStateException("Crash #$i"),
                timestampMs = 1_700_000_000_000L + (i * 1_000L),
            )
        }

        val logs = LocalCrashLogger.loadCrashLogs(context)
        assertEquals(LocalCrashLogger.MAX_CRASH_LOGS, logs.size)
        assertEquals(5, LocalCrashLogger.getCrashLogCount(context))

        val newest = logs.first()
        assertTrue(newest.fullText.contains("Date & Time:"))
        assertTrue(newest.fullText.contains("App Version:"))
        assertTrue(newest.fullText.contains("Device Model:"))
        assertTrue(newest.fullText.contains("Android Version:"))
        assertTrue(newest.fullText.contains("Screen / Route: pdf_viewer"))
        assertTrue(newest.fullText.contains("IllegalStateException: Crash #7"))

        // Pending crash dialog should trigger until dismissed, while log stays viewable
        val pending = LocalCrashLogger.getPendingCrashLog(context)
        assertNotNull(pending)
        assertTrue(pending!!.fullText.contains("Crash #7"))

        LocalCrashLogger.markPendingCrashDismissed(context)
        assertNull(LocalCrashLogger.getPendingCrashLog(context))
        assertEquals(5, LocalCrashLogger.getCrashLogCount(context))

        val cleared = LocalCrashLogger.clearAllCrashLogs(context)
        assertEquals(5, cleared)
        assertEquals(0, LocalCrashLogger.getCrashLogCount(context))
    }

    @Test
    fun externalIntentHandler_resolvesPdfViewAndSendIntents() = runTest {
        val pdfFile = File(context.cacheDir, "sample_test.pdf").apply {
            writeText("%PDF-1.4\n%test\n", Charsets.ISO_8859_1)
        }
        val pdfUri = Uri.fromFile(pdfFile)

        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(pdfUri, "application/pdf")
        }
        val viewRes = ExternalIntentHandler.resolveIntent(context, viewIntent)
        assertTrue(viewRes is IncomingIntentResolution.OpenPdf)
        assertEquals(pdfUri, (viewRes as IncomingIntentResolution.OpenPdf).uri)

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, pdfUri)
        }
        val sendRes = ExternalIntentHandler.resolveIntent(context, sendIntent)
        assertTrue(sendRes is IncomingIntentResolution.OpenPdf)

        val historyIntent = Intent(viewIntent).apply {
            addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)
        }
        val historyRes = ExternalIntentHandler.resolveIntent(context, historyIntent)
        assertEquals(IncomingIntentResolution.Ignored, historyRes)
    }

    @Test
    fun externalIntentHandler_stagesSharedImagesAndDetectsErrors() = runTest {
        val imgFile = File(context.cacheDir, "sample_image.png")
        val bmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        FileOutputStream(imgFile).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bmp.recycle()

        val sendImage = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, Uri.fromFile(imgFile))
        }
        val imageRes = ExternalIntentHandler.resolveIntent(context, sendImage)
        assertTrue(imageRes is IncomingIntentResolution.ChooseImageAction)
        assertEquals(1, (imageRes as IncomingIntentResolution.ChooseImageAction).stagedImageUris.size)

        // Unsupported file type
        val txtFile = File(context.cacheDir, "notes.txt").apply {
            writeText("Hello plain text")
        }
        val unsupportedIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, Uri.fromFile(txtFile))
        }
        val unsupportedRes = ExternalIntentHandler.resolveIntent(context, unsupportedIntent)
        assertEquals(
            IncomingIntentResolution.Error(IncomingIntentError.UNSUPPORTED_TYPE),
            unsupportedRes,
        )

        // Missing / unreadable URI
        val missingFile = File(context.cacheDir, "does_not_exist.png")
        val missingIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, Uri.fromFile(missingFile))
        }
        val missingRes = ExternalIntentHandler.resolveIntent(context, missingIntent)
        assertEquals(
            IncomingIntentResolution.Error(IncomingIntentError.UNREADABLE_FILE),
            missingRes,
        )
    }
}
