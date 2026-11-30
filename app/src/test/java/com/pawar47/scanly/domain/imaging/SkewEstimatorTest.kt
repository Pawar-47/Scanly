package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.core.imaging.ImageOps
import com.pawar47.scanly.domain.model.Quad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * The straightening estimate, tested against pages built by the warp it has to undo.
 *
 * The sign is the whole point of these tests. A correction with the right magnitude and the wrong
 * direction doubles the tilt instead of removing it, and nothing in a screenshot would say so
 * unless it happened to be looked at.
 */
class SkewEstimatorTest {

    private val width = 240
    private val height = 300

    /** A page of horizontal text rules: 4 px lines every 24 px. */
    private fun page(): IntArray = IntArray(width * height) { index ->
        val x = index % width
        val y = index / width
        val ink = y % 24 < 4 && x in 20 until width - 20
        ImageOps.argb(if (ink) 30 else 235, if (ink) 30 else 235, if (ink) 30 else 235)
    }

    private fun gray(pixels: IntArray) = ImageOps.grayOf(pixels, width, height)

    private fun rotated(degrees: Float): IntArray = MeshDewarp.warp(
        source = page(),
        srcWidth = width,
        srcHeight = height,
        quad = Quad.FullFrame,
        outWidth = width,
        outHeight = height,
        curl = 0f,
        skewDegrees = degrees,
    )

    @Test
    fun `a level page needs no correction`() {
        assertEquals(0f, SkewEstimator.estimate(gray(page())), 0.5f)
    }

    @Test
    fun `a page turned clockwise reports the counter rotation`() {
        val estimate = SkewEstimator.estimate(gray(rotated(3f)))

        assertEquals(-3f, estimate, 0.8f)
    }

    @Test
    fun `a page turned the other way reports the opposite correction`() {
        val estimate = SkewEstimator.estimate(gray(rotated(-2.5f)))

        assertEquals(2.5f, estimate, 0.8f)
    }

    @Test
    fun `applying the estimate levels the page`() {
        val tilted = rotated(-4f)
        val estimate = SkewEstimator.estimate(gray(tilted))
        val levelled = MeshDewarp.warp(
            source = tilted,
            srcWidth = width,
            srcHeight = height,
            quad = Quad.FullFrame,
            outWidth = width,
            outHeight = height,
            curl = 0f,
            skewDegrees = estimate,
        )

        assertTrue(
            "still off by ${SkewEstimator.estimate(gray(levelled))}",
            abs(SkewEstimator.estimate(gray(levelled))) <= 0.8f,
        )
    }

    @Test
    fun `a blank page has no angle to report`() {
        val blank = IntArray(width * height) { ImageOps.argb(240, 240, 240) }

        assertEquals(0f, SkewEstimator.estimate(gray(blank)), 0.001f)
    }

    @Test
    fun `a frame with no contrast is ignored rather than guessed at`() {
        val noise = IntArray(width * height) { index ->
            val shade = 200 + (index % 7)
            ImageOps.argb(shade, shade, shade)
        }

        assertEquals(0f, SkewEstimator.estimate(gray(noise)), 0.001f)
    }

    @Test
    fun `an angle beyond the limit is never reported`() {
        val estimate = SkewEstimator.estimate(gray(rotated(7f)))

        assertTrue("estimate was $estimate", abs(estimate) <= SkewEstimator.MAX_DEGREES)
    }
}
