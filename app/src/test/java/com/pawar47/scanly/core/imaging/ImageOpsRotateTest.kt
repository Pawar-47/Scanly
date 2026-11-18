package com.pawar47.scanly.core.imaging

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * Rotation runs on raw ARGB buffers before enhancement, so a wrong index here would shear
 * every edited page. The buffer is non-square on purpose: a square one hides stride bugs.
 */
class ImageOpsRotateTest {

    private val width = 4
    private val height = 3

    /** Value identifies the source pixel, so a moved pixel is visible immediately. */
    private fun source(): IntArray = IntArray(width * height) { it + 1 }

    private fun index(x: Int, y: Int, stride: Int): Int = y * stride + x

    @Test
    fun `zero degrees returns the buffer untouched`() {
        val pixels = source()
        val result = ImageOps.rotateArgb(pixels, width, height, 0)
        assertEquals(width, result.width)
        assertEquals(height, result.height)
        assertSame(pixels, result.pixels)
    }

    @Test
    fun `90 degrees swaps dimensions and moves each corner clockwise`() {
        val pixels = source()
        val result = ImageOps.rotateArgb(pixels, width, height, 90)

        assertEquals(height, result.width)
        assertEquals(width, result.height)

        // Source index -> destination corner, clockwise.
        assertEquals(
            pixels[index(0, height - 1, width)],
            result.pixels[index(0, 0, result.width)],
        )
        assertEquals(
            pixels[index(0, 0, width)],
            result.pixels[index(result.width - 1, 0, result.width)],
        )
        assertEquals(
            pixels[index(width - 1, 0, width)],
            result.pixels[index(result.width - 1, result.height - 1, result.width)],
        )
        assertEquals(
            pixels[index(width - 1, height - 1, width)],
            result.pixels[index(0, result.height - 1, result.width)],
        )
    }

    @Test
    fun `90 degrees maps every pixel by the clockwise rule`() {
        val pixels = source()
        val result = ImageOps.rotateArgb(pixels, width, height, 90)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val destinationX = height - 1 - y
                val destinationY = x
                assertEquals(
                    pixels[index(x, y, width)],
                    result.pixels[index(destinationX, destinationY, result.width)],
                )
            }
        }
    }

    @Test
    fun `180 degrees is a full flip without changing dimensions`() {
        val pixels = source()
        val result = ImageOps.rotateArgb(pixels, width, height, 180)
        assertEquals(width, result.width)
        assertEquals(height, result.height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                assertEquals(
                    pixels[index(width - 1 - x, height - 1 - y, width)],
                    result.pixels[index(x, y, width)],
                )
            }
        }
    }

    @Test
    fun `two quarter turns make a half turn`() {
        val pixels = source()
        val half = ImageOps.rotateArgb(pixels, width, height, 180)
        val quarters = ImageOps.rotateArgb(
            ImageOps.rotateArgb(pixels, width, height, 90).pixels,
            height,
            width,
            90,
        )
        assertEquals(half.width, quarters.width)
        assertEquals(half.height, quarters.height)
        assertEquals(half.pixels.toList(), quarters.pixels.toList())
    }

    @Test
    fun `four quarter turns restore the original`() {
        var pixels = source()
        var w = width
        var h = height
        repeat(4) {
            val step = ImageOps.rotateArgb(pixels, w, h, 90)
            pixels = step.pixels
            val previousWidth = w
            w = step.width
            h = step.height
            assertEquals(h, previousWidth)
        }
        assertEquals(width, w)
        assertEquals(height, h)
        assertEquals(source().toList(), pixels.toList())
    }

    @Test
    fun `270 degrees undoes a quarter turn`() {
        val pixels = source()
        val clockwise = ImageOps.rotateArgb(pixels, width, height, 90)
        val restored = ImageOps.rotateArgb(clockwise.pixels, clockwise.width, clockwise.height, 270)
        assertEquals(width, restored.width)
        assertEquals(height, restored.height)
        assertEquals(pixels.toList(), restored.pixels.toList())
    }

    @Test
    fun `negative and wrapping angles are normalised`() {
        val pixels = source()
        val left = ImageOps.rotateArgb(pixels, width, height, -90)
        val right = ImageOps.rotateArgb(pixels, width, height, 270)
        assertEquals(right.width, left.width)
        assertEquals(right.height, left.height)
        assertEquals(right.pixels.toList(), left.pixels.toList())

        // 450 degrees is one quarter turn past a full circle, not a full turn.
        val quarter = ImageOps.rotateArgb(pixels, width, height, 90)
        val wrapped = ImageOps.rotateArgb(pixels, width, height, 450)
        assertEquals(quarter.width, wrapped.width)
        assertEquals(quarter.height, wrapped.height)
        assertEquals(quarter.pixels.toList(), wrapped.pixels.toList())

        val full = ImageOps.rotateArgb(pixels, width, height, 720)
        assertEquals(width, full.width)
        assertEquals(height, full.height)
        assertEquals(pixels.toList(), full.pixels.toList())
    }
}
