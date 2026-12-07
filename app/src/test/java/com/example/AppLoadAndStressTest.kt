package com.example

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.core.DocumentOrganizationStore
import com.example.core.LocalCrashLogger
import com.example.core.SafeFileShareHelper
import com.example.core.UserPreferencesRepository
import com.example.manage.ManageMultiOperationResult
import com.example.manage.ManageOperationResult
import com.example.manage.ManagePdfInspectionResult
import com.example.manage.PdfManageEngine
import com.example.ocr.OcrViewModel
import com.example.stage6.AiChatHistoryStore
import com.example.stage6.AiChatMessage
import com.example.stage6.AiDocumentContext
import com.example.stage6.AiDocumentLoadOutcome
import com.example.stage6.AiFreeTierGuard
import com.example.stage6.AiInclusionNotice
import com.example.stage6.AiLocalCacheStore
import com.example.stage6.AiOutputLanguage
import com.example.stage6.AiPdfPage
import com.example.stage6.AiPdfTextExtractor
import com.example.stage6.AiQuotaCheckResult
import com.example.stage6.AiSummaryType
import com.example.stage6.AiTextSource
import com.example.stage6.GeminiAiService
import com.example.stage6.Stage6AiViewModel
import com.example.stage6.configureAppCheck
import com.example.ui.SmartDocViewModel
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Comprehensive local load, concurrency, and heavy-document stress test suite.
 *
 * Tests real production engines (AI quota guard, local disk caches, chat history store,
 * 120-page PDF text extraction & chunking, heavy PDF merge/split, and concurrent
 * document organization) under multi-threaded load to catch race conditions,
 * file corruption, and OOM/crash risks.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AppLoadAndStressTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        PDFBoxResourceLoader.init(context)
        SafeFileShareHelper.getDocumentsDir(context).listFiles()?.forEach { it.delete() }
    }

    private fun createTestPdf(file: File, pageCount: Int, linesPerPage: Int = 6): File {
        file.parentFile?.mkdirs()
        PDDocument().use { doc ->
            for (pageNum in 1..pageCount) {
                val page = PDPage(PDRectangle.A4)
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 11f)
                    cs.newLineAtOffset(48f, 750f)
                    cs.setLeading(15f)
                    for (line in 1..linesPerPage) {
                        cs.showText("PDF Fleet Load Test - Page $pageNum Line $line - Invoice #INV-${pageNum * 100 + line} Amount 1250 INR")
                        cs.newLine()
                    }
                    cs.endText()
                }
            }
            doc.save(file)
        }
        return file
    }

    @Test
    fun stressTest_100ConcurrentAiQuotaAttempts_strictlyEnforcesCooldownAndDailyCap() {
        val prefs = context.getSharedPreferences("load_test_quota_${System.nanoTime()}", Context.MODE_PRIVATE)
        val fakeNow = AtomicLong(100_000L)
        val guard = AiFreeTierGuard(
            prefs = prefs,
            dailyLimit = 20,
            cooldownMs = 4_000L,
            nowProvider = { fakeNow.get() },
            dayKeyProvider = { "2026-12-07" },
        )

        // Phase 1: 100 threads hit simultaneously at the exact same timestamp (burst spam)
        val pool = Executors.newFixedThreadPool(16)
        val startGate = CountDownLatch(1)
        val allowedBurst = AtomicInteger(0)
        val blockedCooldown = AtomicInteger(0)

        try {
            val burstTasks = (1..100).map {
                Callable {
                    startGate.await()
                    when (guard.tryAcquireRequestSlot(enforceCooldown = true)) {
                        AiQuotaCheckResult.Allowed -> allowedBurst.incrementAndGet()
                        is AiQuotaCheckResult.CooldownActive -> blockedCooldown.incrementAndGet()
                        is AiQuotaCheckResult.DailyLimitReached -> Unit
                    }
                }
            }
            val futures = burstTasks.map { pool.submit(it) }
            startGate.countDown()
            futures.forEach { it.get() }

            // Exactly 1 burst call should win the cooldown slot; the other 99 must be blocked
            assertEquals("Only 1 request should pass a simultaneous burst", 1, allowedBurst.get())
            assertEquals("Remaining 99 simultaneous taps must hit cooldown", 99, blockedCooldown.get())
            guard.recordSuccessfulRequest()

            // Phase 2: Simulate 50 spaced requests trying to exceed the 20/day limit concurrently
            val totalSucceeded = AtomicInteger(1)
            val totalDailyBlocked = AtomicInteger(0)
            for (wave in 1..25) {
                fakeNow.addAndGet(5_000L)
                val waveGate = CountDownLatch(1)
                val waveFutures = (1..2).map {
                    pool.submit {
                        waveGate.await()
                        when (guard.tryAcquireRequestSlot(enforceCooldown = false)) {
                            AiQuotaCheckResult.Allowed -> {
                                guard.recordSuccessfulRequest()
                                totalSucceeded.incrementAndGet()
                            }
                            is AiQuotaCheckResult.DailyLimitReached -> totalDailyBlocked.incrementAndGet()
                            is AiQuotaCheckResult.CooldownActive -> Unit
                        }
                    }
                }
                waveGate.countDown()
                waveFutures.forEach { it.get() }
            }

            assertEquals("Daily usage must cap strictly at 20", 20, guard.status.value.usedToday)
            assertEquals(0, guard.status.value.remainingToday)
            assertTrue("Requests beyond 20/day must be rejected", totalDailyBlocked.get() > 0)
        } finally {
            pool.shutdownNow()
        }
    }

    @Test
    fun stressTest_50ConcurrentLocalCacheAndChatHistoryReadsWrites_noCorruption() {
        runBlocking {
        val cache = AiLocalCacheStore(
            appContext = context,
            maxSummaryEntries = 20,
            maxTranslationEntries = 30,
        )
        val chatStore = AiChatHistoryStore(context)
        cache.clearAll()
        chatStore.clearAllHistories()

        val sharedDoc = AiDocumentContext(
            docKey = "shared_stress_doc",
            workingFile = File(context.cacheDir, "shared.pdf"),
            displayName = "shared.pdf",
            sizeBytes = 4096L,
            totalPages = 3,
            pages = listOf(AiPdfPage(1, "Shared contract content for stress test")),
            textSource = AiTextSource.PDF_TEXT_LAYER,
            totalChars = 42,
        )
        val sharedKey = cache.buildSummaryCacheKey(sharedDoc, AiSummaryType.SHORT, AiOutputLanguage.ENGLISH)

        val jobs = (1..50).map { idx ->
            async(Dispatchers.IO) {
                // Half write to the exact same key (maximum contention), half write unique keys
                val key = if (idx % 2 == 0) sharedKey else "unique_key_$idx"
                val text = "Summary payload #$idx with [Page 1] details."
                assertTrue(
                    cache.saveSummary(
                        cacheKey = key,
                        documentName = "doc_$idx.pdf",
                        summaryType = AiSummaryType.SHORT,
                        outputLanguage = AiOutputLanguage.ENGLISH,
                        summaryText = text,
                        inclusionNotice = AiInclusionNotice(1, 3, 1),
                    ),
                )
                val readBack = cache.loadSummary(key)
                if (readBack != null) {
                    assertTrue(readBack.summaryText.startsWith("Summary payload #"))
                }

                val source = if (idx % 3 == 0) "Shared OCR line" else "OCR line #$idx"
                assertTrue(cache.saveTranslation(source, AiOutputLanguage.HINDI, "अनुवाद #$idx"))
                val translatedBack = cache.loadTranslation(source, AiOutputLanguage.HINDI)
                if (translatedBack != null) {
                    assertTrue(translatedBack.startsWith("अनुवाद #"))
                }

                // Concurrent chat history saves on overlapping doc keys
                val docKey = "chat_doc_${idx % 5}"
                val msgs = listOf(
                    AiChatMessage(id = "u_$idx", isUser = true, text = "Question $idx"),
                    AiChatMessage(id = "a_$idx", isUser = false, text = "Answer $idx", pageReferences = listOf(1)),
                )
                assertTrue(chatStore.saveMessages(docKey, "Doc $idx", msgs))
                val loadedMsgs = chatStore.loadMessages(docKey)
                assertTrue("Chat history must remain valid JSON under contention", loadedMsgs.isNotEmpty())
            }
        }
        jobs.awaitAll()

        // Verify LRU pruning kept file counts strictly bounded and every remaining file is valid JSON
        val summaryDir = File(context.filesDir, "ai_summary_cache")
        val remainingSummaryFiles = summaryDir.listFiles()?.filter { it.name.endsWith(".json") }.orEmpty()
        assertTrue("Summary cache should stay pruned <= 20, was ${remainingSummaryFiles.size}", remainingSummaryFiles.size in 1..20)
        remainingSummaryFiles.forEach { file ->
            val json = org.json.JSONObject(file.readText(Charsets.UTF_8))
            assertTrue(json.optString("summaryText").startsWith("Summary payload #"))
        }

        val translationDir = File(context.filesDir, "ai_translation_cache")
        val remainingTranslationFiles = translationDir.listFiles()?.filter { it.name.endsWith(".json") }.orEmpty()
        assertTrue("Translation cache should stay pruned <= 30, was ${remainingTranslationFiles.size}", remainingTranslationFiles.size in 1..30)
        remainingTranslationFiles.forEach { file ->
            val json = org.json.JSONObject(file.readText(Charsets.UTF_8))
            assertTrue(json.optString("translatedText").startsWith("अनुवाद #"))
        }

        cache.clearAll()
        chatStore.clearAllHistories()
        }
    }

    @Test
    fun stressTest_120PageLargePdfAiExtractionAndChunking_boundedAndFast() {
        runBlocking {
        val largePdf = createTestPdf(
            file = File(context.cacheDir, "stress_120_pages.pdf"),
            pageCount = 120,
            linesPerPage = 10,
        )
        val extractor = AiPdfTextExtractor(context)
        try {
            val startMs = System.currentTimeMillis()
            val outcome = extractor.loadFromLocalFile(largePdf, "Large_120_Pages.pdf")
            val elapsedMs = System.currentTimeMillis() - startMs

            assertTrue("120-page PDF extraction must succeed", outcome is AiDocumentLoadOutcome.Ready)
            val doc = (outcome as AiDocumentLoadOutcome.Ready).document
            assertEquals(120, doc.totalPages)
            assertTrue(doc.hasUsableText)
            assertTrue("Extraction should finish cleanly without hanging ($elapsedMs ms)", elapsedMs < 30_000L)

            val summaryPrepared = extractor.prepareSummaryChunks(doc)
            assertTrue(summaryPrepared.chunks.isNotEmpty())
            assertTrue(
                "Summary chunks must stay capped at <= ${AiPdfTextExtractor.SUMMARY_MAX_CHUNKS}",
                summaryPrepared.chunks.size <= AiPdfTextExtractor.SUMMARY_MAX_CHUNKS,
            )

            val chatPrepared = extractor.prepareChatContext(doc, "What is Invoice INV-10005?")
            assertTrue(chatPrepared.documentText.isNotBlank())
            assertTrue(
                "Chat context must stay within free-tier char budget",
                chatPrepared.documentText.length <= AiPdfTextExtractor.MAX_CHAT_CONTEXT_CHARS + 500,
            )
        } finally {
            extractor.close()
            largePdf.delete()
        }
        }
    }

    @Test
    fun stressTest_heavyPdfMerge20FilesAndSplit60Pages_validOutputsNoCrash() {
        runBlocking {
        val engine = PdfManageEngine(context)
        engine.clearWorkDirBlocking()

        val inputDir = File(context.cacheDir, "stress_merge_inputs").apply {
            deleteRecursively()
            mkdirs()
        }
        try {
            val sources = (1..20).map { i ->
                val f = createTestPdf(File(inputDir, "part_$i.pdf"), pageCount = 3, linesPerPage = 3)
                val inspected = engine.inspectLocalFile(f)
                assertTrue(inspected is ManagePdfInspectionResult.Success)
                (inspected as ManagePdfInspectionResult.Success).source
            }

            val mergeResult = engine.mergePdfs(sources, "Stress_Merged_60Pages") { _, _ -> }
            assertTrue("Merging 20 PDFs (60 pages) must succeed", mergeResult is ManageOperationResult.Success)
            val mergedFile = (mergeResult as ManageOperationResult.Success).savedFile
            assertTrue(mergedFile.exists() && mergedFile.length() > 0L)

            PDDocument.load(mergedFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                assertEquals(60, doc.numberOfPages)
            }

            val ranges = listOf(1..10, 11..20, 21..30, 31..40, 41..50, 51..60)
            val splitResult = engine.splitPdfByRanges(mergedFile, ranges, "Stress_Split") { _, _ -> }
            assertTrue("Splitting 60-page PDF into 6 files must succeed", splitResult is ManageMultiOperationResult.Success)
            val splitFiles = (splitResult as ManageMultiOperationResult.Success).savedFiles
            assertEquals(6, splitFiles.size)
            splitFiles.forEach { splitFile ->
                PDDocument.load(splitFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                    assertEquals(10, doc.numberOfPages)
                }
            }
        } finally {
            inputDir.deleteRecursively()
            engine.clearWorkDirBlocking()
        }
        }
    }

    @Test
    fun stressTest_50ConcurrentDocumentOrganizationOps_threadSafeAndConsistent() {
        runBlocking {
        val store = DocumentOrganizationStore(context)
        val jobs = (1..50).map { i ->
            async(Dispatchers.IO) {
                val folderRes = store.createFolder("StressFolder_${i % 10}")
                val folderId = folderRes.getOrNull()?.id
                val fileName = "stress_doc_$i.pdf"
                if (folderId != null) {
                    store.moveFileToFolder(fileName, folderId)
                }
                store.addTagToFile(fileName, "tag_${i % 6}")
                store.saveReadingPosition(
                    docKey = store.documentReadingKeyForName(fileName),
                    pageIndex = i % 15,
                    totalPages = 20,
                )
                val state = store.loadState()
                assertTrue(state.folders.isNotEmpty())
            }
        }
        jobs.awaitAll()

        val finalState = store.loadState()
        assertEquals("All 10 distinct folders must be intact", 10, finalState.folders.size)
        assertTrue("All 50 file tags must persist without corruption", finalState.fileTagsMap.size >= 50)
        assertTrue("Reading positions must persist cleanly", finalState.readingPositions.size >= 50)
        }
    }

    @Test
    fun stressTest_40ParallelMixedWorkloadsAndDuplicateDetection_zeroErrors() {
        runBlocking {
            val dupDir = File(context.cacheDir, "stress_dups").apply {
                deleteRecursively()
                mkdirs()
            }
            try {
                // 30 files: 10 unique content groups x 3 duplicates each
                val files = (1..30).map { i ->
                    val group = (i - 1) % 10
                    File(dupDir, "file_$i.pdf").apply {
                        writeBytes("PDF_FLEET_DUPLICATE_GROUP_$group".repeat(512).toByteArray())
                    }
                }
                val orgStore = DocumentOrganizationStore(context)

                val tasks = (1..40).map { i ->
                    async(Dispatchers.Default) {
                        val ranges = PdfManageEngine.parsePageRanges("1-5, 10, 15-20", totalPages = 30)
                        assertEquals(3, ranges?.size)

                        val refs = GeminiAiService.extractPageReferences(
                            "See [Page 2], Pages 4-6, and [पेज 12] for invoice totals #$i.",
                            maxPage = 50,
                        )
                        assertEquals(listOf(2, 4, 6, 12), refs)

                        if (i % 5 == 0) {
                            val groups = orgStore.detectDuplicateGroups(files)
                            assertEquals("Should consistently find all 10 duplicate groups", 10, groups.size)
                        }
                    }
                }
                tasks.awaitAll()
            } finally {
                dupDir.deleteRecursively()
            }
        }
    }

    @Test
    fun stressTest_100SimultaneousAppStartupSessions_zeroCrashes() {
        LocalCrashLogger.clearAllCrashLogs(context)
        val pool = Executors.newFixedThreadPool(20)
        val startGate = CountDownLatch(1)
        val succeededSessions = AtomicInteger(0)
        val failedSessions = AtomicInteger(0)
        val firstFailure = java.util.concurrent.atomic.AtomicReference<Throwable?>(null)

        try {
            val tasks = (1..100).map { userIndex ->
                Callable {
                    startGate.await()
                    try {
                        // Full cold-start stack per simulated user opening the app simultaneously
                        LocalCrashLogger.install(context)
                        configureAppCheck(context, Intent(Intent.ACTION_MAIN))

                        val prefsRepo = UserPreferencesRepository(context)
                        val prefs = runBlocking { prefsRepo.userPreferencesFlow.first() }
                        assertNotNull(prefs)

                        val orgState = DocumentOrganizationStore(context).loadStateBlocking()
                        assertNotNull(orgState)

                        val quota = AiFreeTierGuard.getInstance(context).refreshStatus()
                        assertTrue(quota.dailyLimit > 0)

                        val mainVm = SmartDocViewModel(context, prefsRepo)
                        assertNotNull(mainVm.uiState.value)

                        val aiVm = Stage6AiViewModel(context, prefsRepo)
                        if (userIndex % 2 == 0) {
                            aiVm.openChatScreen()
                        } else {
                            aiVm.openSummaryScreen()
                        }

                        val ocrVm = OcrViewModel(context)
                        assertNotNull(ocrVm.uiState.value)

                        succeededSessions.incrementAndGet()
                    } catch (t: Throwable) {
                        firstFailure.compareAndSet(null, t)
                        failedSessions.incrementAndGet()
                    }
                }
            }
            val futures = tasks.map { pool.submit(it) }
            startGate.countDown()
            futures.forEach { it.get() }

            assertEquals(
                "Expected 0 crashes across 100 simultaneous app opens, got: ${firstFailure.get()}",
                0,
                failedSessions.get(),
            )
            assertEquals(100, succeededSessions.get())
            assertTrue(
                "Crash logger should remain empty",
                LocalCrashLogger.loadCrashLogs(context).isEmpty(),
            )
        } finally {
            pool.shutdownNow()
        }
    }

    @Test
    fun stressTest_repeatedMainActivityColdLaunches_zeroUncaughtExceptions() {
        LocalCrashLogger.clearAllCrashLogs(context)
        repeat(10) { cycle ->
            val controller = Robolectric.buildActivity(MainActivity::class.java)
            val activity = controller.create().start().resume().get()
            assertNotNull("MainActivity must mount cleanly on launch cycle #$cycle", activity)
            controller.pause().stop().destroy()
        }
        assertTrue(
            "No crash logs should be recorded across 10 full MainActivity launches",
            LocalCrashLogger.loadCrashLogs(context).isEmpty(),
        )
    }
}
