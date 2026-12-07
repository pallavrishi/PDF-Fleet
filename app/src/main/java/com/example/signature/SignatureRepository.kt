package com.example.signature

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.net.Uri
import android.os.Build
import android.os.StatFs
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

sealed interface SignatureSaveOutcome {
    data class Success(val signature: SavedSignature, val file: File) : SignatureSaveOutcome
    data class Failure(val reason: SignatureFailureReason) : SignatureSaveOutcome
}

/**
 * Local-only repository for saved transparent-background PNG signatures.
 * Stored strictly inside app-private filesDir/saved_signatures/ — never uploaded.
 */
class SignatureRepository(private val appContext: Context) {

    companion object {
        private const val ROOT_DIR_NAME = "saved_signatures"
        private const val INDEX_JSON_NAME = "signatures.json"
        private const val MIN_FREE_BYTES = 4L * 1024L * 1024L
        private const val MAX_IMAGE_DIM = 1200
        private const val DRAW_RENDER_W = 1200
        private const val DRAW_RENDER_H = 480
    }

    private val rootDir: File
        get() = File(appContext.filesDir, ROOT_DIR_NAME).apply { mkdirs() }

    private val indexFile: File
        get() = File(rootDir, INDEX_JSON_NAME)

    fun resolveSignatureFile(fileName: String): File = File(rootDir, fileName)

    fun hasEnoughStorage(): Boolean {
        return runCatching {
            StatFs(rootDir.absolutePath).availableBytes >= MIN_FREE_BYTES
        }.getOrDefault(true)
    }

    suspend fun loadSignatures(): List<SavedSignature> = withContext(Dispatchers.IO) {
        val file = indexFile
        if (!file.exists()) return@withContext emptyList()
        runCatching {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val fileName = obj.optString("fileName", "")
                    if (fileName.isBlank() || !resolveSignatureFile(fileName).exists()) continue
                    add(
                        SavedSignature(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            name = obj.optString("name", "Signature"),
                            fileName = fileName,
                            sourceType = runCatching {
                                SignatureSourceType.valueOf(obj.optString("sourceType", "DRAW"))
                            }.getOrDefault(SignatureSourceType.DRAW),
                            createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
                            aspectRatio = obj.optDouble("aspectRatio", 2.5).toFloat().coerceIn(0.4f, 6f),
                        ),
                    )
                }
            }.sortedByDescending { it.createdAtMs }
        }.getOrDefault(emptyList())
    }

    suspend fun loadSignatureBitmap(fileName: String): Bitmap? = withContext(Dispatchers.IO) {
        val file = resolveSignatureFile(fileName)
        if (!file.exists()) return@withContext null
        try {
            val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        } catch (_: OutOfMemoryError) {
            System.gc()
            null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun renderDrawnSignatureBitmap(
        strokes: List<SignatureStroke>,
        canvasWidthPx: Float,
        canvasHeightPx: Float,
    ): Bitmap? = withContext(Dispatchers.Default) {
        val validStrokes = strokes.filter { it.points.isNotEmpty() }
        if (validStrokes.isEmpty()) return@withContext null

        val safeCanvasW = max(1f, canvasWidthPx)
        val safeCanvasH = max(1f, canvasHeightPx)
        val outW = DRAW_RENDER_W
        val outH = (outW * (safeCanvasH / safeCanvasW)).roundToInt().coerceIn(320, 720)
        val scaleX = outW.toFloat() / safeCanvasW
        val scaleY = outH.toFloat() / safeCanvasH
        val strokeScale = (scaleX + scaleY) / 2f

        val rawBitmap = try {
            Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        } catch (_: OutOfMemoryError) {
            System.gc()
            return@withContext null
        }

        val canvas = Canvas(rawBitmap)
        canvas.drawColor(Color.TRANSPARENT)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        for (stroke in validStrokes) {
            paint.color = stroke.colorArgb
            paint.strokeWidth = max(3f, stroke.strokeWidthPx * strokeScale)
            if (stroke.points.size == 1) {
                val p = stroke.points.first()
                paint.style = Paint.Style.FILL
                canvas.drawCircle(p.x * outW, p.y * outH, paint.strokeWidth / 2f, paint)
                paint.style = Paint.Style.STROKE
            } else {
                val path = Path()
                val first = stroke.points.first()
                path.moveTo(first.x * outW, first.y * outH)
                for (i in 1 until stroke.points.size) {
                    val prev = stroke.points[i - 1]
                    val cur = stroke.points[i]
                    val midX = ((prev.x + cur.x) * 0.5f) * outW
                    val midY = ((prev.y + cur.y) * 0.5f) * outH
                    path.quadTo(prev.x * outW, prev.y * outH, midX, midY)
                }
                val last = stroke.points.last()
                path.lineTo(last.x * outW, last.y * outH)
                canvas.drawPath(path, paint)
            }
        }

        val cropped = trimTransparentPadding(rawBitmap, paddingPx = 22)
        if (cropped !== rawBitmap && !rawBitmap.isRecycled) {
            rawBitmap.recycle()
        }
        cropped
    }

    suspend fun renderTypedSignatureBitmap(
        text: String,
        style: TypedSignatureStyle,
        colorArgb: Int,
    ): Bitmap? = withContext(Dispatchers.Default) {
        val clean = text.trim()
        if (clean.isEmpty()) return@withContext null

        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = colorArgb
            textSize = when (style) {
                TypedSignatureStyle.CLASSIC_SCRIPT -> 128f
                TypedSignatureStyle.ELEGANT_CURSIVE -> 122f
                TypedSignatureStyle.FORMAL_SERIF -> 114f
                TypedSignatureStyle.MODERN_CLEAN -> 110f
            }
            typeface = buildSignatureTypeface(clean, style)
            when (style) {
                TypedSignatureStyle.CLASSIC_SCRIPT -> {
                    textSkewX = -0.32f
                    letterSpacing = 0.03f
                }
                TypedSignatureStyle.ELEGANT_CURSIVE -> {
                    textSkewX = -0.24f
                    letterSpacing = 0.08f
                }
                TypedSignatureStyle.FORMAL_SERIF -> {
                    isFakeBoldText = true
                    letterSpacing = 0.04f
                }
                TypedSignatureStyle.MODERN_CLEAN -> {
                    textSkewX = -0.10f
                    letterSpacing = 0.05f
                }
            }
        }

        val fm = paint.fontMetrics
        val padX = 56
        val padY = 34
        val measuredW = paint.measureText(clean).coerceAtLeast(60f)
        val measuredH = (fm.descent - fm.ascent).coerceAtLeast(60f)
        val bmpW = (measuredW + padX * 2).roundToInt().coerceIn(120, 2200)
        val bmpH = (measuredH + padY * 2 + 18).roundToInt().coerceIn(80, 720)

        val rawBitmap = try {
            Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        } catch (_: OutOfMemoryError) {
            System.gc()
            return@withContext null
        }

        val canvas = Canvas(rawBitmap)
        canvas.drawColor(Color.TRANSPARENT)
        val baseline = padY - fm.ascent
        canvas.drawText(clean, padX.toFloat(), baseline, paint)

        // Subtle signature flourish underline for Classic Script & Elegant Cursive
        if (style == TypedSignatureStyle.CLASSIC_SCRIPT || style == TypedSignatureStyle.ELEGANT_CURSIVE) {
            val flourishPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colorArgb
                this.style = Paint.Style.STROKE
                strokeWidth = 4.2f
                strokeCap = Paint.Cap.ROUND
                alpha = 200
            }
            val startX = padX.toFloat() + measuredW * 0.06f
            val endX = padX.toFloat() + measuredW * 0.94f
            val baseY = baseline + fm.descent * 0.55f + 6f
            val path = Path().apply {
                moveTo(startX, baseY + 4f)
                quadTo(
                    (startX + endX) * 0.5f,
                    baseY - 6f,
                    endX,
                    baseY + 2f,
                )
            }
            canvas.drawPath(path, flourishPaint)
        }

        val cropped = trimTransparentPadding(rawBitmap, paddingPx = 20)
        if (cropped !== rawBitmap && !rawBitmap.isRecycled) {
            rawBitmap.recycle()
        }
        cropped
    }

    suspend fun renderImageSignatureBitmap(
        uri: Uri,
        removeWhiteBackground: Boolean,
        threshold: Int = 205,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val decoded = decodeDownscaledUri(uri, MAX_IMAGE_DIM) ?: return@withContext null
        val processed = withContext(Dispatchers.Default) {
            try {
                if (removeWhiteBackground) {
                    knockOutLightBackground(decoded, threshold.coerceIn(120, 245))
                } else {
                    decoded.copy(Bitmap.Config.ARGB_8888, false)
                }
            } finally {
                if (!decoded.isRecycled) decoded.recycle()
            }
        }
        val cropped = withContext(Dispatchers.Default) {
            trimTransparentPadding(processed, paddingPx = 16)
        }
        if (cropped !== processed && !processed.isRecycled) {
            processed.recycle()
        }
        cropped
    }

    suspend fun saveDrawnSignature(
        strokes: List<SignatureStroke>,
        canvasWidthPx: Float,
        canvasHeightPx: Float,
        name: String,
    ): SignatureSaveOutcome {
        val bmp = renderDrawnSignatureBitmap(strokes, canvasWidthPx, canvasHeightPx)
            ?: return SignatureSaveOutcome.Failure(SignatureFailureReason.EMPTY_SIGNATURE)
        return persistBitmapSignature(bmp, SignatureSourceType.DRAW, name)
    }

    suspend fun saveTypedSignature(
        text: String,
        style: TypedSignatureStyle,
        colorArgb: Int,
        name: String,
    ): SignatureSaveOutcome {
        val bmp = renderTypedSignatureBitmap(text, style, colorArgb)
            ?: return SignatureSaveOutcome.Failure(SignatureFailureReason.EMPTY_SIGNATURE)
        return persistBitmapSignature(bmp, SignatureSourceType.TYPE, name)
    }

    suspend fun saveImageSignature(
        uri: Uri,
        removeWhiteBackground: Boolean,
        threshold: Int,
        name: String,
    ): SignatureSaveOutcome {
        val bmp = renderImageSignatureBitmap(uri, removeWhiteBackground, threshold)
            ?: return SignatureSaveOutcome.Failure(SignatureFailureReason.IMAGE_READ_FAILED)
        return persistBitmapSignature(bmp, SignatureSourceType.IMAGE, name)
    }

    suspend fun persistBitmapSignature(
        bitmap: Bitmap,
        sourceType: SignatureSourceType,
        requestedName: String,
    ): SignatureSaveOutcome = withContext(Dispatchers.IO) {
        try {
            if (!hasEnoughStorage()) {
                return@withContext SignatureSaveOutcome.Failure(SignatureFailureReason.LOW_STORAGE)
            }
            val id = UUID.randomUUID().toString()
            val fileName = "sig_$id.png"
            val outFile = resolveSignatureFile(fileName)
            val aspect = if (bitmap.height > 0) {
                (bitmap.width.toFloat() / bitmap.height.toFloat()).coerceIn(0.4f, 6f)
            } else {
                2.5f
            }

            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
                fos.flush()
            }
            if (!outFile.exists() || outFile.length() <= 0L) {
                outFile.delete()
                return@withContext SignatureSaveOutcome.Failure(SignatureFailureReason.SAVE_FAILED)
            }

            val existing = loadSignatures()
            val finalName = requestedName.trim().ifBlank {
                "Signature ${existing.size + 1}"
            }
            val entry = SavedSignature(
                id = id,
                name = finalName,
                fileName = fileName,
                sourceType = sourceType,
                createdAtMs = System.currentTimeMillis(),
                aspectRatio = aspect,
            )
            writeIndex(listOf(entry) + existing)
            SignatureSaveOutcome.Success(entry, outFile)
        } catch (_: OutOfMemoryError) {
            System.gc()
            SignatureSaveOutcome.Failure(SignatureFailureReason.OUT_OF_MEMORY)
        } catch (_: IOException) {
            SignatureSaveOutcome.Failure(
                if (!hasEnoughStorage()) SignatureFailureReason.LOW_STORAGE else SignatureFailureReason.SAVE_FAILED,
            )
        } catch (_: Exception) {
            SignatureSaveOutcome.Failure(SignatureFailureReason.SAVE_FAILED)
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    suspend fun deleteSignature(id: String): List<SavedSignature> = withContext(Dispatchers.IO) {
        val current = loadSignatures()
        val target = current.firstOrNull { it.id == id }
        if (target != null) {
            runCatching { resolveSignatureFile(target.fileName).delete() }
        }
        val updated = current.filterNot { it.id == id }
        writeIndex(updated)
        updated
    }

    suspend fun renameSignature(id: String, newName: String): List<SavedSignature> = withContext(Dispatchers.IO) {
        val clean = newName.trim()
        if (clean.isEmpty()) return@withContext loadSignatures()
        val updated = loadSignatures().map {
            if (it.id == id) it.copy(name = clean) else it
        }
        writeIndex(updated)
        updated
    }

    private fun writeIndex(list: List<SavedSignature>) {
        val arr = JSONArray()
        for (item in list) {
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("name", item.name)
                    put("fileName", item.fileName)
                    put("sourceType", item.sourceType.name)
                    put("createdAtMs", item.createdAtMs)
                    put("aspectRatio", item.aspectRatio.toDouble())
                },
            )
        }
        val tmp = File(rootDir, "$INDEX_JSON_NAME.tmp")
        tmp.writeText(arr.toString(), Charsets.UTF_8)
        if (!tmp.renameTo(indexFile)) {
            tmp.copyTo(indexFile, overwrite = true)
            tmp.delete()
        }
    }

    private fun decodeDownscaledUri(uri: Uri, maxDimPx: Int): Bitmap? {
        return com.example.core.SafeImageDecoder.decodeDownscaledUri(
            context = appContext,
            uri = uri,
            maxDimPx = maxDimPx,
        )
    }

    /**
     * Converts light/white paper background pixels to transparent alpha with smooth feathering
     * while preserving dark or colored ink strokes cleanly.
     */
    private fun knockOutLightBackground(src: Bitmap, threshold: Int): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        val featherSpan = 42f
        val lowCutoff = (threshold - featherSpan).coerceAtLeast(60f)

        for (i in pixels.indices) {
            val p = pixels[i]
            val a = (p ushr 24) and 0xFF
            if (a < 10) {
                pixels[i] = Color.TRANSPARENT
                continue
            }
            val r = (p ushr 16) and 0xFF
            val g = (p ushr 8) and 0xFF
            val b = p and 0xFF

            val maxC = max(r, max(g, b))
            val minC = min(r, min(g, b))
            val chroma = maxC - minC
            val luma = (0.299f * r + 0.587f * g + 0.114f * b)

            // Preserve colored ink (e.g., blue/green/red pens) even if moderately bright
            val effectiveLuma = luma - chroma * 0.45f
            if (effectiveLuma >= threshold) {
                pixels[i] = Color.TRANSPARENT
            } else if (effectiveLuma > lowCutoff) {
                val keepFraction = ((threshold - effectiveLuma) / (threshold - lowCutoff)).coerceIn(0f, 1f)
                val newAlpha = (a * keepFraction).roundToInt().coerceIn(0, 255)
                pixels[i] = (newAlpha shl 24) or (r shl 16) or (g shl 8) or b
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun trimTransparentPadding(src: Bitmap, paddingPx: Int): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1

        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                val alpha = (pixels[rowOffset + x] ushr 24) and 0xFF
                if (alpha > 12) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }

        if (maxX < minX || maxY < minY) return src

        val cropLeft = (minX - paddingPx).coerceAtLeast(0)
        val cropTop = (minY - paddingPx).coerceAtLeast(0)
        val cropRight = (maxX + paddingPx + 1).coerceAtMost(w)
        val cropBottom = (maxY + paddingPx + 1).coerceAtMost(h)
        val cropW = max(1, cropRight - cropLeft)
        val cropH = max(1, cropBottom - cropTop)

        return Bitmap.createBitmap(src, cropLeft, cropTop, cropW, cropH)
    }

    private fun buildSignatureTypeface(text: String, style: TypedSignatureStyle): Typeface {
        val hasDevanagari = text.any { it.code in 0x0900..0x097F }
        if (hasDevanagari) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    val devFont = Font.Builder(appContext.resources, R.font.noto_sans_devanagari).build()
                    val devFamily = FontFamily.Builder(devFont).build()
                    val latinFont = Font.Builder(appContext.resources, R.font.noto_sans).build()
                    val latinFamily = FontFamily.Builder(latinFont).build()
                    val built = Typeface.CustomFallbackBuilder(latinFamily)
                        .addCustomFallback(devFamily)
                        .build()
                    val tfStyle = when (style) {
                        TypedSignatureStyle.CLASSIC_SCRIPT, TypedSignatureStyle.ELEGANT_CURSIVE -> Typeface.ITALIC
                        TypedSignatureStyle.FORMAL_SERIF -> Typeface.BOLD
                        TypedSignatureStyle.MODERN_CLEAN -> Typeface.NORMAL
                    }
                    return Typeface.create(built, tfStyle)
                }
            }
            val base = runCatching {
                ResourcesCompat.getFont(appContext, R.font.noto_sans_devanagari)
            }.getOrNull() ?: Typeface.SANS_SERIF
            return when (style) {
                TypedSignatureStyle.CLASSIC_SCRIPT, TypedSignatureStyle.ELEGANT_CURSIVE -> Typeface.create(base, Typeface.ITALIC)
                TypedSignatureStyle.FORMAL_SERIF -> Typeface.create(base, Typeface.BOLD)
                TypedSignatureStyle.MODERN_CLEAN -> base
            }
        }

        return when (style) {
            TypedSignatureStyle.CLASSIC_SCRIPT -> Typeface.create(Typeface.SERIF, Typeface.ITALIC)
            TypedSignatureStyle.ELEGANT_CURSIVE -> Typeface.create("cursive", Typeface.ITALIC)
            TypedSignatureStyle.FORMAL_SERIF -> Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
            TypedSignatureStyle.MODERN_CLEAN -> Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
        }
    }
}
