package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.core.imaging.ImageOps
import com.pawar47.scanly.domain.model.Adjustments
import com.pawar47.scanly.domain.model.FilterPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class EnhancerTest {

    private val width = 12
    private val height = 9

    private fun pixels(): IntArray = IntArray(width * height) { index ->
        val shade = (index * 37) % 256
        ImageOps.argb(shade, (shade + 40) % 256, (shade + 90) % 256)
    }

    @Test
    fun `grayscale produces equal channels matching luminance`() {
        val input = pixels()
        val output = Enhancer.grayscale(input)

        assertEquals(input.size, output.size)
        output.forEachIndexed { index, pixel ->
            val r = ImageOps.red(pixel)
            val g = ImageOps.green(pixel)
            val b = ImageOps.blue(pixel)
            assertTrue(r == g && g == b)
            assertEquals(shadeOf(input[index]), r)
        }
    }

    private fun shadeOf(pixel: Int): Int =
        ((ImageOps.red(pixel) * 77 + ImageOps.green(pixel) * 150 + ImageOps.blue(pixel) * 29) shr 8)

    @Test
    fun `black and white output contains only pure black or pure white`() {
        val output = Enhancer.binarize(pixels(), width, height)

        assertEquals(width * height, output.size)
        output.forEach { pixel ->
            val shade = ImageOps.red(pixel)
            assertTrue("expected 0 or 255, was $shade", shade == 0 || shade == 255)
        }
    }

    @Test
    fun `every preset preserves pixel count`() {
        val input = pixels()
        FilterPreset.entries.forEach { preset ->
            val output = Enhancer.apply(input, width, height, preset)
            assertEquals("preset $preset changed the buffer size", input.size, output.size)
        }
    }

    @Test
    fun `original with neutral adjustments is a no-op`() {
        val input = pixels()
        val output = Enhancer.apply(input, width, height, FilterPreset.Original, Adjustments())
        assertSame(input, output)
    }

    @Test
    fun `adjustments clamp instead of overflowing`() {
        val input = IntArray(16) { ImageOps.argb(250, 250, 250) }
        val output = Enhancer.applyAdjustments(
            input,
            4,
            4,
            Adjustments(brightness = 1f, contrast = 1f, exposure = 1f, sharpness = 0.8f),
        )

        output.forEach { pixel ->
            listOf(ImageOps.red(pixel), ImageOps.green(pixel), ImageOps.blue(pixel)).forEach { channel ->
                assertTrue(channel in 0..255)
            }
        }
    }
}
