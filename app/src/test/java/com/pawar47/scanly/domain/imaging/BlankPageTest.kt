package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.core.imaging.GrayImage
import com.pawar47.scanly.core.imaging.ImageOps
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The blank-page rule.
 *
 * The cases are the ones that decide whether the notice is useful or noise: a flat sheet, a shaded but
 * empty sheet, a page of text, a page with one small mark, and a frame too small to measure.
 */
class BlankPageTest {

    private val width = 64
    private val height = 64

    private fun pixels(shade: (Int, Int) -> Int): IntArray = IntArray(width * height) { index ->
        val x = index % width
        val y = index / width
        val value = shade(x, y).coerceIn(0, 255)
        ImageOps.argb(value, value, value)
    }

    @Test
    fun `a flat sheet is blank`() {
        assertTrue(BlankPage.isBlank(pixels { _, _ -> 240 }, width, height))
    }

    @Test
    fun `a shaded but empty sheet is blank`() {
        // 200 to 250 left to right: a lamp's falloff, not content.
        val shaded = pixels { x, _ -> 200 + (x * 50) / (width - 1) }

        assertTrue(BlankPage.isBlank(shaded, width, height))
    }

    @Test
    fun `a page of text is not blank`() {
        val text = pixels { _, y -> if (y % 8 < 3) 30 else 235 }

        assertFalse(BlankPage.isBlank(text, width, height))
    }

    @Test
    fun `a page with one small stamp is not blank`() {
        val stamped = pixels { x, y ->
            if (x in 20..32 && y in 24..36) 60 else 238
        }

        assertFalse(BlankPage.isBlank(stamped, width, height))
    }

    @Test
    fun `a frame too small to measure is never called blank`() {
        assertFalse(BlankPage.isBlank(IntArray(16) { ImageOps.argb(240, 240, 240) }, 4, 4))
    }

    @Test
    fun `a buffer that does not match its dimensions is not called blank`() {
        assertFalse(BlankPage.isBlank(IntArray(16), width, height))
    }

    @Test
    fun `the measurement works on any brightness level`() {
        // A dark page is still blank if it carries nothing: luminance is a scale, not content.
        assertTrue(BlankPage.isBlank(pixels { _, _ -> 40 }, width, height))
    }
}
