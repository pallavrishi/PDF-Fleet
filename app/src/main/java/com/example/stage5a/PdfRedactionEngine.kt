package com.example.stage5a

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.example.core.SafeFileShareHelper
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Local-first Secure Redaction Engine.
 *
 * True permanent redaction:
 * - For every page that has one or more redaction boxes, the engine renders the page to a high-res
 *   bitmap, overwrites the redacted pixels directly with opaque black, and writes ONLY the
 *   flattened image onto a brand-new PDPage in a fresh PDDocument.
 * - Original text streams, vector paths, annotations, and form fields on redacted pages are NEVER
 *   imported into the saved PDF.
 * - Non-redacted pages are imported intact so they remain sharp and searchable.
 * - Never overwrites the original file.
 */
class PdfRedactionEngine(private val appContext: Context) {

    companion object {
        private const val MIN_REQUIRED_FREE_BYTES = 10L * 1024L * 1024L
        private const val MAX_REDACT_BITMAP_DIM = 2200
        private const val REDACT_RENDER_SCALE = 2.4f
        private val pdfBoxInitialized = AtomicBoolean(false)
    }

    private val renderMutex = Mutex()

    private val workDir: File
        get() = File(appContext.cacheDir, "stage5a_redact").apply { mkdirs() }

    private fun ensurePdfBoxInitialized() {
        if (pdfBoxInitialized.compareAndSet(false, true)) {
            PDFBoxResourceLoader.init(appContext)
        }
    }

    fun hasEnoughStorage(estimatedBytes: Long = MIN_REQUIRED_FREE_BYTES): Boolean {
        val required = max(MIN_REQUIRED_FREE_BYTES, estimatedBytes)
        val docsSpace = SafeFileShareHelper.getDocumentsDir(appContext).usableSpace
        val cacheSpace = appContext.cacheDir.usableSpace
        return docsSpace >= required && cacheSpace >= MIN_REQUIRED_FREE_BYTES
    }

    suspend fun renderPageBitmap(
        pdfFile: File,
        pageIndex: Int,
        targetWidthPx: Int = 1080,
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (!pdfFile.exists() || pageIndex < 0) return@withContext null
        renderMutex.withLock {
            var pfd: ParcelFileDescriptor? = null
            var renderer: PdfRenderer? = null
            var page: PdfRenderer.Page? = null
            try {
                pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
                renderer = PdfRenderer(pfd)
                if (pageIndex >= renderer.pageCount) return@withLock null
                page = renderer.openPage(pageIndex)
                val safeWidth = targetWidthPx.coerceIn(240, 1600)
                val scale = safeWidth.toFloat() / max(1, page.width).toFloat()
                val outW = max(1, (page.width * scale).roundToInt())
                val outH = max(1, (page.height * scale).roundToInt()).coerceAtMost(2400)
                val finalW = if (outH == 2400 && page.height > 0) {
                    max(1, (2400f * page.width / page.height).roundToInt())
                } else {
                    outW
                }
                val bitmap = Bitmap.createBitmap(finalW, outH, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmap
            } catch (_: OutOfMemoryError) {
                null
            } catch (_: Exception) {
                null
            } finally {
                runCatching { page?.close() }
                runCatching { renderer?.close() }
                runCatching { pfd?.close() }
            }
        }
    }

    /**
     * Searches all pages for case-insensitive occurrences of [query] and calculates normalized
     * visual bounding boxes [0f..1f] suitable for redacting directly on the rendered page.
     */
    suspend fun searchTextToRedact(
        sourceFile: File,
        query: String,
        onProgress: (Int, Int) -> Unit,
    ): RedactionSearchOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return@withContext RedactionSearchOutcome.Failure(Stage5aFailureReason.EMPTY_INPUT)
        }
        if (!sourceFile.exists() || !sourceFile.canRead()) {
            return@withContext RedactionSearchOutcome.Failure(Stage5aFailureReason.READ_FAILED)
        }

        try {
            val matches = mutableListOf<RedactionSearchMatch>()
            var totalExtractedChars = 0

            PDDocument.load(sourceFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                if (doc.isEncrypted) {
                    return@withContext RedactionSearchOutcome.Failure(Stage5aFailureReason.PASSWORD_PROTECTED)
                }
                val totalPages = doc.numberOfPages
                if (totalPages <= 0) {
                    return@withContext RedactionSearchOutcome.Failure(Stage5aFailureReason.CORRUPTED_FILE)
                }

                val lowerQuery = trimmed.lowercase()

                for (pageIndex in 0 until totalPages) {
                    coroutineContext.ensureActive()
                    onProgress(pageIndex + 1, totalPages)

                    val page = doc.getPage(pageIndex)
                    val cropBox = page.cropBox ?: page.mediaBox
                    val rotation = ((page.rotation % 360) + 360) % 360
                    val visualWidth = if (rotation == 90 || rotation == 270) cropBox.height else cropBox.width
                    val visualHeight = if (rotation == 90 || rotation == 270) cropBox.width else cropBox.height

                    val collector = PageGlyphCollector(pageIndex + 1)
                    collector.getText(doc)

                    val glyphs = collector.glyphs
                    val fullText = collector.textBuffer.toString()
                    totalExtractedChars += fullText.count { !it.isWhitespace() }

                    if (fullText.isBlank() || glyphs.isEmpty()) continue

                    val lowerFull = fullText.lowercase()
                    var searchFrom = 0
                    while (searchFrom < lowerFull.length) {
                        val matchStart = lowerFull.indexOf(lowerQuery, startIndex = searchFrom)
                        if (matchStart < 0) break
                        val matchEnd = (matchStart + lowerQuery.length).coerceAtMost(glyphs.size)

                        val matchedPositions = mutableListOf<TextPosition>()
                        for (idx in matchStart until matchEnd) {
                            glyphs.getOrNull(idx)?.let { matchedPositions.add(it) }
                        }

                        if (matchedPositions.isNotEmpty() && visualWidth > 0f && visualHeight > 0f) {
                            // Group by line in case a match wraps across lines
                            val rect = computeNormalizedRect(
                                positions = matchedPositions,
                                visualWidth = visualWidth,
                                visualHeight = visualHeight,
                            )
                            if (rect != null && rect.isValid()) {
                                val snippetStart = (matchStart - 22).coerceAtLeast(0)
                                val snippetEnd = (matchEnd + 28).coerceAtMost(fullText.length)
                                val rawSnippet = fullText.substring(snippetStart, snippetEnd)
                                    .replace('\n', ' ')
                                    .replace('\r', ' ')
                                    .replace(Regex("\\s+"), " ")
                                    .trim()
                                val snippet = buildString {
                                    if (snippetStart > 0) append("…")
                                    append(rawSnippet)
                                    if (snippetEnd < fullText.length) append("…")
                                }
                                matches.add(
                                    RedactionSearchMatch(
                                        pageIndex = pageIndex,
                                        matchedText = fullText.substring(
                                            matchStart,
                                            (matchStart + lowerQuery.length).coerceAtMost(fullText.length),
                                        ),
                                        contextSnippet = snippet,
                                        rect = rect,
                                    ),
                                )
                            }
                        }

                        searchFrom = matchStart + max(1, lowerQuery.length)
                    }
                }
            }

            RedactionSearchOutcome.Success(
                matches = matches,
                hasNoTextLayer = totalExtractedChars < 8,
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: InvalidPasswordException) {
            RedactionSearchOutcome.Failure(Stage5aFailureReason.PASSWORD_PROTECTED)
        } catch (_: OutOfMemoryError) {
            RedactionSearchOutcome.Failure(Stage5aFailureReason.OUT_OF_MEMORY)
        } catch (_: Exception) {
            RedactionSearchOutcome.Failure(Stage5aFailureReason.CORRUPTED_FILE)
        }
    }

    /**
     * Permanently redacts all [boxes] by rasterizing each affected page to a bitmap, painting
     * solid black over the redacted pixels, and placing ONLY the flattened image into a brand-new
     * PDF. Original file is never modified.
     */
    suspend fun applyPermanentRedaction(
        sourceFile: File,
        boxes: List<RedactionBox>,
        outputBaseName: String,
        onProgress: (Int, Int) -> Unit,
    ): RedactionSaveOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized()
        if (!sourceFile.exists() || !sourceFile.canRead()) {
            return@withContext RedactionSaveOutcome.Failure(Stage5aFailureReason.READ_FAILED)
        }
        val validBoxes = boxes.filter { it.rect.isValid() }
        if (validBoxes.isEmpty()) {
            return@withContext RedactionSaveOutcome.Failure(Stage5aFailureReason.NO_REDACTIONS)
        }
        if (!hasEnoughStorage(sourceFile.length() * 2L + MIN_REQUIRED_FREE_BYTES)) {
            return@withContext RedactionSaveOutcome.Failure(Stage5aFailureReason.LOW_STORAGE)
        }

        val boxesByPage = validBoxes.groupBy { it.pageIndex }
        val tempOut = File(workDir, "redacted_${UUID.randomUUID()}.pdf")
        var pfd: ParcelFileDescriptor? = null
        var pdfRenderer: PdfRenderer? = null

        try {
            pfd = ParcelFileDescriptor.open(sourceFile, ParcelFileDescriptor.MODE_READ_ONLY)
            pdfRenderer = PdfRenderer(pfd)

            var redactedPagesCount = 0

            PDDocument.load(sourceFile, MemoryUsageSetting.setupTempFileOnly()).use { srcDoc ->
                if (srcDoc.isEncrypted) {
                    return@withContext RedactionSaveOutcome.Failure(Stage5aFailureReason.PASSWORD_PROTECTED)
                }
                val totalPages = srcDoc.numberOfPages
                if (totalPages <= 0) {
                    return@withContext RedactionSaveOutcome.Failure(Stage5aFailureReason.CORRUPTED_FILE)
                }

                PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { outputDoc ->
                    val blackPaint = Paint().apply {
                        color = Color.BLACK
                        style = Paint.Style.FILL
                        isAntiAlias = false
                    }

                    for (pageIndex in 0 until totalPages) {
                        coroutineContext.ensureActive()
                        onProgress(pageIndex + 1, totalPages)

                        val pageBoxes = boxesByPage[pageIndex]
                        val srcPage = srcDoc.getPage(pageIndex)

                        if (pageBoxes.isNullOrEmpty()) {
                            // Unredacted page: import intact
                            outputDoc.importPage(srcPage)
                        } else {
                            // Redacted page: render -> destroy pixels -> embed image-only page
                            redactedPagesCount++
                            val rendererPage = pdfRenderer.openPage(pageIndex)
                            var bitmap: Bitmap? = null
                            try {
                                val visualWidthPt = max(72f, rendererPage.width.toFloat())
                                val visualHeightPt = max(72f, rendererPage.height.toFloat())

                                val desiredW = (visualWidthPt * REDACT_RENDER_SCALE).roundToInt()
                                val desiredH = (visualHeightPt * REDACT_RENDER_SCALE).roundToInt()
                                val maxDesired = max(desiredW, desiredH)
                                val downscale = if (maxDesired > MAX_REDACT_BITMAP_DIM) {
                                    MAX_REDACT_BITMAP_DIM.toFloat() / maxDesired.toFloat()
                                } else {
                                    1f
                                }
                                val bmpW = max(1, (desiredW * downscale).roundToInt())
                                val bmpH = max(1, (desiredH * downscale).roundToInt())

                                bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                                bitmap.eraseColor(Color.WHITE)
                                rendererPage.render(
                                    bitmap,
                                    null,
                                    null,
                                    PdfRenderer.Page.RENDER_MODE_FOR_PRINT,
                                )

                                // Permanently paint solid opaque black over the rendered pixel buffer
                                val canvas = Canvas(bitmap)
                                val safetyPadPx = 2f
                                pageBoxes.forEach { box ->
                                    val r = RectF(
                                        (box.rect.left * bmpW - safetyPadPx).coerceIn(0f, bmpW.toFloat()),
                                        (box.rect.top * bmpH - safetyPadPx).coerceIn(0f, bmpH.toFloat()),
                                        (box.rect.right * bmpW + safetyPadPx).coerceIn(0f, bmpW.toFloat()),
                                        (box.rect.bottom * bmpH + safetyPadPx).coerceIn(0f, bmpH.toFloat()),
                                    )
                                    canvas.drawRect(r, blackPaint)
                                }

                                val newPage = PDPage(PDRectangle(visualWidthPt, visualHeightPt))
                                outputDoc.addPage(newPage)

                                val pdImage = JPEGFactory.createFromImage(outputDoc, bitmap, 0.92f)
                                PDPageContentStream(
                                    outputDoc,
                                    newPage,
                                    PDPageContentStream.AppendMode.OVERWRITE,
                                    true,
                                    true,
                                ).use { cs ->
                                    cs.drawImage(pdImage, 0f, 0f, visualWidthPt, visualHeightPt)
                                }
                            } finally {
                                bitmap?.recycle()
                                runCatching { rendererPage.close() }
                            }
                        }
                    }

                    outputDoc.save(tempOut)
                }
            }

            val finalOut = createUniqueOutputFile(outputBaseName)
            if (!moveOrCopyToOutput(tempOut, finalOut)) {
                return@withContext RedactionSaveOutcome.Failure(Stage5aFailureReason.SAVE_FAILED)
            }

            RedactionSaveOutcome.Success(
                savedFile = finalOut,
                redactedPageCount = redactedPagesCount,
                totalBoxesCount = validBoxes.size,
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: InvalidPasswordException) {
            RedactionSaveOutcome.Failure(Stage5aFailureReason.PASSWORD_PROTECTED)
        } catch (_: OutOfMemoryError) {
            RedactionSaveOutcome.Failure(Stage5aFailureReason.OUT_OF_MEMORY)
        } catch (_: IOException) {
            RedactionSaveOutcome.Failure(
                if (!hasEnoughStorage()) Stage5aFailureReason.LOW_STORAGE else Stage5aFailureReason.SAVE_FAILED,
            )
        } catch (_: Exception) {
            RedactionSaveOutcome.Failure(Stage5aFailureReason.CORRUPTED_FILE)
        } finally {
            runCatching { pdfRenderer?.close() }
            runCatching { pfd?.close() }
            tempOut.delete()
        }
    }

    private fun computeNormalizedRect(
        positions: List<TextPosition>,
        visualWidth: Float,
        visualHeight: Float,
    ): NormalizedRect? {
        if (positions.isEmpty()) return null
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = Float.MIN_VALUE
        var maxY = Float.MIN_VALUE

        positions.forEach { pos ->
            val x = pos.xDirAdj
            val w = max(pos.widthDirAdj, 1f)
            val h = max(pos.heightDir, pos.fontSizeInPt * 0.85f).coerceAtLeast(6f)
            val baselineY = pos.yDirAdj
            val topY = baselineY - h * 1.05f
            val bottomY = baselineY + h * 0.28f

            minX = min(minX, x)
            maxX = max(maxX, x + w)
            minY = min(minY, topY)
            maxY = max(maxY, bottomY)
        }

        if (minX >= maxX || minY >= maxY) return null

        val padX = 2f
        val padY = 1.5f
        val left = ((minX - padX) / visualWidth).coerceIn(0f, 1f)
        val right = ((maxX + padX) / visualWidth).coerceIn(0f, 1f)
        val top = ((minY - padY) / visualHeight).coerceIn(0f, 1f)
        val bottom = ((maxY + padY) / visualHeight).coerceIn(0f, 1f)

        return NormalizedRect(
            left = min(left, right),
            top = min(top, bottom),
            right = max(left, right),
            bottom = max(top, bottom),
        )
    }

    private class PageGlyphCollector(pageOneBased: Int) : PDFTextStripper() {
        val textBuffer = StringBuilder()
        val glyphs = mutableListOf<TextPosition?>()

        init {
            startPage = pageOneBased
            endPage = pageOneBased
            sortByPosition = true
        }

        override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
            if (text.isNullOrEmpty()) return
            val posList = textPositions ?: emptyList()
            for (i in text.indices) {
                textBuffer.append(text[i])
                glyphs.add(posList.getOrNull(i) ?: posList.lastOrNull())
            }
        }

        override fun writeWordSeparator() {
            textBuffer.append(' ')
            glyphs.add(null)
        }

        override fun writeLineSeparator() {
            textBuffer.append('\n')
            glyphs.add(null)
        }
    }

    private fun createUniqueOutputFile(requestedBaseName: String): File {
        val docsDir = SafeFileShareHelper.getDocumentsDir(appContext)
        val cleanBase = sanitizeBaseName(requestedBaseName)
        var candidate = File(docsDir, "$cleanBase.pdf")
        var counter = 1
        while (candidate.exists()) {
            candidate = File(docsDir, "${cleanBase}_$counter.pdf")
            counter++
        }
        return candidate
    }

    fun sanitizeBaseName(raw: String): String {
        val stripped = raw.trim().removeSuffix(".pdf").removeSuffix(".PDF")
        val cleaned = stripped.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim('_', '.')
        return cleaned.ifBlank { "SmartDoc_Redacted_${System.currentTimeMillis()}" }
    }

    private fun moveOrCopyToOutput(temp: File, dest: File): Boolean {
        if (!temp.exists() || temp.length() <= 0L) return false
        if (temp.renameTo(dest)) return true
        return try {
            FileInputStream(temp).use { input ->
                FileOutputStream(dest).use { output ->
                    val buffer = ByteArray(128 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            }
            temp.delete()
            dest.exists() && dest.length() > 0L
        } catch (_: Exception) {
            dest.delete()
            false
        }
    }
}
