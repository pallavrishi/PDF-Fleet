package com.example.core

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Lightweight, memory-safe thumbnail renderer for local PDF and JPEG files in My Documents.
 */
object DocumentThumbnailLoader {

    private val cache = object : LruCache<String, Bitmap>(12 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.byteCount / 1024).coerceAtLeast(1)
        }
    }

    suspend fun loadThumbnail(file: File, targetWidthPx: Int = 240): Bitmap? {
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null
        val key = "${file.absolutePath}_${file.lastModified()}_$targetWidthPx"
        cache.get(key)?.let { cached ->
            if (!cached.isRecycled) return cached
        }

        return withContext(Dispatchers.IO) {
            val bitmap = when (file.extension.lowercase()) {
                "pdf" -> renderPdfFirstPage(file, targetWidthPx)
                "jpg", "jpeg", "png", "webp" -> decodeImageThumbnail(file, targetWidthPx)
                else -> null
            }
            if (bitmap != null && !bitmap.isRecycled) {
                cache.put(key, bitmap)
            }
            bitmap
        }
    }

    fun invalidate(file: File) {
        val prefix = file.absolutePath
        cache.snapshot().keys
            .filter { it.startsWith(prefix) }
            .forEach { cache.remove(it) }
    }

    fun evictAll() {
        cache.evictAll()
    }

    private fun renderPdfFirstPage(file: File, targetWidthPx: Int): Bitmap? {
        return try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (renderer.pageCount <= 0) return@use null
                    renderer.openPage(0).use { page ->
                        val pageW = max(1, page.width)
                        val pageH = max(1, page.height)
                        val outW = targetWidthPx.coerceIn(96, 420)
                        val outH = ((outW.toFloat() / pageW.toFloat()) * pageH.toFloat())
                            .roundToInt()
                            .coerceIn(96, 560)
                        val bitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.RGB_565)
                        val canvas = Canvas(bitmap)
                        canvas.drawColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmap
                    }
                }
            }
        } catch (_: OutOfMemoryError) {
            cache.evictAll()
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeImageThumbnail(file: File, targetWidthPx: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val rawW = bounds.outWidth
            val rawH = bounds.outHeight
            if (rawW <= 0 || rawH <= 0) return null
            var sampleSize = 1
            while ((rawW / sampleSize) > targetWidthPx * 2 || (rawH / sampleSize) > targetWidthPx * 2) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        } catch (_: OutOfMemoryError) {
            cache.evictAll()
            null
        } catch (_: Exception) {
            null
        }
    }
}
