package com.example.scanner

import android.graphics.Bitmap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class EdgeDetectionOutput(
    val quad: ScanQuad,
    val confidence: Float,
)

/**
 * Pure on-device document quadrilateral edge detector designed for real-world camera frames
 * and captured photos (zero native .so or network dependencies).
 *
 * Pipeline:
 * 1. Area-averaged upright grayscale resampling (handles 0/90/180/270 deg + arbitrary YUV strides).
 * 2. Morphological closing (erases dark printed text/lines on light paper) and opening (for dark
 *    cards on bright surfaces) followed by 3x3 Gaussian smoothing.
 * 3. Dual candidate generation:
 *    - Cue A: Directional Sobel + Non-Maximum Suppression + Weighted Hough Line voting (±36 deg)
 *      + weighted PCA line refitting + 4-line perspective intersection.
 *    - Cue B: Adaptive Otsu & border-contrast foreground segmentation + connected-component contour
 *      + Andrew's monotone-chain convex hull + max-area 4-corner fit + Sobel edge snapping.
 * 4. Unified physical quad scoring (per-side directional edge support, consistent inside/outside
 *    contrast polarity, corner angle plausibility, and area weighting).
 */
object DocumentEdgeDetector {

    private const val ANALYSIS_TARGET_MAX = 200
    private const val ANGLE_STEPS = 37 // -36..+36 degrees in 2-degree steps

    // Precomputed sin/cos tables for -36..+36 degrees (step 2 deg)
    private val COS_TABLE = FloatArray(ANGLE_STEPS) { i ->
        cos((-36 + i * 2) * PI / 180.0).toFloat()
    }
    private val SIN_TABLE = FloatArray(ANGLE_STEPS) { i ->
        sin((-36 + i * 2) * PI / 180.0).toFloat()
    }

    fun detectDocumentQuadFromLuma(
        yPlane: ByteArray,
        planeWidth: Int,
        planeHeight: Int,
        rowStride: Int,
        pixelStride: Int,
        rotationDegrees: Int,
    ): EdgeDetectionOutput? {
        if (planeWidth <= 16 || planeHeight <= 16 || yPlane.isEmpty()) return null
        if (rowStride <= 0 || pixelStride <= 0) return null

        val normRot = ((rotationDegrees % 360) + 360) % 360
        val uprightW = if (normRot == 90 || normRot == 270) planeHeight else planeWidth
        val uprightH = if (normRot == 90 || normRot == 270) planeWidth else planeHeight
        val scale = min(1f, ANALYSIS_TARGET_MAX.toFloat() / max(uprightW, uprightH).toFloat())
        val dstW = max(48, (uprightW * scale).roundToInt())
        val dstH = max(48, (uprightH * scale).roundToInt())

        val useAreaSample = uprightW >= dstW * 2 && uprightH >= dstH * 2
        val gray = IntArray(dstW * dstH)

        fun sampleUpright(ux: Int, uy: Int): Int {
            val sx: Int
            val sy: Int
            when (normRot) {
                90 -> {
                    sx = uy.coerceIn(0, planeWidth - 1)
                    sy = (planeHeight - 1 - ux).coerceIn(0, planeHeight - 1)
                }
                180 -> {
                    sx = (planeWidth - 1 - ux).coerceIn(0, planeWidth - 1)
                    sy = (planeHeight - 1 - uy).coerceIn(0, planeHeight - 1)
                }
                270 -> {
                    sx = (planeWidth - 1 - uy).coerceIn(0, planeWidth - 1)
                    sy = ux.coerceIn(0, planeHeight - 1)
                }
                else -> {
                    sx = ux.coerceIn(0, planeWidth - 1)
                    sy = uy.coerceIn(0, planeHeight - 1)
                }
            }
            val idx = sy * rowStride + sx * pixelStride
            return if (idx in yPlane.indices) yPlane[idx].toInt() and 0xFF else 0
        }

        val maxUx = max(1, uprightW - 1)
        val maxUy = max(1, uprightH - 1)
        val denomX = max(1, dstW - 1)
        val denomY = max(1, dstH - 1)

        if (useAreaSample) {
            val stepX = max(1, uprightW / (dstW * 2))
            val stepY = max(1, uprightH / (dstH * 2))
            for (dy in 0 until dstH) {
                val uy = (dy * maxUy) / denomY
                val uy2 = min(maxUy, uy + stepY)
                val rowOff = dy * dstW
                for (dx in 0 until dstW) {
                    val ux = (dx * maxUx) / denomX
                    val ux2 = min(maxUx, ux + stepX)
                    val s = sampleUpright(ux, uy) +
                        sampleUpright(ux2, uy) +
                        sampleUpright(ux, uy2) +
                        sampleUpright(ux2, uy2)
                    gray[rowOff + dx] = s shr 2
                }
            }
        } else {
            for (dy in 0 until dstH) {
                val uy = (dy * maxUy) / denomY
                val rowOff = dy * dstW
                for (dx in 0 until dstW) {
                    val ux = (dx * maxUx) / denomX
                    gray[rowOff + dx] = sampleUpright(ux, uy)
                }
            }
        }
        return detectFromGrayscale(gray, dstW, dstH)
    }

    fun detectDocumentQuadFromBitmap(bitmap: Bitmap): EdgeDetectionOutput? {
        if (bitmap.isRecycled || bitmap.width < 32 || bitmap.height < 32) return null
        val srcW = bitmap.width
        val srcH = bitmap.height
        val scale = min(1f, ANALYSIS_TARGET_MAX.toFloat() / max(srcW, srcH).toFloat())
        val dstW = max(48, (srcW * scale).roundToInt())
        val dstH = max(48, (srcH * scale).roundToInt())

        val scaled = if (dstW != srcW || dstH != srcH) {
            Bitmap.createScaledBitmap(bitmap, dstW, dstH, true)
        } else {
            bitmap
        }

        return try {
            val pixels = IntArray(dstW * dstH)
            scaled.getPixels(pixels, 0, dstW, 0, 0, dstW, dstH)
            val gray = IntArray(dstW * dstH)
            for (i in pixels.indices) {
                val p = pixels[i]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                gray[i] = (r * 30 + g * 59 + b * 11) / 100
            }
            detectFromGrayscale(gray, dstW, dstH)
        } finally {
            if (scaled !== bitmap) {
                scaled.recycle()
            }
        }
    }

    internal fun detectFromGrayscale(gray: IntArray, w: Int, h: Int): EdgeDetectionOutput? {
        if (w < 40 || h < 40 || gray.size != w * h) return null

        // Quick flat-frame rejection: reject blank walls before doing morphological/Hough work
        val lumaRange = computeRobustRange(gray)
        if (lumaRange < 14) return null

        val morphRadius = max(2, min(w, h) / 48)
        val closed = morphClose(gray, w, h, morphRadius)
        val closedSmooth = gaussian3x3(closed, w, h)
        val closedGrad = computeSobel(closedSmooth, w, h)

        val candidates = ArrayList<ScanQuad>(24)

        // Cue A1: Directional Hough lines on morphologically-closed image (best for light paper w/ text)
        candidates.addAll(generateHoughCandidates(closedGrad, w, h))

        // Cue B1: Otsu & border-contrast bright foreground segmentation -> convex hull 4-corner + edge snap
        candidates.addAll(generateRegionCandidates(closedSmooth, closedGrad, w, h, detectBright = true))

        var bestQuad: ScanQuad? = null
        var bestScore = 0f

        for (q in candidates) {
            val clamped = clampQuad(q)
            if (!isValidDocumentQuad(clamped)) continue
            val sc = scoreQuad(clamped, closedSmooth, closedGrad, w, h, expectBrightInterior = true)
            if (sc > bestScore) {
                bestScore = sc
                bestQuad = clamped
            }
        }

        // If light-paper pass did not find a high-confidence quad, also try dark-document-on-bright-surface
        if (bestScore < 0.72f) {
            val opened = morphOpen(gray, w, h, morphRadius)
            val openedSmooth = gaussian3x3(opened, w, h)
            val openedGrad = computeSobel(openedSmooth, w, h)

            val darkCandidates = ArrayList<ScanQuad>(16)
            darkCandidates.addAll(generateRegionCandidates(openedSmooth, openedGrad, w, h, detectBright = false))
            darkCandidates.addAll(generateHoughCandidates(openedGrad, w, h))

            for (q in darkCandidates) {
                val clamped = clampQuad(q)
                if (!isValidDocumentQuad(clamped)) continue
                val sc = scoreQuad(clamped, openedSmooth, openedGrad, w, h, expectBrightInterior = false)
                if (sc > bestScore) {
                    bestScore = sc
                    bestQuad = clamped
                }
            }
        }

        val winner = bestQuad ?: return null
        if (bestScore < 0.56f) return null
        return EdgeDetectionOutput(
            quad = winner,
            confidence = bestScore.coerceIn(0f, 1f),
        )
    }

    // ============================================================================================
    // Preprocessing: Separable Morphology, Gaussian, Sobel
    // ============================================================================================

    private fun computeRobustRange(gray: IntArray): Int {
        val hist = IntArray(256)
        for (v in gray) {
            hist[v.coerceIn(0, 255)]++
        }
        val total = gray.size
        val lowTarget = (total * 0.02f).roundToInt()
        val highTarget = (total * 0.98f).roundToInt()
        var acc = 0
        var pLow = 0
        var pHigh = 255
        var foundLow = false
        for (i in 0..255) {
            acc += hist[i]
            if (!foundLow && acc >= lowTarget) {
                pLow = i
                foundLow = true
            }
            if (acc >= highTarget) {
                pHigh = i
                break
            }
        }
        return pHigh - pLow
    }

    private fun morphClose(src: IntArray, w: Int, h: Int, radius: Int): IntArray {
        val dilated = morphFilter(src, w, h, radius, isDilate = true)
        return morphFilter(dilated, w, h, radius, isDilate = false)
    }

    private fun morphOpen(src: IntArray, w: Int, h: Int, radius: Int): IntArray {
        val eroded = morphFilter(src, w, h, radius, isDilate = false)
        return morphFilter(eroded, w, h, radius, isDilate = true)
    }

    private fun morphFilter(src: IntArray, w: Int, h: Int, radius: Int, isDilate: Boolean): IntArray {
        val tmp = IntArray(w * h)
        val out = IntArray(w * h)
        // Horizontal pass
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val x0 = max(0, x - radius)
                val x1 = min(w - 1, x + radius)
                var best = src[row + x0]
                if (isDilate) {
                    for (kx in x0 + 1..x1) {
                        val v = src[row + kx]
                        if (v > best) best = v
                    }
                } else {
                    for (kx in x0 + 1..x1) {
                        val v = src[row + kx]
                        if (v < best) best = v
                    }
                }
                tmp[row + x] = best
            }
        }
        // Vertical pass
        for (y in 0 until h) {
            val y0 = max(0, y - radius)
            val y1 = min(h - 1, y + radius)
            val row = y * w
            for (x in 0 until w) {
                var best = tmp[y0 * w + x]
                if (isDilate) {
                    for (ky in y0 + 1..y1) {
                        val v = tmp[ky * w + x]
                        if (v > best) best = v
                    }
                } else {
                    for (ky in y0 + 1..y1) {
                        val v = tmp[ky * w + x]
                        if (v < best) best = v
                    }
                }
                out[row + x] = best
            }
        }
        return out
    }

    private fun gaussian3x3(src: IntArray, w: Int, h: Int): IntArray {
        val out = src.copyOf()
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val sum =
                    src[row - w + x - 1] + 2 * src[row - w + x] + src[row - w + x + 1] +
                        2 * src[row + x - 1] + 4 * src[row + x] + 2 * src[row + x + 1] +
                        src[row + w + x - 1] + 2 * src[row + w + x] + src[row + w + x + 1]
                out[row + x] = sum shr 4
            }
        }
        return out
    }

    private class SobelMap(
        val gx: IntArray,
        val gy: IntArray,
        val mag: IntArray,
    )

    private fun computeSobel(src: IntArray, w: Int, h: Int): SobelMap {
        val gx = IntArray(w * h)
        val gy = IntArray(w * h)
        val mag = IntArray(w * h)
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val tl = src[row - w + x - 1]
                val tc = src[row - w + x]
                val tr = src[row - w + x + 1]
                val ml = src[row + x - 1]
                val mr = src[row + x + 1]
                val bl = src[row + w + x - 1]
                val bc = src[row + w + x]
                val br = src[row + w + x + 1]

                val dx = -tl + tr - 2 * ml + 2 * mr - bl + br
                val dy = -tl - 2 * tc - tr + bl + 2 * bc + br
                val ax = abs(dx)
                val ay = abs(dy)
                val hi = max(ax, ay)
                val lo = min(ax, ay)
                gx[row + x] = dx
                gy[row + x] = dy
                // Fast Euclidean magnitude approximation: max + 0.414 * min
                mag[row + x] = hi + ((lo * 414) / 1000)
            }
        }
        return SobelMap(gx, gy, mag)
    }

    // ============================================================================================
    // Cue A: Directional NMS + Weighted Hough Line Transform + PCA Refit
    // ============================================================================================

    private data class Line2D(val a: Float, val b: Float, val c: Float)

    private data class HoughLine(
        val line: Line2D,
        val meanPos: Float,
        val votes: Float,
    )

    private fun generateHoughCandidates(sobel: SobelMap, w: Int, h: Int): List<ScanQuad> {
        val horizPtsX = IntArray(w * h / 4 + 64)
        val horizPtsY = IntArray(w * h / 4 + 64)
        val horizPtsS = IntArray(w * h / 4 + 64)
        var horizCount = 0

        val vertPtsX = IntArray(w * h / 4 + 64)
        val vertPtsY = IntArray(w * h / 4 + 64)
        val vertPtsS = IntArray(w * h / 4 + 64)
        var vertCount = 0

        val histH = IntArray(256)
        val histV = IntArray(256)

        val border = 2
        for (y in border until h - border) {
            val row = y * w
            for (x in border until w - border) {
                val idx = row + x
                val agx = abs(sobel.gx[idx])
                val agy = abs(sobel.gy[idx])

                // Horizontal edge ridge (vertical gradient local maximum)
                if (agy >= 20 && agy > agx * 1.15f) {
                    val prev = abs(sobel.gy[idx - w])
                    val next = abs(sobel.gy[idx + w])
                    if (agy >= prev && agy > next) {
                        histH[min(255, agy shr 2)]++
                        if (horizCount < horizPtsX.size) {
                            horizPtsX[horizCount] = x
                            horizPtsY[horizCount] = y
                            horizPtsS[horizCount] = agy
                            horizCount++
                        }
                    }
                }
                // Vertical edge ridge (horizontal gradient local maximum)
                if (agx >= 20 && agx > agy * 1.15f) {
                    val prev = abs(sobel.gx[idx - 1])
                    val next = abs(sobel.gx[idx + 1])
                    if (agx >= prev && agx > next) {
                        histV[min(255, agx shr 2)]++
                        if (vertCount < vertPtsX.size) {
                            vertPtsX[vertCount] = x
                            vertPtsY[vertCount] = y
                            vertPtsS[vertCount] = agx
                            vertCount++
                        }
                    }
                }
            }
        }

        if (horizCount < 16 || vertCount < 16) return emptyList()

        val threshH = max(24, percentileFromHist(histH, horizCount, 0.45f) shl 2)
        val threshV = max(24, percentileFromHist(histV, vertCount, 0.45f) shl 2)

        val horizLines = extractHoughLines(
            ptsX = horizPtsX,
            ptsY = horizPtsY,
            ptsS = horizPtsS,
            count = horizCount,
            minStrength = threshH,
            w = w,
            h = h,
            isHorizontal = true,
            maxLines = 6,
        )
        val vertLines = extractHoughLines(
            ptsX = vertPtsX,
            ptsY = vertPtsY,
            ptsS = vertPtsS,
            count = vertCount,
            minStrength = threshV,
            w = w,
            h = h,
            isHorizontal = false,
            maxLines = 6,
        )

        if (horizLines.size < 2 || vertLines.size < 2) return emptyList()

        val minSpanY = h * 0.18f
        val minSpanX = w * 0.18f
        val result = ArrayList<ScanQuad>(24)

        for (i in 0 until horizLines.size) {
            for (j in i + 1 until horizLines.size) {
                val (top, bot) = if (horizLines[i].meanPos < horizLines[j].meanPos) {
                    horizLines[i] to horizLines[j]
                } else {
                    horizLines[j] to horizLines[i]
                }
                if (bot.meanPos - top.meanPos < minSpanY) continue

                for (k in 0 until vertLines.size) {
                    for (m in k + 1 until vertLines.size) {
                        val (left, right) = if (vertLines[k].meanPos < vertLines[m].meanPos) {
                            vertLines[k] to vertLines[m]
                        } else {
                            vertLines[m] to vertLines[k]
                        }
                        if (right.meanPos - left.meanPos < minSpanX) continue

                        val tlPx = intersectLines(top.line, left.line) ?: continue
                        val trPx = intersectLines(top.line, right.line) ?: continue
                        val brPx = intersectLines(bot.line, right.line) ?: continue
                        val blPx = intersectLines(bot.line, left.line) ?: continue

                        result.add(
                            ScanQuad(
                                topLeft = ScanPoint(tlPx.first / w, tlPx.second / h),
                                topRight = ScanPoint(trPx.first / w, trPx.second / h),
                                bottomRight = ScanPoint(brPx.first / w, brPx.second / h),
                                bottomLeft = ScanPoint(blPx.first / w, blPx.second / h),
                            ),
                        )
                    }
                }
            }
        }
        return result
    }

    private fun percentileFromHist(hist: IntArray, total: Int, fraction: Float): Int {
        val target = (total * fraction).roundToInt()
        var acc = 0
        for (i in hist.indices) {
            acc += hist[i]
            if (acc >= target) return i
        }
        return hist.lastIndex
    }

    private fun extractHoughLines(
        ptsX: IntArray,
        ptsY: IntArray,
        ptsS: IntArray,
        count: Int,
        minStrength: Int,
        w: Int,
        h: Int,
        isHorizontal: Boolean,
        maxLines: Int,
    ): List<HoughLine> {
        val diag = hypot(w.toFloat(), h.toFloat()).roundToInt() + 4
        val rhoOffset = diag
        val rhoBins = diag * 2 + 1
        val acc = FloatArray(ANGLE_STEPS * rhoBins)

        val normFactor = max(24f, minStrength.toFloat())
        for (i in 0 until count) {
            val s = ptsS[i]
            if (s < minStrength) continue
            val x = ptsX[i].toFloat()
            val y = ptsY[i].toFloat()
            val weight = min(3.0f, s.toFloat() / normFactor)
            for (aIdx in 0 until ANGLE_STEPS) {
                val rho = if (isHorizontal) {
                    -x * SIN_TABLE[aIdx] + y * COS_TABLE[aIdx]
                } else {
                    x * COS_TABLE[aIdx] + y * SIN_TABLE[aIdx]
                }
                val rBin = rho.roundToInt() + rhoOffset
                if (rBin in 1 until rhoBins - 1) {
                    val base = aIdx * rhoBins + rBin
                    acc[base] += weight
                    acc[base - 1] += weight * 0.45f
                    acc[base + 1] += weight * 0.45f
                }
            }
        }

        // Extract top non-overlapping peaks
        val minRhoSep = max(6f, min(w, h) * 0.08f)
        val minVote = (if (isHorizontal) w else h) * 0.16f
        val peaks = ArrayList<HoughLine>(maxLines)
        val suppressed = BooleanArray(ANGLE_STEPS * rhoBins)

        val cx = w * 0.5f
        val cy = h * 0.5f

        for (p in 0 until maxLines * 2) {
            if (peaks.size >= maxLines) break
            var bestVal = minVote
            var bestA = -1
            var bestR = -1
            for (aIdx in 0 until ANGLE_STEPS) {
                val base = aIdx * rhoBins
                for (rBin in 0 until rhoBins) {
                    val idx = base + rBin
                    if (suppressed[idx]) continue
                    val v = acc[idx]
                    if (v > bestVal) {
                        bestVal = v
                        bestA = aIdx
                        bestR = rBin
                    }
                }
            }
            if (bestA < 0) break

            // Suppress local neighborhood in (angle, rho) space
            for (da in -4..4) {
                val na = bestA + da
                if (na !in 0 until ANGLE_STEPS) continue
                val base = na * rhoBins
                val rRange = minRhoSep.roundToInt()
                val r0 = max(0, bestR - rRange)
                val r1 = min(rhoBins - 1, bestR + rRange)
                for (nr in r0..r1) {
                    suppressed[base + nr] = true
                }
            }

            val rho = (bestR - rhoOffset).toFloat()
            val initLine = if (isHorizontal) {
                Line2D(-SIN_TABLE[bestA], COS_TABLE[bestA], -rho)
            } else {
                Line2D(COS_TABLE[bestA], SIN_TABLE[bestA], -rho)
            }

            // Sub-pixel weighted PCA refit against nearby edge points
            val refined = refitLineWeightedPca(
                initLine = initLine,
                ptsX = ptsX,
                ptsY = ptsY,
                ptsS = ptsS,
                count = count,
                minStrength = minStrength,
                tol = 2.6f,
                isHorizontal = isHorizontal,
                minSpanPx = (if (isHorizontal) w else h) * 0.16f,
            ) ?: continue

            val meanPos = if (isHorizontal) {
                if (abs(refined.b) > 1e-3f) -(refined.a * cx + refined.c) / refined.b else cy
            } else {
                if (abs(refined.a) > 1e-3f) -(refined.b * cy + refined.c) / refined.a else cx
            }

            // Avoid duplicate lines with nearly identical center intersection and slope
            val isDup = peaks.any { existing ->
                abs(existing.meanPos - meanPos) < minRhoSep &&
                    abs(existing.line.a * refined.a + existing.line.b * refined.b) > 0.96f
            }
            if (!isDup) {
                peaks.add(HoughLine(refined, meanPos, bestVal))
            }
        }
        return peaks
    }

    private fun refitLineWeightedPca(
        initLine: Line2D,
        ptsX: IntArray,
        ptsY: IntArray,
        ptsS: IntArray,
        count: Int,
        minStrength: Int,
        tol: Float,
        isHorizontal: Boolean,
        minSpanPx: Float,
    ): Line2D? {
        var sumW = 0.0
        var sumX = 0.0
        var sumY = 0.0
        var minAlong = Float.MAX_VALUE
        var maxAlong = -Float.MAX_VALUE
        var inliers = 0

        for (i in 0 until count) {
            val s = ptsS[i]
            if (s < minStrength) continue
            val x = ptsX[i].toFloat()
            val y = ptsY[i].toFloat()
            val d = abs(initLine.a * x + initLine.b * y + initLine.c)
            if (d <= tol) {
                val wgt = s.toDouble()
                sumW += wgt
                sumX += wgt * x
                sumY += wgt * y
                val along = if (isHorizontal) x else y
                if (along < minAlong) minAlong = along
                if (along > maxAlong) maxAlong = along
                inliers++
            }
        }
        if (inliers < 8 || sumW <= 0.0 || (maxAlong - minAlong) < minSpanPx) return null

        val mx = sumX / sumW
        val my = sumY / sumW
        var sxx = 0.0
        var syy = 0.0
        var sxy = 0.0

        for (i in 0 until count) {
            val s = ptsS[i]
            if (s < minStrength) continue
            val x = ptsX[i].toFloat()
            val y = ptsY[i].toFloat()
            val d = abs(initLine.a * x + initLine.b * y + initLine.c)
            if (d <= tol) {
                val wgt = s.toDouble()
                val dx = x - mx
                val dy = y - my
                sxx += wgt * dx * dx
                syy += wgt * dy * dy
                sxy += wgt * dx * dy
            }
        }

        // Eigenvector of smallest eigenvalue of 2x2 covariance matrix gives the line normal (a, b)
        val trace = sxx + syy
        val diff = sxx - syy
        val root = sqrt(diff * diff + 4.0 * sxy * sxy)
        val lambdaMin = (trace - root) * 0.5
        var nx = sxy
        var ny = lambdaMin - sxx
        var norm = hypot(nx, ny)
        if (norm < 1e-6) {
            nx = lambdaMin - syy
            ny = sxy
            norm = hypot(nx, ny)
        }
        if (norm < 1e-6) return initLine

        val a = (nx / norm).toFloat()
        val b = (ny / norm).toFloat()
        val c = -(a * mx.toFloat() + b * my.toFloat())

        // Verify orientation matches expected horizontal/vertical category (<= 40 deg tilt)
        if (isHorizontal && abs(a) > abs(b) * 0.85f) return null
        if (!isHorizontal && abs(b) > abs(a) * 0.85f) return null

        return Line2D(a, b, c)
    }

    // ============================================================================================
    // Cue B: Adaptive Foreground Segmentation -> Connected Component -> Convex Hull -> 4-Corner Fit
    // ============================================================================================

    private fun generateRegionCandidates(
        smooth: IntArray,
        sobel: SobelMap,
        w: Int,
        h: Int,
        detectBright: Boolean,
    ): List<ScanQuad> {
        val masks = ArrayList<BooleanArray>(2)

        // Mask 1: Otsu bimodal threshold
        val otsuThresh = computeOtsuThreshold(smooth)
        if (otsuThresh != null) {
            val mask = BooleanArray(w * h)
            if (detectBright) {
                for (i in smooth.indices) mask[i] = smooth[i] >= otsuThresh
            } else {
                for (i in smooth.indices) mask[i] = smooth[i] <= otsuThresh
            }
            masks.add(mask)
        }

        // Mask 2: Border-sampled background contrast threshold
        val (bgMedian, bgMad) = computeBorderStats(smooth, w, h)
        val delta = max(16f, bgMad * 2.4f)
        val borderMask = BooleanArray(w * h)
        if (detectBright) {
            val thresh = (bgMedian + delta).roundToInt()
            for (i in smooth.indices) borderMask[i] = smooth[i] >= thresh
        } else {
            val thresh = (bgMedian - delta).roundToInt()
            for (i in smooth.indices) borderMask[i] = smooth[i] <= thresh
        }
        masks.add(borderMask)

        val candidates = ArrayList<ScanQuad>(4)
        for (mask in masks) {
            val quad = extractBestQuadFromMask(mask, sobel, w, h)
            if (quad != null) {
                candidates.add(quad)
                val snapped = snapQuadToSobelEdges(quad, sobel, w, h)
                if (snapped != null) {
                    candidates.add(snapped)
                }
            }
        }
        return candidates
    }

    private fun computeOtsuThreshold(gray: IntArray): Int? {
        val hist = IntArray(256)
        var totalSum = 0.0
        for (v in gray) {
            val c = v.coerceIn(0, 255)
            hist[c]++
            totalSum += c
        }
        val total = gray.size.toDouble()
        var wB = 0.0
        var sumB = 0.0
        var bestVar = -1.0
        var bestT = -1
        var bestMeanDiff = 0.0

        for (t in 0..254) {
            wB += hist[t]
            if (wB <= 0.0) continue
            val wF = total - wB
            if (wF <= 0.0) break
            sumB += t * hist[t]
            val mB = sumB / wB
            val mF = (totalSum - sumB) / wF
            val diff = mF - mB
            val betweenVar = wB * wF * diff * diff
            if (betweenVar > bestVar) {
                bestVar = betweenVar
                bestT = t
                bestMeanDiff = abs(diff)
            }
        }
        return if (bestT in 10..245 && bestMeanDiff >= 18.0) bestT else null
    }

    private fun computeBorderStats(gray: IntArray, w: Int, h: Int): Pair<Float, Float> {
        val ring = max(2, min(w, h) / 36)
        val samples = ArrayList<Int>(2 * (w + h) * ring)
        for (y in 0 until h) {
            val row = y * w
            if (y < ring || y >= h - ring) {
                for (x in 0 until w step 2) samples.add(gray[row + x])
            } else {
                for (x in 0 until ring) samples.add(gray[row + x])
                for (x in w - ring until w) samples.add(gray[row + x])
            }
        }
        if (samples.isEmpty()) return 128f to 10f
        samples.sort()
        val median = samples[samples.size / 2].toFloat()
        val devs = IntArray(samples.size) { abs(samples[it] - median.roundToInt()) }
        devs.sort()
        val mad = devs[devs.size / 2].toFloat()
        return median to mad
    }

    private fun extractBestQuadFromMask(
        mask: BooleanArray,
        sobel: SobelMap,
        w: Int,
        h: Int,
    ): ScanQuad? {
        val visited = BooleanArray(w * h)
        val queue = IntArray(w * h)
        val totalPixels = (w * h).toFloat()
        val minArea = (totalPixels * 0.10f).roundToInt()
        val maxArea = (totalPixels * 0.94f).roundToInt()
        val framePerimeter = 2 * (w + h)

        var bestBoundary: List<Pair<Float, Float>>? = null
        var bestCompScore = 0f

        for (start in mask.indices) {
            if (!mask[start] || visited[start]) continue
            var head = 0
            var tail = 0
            queue[tail++] = start
            visited[start] = true

            var area = 0
            var borderTouches = 0
            val boundary = ArrayList<Pair<Float, Float>>(256)

            while (head < tail) {
                val idx = queue[head++]
                val x = idx % w
                val y = idx / w
                area++

                val onFrameBorder = x <= 1 || x >= w - 2 || y <= 1 || y >= h - 2
                if (onFrameBorder) borderTouches++

                var isBoundary = onFrameBorder
                // 4-neighbors
                if (x > 0) {
                    val n = idx - 1
                    if (!mask[n]) isBoundary = true else if (!visited[n]) {
                        visited[n] = true
                        queue[tail++] = n
                    }
                }
                if (x + 1 < w) {
                    val n = idx + 1
                    if (!mask[n]) isBoundary = true else if (!visited[n]) {
                        visited[n] = true
                        queue[tail++] = n
                    }
                }
                if (y > 0) {
                    val n = idx - w
                    if (!mask[n]) isBoundary = true else if (!visited[n]) {
                        visited[n] = true
                        queue[tail++] = n
                    }
                }
                if (y + 1 < h) {
                    val n = idx + w
                    if (!mask[n]) isBoundary = true else if (!visited[n]) {
                        visited[n] = true
                        queue[tail++] = n
                    }
                }

                if (isBoundary) {
                    boundary.add(x.toFloat() to y.toFloat())
                }
            }

            if (area !in minArea..maxArea || boundary.size < 20) continue
            // Reject background mask that wraps most of the frame perimeter
            if (borderTouches > framePerimeter * 0.62f) continue

            val hull = convexHull(boundary)
            if (hull.size < 4) continue
            val hullArea = polygonArea(hull)
            if (hullArea <= 1f) continue
            val solidity = area.toFloat() / hullArea
            if (solidity < 0.64f) continue

            val compScore = (area.toFloat() / totalPixels) * solidity
            if (compScore > bestCompScore) {
                bestCompScore = compScore
                bestBoundary = hull
            }
        }

        val hull = bestBoundary ?: return null
        val corners = fitFourCornersFromHull(hull) ?: return null
        val ordered = orderCornersClockwise(corners)
        return ScanQuad(
            topLeft = ScanPoint(ordered[0].first / w, ordered[0].second / h),
            topRight = ScanPoint(ordered[1].first / w, ordered[1].second / h),
            bottomRight = ScanPoint(ordered[2].first / w, ordered[2].second / h),
            bottomLeft = ScanPoint(ordered[3].first / w, ordered[3].second / h),
        )
    }

    /**
     * Andrew's monotone chain 2D convex hull. Returns hull vertices in CCW/CW order without repeat.
     */
    private fun convexHull(points: List<Pair<Float, Float>>): List<Pair<Float, Float>> {
        if (points.size <= 3) return points
        val sorted = points.sortedWith(compareBy<Pair<Float, Float>>({ it.first }, { it.second }))
        val lower = ArrayList<Pair<Float, Float>>(sorted.size)
        for (p in sorted) {
            while (lower.size >= 2 && cross2D(lower[lower.size - 2], lower[lower.size - 1], p) <= 0f) {
                lower.removeAt(lower.lastIndex)
            }
            lower.add(p)
        }
        val upper = ArrayList<Pair<Float, Float>>(sorted.size)
        for (i in sorted.lastIndex downTo 0) {
            val p = sorted[i]
            while (upper.size >= 2 && cross2D(upper[upper.size - 2], upper[upper.size - 1], p) <= 0f) {
                upper.removeAt(upper.lastIndex)
            }
            upper.add(p)
        }
        lower.removeAt(lower.lastIndex)
        upper.removeAt(upper.lastIndex)
        lower.addAll(upper)
        return lower
    }

    private fun cross2D(o: Pair<Float, Float>, a: Pair<Float, Float>, b: Pair<Float, Float>): Float {
        return (a.first - o.first) * (b.second - o.second) - (a.second - o.second) * (b.first - o.first)
    }

    private fun polygonArea(poly: List<Pair<Float, Float>>): Float {
        var area2 = 0f
        val n = poly.size
        for (i in 0 until n) {
            val p0 = poly[i]
            val p1 = poly[(i + 1) % n]
            area2 += p0.first * p1.second - p1.first * p0.second
        }
        return abs(area2) * 0.5f
    }

    /**
     * Finds the maximum-area 4-vertex quadrilateral inscribed in a convex hull.
     * For every diagonal (i, j) on the hull, finds the farthest vertex on each side in O(m)
     * -> total O(m^2) where m is typically 15..45 vertices (<0.2 ms!).
     */
    private fun fitFourCornersFromHull(hull: List<Pair<Float, Float>>): List<Pair<Float, Float>>? {
        val m = hull.size
        if (m < 4) return null
        if (m == 4) return hull

        var bestArea = -1f
        var b0 = 0
        var b1 = 1
        var b2 = 2
        var b3 = 3

        for (i in 0 until m) {
            val pi = hull[i]
            for (j in i + 2 until m) {
                if (i == 0 && j == m - 1) continue
                val pj = hull[j]

                // Best vertex between i+1..j-1
                var maxLeft = -1f
                var bestA = -1
                for (a in i + 1 until j) {
                    val area = abs(cross2D(pi, pj, hull[a]))
                    if (area > maxLeft) {
                        maxLeft = area
                        bestA = a
                    }
                }

                // Best vertex between j+1..m-1 and 0..i-1
                var maxRight = -1f
                var bestB = -1
                for (b in j + 1 until m) {
                    val area = abs(cross2D(pi, pj, hull[b]))
                    if (area > maxRight) {
                        maxRight = area
                        bestB = b
                    }
                }
                for (b in 0 until i) {
                    val area = abs(cross2D(pi, pj, hull[b]))
                    if (area > maxRight) {
                        maxRight = area
                        bestB = b
                    }
                }

                if (bestA >= 0 && bestB >= 0) {
                    val totalArea = maxLeft + maxRight
                    if (totalArea > bestArea) {
                        bestArea = totalArea
                        b0 = i
                        b1 = bestA
                        b2 = j
                        b3 = bestB
                    }
                }
            }
        }
        if (bestArea <= 1f) return null
        return listOf(hull[b0], hull[b1], hull[b2], hull[b3])
    }

    private fun orderCornersClockwise(pts: List<Pair<Float, Float>>): List<Pair<Float, Float>> {
        val cx = pts.sumOf { it.first.toDouble() }.toFloat() / 4f
        val cy = pts.sumOf { it.second.toDouble() }.toFloat() / 4f
        // Sort clockwise in image coordinates (y downwards): atan2(y - cy, x - cx) ascending
        val sorted = pts.sortedBy { kotlin.math.atan2((it.second - cy).toDouble(), (it.first - cx).toDouble()) }
        // Rotate list so Top-Left (minimum x + y) is index 0
        var tlIdx = 0
        var minSum = Float.MAX_VALUE
        for (i in sorted.indices) {
            val s = sorted[i].first + sorted[i].second
            if (s < minSum) {
                minSum = s
                tlIdx = i
            }
        }
        return List(4) { i -> sorted[(tlIdx + i) % 4] }
    }

    /**
     * Refines a region-derived quad by snapping each of its 4 edges onto the strongest nearby
     * directional Sobel gradient ridge within ±4 px and re-intersecting the 4 refined lines.
     */
    private fun snapQuadToSobelEdges(
        quad: ScanQuad,
        sobel: SobelMap,
        w: Int,
        h: Int,
    ): ScanQuad? {
        val corners = listOf(
            quad.topLeft.x * w to quad.topLeft.y * h,
            quad.topRight.x * w to quad.topRight.y * h,
            quad.bottomRight.x * w to quad.bottomRight.y * h,
            quad.bottomLeft.x * w to quad.bottomLeft.y * h,
        )
        val lines = ArrayList<Line2D>(4)
        for (e in 0 until 4) {
            val p0 = corners[e]
            val p1 = corners[(e + 1) % 4]
            val dx = p1.first - p0.first
            val dy = p1.second - p0.second
            val len = hypot(dx, dy)
            if (len < 12f) return null
            // Outward unit normal for clockwise polygon (y downward)
            val nx = dy / len
            val ny = -dx / len

            val samples = 24
            val ptsX = IntArray(samples)
            val ptsY = IntArray(samples)
            val ptsS = IntArray(samples)
            var count = 0

            for (s in 0 until samples) {
                val t = 0.10f + 0.80f * (s.toFloat() / (samples - 1).toFloat())
                val bx = p0.first + dx * t
                val by = p0.second + dy * t

                var bestGrad = 18f
                var bestX = -1
                var bestY = -1
                for (step in -4..4) {
                    val sx = (bx + nx * step).roundToInt()
                    val sy = (by + ny * step).roundToInt()
                    if (sx !in 2 until w - 2 || sy !in 2 until h - 2) continue
                    val idx = sy * w + sx
                    val proj = abs(sobel.gx[idx] * nx + sobel.gy[idx] * ny)
                    if (proj > bestGrad) {
                        bestGrad = proj
                        bestX = sx
                        bestY = sy
                    }
                }
                if (bestX >= 0) {
                    ptsX[count] = bestX
                    ptsY[count] = bestY
                    ptsS[count] = bestGrad.roundToInt()
                    count++
                }
            }

            if (count < 8) {
                // Keep original line for this side
                val a = -dy / len
                val b = dx / len
                val c = -(a * p0.first + b * p0.second)
                lines.add(Line2D(a, b, c))
            } else {
                val initA = -dy / len
                val initB = dx / len
                val initC = -(initA * p0.first + initB * p0.second)
                val isHorizontal = abs(dx) >= abs(dy)
                val refitted = refitLineWeightedPca(
                    initLine = Line2D(initA, initB, initC),
                    ptsX = ptsX,
                    ptsY = ptsY,
                    ptsS = ptsS,
                    count = count,
                    minStrength = 18,
                    tol = 3.5f,
                    isHorizontal = isHorizontal,
                    minSpanPx = len * 0.35f,
                ) ?: Line2D(initA, initB, initC)
                lines.add(refitted)
            }
        }

        val tl = intersectLines(lines[0], lines[3]) ?: return null
        val tr = intersectLines(lines[0], lines[1]) ?: return null
        val br = intersectLines(lines[2], lines[1]) ?: return null
        val bl = intersectLines(lines[2], lines[3]) ?: return null
        return ScanQuad(
            topLeft = ScanPoint(tl.first / w, tl.second / h),
            topRight = ScanPoint(tr.first / w, tr.second / h),
            bottomRight = ScanPoint(br.first / w, br.second / h),
            bottomLeft = ScanPoint(bl.first / w, bl.second / h),
        )
    }

    // ============================================================================================
    // Unified Physical Quad Scoring & Geometric Validation
    // ============================================================================================

    private fun scoreQuad(
        quad: ScanQuad,
        smooth: IntArray,
        sobel: SobelMap,
        w: Int,
        h: Int,
        expectBrightInterior: Boolean,
    ): Float {
        val corners = listOf(
            quad.topLeft.x * w to quad.topLeft.y * h,
            quad.topRight.x * w to quad.topRight.y * h,
            quad.bottomRight.x * w to quad.bottomRight.y * h,
            quad.bottomLeft.x * w to quad.bottomLeft.y * h,
        )

        var minSideSupport = 1f
        var sumSideSupport = 0f
        var sumPolarity = 0f
        var polaritySamples = 0
        var sumStrength = 0f

        val samplesPerSide = 24
        val strongGradFloor = 28f

        for (e in 0 until 4) {
            val p0 = corners[e]
            val p1 = corners[(e + 1) % 4]
            val dx = p1.first - p0.first
            val dy = p1.second - p0.second
            val len = hypot(dx, dy)
            if (len < 12f) return 0f

            // Outward unit normal for clockwise polygon (y pointing downwards)
            val nx = dy / len
            val ny = -dx / len

            var supported = 0
            var sideStrength = 0f
            var validSamples = 0

            for (s in 0 until samplesPerSide) {
                val t = 0.08f + 0.84f * (s.toFloat() / (samplesPerSide - 1).toFloat())
                val bx = p0.first + dx * t
                val by = p0.second + dy * t

                var peak = 0f
                for (step in -2..2) {
                    val sx = (bx + nx * step).roundToInt()
                    val sy = (by + ny * step).roundToInt()
                    if (sx !in 1 until w - 1 || sy !in 1 until h - 1) continue
                    val idx = sy * w + sx
                    val proj = abs(sobel.gx[idx] * nx + sobel.gy[idx] * ny)
                    if (proj > peak) peak = proj
                }

                validSamples++
                if (peak >= strongGradFloor) {
                    supported++
                    sideStrength += min(1f, peak / 140f)
                }

                // Sample 4 px inside vs 4 px outside along normal to verify consistent contrast polarity
                val inX = (bx - nx * 4f).roundToInt().coerceIn(0, w - 1)
                val inY = (by - ny * 4f).roundToInt().coerceIn(0, h - 1)
                val outX = (bx + nx * 4f).roundToInt().coerceIn(0, w - 1)
                val outY = (by + ny * 4f).roundToInt().coerceIn(0, h - 1)
                val diff = smooth[inY * w + inX] - smooth[outY * w + outX]
                val expectedDiff = if (expectBrightInterior) diff else -diff
                polaritySamples++
                if (expectedDiff >= 10) {
                    sumPolarity += 1f
                } else if (expectedDiff >= 4) {
                    sumPolarity += 0.45f
                }
            }

            if (validSamples == 0) return 0f
            val support = supported.toFloat() / validSamples.toFloat()
            if (support < minSideSupport) minSideSupport = support
            sumSideSupport += support
            sumStrength += sideStrength / validSamples.toFloat()
        }

        val avgSideSupport = sumSideSupport / 4f
        val avgStrength = sumStrength / 4f
        val polarityRatio = if (polaritySamples > 0) sumPolarity / polaritySamples.toFloat() else 0f

        // Every single side must have meaningful real edge evidence
        if (minSideSupport < 0.42f || avgSideSupport < 0.54f) return 0f
        if (polarityRatio < 0.42f && avgSideSupport < 0.75f) return 0f

        val area = computeQuadArea(quad)
        // Mild preference for realistic document scale (avoids tiny inner text box beating full page)
        val areaFactor = (0.78f + 0.22f * min(1f, area / 0.55f))

        val rawScore =
            avgSideSupport * 0.44f +
                minSideSupport * 0.24f +
                polarityRatio * 0.20f +
                avgStrength * 0.12f

        return (rawScore * areaFactor).coerceIn(0f, 1f)
    }

    private fun intersectLines(l1: Line2D, l2: Line2D): Pair<Float, Float>? {
        val det = l1.a * l2.b - l2.a * l1.b
        if (abs(det) < 1e-4f) return null
        val x = (l1.b * l2.c - l2.b * l1.c) / det
        val y = (l2.a * l1.c - l1.a * l2.c) / det
        return x to y
    }

    private fun clampQuad(quad: ScanQuad): ScanQuad {
        return ScanQuad(
            topLeft = quad.topLeft.clamped(),
            topRight = quad.topRight.clamped(),
            bottomRight = quad.bottomRight.clamped(),
            bottomLeft = quad.bottomLeft.clamped(),
        )
    }

    private fun computeQuadArea(quad: ScanQuad): Float {
        val pts = quad.asList()
        var area2 = 0f
        for (i in 0 until 4) {
            val p0 = pts[i]
            val p1 = pts[(i + 1) % 4]
            area2 += (p0.x * p1.y - p1.x * p0.y)
        }
        return abs(area2) * 0.5f
    }

    internal fun isValidDocumentQuad(quad: ScanQuad): Boolean {
        val pts = quad.asList()
        if (pts.any { it.x !in -0.03f..1.03f || it.y !in -0.03f..1.03f }) return false

        // Convexity + interior corner angle check (42..138 deg)
        var positiveSign: Boolean? = null
        val edgeLengths = FloatArray(4)
        for (i in 0 until 4) {
            val p0 = pts[i]
            val p1 = pts[(i + 1) % 4]
            val p2 = pts[(i + 2) % 4]
            val v1x = p1.x - p0.x
            val v1y = p1.y - p0.y
            val v2x = p2.x - p1.x
            val v2y = p2.y - p1.y
            val len1 = hypot(v1x, v1y)
            val len2 = hypot(v2x, v2y)
            if (len1 < 0.16f || len2 < 0.16f) return false
            edgeLengths[i] = len1

            val cross = v1x * v2y - v1y * v2x
            if (abs(cross) < 0.002f) return false
            val isPos = cross > 0f
            if (positiveSign == null) {
                positiveSign = isPos
            } else if (positiveSign != isPos) {
                return false
            }

            // Interior angle cosine between -v1 and v2; reject extreme shear (<42 deg or >138 deg)
            val cosAngle = ((-v1x) * v2x + (-v1y) * v2y) / (len1 * len2)
            if (abs(cosAngle) > 0.74f) return false
        }

        // Opposite edge length symmetry under realistic perspective
        val horizRatio = min(edgeLengths[0], edgeLengths[2]) / max(edgeLengths[0], edgeLengths[2])
        val vertRatio = min(edgeLengths[1], edgeLengths[3]) / max(edgeLengths[1], edgeLengths[3])
        if (horizRatio < 0.42f || vertRatio < 0.42f) return false

        val area = computeQuadArea(quad)
        return area in 0.10f..0.95f
    }
}

/**
 * Tracks consecutive live detections in Auto Scan mode with EMA corner smoothing so the green
 * overlay glides smoothly and auto-capture fires only when the document quad stays steady.
 */
class ScanStabilityTracker(
    private val requiredStableFrames: Int = 5,
    private val maxCornerDelta: Float = 0.045f,
    private val minConfidence: Float = 0.54f,
    private val maxMissesBeforeReset: Int = 2,
    private val smoothingAlpha: Float = 0.45f,
) {
    private var lastQuad: ScanQuad? = null
    private var stableCount: Int = 0
    private var missCount: Int = 0
    private var lastAspectRatio: Float = 0.75f

    fun update(
        output: EdgeDetectionOutput?,
        frameAspectRatio: Float = lastAspectRatio,
    ): LiveDocumentDetection {
        if (frameAspectRatio > 0.1f) {
            lastAspectRatio = frameAspectRatio
        }
        if (output == null || output.confidence < minConfidence) {
            missCount++
            if (missCount >= maxMissesBeforeReset) {
                lastQuad = null
                stableCount = 0
            }
            return LiveDocumentDetection(
                quad = if (missCount < maxMissesBeforeReset) lastQuad else null,
                confidence = 0f,
                stabilityProgress = (stableCount.toFloat() / requiredStableFrames).coerceIn(0f, 1f),
                isReadyToCapture = false,
                frameAspectRatio = lastAspectRatio,
            )
        }

        missCount = 0
        val prev = lastQuad
        val raw = output.quad
        val smoothed: ScanQuad
        if (prev != null && prev.averageCornerDistanceTo(raw) <= maxCornerDelta) {
            stableCount++
            smoothed = prev.lerpTo(raw, smoothingAlpha)
        } else {
            stableCount = 1
            // Mild smoothing on jump only if close enough, else snap cleanly to new document
            smoothed = if (prev != null && prev.averageCornerDistanceTo(raw) <= maxCornerDelta * 2.2f) {
                prev.lerpTo(raw, 0.65f)
            } else {
                raw
            }
        }
        lastQuad = smoothed

        val progress = (stableCount.toFloat() / requiredStableFrames).coerceIn(0f, 1f)
        return LiveDocumentDetection(
            quad = smoothed,
            confidence = output.confidence,
            stabilityProgress = progress,
            isReadyToCapture = stableCount >= requiredStableFrames,
            frameAspectRatio = lastAspectRatio,
        )
    }

    fun reset() {
        lastQuad = null
        stableCount = 0
        missCount = 0
    }
}
