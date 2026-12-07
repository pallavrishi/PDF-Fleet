package com.example.stage6

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AiFreeTierGuardAndCacheTest {

    @Test
    fun `daily quota enforces limit and resets automatically on next day`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("test_quota_daily_${System.nanoTime()}", Context.MODE_PRIVATE)
        var fakeNow = 1_000_000L
        var fakeDay = "2026-12-07"

        val guard = AiFreeTierGuard(
            prefs = prefs,
            dailyLimit = 3,
            cooldownMs = 1_000L,
            nowProvider = { fakeNow },
            dayKeyProvider = { fakeDay },
        )

        assertEquals(3, guard.status.value.remainingToday)

        repeat(3) {
            assertEquals(AiQuotaCheckResult.Allowed, guard.checkCanProceed())
            guard.markRequestStarted()
            guard.recordSuccessfulRequest()
            fakeNow += 2_000L
        }

        assertEquals(0, guard.status.value.remainingToday)
        assertTrue(guard.status.value.isDailyLimitReached)
        assertEquals(
            AiQuotaCheckResult.DailyLimitReached(3),
            guard.checkCanProceed(),
        )

        // Roll over to next calendar day -> daily quota resets cleanly
        fakeDay = "2026-12-08"
        fakeNow += 86_400_000L
        assertEquals(AiQuotaCheckResult.Allowed, guard.checkCanProceed())
        assertEquals(3, guard.status.value.remainingToday)
    }

    @Test
    fun `cooldown blocks rapid repeat calls and allows after window expires`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("test_quota_cooldown_${System.nanoTime()}", Context.MODE_PRIVATE)
        var fakeNow = 50_000L

        val guard = AiFreeTierGuard(
            prefs = prefs,
            dailyLimit = 20,
            cooldownMs = 4_000L,
            nowProvider = { fakeNow },
            dayKeyProvider = { "2026-12-07" },
        )

        assertEquals(AiQuotaCheckResult.Allowed, guard.checkCanProceed(enforceCooldown = true))
        guard.markRequestStarted()

        // 1.5s later -> blocked with 3 seconds remaining
        fakeNow += 1_500L
        val blocked = guard.checkCanProceed(enforceCooldown = true)
        assertTrue(blocked is AiQuotaCheckResult.CooldownActive)
        assertEquals(3, (blocked as AiQuotaCheckResult.CooldownActive).remainingSeconds)

        // Multi-page batch bypasses inter-page cooldown while respecting daily quota
        assertEquals(AiQuotaCheckResult.Allowed, guard.checkCanProceed(enforceCooldown = false))

        // After full 4s window -> allowed again
        fakeNow += 2_500L
        assertEquals(AiQuotaCheckResult.Allowed, guard.checkCanProceed(enforceCooldown = true))
    }

    @Test
    fun `summary and translation cache round-trips and invalidates on text or type change`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var fakeNow = 10_000L
        val cache = AiLocalCacheStore(
            appContext = context,
            maxSummaryEntries = 2,
            maxTranslationEntries = 5,
            ttlMs = 60_000L,
            nowProvider = { fakeNow },
        )
        cache.clearAll()

        val docV1 = AiDocumentContext(
            docKey = "doc_invoice_1",
            workingFile = File(context.cacheDir, "invoice.pdf"),
            displayName = "invoice.pdf",
            sizeBytes = 2048L,
            totalPages = 2,
            pages = listOf(
                AiPdfPage(1, "Invoice total is 500 INR"),
                AiPdfPage(2, "Due date 15 Dec"),
            ),
            textSource = AiTextSource.PDF_TEXT_LAYER,
            totalChars = 40,
        )
        val docV2Edited = docV1.copy(
            pages = listOf(
                AiPdfPage(1, "Invoice total is 900 INR"),
                AiPdfPage(2, "Due date 15 Dec"),
            ),
        )

        val shortEnKey = cache.buildSummaryCacheKey(docV1, AiSummaryType.SHORT, AiOutputLanguage.ENGLISH)
        val detailedEnKey = cache.buildSummaryCacheKey(docV1, AiSummaryType.DETAILED, AiOutputLanguage.ENGLISH)
        val shortHiKey = cache.buildSummaryCacheKey(docV1, AiSummaryType.SHORT, AiOutputLanguage.HINDI)
        val editedKey = cache.buildSummaryCacheKey(docV2Edited, AiSummaryType.SHORT, AiOutputLanguage.ENGLISH)

        assertNotEquals(shortEnKey, detailedEnKey)
        assertNotEquals(shortEnKey, shortHiKey)
        assertNotEquals(shortEnKey, editedKey)

        val notice = AiInclusionNotice(includedPagesCount = 2, totalPages = 2, chunkCount = 1)
        assertTrue(
            cache.saveSummary(
                cacheKey = shortEnKey,
                documentName = docV1.displayName,
                summaryType = AiSummaryType.SHORT,
                outputLanguage = AiOutputLanguage.ENGLISH,
                summaryText = "Short summary: Total 500 INR due 15 Dec [Page 1].",
                inclusionNotice = notice,
            ),
        )

        val loaded = cache.loadSummary(shortEnKey)
        assertNotNull(loaded)
        assertEquals("Short summary: Total 500 INR due 15 Dec [Page 1].", loaded!!.summaryText)
        assertEquals(2, loaded.inclusionNotice?.includedPagesCount)

        // Translation cache round-trip
        assertTrue(
            cache.saveTranslation(
                sourceText = "Invoice total is 500 INR",
                targetLanguage = AiOutputLanguage.HINDI,
                translatedText = "इनवॉइस की कुल राशि 500 रुपये है",
            ),
        )
        assertEquals(
            "इनवॉइस की कुल राशि 500 रुपये है",
            cache.loadTranslation("Invoice total is 500 INR", AiOutputLanguage.HINDI),
        )
        assertNull(cache.loadTranslation("Invoice total is 500 INR", AiOutputLanguage.ENGLISH))

        // TTL expiry removes stale entries cleanly
        fakeNow += 120_000L
        assertNull(cache.loadSummary(shortEnKey))
        assertNull(cache.loadTranslation("Invoice total is 500 INR", AiOutputLanguage.HINDI))

        cache.clearAll()
    }

    @Test
    fun `firebase app initializes from google-services resources and app check configures cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val firebaseApp = ensureFirebaseAppInitialized(context)
        assertNotNull("Expected FirebaseApp to initialize from google-services resources", firebaseApp)
        assertTrue(
            "Expected google_app_id to match provisioned Firebase Android app",
            firebaseApp!!.options.applicationId.isNotBlank(),
        )
        assertTrue(
            "Expected project_id to be populated",
            !firebaseApp.options.projectId.isNullOrBlank(),
        )
        assertTrue(
            "Expected ensureFirebaseAndAppCheckReady to report ready",
            ensureFirebaseAndAppCheckReady(context),
        )
    }
}
