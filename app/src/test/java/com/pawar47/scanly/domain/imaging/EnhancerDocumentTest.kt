package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.core.imaging.ImageOps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The document enhancement path: what a capture gets automatically, before anyone touches a slider.
 *
 * The assertions are about properties a scanner must have — paper comes out white, ink comes out
 * dark, a shadow gradient is flattened, flat paper does not speckle — rather than about exact pixel
 * values, so the maths can improve without rewriting the tests.
 */
class EnhancerDocumentTest {

    private fun argb(luma: Int): Int = ImageOps.argb(luma, luma, luma)

    private fun luma(pixel: Int): Int = com.pawar47.scanly.core.imaging.GrayImage.luminance(pixel)

    private fun meanLuma(pixels: IntArray, from: Int, to: Int): Double {
        var sum = 0.0
        var count = 0
        val last = minOf(to, pixels.size)
        for (index in from until last) {
            sum += luma(pixels[index])
            count++
        }
        return if (count == 0) 0.0 else sum / count
    }

    @Test
    fun `flat paper stays flat instead of speckling or blowing out`() {
        val width = 32
        val height = 32
        val pixels = IntArray(width * height) { argb(128) }

        val result = Enhancer.autoDocument(pixels, width, height)

        assertEquals(pixels.size, result.size)
        for (pixel in result) {
            val value = luma(pixel)
            assertTrue("a flat page produced $value", value in 225..239)
        }
    }

    @Test
    fun `a shadow across the paper is flattened`() {
        val width = 64
        val height = 32
        // Paper falling from 120 to 220 luma left to right: a shadow, not a document edge.
        val pixels = IntArray(width * height) { index ->
            val x = index % width
            argb(120 + (x * 100) / (width - 1))
        }

        val result = Enhancer.autoDocument(pixels, width, height)

        val left = meanLuma(result, 0, width * height / 4)
        val right = meanLuma(result, 3 * width * height / 4, width * height)
        assertTrue("paper left at $left, right at $right", kotlin.math.abs(left - right) < 25)
        assertTrue("paper was not brightened: left $left", left > 180)
    }

    @Test
    fun `thin ink stays clearly darker than the paper around it`() {
        val width = 64
        val height = 64
        // Two-pixel rules, which is what small print looks like at capture resolution. A solid
        // dark block this size is not text: the illumination estimate would rightly treat it as
        // part of the background and normalise it away.
        val pixels = IntArray(width * height) { index ->
            val y = index / width
            argb(if (y % 6 in 0..1) 60 else 200)
        }

        val result = Enhancer.autoDocument(pixels, width, height)

        val paper = meanLuma(result, 5 * width, 6 * width)
        val ink = meanLuma(result, 6 * width, 7 * width)
        assertTrue("paper was $paper", paper > 170)
        assertTrue("ink was $ink", ink < 120)
        assertTrue("ink $ink was not clearly below paper $paper", paper - ink > 60)
    }

    @Test
    fun `a single hot pixel is removed`() {
        val width = 16
        val height = 16
        val pixels = IntArray(width * height) { argb(100) }
        val target = 8 * width + 8
        pixels[target] = argb(255)

        val result = Enhancer.denoise(pixels, width, height)

        assertEquals(pixels.size, result.size)
        assertEquals(100.0, luma(result[target]).toDouble(), 2.0)
    }

    @Test
    fun `denoising leaves a hard edge where it was`() {
        val width = 16
        val height = 16
        val pixels = IntArray(width * height) { index ->
            val x = index % width
            argb(if (x < width / 2) 0 else 255)
        }

        val result = Enhancer.denoise(pixels, width, height)

        for (index in result.indices) {
            val value = luma(result[index])
            assertTrue("edge pixel became $value", value == 0 || value == 255)
            val x = index % width
            if (x < width / 2) assertEquals(0, value) else assertEquals(255, value)
        }
    }

    @Test
    fun `black and white clears the paper and keeps the ink`() {
        val width = 64
        val height = 32
        // Uneven lighting with a dark line of text through the middle.
        val pixels = IntArray(width * height) { index ->
            val x = index % width
            val y = index / width
            val text = y in 14..17
            val paper = 150 + (x * 80) / (width - 1)
            argb(if (text) 70 else paper)
        }

        val result = Enhancer.binarize(pixels, width, height)

        for (index in result.indices) {
            val value = luma(result[index])
            assertTrue("binarize produced $value", value == 0 || value == 255)
        }
        // The text row is ink everywhere, the paper row is not.
        assertEquals(0, luma(result[15 * width + width / 2]))
        assertEquals(255, luma(result[4 * width + width / 2]))
    }
}
