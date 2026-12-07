package com.example.stage5b

import android.content.Context
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.webkit.WebView
import com.example.core.SafeFileShareHelper
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Local-first Web to PDF and HTML to PDF engine for Stage 5b.
 *
 * Security & Privacy:
 * - Strictly validates http:// and https:// schemes only for Web to PDF (blocks file://, javascript:, content:, data:).
 * - HTML to PDF runs with UTF-8 Devanagari/Hindi support and network/JS disabled in the WebView.
 * - Captures WebView content directly into an A4 multi-page PdfDocument locally on-device with zero uploads.
 * - Never overwrites existing files; saves each PDF as a unique new file in My Documents.
 */
class WebAndHtmlPdfEngine(
    private val appContext: Context,
) {
    companion object {
        private const val A4_WIDTH_PT = 595
        private const val A4_HEIGHT_PT = 842
        private const val PAGE_MARGIN_PT = 24
        private const val MAX_PDF_PAGES = 30
        private const val MIN_REQUIRED_FREE_BYTES = 8L * 1024L * 1024L
        private const val MAX_HTML_FILE_BYTES = 2L * 1024L * 1024L
        private val slowWholeDocDrawEnabled = AtomicBoolean(false)

        /**
         * Lazily prepares the app's cache directory and enables full-document WebView drawing
         * right before instantiating a WebView, avoiding eager Chromium initialization on cold start.
         */
        fun prepareWebView(context: Context) {
            runCatching {
                context.applicationContext.cacheDir?.let { dir ->
                    if (!dir.exists()) dir.mkdirs()
                }
            }
            if (slowWholeDocDrawEnabled.compareAndSet(false, true)) {
                runCatching { WebView.enableSlowWholeDocumentDraw() }
            }
        }

        /**
         * Safely stops and destroys a WebView instance to avoid leaking native Chromium resources.
         */
        fun releaseWebView(webView: WebView?) {
            if (webView == null) return
            runCatching {
                webView.stopLoading()
                webView.onPause()
                webView.destroy()
            }
        }

        /**
         * Validates and normalizes a user-supplied URL.
         * Returns a normalized http:// or https:// URL, or null if invalid/unsafe.
         */
        fun validateAndNormalizeWebUrl(rawInput: String): String? {
            val trimmed = rawInput.trim()
            if (trimmed.isEmpty() || trimmed.contains(' ') || trimmed.contains('\n')) return null

            val lower = trimmed.lowercase()
            // Explicitly reject dangerous or non-web schemes
            if (
                lower.startsWith("javascript:") ||
                lower.startsWith("file:") ||
                lower.startsWith("content:") ||
                lower.startsWith("data:") ||
                lower.startsWith("intent:") ||
                lower.startsWith("about:") ||
                lower.startsWith("vbscript:")
            ) {
                return null
            }

            val withScheme = if (lower.startsWith("http://") || lower.startsWith("https://")) {
                trimmed
            } else if (!trimmed.contains("://")) {
                "https://$trimmed"
            } else {
                return null
            }

            val parsed = runCatching { Uri.parse(withScheme) }.getOrNull() ?: return null
            val scheme = parsed.scheme?.lowercase() ?: return null
            if (scheme != "http" && scheme != "https") return null
            val host = parsed.host?.trim().orEmpty()
            if (host.isEmpty() || !host.contains('.')) return null
            return withScheme
        }

        fun isAllowedNavigationUrl(url: String?): Boolean {
            if (url.isNullOrBlank()) return false
            val parsed = runCatching { Uri.parse(url) }.getOrNull() ?: return false
            val scheme = parsed.scheme?.lowercase()
            return scheme == "http" || scheme == "https"
        }

        /**
         * Ensures HTML includes UTF-8 declaration and clean Devanagari/Hindi font fallback
         * so Hindi text renders properly in Android WebView and exported PDFs.
         */
        fun prepareUtf8HindiSafeHtml(rawHtml: String): String {
            val trimmed = rawHtml.trim()
            if (trimmed.isEmpty()) return ""
            val lower = trimmed.lowercase()
            val defaultStyle = """
                <meta charset="UTF-8" />
                <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                <style>
                    body {
                        font-family: 'Noto Sans Devanagari', 'Noto Sans', Roboto, sans-serif;
                        line-height: 1.55;
                        color: #111827;
                        padding: 16px;
                        word-wrap: break-word;
                    }
                    img { max-width: 100%; height: auto; }
                    table { border-collapse: collapse; max-width: 100%; }
                </style>
            """.trimIndent()

            val headMatch = Regex("<head>", RegexOption.IGNORE_CASE).find(trimmed)
            val htmlMatch = Regex("<html[^>]*>", RegexOption.IGNORE_CASE).find(trimmed)
            return when {
                headMatch != null -> buildString {
                    append(trimmed, 0, headMatch.range.last + 1)
                    append("\n")
                    append(defaultStyle)
                    append("\n")
                    append(trimmed, headMatch.range.last + 1, trimmed.length)
                }
                htmlMatch != null -> buildString {
                    append(trimmed, 0, htmlMatch.range.last + 1)
                    append("\n<head>\n")
                    append(defaultStyle)
                    append("\n</head>\n")
                    append(trimmed, htmlMatch.range.last + 1, trimmed.length)
                }
                else -> """
                    <!DOCTYPE html>
                    <html lang="hi">
                    <head>
                    $defaultStyle
                    </head>
                    <body>
                    $trimmed
                    </body>
                    </html>
                """.trimIndent()
            }
        }

        fun sampleBilingualHtml(): String = """
            <!DOCTYPE html>
            <html lang="hi">
            <head>
              <meta charset="UTF-8" />
              <style>
                body { font-family: 'Noto Sans Devanagari', sans-serif; padding: 20px; color: #1F2937; }
                h1 { color: #00BF63; border-bottom: 2px solid #00BF63; padding-bottom: 8px; }
                .box { background: #ECFDF5; border-left: 4px solid #00BF63; padding: 12px; margin: 14px 0; border-radius: 6px; }
                table { width: 100%; border-collapse: collapse; margin-top: 12px; }
                th, td { border: 1px solid #D1D5DB; padding: 8px; text-align: left; }
                th { background: #F3F4F6; }
              </style>
            </head>
            <body>
              <h1>PDF Fleet — पीडीएफ फ्लीट रिपोर्ट</h1>
              <p>This HTML document renders both <strong>English</strong> and <strong>हिन्दी (देवनागरी)</strong> completely offline.</p>
              <div class="box">
                <strong>सूचना:</strong> सभी दस्तावेज़ आपके डिवाइस पर सुरक्षित रूप से सहेजे जाते हैं।
              </div>
              <table>
                <tr><th>Item / मद</th><th>Status / स्थिति</th></tr>
                <tr><td>UTF-8 Hindi Support</td><td>सक्रिय (Active)</td></tr>
                <tr><td>Offline PDF Export</td><td>तैयार (Ready)</td></tr>
              </table>
            </body>
            </html>
        """.trimIndent()
    }

    private val workDir: File
        get() = File(appContext.cacheDir, "stage5b_web_work").apply { mkdirs() }

    fun isNetworkAvailable(): Boolean {
        return runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                (
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                    )
        }.getOrDefault(false)
    }

    fun hasEnoughStorage(estimatedBytes: Long = MIN_REQUIRED_FREE_BYTES): Boolean {
        val required = max(MIN_REQUIRED_FREE_BYTES, estimatedBytes)
        val docsSpace = SafeFileShareHelper.getDocumentsDir(appContext).usableSpace
        val cacheSpace = appContext.cacheDir.usableSpace
        return docsSpace >= required && cacheSpace >= MIN_REQUIRED_FREE_BYTES
    }

    suspend fun loadHtmlFileFromUri(uri: Uri): HtmlLoadOutcome = withContext(Dispatchers.IO) {
        val (displayName, reportedSize) = resolveUriMetadata(uri)
        if (reportedSize > MAX_HTML_FILE_BYTES) {
            return@withContext HtmlLoadOutcome.Failure(Stage5bFailureReason.HTML_TOO_LARGE)
        }
        try {
            val bytes = appContext.contentResolver.openInputStream(uri)?.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    total += read
                    if (total > MAX_HTML_FILE_BYTES) {
                        return@withContext HtmlLoadOutcome.Failure(Stage5bFailureReason.HTML_TOO_LARGE)
                    }
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            } ?: return@withContext HtmlLoadOutcome.Failure(Stage5bFailureReason.READ_FAILED)

            val content = bytes.toString(Charsets.UTF_8)
            if (content.isBlank()) {
                return@withContext HtmlLoadOutcome.Failure(Stage5bFailureReason.EMPTY_HTML)
            }
            HtmlLoadOutcome.Success(htmlContent = content, displayName = displayName)
        } catch (_: OutOfMemoryError) {
            HtmlLoadOutcome.Failure(Stage5bFailureReason.OUT_OF_MEMORY)
        } catch (_: Exception) {
            HtmlLoadOutcome.Failure(Stage5bFailureReason.READ_FAILED)
        }
    }

    /**
     * Captures the full scrollable content of a loaded WebView into a clean multi-page A4 PDF
     * saved as a new unique file in My Documents.
     *
     * Scrolls page-by-page on the Main thread (waiting for Chromium visual state commit per slice)
     * and writes the finished PdfDocument to disk on Dispatchers.IO.
     */
    suspend fun exportWebViewToPdf(
        webView: WebView,
        outputBaseName: String,
        onProgress: (currentPage: Int, totalPages: Int) -> Unit,
    ): WebViewPdfExportOutcome {
        if (!hasEnoughStorage()) {
            return WebViewPdfExportOutcome.Failure(Stage5bFailureReason.LOW_STORAGE)
        }

        val tempOut = File(workDir, "webpdf_${UUID.randomUUID()}.pdf")
        var pdfDocument: PdfDocument? = null

        return try {
            val pageCount = withContext(Dispatchers.Main) {
                val viewWidth = webView.width.coerceAtLeast(360)
                val viewHeight = webView.height.coerceAtLeast(480)
                val density = webView.resources.displayMetrics.density.coerceAtLeast(1f)

                // Query exact DOM scrollHeight when JS is enabled, falling back to WebView.contentHeight
                val jsHeightCss = if (webView.settings.javaScriptEnabled) {
                    queryDocumentScrollHeightCss(webView)
                } else {
                    null
                }
                val webContentHeightPx = max(
                    viewHeight,
                    max(
                        ((jsHeightCss ?: 0f) * density).roundToInt(),
                        (webView.contentHeight * density).roundToInt(),
                    ),
                )

                val printableWidthPt = (A4_WIDTH_PT - PAGE_MARGIN_PT * 2).toFloat()
                val printableHeightPt = (A4_HEIGHT_PT - PAGE_MARGIN_PT * 2).toFloat()
                val scale = printableWidthPt / viewWidth.toFloat()
                val sliceHeightPx = max(120, (printableHeightPt / scale).roundToInt())
                val rawPageCount = ceil(webContentHeightPx.toDouble() / sliceHeightPx.toDouble())
                    .toInt()
                    .coerceIn(1, MAX_PDF_PAGES)

                val origScrollX = webView.scrollX
                val origScrollY = webView.scrollY

                val doc = PdfDocument()
                pdfDocument = doc

                try {
                    for (pageIdx in 0 until rawPageCount) {
                        coroutineContext.ensureActive()
                        onProgress(pageIdx + 1, rawPageCount)

                        val sliceTopPx = pageIdx * sliceHeightPx
                        val remainingPx = (webContentHeightPx - sliceTopPx).coerceAtLeast(1)
                        val thisSlicePx = min(sliceHeightPx, remainingPx)
                        val drawHeightPt = min(printableHeightPt, thisSlicePx * scale)

                        webView.scrollTo(0, sliceTopPx)
                        awaitWebViewFrame(webView)

                        val actualScrollY = webView.scrollY
                        val pageInfo = PdfDocument.PageInfo.Builder(
                            A4_WIDTH_PT,
                            A4_HEIGHT_PT,
                            pageIdx + 1,
                        ).create()
                        val page = doc.startPage(pageInfo)
                        val canvas = page.canvas
                        canvas.drawColor(Color.WHITE)

                        canvas.save()
                        canvas.clipRect(
                            PAGE_MARGIN_PT.toFloat(),
                            PAGE_MARGIN_PT.toFloat(),
                            PAGE_MARGIN_PT + printableWidthPt,
                            PAGE_MARGIN_PT + drawHeightPt,
                        )
                        canvas.translate(PAGE_MARGIN_PT.toFloat(), PAGE_MARGIN_PT.toFloat())
                        canvas.scale(scale, scale)
                        // View.draw applies translate(-scrollX, -actualScrollY);
                        // compensate for any clamping near the bottom of the page.
                        canvas.translate(0f, -(sliceTopPx - actualScrollY).toFloat())
                        webView.draw(canvas)
                        canvas.restore()

                        doc.finishPage(page)
                    }
                } finally {
                    webView.scrollTo(origScrollX, origScrollY)
                }
                rawPageCount
            }

            withContext(Dispatchers.IO) {
                coroutineContext.ensureActive()
                val doc = pdfDocument ?: throw IOException("PDF document missing")
                FileOutputStream(tempOut).use { os ->
                    doc.writeTo(os)
                    os.flush()
                }
                doc.close()
                pdfDocument = null

                val finalOut = createUniquePdfFile(outputBaseName)
                val moved = tempOut.renameTo(finalOut) || run {
                    tempOut.copyTo(finalOut, overwrite = true)
                    tempOut.delete()
                    finalOut.exists() && finalOut.length() > 0L
                }
                if (!moved || !finalOut.exists() || finalOut.length() <= 0L) {
                    finalOut.delete()
                    WebViewPdfExportOutcome.Failure(Stage5bFailureReason.SAVE_FAILED)
                } else {
                    WebViewPdfExportOutcome.Success(savedFile = finalOut, pageCount = pageCount)
                }
            }
        } catch (ce: CancellationException) {
            tempOut.delete()
            throw ce
        } catch (_: OutOfMemoryError) {
            tempOut.delete()
            WebViewPdfExportOutcome.Failure(Stage5bFailureReason.OUT_OF_MEMORY)
        } catch (_: IOException) {
            tempOut.delete()
            WebViewPdfExportOutcome.Failure(
                if (!hasEnoughStorage()) Stage5bFailureReason.LOW_STORAGE else Stage5bFailureReason.SAVE_FAILED,
            )
        } catch (_: Exception) {
            tempOut.delete()
            WebViewPdfExportOutcome.Failure(Stage5bFailureReason.SAVE_FAILED)
        } finally {
            runCatching { pdfDocument?.close() }
            tempOut.delete()
        }
    }

    private suspend fun queryDocumentScrollHeightCss(webView: WebView): Float? {
        return withTimeoutOrNull(800L) {
            suspendCancellableCoroutine { cont ->
                webView.evaluateJavascript(
                    "(function(){return Math.max(document.body?document.body.scrollHeight:0, document.documentElement?document.documentElement.scrollHeight:0);})()",
                ) { raw ->
                    val parsed = raw?.trim()?.trim('"')?.toFloatOrNull()
                    if (cont.isActive) cont.resume(parsed)
                }
            }
        }
    }

    private suspend fun awaitWebViewFrame(webView: WebView) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            withTimeoutOrNull(220L) {
                suspendCancellableCoroutine<Unit> { cont ->
                    webView.postVisualStateCallback(
                        System.nanoTime(),
                        object : WebView.VisualStateCallback() {
                            override fun onComplete(requestId: Long) {
                                if (cont.isActive) cont.resume(Unit)
                            }
                        },
                    )
                }
            }
        }
        delay(45L)
    }

    fun sanitizeBaseName(raw: String, fallback: String): String {
        val cleaned = raw.trim()
            .removeSuffix(".pdf")
            .removeSuffix(".PDF")
            .removeSuffix(".html")
            .removeSuffix(".HTML")
            .removeSuffix(".htm")
            .removeSuffix(".HTM")
            .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
            .trim('_', '.', ' ')
        return cleaned.ifBlank { fallback }
    }

    fun suggestNameForUrl(url: String): String {
        val host = runCatching { Uri.parse(url).host }.getOrNull().orEmpty()
            .removePrefix("www.")
            .replace('.', '_')
        return sanitizeBaseName(if (host.isNotBlank()) "web_$host" else "webpage", "webpage_pdf")
    }

    private fun createUniquePdfFile(requestedBaseName: String): File {
        val docsDir = SafeFileShareHelper.getDocumentsDir(appContext)
        val stem = sanitizeBaseName(requestedBaseName, "SmartDoc_Web")
        var candidate = File(docsDir, "$stem.pdf")
        var counter = 1
        while (candidate.exists()) {
            candidate = File(docsDir, "${stem}_$counter.pdf")
            counter++
        }
        return candidate
    }

    private fun resolveUriMetadata(uri: Uri): Pair<String, Long> {
        var name = "page.html"
        var size = -1L
        runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        val queried = cursor.getString(nameIdx)
                        if (!queried.isNullOrBlank()) name = queried
                    }
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx)
                    }
                }
            }
        }
        return name to size
    }
}
