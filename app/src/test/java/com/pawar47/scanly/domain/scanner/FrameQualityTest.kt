package com.pawar47.scanly.domain.scanner

import com.pawar47.scanly.core.imaging.GrayImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The frame-quality veto and the coaching it produces.
 *
 * These describe the measurement and the rule, not the camera: no threshold here has been checked
 * against a real capture, and a passing test says the arithmetic is right, not that a phone in a
 * badly lit room will agree.
 */
class FrameQualityTest {

    private fun frame(width: Int, height: Int, value: (Int, Int) -> Int): GrayImage {
        val data = ByteArray(width * height)
        var index = 0
        for (y in 0 until height) {
            for (x in 0 until width) {
                data[index++] = value(x, y).coerceIn(0, 255).toByte()
            }
        }
        return GrayImage(width, height, data)
    }

    /** Alternating columns of 0 and 200: plenty of detail, no pixel near the glare level. */
    private fun detailed(width: Int = 64, height: Int = 64): GrayImage =
        frame(width, height) { x, _ -> if (x % 2 == 0) 200 else 0 }

    @Test
    fun `a flat frame has no sharpness`() {
        val quality = FrameQuality.of(frame(64, 64) { _, _ -> 200 })

        assertEquals(0f, quality.sharpness, 0.0001f)
        assertFalse(quality.isSharp)
        assertFalse(quality.isUsable)
    }

    @Test
    fun `detail makes a frame sharp and usable`() {
        val quality = FrameQuality.of(detailed())

        assertTrue("sharpness was ${quality.sharpness}", quality.isSharp)
        assertTrue(quality.isWellLit)
        assertFalse(quality.hasGlare)
        assertTrue(quality.isUsable)
    }

    @Test
    fun `a dark frame is not usable`() {
        val quality = FrameQuality.of(frame(64, 64) { _, _ -> 10 })

        assertFalse(quality.isWellLit)
        assertFalse(quality.isUsable)
        assertEquals(Coaching.TooDark, CaptureCoach.advise(true, true, false, quality))
    }

    @Test
    fun `glare is measured as the fraction of blown pixels`() {
        val quality = FrameQuality.of(frame(100, 100) { x, _ -> if (x < 30) 255 else 120 })

        assertEquals(0.3f, quality.glare, 0.01f)
        assertTrue(quality.hasGlare)
        assertEquals(Coaching.Glare, CaptureCoach.advise(true, true, false, quality))
    }

    @Test
    fun `an unmeasured frame leaves the decision to the detector`() {
        assertEquals(FrameQuality.Unknown, FrameQuality.of(GrayImage(4, 4, ByteArray(16))))
        assertTrue(FrameQuality.Unknown.isUsable)
        assertEquals(Coaching.Align, CaptureCoach.advise(true, false, false, null))
        assertEquals(Coaching.NoPage, CaptureCoach.advise(false, false, false, null))
    }

    @Test
    fun `coaching walks from no page to ready`() {
        val good = FrameQuality.of(detailed())

        assertEquals(Coaching.NoPage, CaptureCoach.advise(false, false, false, good))
        assertEquals(Coaching.Align, CaptureCoach.advise(true, false, false, good))
        assertEquals(Coaching.HoldSteady, CaptureCoach.advise(true, true, false, good))
        assertEquals(Coaching.Ready, CaptureCoach.advise(true, true, true, good))
    }

    @Test
    fun `a confident but soft page asks for a steady hand`() {
        val soft = FrameQuality(sharpness = 0.005f, brightness = 0.5f, glare = 0f)

        assertEquals(Coaching.Blurred, CaptureCoach.advise(true, true, false, soft))
        // Without a page, softness is not advice the user can act on.
        assertEquals(Coaching.NoPage, CaptureCoach.advise(false, false, false, soft))
    }
}
