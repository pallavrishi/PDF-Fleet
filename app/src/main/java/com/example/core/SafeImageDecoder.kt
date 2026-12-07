package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.annotation.RequiresApi
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Reliable, OOM-safe image URI decoder for Android 7–16 (API 24–36).
 *
 * Uses [ImageDecoder] on API 28+ (native HEIC/HEIF/AVIF/WebP/HDR + EXIF orientation support)
 * with software ARGB_8888 allocation, and falls back to copying the URI to a temporary seekable
 * file + [BitmapFactory] + [ExifInterface] (and file-backed [ImageDecoder] on API 28+) so
 * Photo Picker and SAF URIs decode consistently across all OEMs.
 */
object SafeImageDecoder {

    fun decodeDownscaledUri(
        context: Context,
        uri: Uri,
        maxDimPx: Int,
    ): Bitmap? {
        val safeMaxDim = maxDimPx.coerceAtLeast(64)

        // Primary path on Android 9+ (API 28+): handles JPEG, PNG, WebP, HEIC/HEIF, AVIF,
        // HDR, and EXIF rotation in one pass without needing to open the URI stream twice.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            decodeWithImageDecoderUri(context, uri, safeMaxDim)?.let { return it }
        }

        // Fallback path (API 24–27, or OEM providers where ImageDecoder on content:// fails):
        // copy URI once into a seekable local temp file, then decode with BitmapFactory + EXIF
        // (and file-backed ImageDecoder on API 28+).
        val tempDir = File(context.cacheDir, "safe_img_decode").apply { mkdirs() }
        val tempFile = File(tempDir, "img_${UUID.randomUUID()}.tmp")
        return try {
            if (!copyUriToTempFile(context, uri, tempFile)) {
                return null
            }

            decodeFileWithBitmapFactory(tempFile, safeMaxDim)?.let { return it }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                decodeWithImageDecoderFile(tempFile, safeMaxDim)?.let { return it }
            }

            null
        } catch (_: OutOfMemoryError) {
            System.gc()
            null
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun decodeWithImageDecoderUri(
        context: Context,
        uri: Uri,
        maxDimPx: Int,
    ): Bitmap? {
        return try {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            decodeImageDecoderSource(source, maxDimPx)
        } catch (_: OutOfMemoryError) {
            System.gc()
            null
        } catch (_: Throwable) {
            null
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun decodeWithImageDecoderFile(
        file: File,
        maxDimPx: Int,
    ): Bitmap? {
        return try {
            val source = ImageDecoder.createSource(file)
            decodeImageDecoderSource(source, maxDimPx)
        } catch (_: OutOfMemoryError) {
            System.gc()
            null
        } catch (_: Throwable) {
            null
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun decodeImageDecoderSource(
        source: ImageDecoder.Source,
        maxDimPx: Int,
    ): Bitmap? {
        val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            val srcW = info.size.width
            val srcH = info.size.height
            val maxSide = max(srcW, srcH)
            if (maxSide > maxDimPx && srcW > 0 && srcH > 0) {
                val scale = maxDimPx.toFloat() / maxSide.toFloat()
                val targetW = max(1, (srcW * scale).roundToInt())
                val targetH = max(1, (srcH * scale).roundToInt())
                decoder.setTargetSize(targetW, targetH)
            }
        }
        if (decoded.width <= 0 || decoded.height <= 0) {
            if (!decoded.isRecycled) decoded.recycle()
            return null
        }
        return ensureSoftwareArgb8888(downscaleIfNeeded(decoded, maxDimPx))
    }

    private fun copyUriToTempFile(
        context: Context,
        uri: Uri,
        dest: File,
    ): Boolean {
        val resolver = context.contentResolver
        val inputStream = runCatching { resolver.openInputStream(uri) }.getOrNull()
            ?: runCatching { resolver.openAssetFileDescriptor(uri, "r")?.createInputStream() }.getOrNull()
            ?: return false

        return try {
            inputStream.use { input ->
                FileOutputStream(dest).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            }
            dest.exists() && dest.length() > 0L
        } catch (_: Throwable) {
            runCatching { dest.delete() }
            false
        }
    }

    private fun decodeFileWithBitmapFactory(
        file: File,
        maxDimPx: Int,
    ): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while ((bounds.outWidth / sample) > maxDimPx * 2 ||
            (bounds.outHeight / sample) > maxDimPx * 2
        ) {
            sample *= 2
        }

        var decoded: Bitmap? = null
        var attemptSample = sample
        for (attempt in 0 until 2) {
            val opts = BitmapFactory.Options().apply {
                inSampleSize = attemptSample
                inPreferredConfig = Bitmap.Config.ARGB_8888
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
                }
            }
            try {
                decoded = BitmapFactory.decodeFile(file.absolutePath, opts)
                break
            } catch (_: OutOfMemoryError) {
                System.gc()
                attemptSample *= 2
            } catch (_: Throwable) {
                return null
            }
        }

        val rawBitmap = decoded ?: return null
        val oriented = applyExifTransform(rawBitmap, file)
        val scaled = downscaleIfNeeded(oriented, maxDimPx)
        return ensureSoftwareArgb8888(scaled)
    }

    private fun applyExifTransform(
        bitmap: Bitmap,
        file: File,
    ): Bitmap {
        val orientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                matrix.postScale(-1f, 1f)
                matrix.postRotate(180f)
            }
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postScale(-1f, 1f)
                matrix.postRotate(90f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postScale(-1f, 1f)
                matrix.postRotate(270f)
            }
            else -> return bitmap
        }

        return try {
            val transformed = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (transformed !== bitmap && !bitmap.isRecycled) {
                bitmap.recycle()
            }
            transformed
        } catch (_: OutOfMemoryError) {
            System.gc()
            bitmap
        } catch (_: Throwable) {
            bitmap
        }
    }

    private fun downscaleIfNeeded(
        bitmap: Bitmap,
        maxDimPx: Int,
    ): Bitmap {
        val maxSide = max(bitmap.width, bitmap.height)
        if (maxSide <= maxDimPx) return bitmap
        val scale = maxDimPx.toFloat() / maxSide.toFloat()
        val outW = max(1, (bitmap.width * scale).roundToInt())
        val outH = max(1, (bitmap.height * scale).roundToInt())
        return try {
            val scaled = Bitmap.createScaledBitmap(bitmap, outW, outH, true)
            if (scaled !== bitmap && !bitmap.isRecycled) {
                bitmap.recycle()
            }
            scaled
        } catch (_: OutOfMemoryError) {
            System.gc()
            bitmap
        }
    }

    private fun ensureSoftwareArgb8888(bitmap: Bitmap): Bitmap {
        if (bitmap.config == Bitmap.Config.ARGB_8888) return bitmap
        return try {
            val converted = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
            Canvas(converted).drawBitmap(bitmap, 0f, 0f, null)
            if (!bitmap.isRecycled) bitmap.recycle()
            converted
        } catch (_: OutOfMemoryError) {
            System.gc()
            bitmap
        } catch (_: Throwable) {
            bitmap
        }
    }
}
