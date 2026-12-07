package com.example

import com.example.scanner.DocumentEdgeDetector
import com.example.scanner.EdgeDetectionOutput
import com.example.scanner.ScanPoint
import com.example.scanner.ScanQuad
import com.example.scanner.ScanStabilityTracker
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests exercising [DocumentEdgeDetector] and [ScanStabilityTracker] across
 * realistic camera scanner conditions: text-heavy documents, low-contrast desks, perspective
 * skew, off-center sheets, desk clutter, uneven illumination, dark cards, YUV rotations with
 * padded row strides, false-positive rejections, latency, and EMA stability tracking.
 */
class DocumentEdgeDetectorUnitTest {

    // -------------------------------------------------------------------------
    // Helpers for generating realistic synthetic grayscale & YUV camera scenes
    // -------------------------------------------------------------------------

    private data class Pt(val x: Float, val y: Float)

    private fun pointInConvexQuad(px: Float, py: Float, tl: Pt, tr: Pt, br: Pt, bl: Pt): Boolean {
        val pts = arrayOf(tl, tr, br, bl)
        var sign = 0
        for (i in 0 until 4) {
            val a = pts[i]
            val b = pts[(i + 1) % 4]
            val cross = (b.x - a.x) * (py - a.y) - (b.y - a.y) * (px - a.x)
            if (cross == 0f) continue
            val s = if (cross > 0f) 1 else -1
            if (sign == 0) {
                sign = s
            } else if (sign != s) {
                return false
            }
        }
        return true
    }

    private fun renderQuadScene(
        w: Int,
        h: Int,
        tl: Pt,
        tr: Pt,
        br: Pt,
        bl: Pt,
        bgValue: (Int, Int) -> Int,
        docValue: (Int, Int, Float, Float) -> Int,
    ): IntArray {
        val out = IntArray(w * h)
        val minX = min(min(tl.x, tr.x), min(br.x, bl.x))
        val maxX = max(max(tl.x, tr.x), max(br.x, bl.x))
        val minY = min(min(tl.y, tr.y), min(br.y, bl.y))
        val maxY = max(max(tl.y, tr.y), max(br.y, bl.y))
        val spanX = max(1f, maxX - minX)
        val spanY = max(1f, maxY - minY)

        for (y in 0 until h) {
            val rowOff = y * w
            for (x in 0 until w) {
                val inside = pointInConvexQuad(x + 0.5f, y + 0.5f, tl, tr, br, bl)
                val v = if (inside) {
                    val u = ((x - minX) / spanX).coerceIn(0f, 1f)
                    val vv = ((y - minY) / spanY).coerceIn(0f, 1f)
                    docValue(x, y, u, vv)
                } else {
                    bgValue(x, y)
                }
                out[rowOff + x] = v.coerceIn(0, 255)
            }
        }
        return out
    }

    private fun boxBlur3x3(src: IntArray, w: Int, h: Int): IntArray {
        val dst = src.copyOf()
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                var s = 0
                for (dy in -1..1) {
                    val r = (y + dy) * w
                    for (dx in -1..1) {
                        s += src[r + x + dx]
                    }
                }
                dst[row + x] = s / 9
            }
        }
        return dst
    }

    private fun assertQuadMatches(
        label: String,
        detected: EdgeDetectionOutput?,
        expectedTl: ScanPoint,
        expectedTr: ScanPoint,
        expectedBr: ScanPoint,
        expectedBl: ScanPoint,
        maxCornerErr: Float = 0.06f,
    ) {
        assertNotNull("$label: expected a detected document quad, got null", detected)
        val q = detected!!.quad
        assertTrue(
            "$label: quad must pass validity check, got $q",
            DocumentEdgeDetector.isValidDocumentQuad(q),
        )
        val eTl = hypot(q.topLeft.x - expectedTl.x, q.topLeft.y - expectedTl.y)
        val eTr = hypot(q.topRight.x - expectedTr.x, q.topRight.y - expectedTr.y)
        val eBr = hypot(q.bottomRight.x - expectedBr.x, q.bottomRight.y - expectedBr.y)
        val eBl = hypot(q.bottomLeft.x - expectedBl.x, q.bottomLeft.y - expectedBl.y)
        val worst = max(max(eTl, eTr), max(eBr, eBl))
        assertTrue(
            "$label: corner error too large (worst=$worst, limit=$maxCornerErr). " +
                "Detected=$q Expected=($expectedTl, $expectedTr, $expectedBr, $expectedBl), " +
                "conf=${detected.confidence}",
            worst <= maxCornerErr,
        )
    }

    /**
     * Packs an upright grayscale image (uprightW x uprightH) into a raw CameraX Y-plane buffer
     * whose sensor needs [rotationDegrees] clockwise to appear upright, with an arbitrary
     * padded [rowStride].
     */
    private fun packUprightIntoRotatedYPlane(
        upright: IntArray,
        uprightW: Int,
        uprightH: Int,
        rotationDegrees: Int,
        rowStridePadding: Int = 64,
    ): QuadYuvFrame {
        val normRot = ((rotationDegrees % 360) + 360) % 360
        val planeW = if (normRot == 90 || normRot == 270) uprightH else uprightW
        val planeH = if (normRot == 90 || normRot == 270) uprightW else uprightH
        val rowStride = planeW + rowStridePadding
        val bytes = ByteArray(planeH * rowStride) { 0x7F.toByte() }

        for (uy in 0 until uprightH) {
            for (ux in 0 until uprightW) {
                val sx: Int
                val sy: Int
                when (normRot) {
                    90 -> {
                        sx = uy
                        sy = planeH - 1 - ux
                    }
                    180 -> {
                        sx = planeW - 1 - ux
                        sy = planeH - 1 - uy
                    }
                    270 -> {
                        sx = planeW - 1 - uy
                        sy = ux
                    }
                    else -> {
                        sx = ux
                        sy = uy
                    }
                }
                bytes[sy * rowStride + sx] = upright[uy * uprightW + ux].toByte()
            }
        }
        return QuadYuvFrame(bytes, planeW, planeH, rowStride)
    }

    private data class QuadYuvFrame(
        val yPlane: ByteArray,
        val planeW: Int,
        val planeH: Int,
        val rowStride: Int,
    )

    // -------------------------------------------------------------------------
    // 1. Core Detection Accuracy Tests
    // -------------------------------------------------------------------------

    @Test
    fun highContrastWhiteSheetOnDarkDesk_detectsExactCorners() {
        val w = 160
        val h = 160
        val tl = Pt(28f, 24f)
        val tr = Pt(132f, 24f)
        val br = Pt(132f, 136f)
        val bl = Pt(28f, 136f)
        val gray = renderQuadScene(
            w = w,
            h = h,
            tl = tl,
            tr = tr,
            br = br,
            bl = bl,
            bgValue = { _, _ -> 25 },
            docValue = { _, _, _, _ -> 240 },
        )

        val result = DocumentEdgeDetector.detectFromGrayscale(gray, w, h)
        assertQuadMatches(
            label = "highContrastWhiteSheet",
            detected = result,
            expectedTl = ScanPoint(28f / w, 24f / h),
            expectedTr = ScanPoint(132f / w, 24f / h),
            expectedBr = ScanPoint(132f / w, 136f / h),
            expectedBl = ScanPoint(28f / w, 136f / h),
            maxCornerErr = 0.045f,
        )
        assertTrue("Confidence should be high", result!!.confidence >= 0.65f)
    }

    @Test
    fun textHeavyDocumentOnMediumWoodDesk_doesNotBreakOnInternalText() {
        val w = 180
        val h = 240
        val tl = Pt(24f, 30f)
        val tr = Pt(156f, 30f)
        val br = Pt(156f, 210f)
        val bl = Pt(24f, 210f)
        val rng = Random(42)

        val gray = renderQuadScene(
            w = w,
            h = h,
            tl = tl,
            tr = tr,
            br = br,
            bl = bl,
            bgValue = { x, y ->
                // Medium-light wood grain desk (contrast only ~65 luma vs paper)
                val grain = ((x * 3 + y / 2) % 11) - 5
                160 + grain + rng.nextInt(-3, 4)
            },
            docValue = { x, y, u, v ->
                // Dense printed black text lines, heading bar, and table border inside paper
                val inMargin = u in 0.08f..0.92f && v in 0.08f..0.92f
                val isHeading = v in 0.10f..0.14f && u in 0.12f..0.68f
                val isTextRow = inMargin && (y % 9 in 0..2) && ((x / 3 + y) % 5 != 0)
                val isTableBox = (abs(v - 0.55f) < 0.008f || abs(v - 0.78f) < 0.008f) && u in 0.12f..0.88f
                if (isHeading || isTextRow || isTableBox) 25 else 232 + rng.nextInt(-2, 3)
            },
        )

        val result = DocumentEdgeDetector.detectFromGrayscale(gray, w, h)
        assertQuadMatches(
            label = "textHeavyOnWoodDesk",
            detected = result,
            expectedTl = ScanPoint(24f / w, 30f / h),
            expectedTr = ScanPoint(156f / w, 30f / h),
            expectedBr = ScanPoint(156f / w, 210f / h),
            expectedBl = ScanPoint(24f / w, 210f / h),
            maxCornerErr = 0.055f,
        )
    }

    @Test
    fun lowContrastSoftFocusIndoorDocument_stillDetectsEdges() {
        val w = 180
        val h = 240
        val tl = Pt(28f, 34f)
        val tr = Pt(152f, 34f)
        val br = Pt(152f, 206f)
        val bl = Pt(28f, 206f)

        val sharp = renderQuadScene(
            w = w,
            h = h,
            tl = tl,
            tr = tr,
            br = br,
            bl = bl,
            bgValue = { _, _ -> 174 },
            docValue = { _, _, _, _ -> 218 }, // Only 44 luma diff before blur
        )
        // Simulate soft camera lens / slight defocus
        val blurred = boxBlur3x3(sharp, w, h)

        val result = DocumentEdgeDetector.detectFromGrayscale(blurred, w, h)
        assertQuadMatches(
            label = "lowContrastSoftFocus",
            detected = result,
            expectedTl = ScanPoint(28f / w, 34f / h),
            expectedTr = ScanPoint(152f / w, 34f / h),
            expectedBr = ScanPoint(152f / w, 206f / h),
            expectedBl = ScanPoint(28f / w, 206f / h),
            maxCornerErr = 0.06f,
        )
    }

    @Test
    fun perspectiveTiltedTrapezoidDocument_detectsAllFourSkewedCorners() {
        val w = 180
        val h = 240
        // Realistic handheld camera angle: top narrower & tilted slightly clockwise
        val tl = Pt(40f, 38f)
        val tr = Pt(148f, 52f)
        val br = Pt(160f, 208f)
        val bl = Pt(22f, 194f)

        val gray = renderQuadScene(
            w = w,
            h = h,
            tl = tl,
            tr = tr,
            br = br,
            bl = bl,
            bgValue = { _, _ -> 65 },
            docValue = { x, y, u, v ->
                val isText = u in 0.14f..0.86f && v in 0.14f..0.86f && (y % 11 in 0..1) && (x % 4 != 0)
                if (isText) 45 else 230
            },
        )

        val result = DocumentEdgeDetector.detectFromGrayscale(gray, w, h)
        assertQuadMatches(
            label = "perspectiveTiltedTrapezoid",
            detected = result,
            expectedTl = ScanPoint(tl.x / w, tl.y / h),
            expectedTr = ScanPoint(tr.x / w, tr.y / h),
            expectedBr = ScanPoint(br.x / w, br.y / h),
            expectedBl = ScanPoint(bl.x / w, bl.y / h),
            maxCornerErr = 0.065f,
        )
    }

    @Test
    fun offCenterSmallReceipt_detectsWithoutCenterAssumptionBug() {
        val w = 180
        val h = 240
        // Positioned in upper-left quadrant — its right edge is near x=0.58 and bottom near y=0.66
        val tl = Pt(14f, 18f)
        val tr = Pt(106f, 18f)
        val br = Pt(106f, 160f)
        val bl = Pt(14f, 160f)

        val gray = renderQuadScene(
            w = w,
            h = h,
            tl = tl,
            tr = tr,
            br = br,
            bl = bl,
            bgValue = { _, _ -> 55 },
            docValue = { _, _, _, _ -> 235 },
        )

        val result = DocumentEdgeDetector.detectFromGrayscale(gray, w, h)
        assertQuadMatches(
            label = "offCenterSmallReceipt",
            detected = result,
            expectedTl = ScanPoint(tl.x / w, tl.y / h),
            expectedTr = ScanPoint(tr.x / w, tr.y / h),
            expectedBr = ScanPoint(br.x / w, br.y / h),
            expectedBl = ScanPoint(bl.x / w, bl.y / h),
            maxCornerErr = 0.06f,
        )
    }

    @Test
    fun clutteredDeskWithObjectsOutsidePaper_locksOntoDocumentNotClutter() {
        val w = 180
        val h = 240
        val tl = Pt(34f, 44f)
        val tr = Pt(148f, 44f)
        val br = Pt(148f, 200f)
        val bl = Pt(34f, 200f)

        val gray = renderQuadScene(
            w = w,
            h = h,
            tl = tl,
            tr = tr,
            br = br,
            bl = bl,
            bgValue = { x, y ->
                // Pen near top, notebook corner near bottom-left, keyboard edge at top border
                when {
                    y in 8..16 && x in 20..120 -> 185 // pen lying above sheet
                    x in 4..14 && y in 60..140 -> 170 // side object
                    y in 222..232 && x in 50..165 -> 160 // bottom cable/ruler
                    else -> 58
                }
            },
            docValue = { _, _, _, _ -> 236 },
        )

        val result = DocumentEdgeDetector.detectFromGrayscale(gray, w, h)
        assertQuadMatches(
            label = "clutteredDesk",
            detected = result,
            expectedTl = ScanPoint(tl.x / w, tl.y / h),
            expectedTr = ScanPoint(tr.x / w, tr.y / h),
            expectedBr = ScanPoint(br.x / w, br.y / h),
            expectedBl = ScanPoint(bl.x / w, bl.y / h),
            maxCornerErr = 0.065f,
        )
    }

    @Test
    fun unevenIlluminationGradientAcrossScene_stillDetectsDocument() {
        val w = 180
        val h = 240
        val tl = Pt(26f, 32f)
        val tr = Pt(154f, 32f)
        val br = Pt(154f, 208f)
        val bl = Pt(26f, 208f)

        val gray = renderQuadScene(
            w = w,
            h = h,
            tl = tl,
            tr = tr,
            br = br,
            bl = bl,
            bgValue = { x, y ->
                val light = ((x.toFloat() / w) * 50f + (y.toFloat() / h) * 30f).toInt()
                (55 + light).coerceIn(0, 255)
            },
            docValue = { x, y, _, _ ->
                val light = ((x.toFloat() / w) * 50f + (y.toFloat() / h) * 30f).toInt()
                (170 + light).coerceIn(0, 255)
            },
        )

        val result = DocumentEdgeDetector.detectFromGrayscale(gray, w, h)
        assertQuadMatches(
            label = "unevenIllumination",
            detected = result,
            expectedTl = ScanPoint(tl.x / w, tl.y / h),
            expectedTr = ScanPoint(tr.x / w, tr.y / h),
            expectedBr = ScanPoint(br.x / w, br.y / h),
            expectedBl = ScanPoint(bl.x / w, bl.y / h),
            maxCornerErr = 0.06f,
        )
    }

    @Test
    fun darkCardOnWhiteTable_detectsInvertedContrastDocument() {
        val w = 180
        val h = 240
        val tl = Pt(30f, 52f)
        val tr = Pt(150f, 52f)
        val br = Pt(150f, 188f)
        val bl = Pt(30f, 188f)

        val gray = renderQuadScene(
            w = w,
            h = h,
            tl = tl,
            tr = tr,
            br = br,
            bl = bl,
            bgValue = { _, _ -> 236 },
            docValue = { x, y, u, v ->
                // White text printed on dark card
                val isWhiteText = u in 0.15f..0.85f && v in 0.25f..0.75f && (y % 12 in 0..1) && (x % 3 != 0)
                if (isWhiteText) 210 else 44
            },
        )

        val result = DocumentEdgeDetector.detectFromGrayscale(gray, w, h)
        assertQuadMatches(
            label = "darkCardOnWhiteTable",
            detected = result,
            expectedTl = ScanPoint(tl.x / w, tl.y / h),
            expectedTr = ScanPoint(tr.x / w, tr.y / h),
            expectedBr = ScanPoint(br.x / w, br.y / h),
            expectedBl = ScanPoint(bl.x / w, bl.y / h),
            maxCornerErr = 0.06f,
        )
    }

    // -------------------------------------------------------------------------
    // 2. CameraX YUV Rotation, Stride & Performance Tests
    // -------------------------------------------------------------------------

    @Test
    fun yuvLumaWithPaddedRowStride_allRotationsMapCorrectlyToUprightQuad() {
        // Upright portrait frame 480x640 with asymmetric doc in upper-left/center so rotation bugs
        // would immediately fail corner assertions!
        val uprightW = 480
        val uprightH = 640
        val tl = Pt(48f, 64f)
        val tr = Pt(360f, 64f)
        val br = Pt(360f, 480f)
        val bl = Pt(48f, 480f)

        val upright = renderQuadScene(
            w = uprightW,
            h = uprightH,
            tl = tl,
            tr = tr,
            br = br,
            bl = bl,
            bgValue = { _, _ -> 52 },
            docValue = { _, _, _, _ -> 232 },
        )

        val expectedTl = ScanPoint(tl.x / uprightW, tl.y / uprightH)
        val expectedTr = ScanPoint(tr.x / uprightW, tr.y / uprightH)
        val expectedBr = ScanPoint(br.x / uprightW, br.y / uprightH)
        val expectedBl = ScanPoint(bl.x / uprightW, bl.y / uprightH)

        for (rot in listOf(0, 90, 180, 270)) {
            val yuv = packUprightIntoRotatedYPlane(
                upright = upright,
                uprightW = uprightW,
                uprightH = uprightH,
                rotationDegrees = rot,
                rowStridePadding = 64,
            )
            val result = DocumentEdgeDetector.detectDocumentQuadFromLuma(
                yPlane = yuv.yPlane,
                planeWidth = yuv.planeW,
                planeHeight = yuv.planeH,
                rowStride = yuv.rowStride,
                pixelStride = 1,
                rotationDegrees = rot,
            )
            assertQuadMatches(
                label = "yuvRotation_$rot",
                detected = result,
                expectedTl = expectedTl,
                expectedTr = expectedTr,
                expectedBr = expectedBr,
                expectedBl = expectedBl,
                maxCornerErr = 0.055f,
            )
        }
    }

    @Test
    fun yuv640x480DetectionLatency_runsFastEnoughForRealtimeCamera() {
        val uprightW = 480
        val uprightH = 640
        val upright = renderQuadScene(
            w = uprightW,
            h = uprightH,
            tl = Pt(60f, 90f),
            tr = Pt(420f, 90f),
            br = Pt(420f, 550f),
            bl = Pt(60f, 550f),
            bgValue = { _, _ -> 70 },
            docValue = { _, y, u, v ->
                if (u in 0.1f..0.9f && v in 0.1f..0.9f && y % 16 in 0..2) 35 else 230
            },
        )
        val yuv = packUprightIntoRotatedYPlane(upright, uprightW, uprightH, rotationDegrees = 90)

        // Warm up JIT once, then measure 5 frames average
        DocumentEdgeDetector.detectDocumentQuadFromLuma(
            yuv.yPlane, yuv.planeW, yuv.planeH, yuv.rowStride, 1, 90,
        )
        val startNs = System.nanoTime()
        repeat(5) {
            val res = DocumentEdgeDetector.detectDocumentQuadFromLuma(
                yuv.yPlane, yuv.planeW, yuv.planeH, yuv.rowStride, 1, 90,
            )
            assertNotNull(res)
        }
        val avgMs = (System.nanoTime() - startNs) / 5_000_000.0
        assertTrue("Average live frame detection should be < 120 ms, was ${avgMs}ms", avgMs < 120.0)
    }

    // -------------------------------------------------------------------------
    // 3. Negative Rejection Tests (must NOT hallucinate documents)
    // -------------------------------------------------------------------------

    @Test
    fun blankUniformFrame_returnsNull() {
        val blank = IntArray(160 * 160) { 128 }
        assertNull(DocumentEdgeDetector.detectFromGrayscale(blank, 160, 160))
    }

    @Test
    fun smoothGradientWithoutDocument_returnsNull() {
        val w = 160
        val h = 200
        val grad = IntArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            ((x * 120) / w + (y * 100) / h).coerceIn(0, 255)
        }
        assertNull(DocumentEdgeDetector.detectFromGrayscale(grad, w, h))
    }

    @Test
    fun randomHighFrequencyNoise_returnsNull() {
        val rng = Random(999)
        val noise = IntArray(160 * 200) { rng.nextInt(0, 256) }
        assertNull(DocumentEdgeDetector.detectFromGrayscale(noise, 160, 200))
    }

    // -------------------------------------------------------------------------
    // 4. ScanStabilityTracker & EMA Smoothing Tests
    // -------------------------------------------------------------------------

    @Test
    fun stabilityTracker_smoothsJitterReachesReadyAndResetsCleanly() {
        val tracker = ScanStabilityTracker(
            requiredStableFrames = 4,
            maxCornerDelta = 0.045f,
            minConfidence = 0.54f,
            maxMissesBeforeReset = 3,
            smoothingAlpha = 0.45f,
        )
        val base = ScanQuad(
            topLeft = ScanPoint(0.15f, 0.15f),
            topRight = ScanPoint(0.85f, 0.15f),
            bottomRight = ScanPoint(0.85f, 0.85f),
            bottomLeft = ScanPoint(0.15f, 0.85f),
        )
        // Slight handheld jitter (+0.02f) within tolerance
        val jittered = ScanQuad(
            topLeft = ScanPoint(0.17f, 0.16f),
            topRight = ScanPoint(0.86f, 0.16f),
            bottomRight = ScanPoint(0.86f, 0.86f),
            bottomLeft = ScanPoint(0.17f, 0.86f),
        )

        val f1 = tracker.update(EdgeDetectionOutput(base, 0.80f), frameAspectRatio = 0.5625f)
        assertFalse(f1.isReadyToCapture)
        assertEquals(0.5625f, f1.frameAspectRatio, 0.001f)
        assertEquals(0.25f, f1.stabilityProgress, 0.01f)

        val f2 = tracker.update(EdgeDetectionOutput(jittered, 0.82f), frameAspectRatio = 0.5625f)
        assertFalse(f2.isReadyToCapture)
        assertEquals(0.50f, f2.stabilityProgress, 0.01f)
        // EMA smoothing means corner moved partially toward jittered (not full jump)
        assertTrue(f2.quad!!.topLeft.x in 0.155f..0.165f)

        // Single dropped frame shouldn't wipe overlay or stability count when maxMissesBeforeReset=3
        val miss1 = tracker.update(null)
        assertNotNull(miss1.quad)
        assertFalse(miss1.isReadyToCapture)
        assertEquals(0.5625f, miss1.frameAspectRatio, 0.001f)

        val f3 = tracker.update(EdgeDetectionOutput(base, 0.81f))
        assertFalse(f3.isReadyToCapture)
        assertEquals(0.75f, f3.stabilityProgress, 0.01f)

        val f4 = tracker.update(EdgeDetectionOutput(base, 0.83f))
        assertTrue(f4.isReadyToCapture)
        assertEquals(1f, f4.stabilityProgress, 0.01f)

        // Reset clears everything cleanly
        tracker.reset()
        val afterReset = tracker.update(null)
        assertNull(afterReset.quad)
        assertEquals(0f, afterReset.stabilityProgress, 0.001f)
    }

    @Test
    fun stabilityTracker_defaultTwoMissResetPreservesLegacyContract() {
        val tracker = ScanStabilityTracker(requiredStableFrames = 3)
        val q = ScanQuad(
            topLeft = ScanPoint(0.15f, 0.15f),
            topRight = ScanPoint(0.85f, 0.15f),
            bottomRight = ScanPoint(0.85f, 0.85f),
            bottomLeft = ScanPoint(0.15f, 0.85f),
        )
        tracker.update(EdgeDetectionOutput(q, 0.8f))
        val m1 = tracker.update(null)
        assertNotNull(m1.quad)
        val m2 = tracker.update(null)
        assertNull(m2.quad)
        assertEquals(0f, m2.stabilityProgress, 0.001f)
    }
}
