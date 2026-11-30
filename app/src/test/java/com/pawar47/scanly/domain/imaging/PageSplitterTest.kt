package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.core.imaging.ImageOps
import com.pawar47.scanly.domain.model.PointF2
import com.pawar47.scanly.domain.model.Quad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * The two-page split, on pages whose layout is known exactly.
 *
 * The refusals matter as much as the detection: a page that is not a spread must not be cut in two,
 * which is what the left-aligned and the full-width cases below check.
 */
class PageSplitterTest {

    private val width = 200
    private val height = 300

    private fun page(ink: (Float) -> Boolean): IntArray = IntArray(width * height) { index ->
        val x = index % width
        val y = index / width
        val fraction = x / (width - 1f)
        // Text rules: every third row is ink inside the inked columns.
        val line = y % 9 < 3
        val shade = if (ink(fraction) && line) 30 else 240
        ImageOps.argb(shade, shade, shade)
    }

    @Test
    fun `two blocks of text report the gutter between them`() {
        val spread = page { it < 0.42f || it > 0.58f }

        val gutter = PageSplitter.split(spread, width, height)

        assertTrue("no gutter was found", gutter != null)
        assertEquals(0.5f, gutter ?: 0f, 0.03f)
    }

    @Test
    fun `a page with ink on one side is not a spread`() {
        val leftAligned = page { it < 0.40f }

        assertNull(PageSplitter.split(leftAligned, width, height))
    }

    @Test
    fun `a full-width page is not a spread`() {
        val fullWidth = page { it > 0.08f && it < 0.92f }

        assertNull(PageSplitter.split(fullWidth, width, height))
    }

    @Test
    fun `an empty page has no gutter`() {
        val blank = IntArray(width * height) { ImageOps.argb(240, 240, 240) }

        assertNull(PageSplitter.split(blank, width, height))
    }

    @Test
    fun `a frame too small to measure has no gutter`() {
        assertNull(PageSplitter.split(IntArray(64) { ImageOps.argb(240, 240, 240) }, 8, 8))
    }

    @Test
    fun `each half of a level crop covers its side of the page`() {
        val crop = Quad(
            topLeft = PointF2(0.1f, 0.1f),
            topRight = PointF2(0.9f, 0.1f),
            bottomRight = PointF2(0.9f, 0.9f),
            bottomLeft = PointF2(0.1f, 0.9f),
        )

        val left = PageSplitter.half(crop, 0.5f, left = true)
        val right = PageSplitter.half(crop, 0.5f, left = false)

        assertEquals(0.1f, left.topLeft.x, 0.0001f)
        assertEquals(0.5f, left.topRight.x, 0.0001f)
        assertEquals(0.5f, right.topLeft.x, 0.0001f)
        assertEquals(0.9f, right.topRight.x, 0.0001f)
        // The two halves meet, and neither crosses the gutter.
        assertEquals(left.topRight.x, right.topLeft.x, 0.0001f)
    }

    @Test
    fun `a skewed crop is cut along its own edges, not with a vertical line`() {
        val skewed = Quad(
            topLeft = PointF2(0.10f, 0.08f),
            topRight = PointF2(0.90f, 0.16f),
            bottomRight = PointF2(0.86f, 0.94f),
            bottomLeft = PointF2(0.14f, 0.88f),
        )

        val left = PageSplitter.half(skewed, 0.5f, left = true)

        // Halfway along a tilted edge is not at the midpoint of the two x values only: the top and
        // bottom intersections differ, which is the point of interpolating along each edge.
        assertEquals(0.50f, left.topRight.x, 0.0001f)
        assertEquals(0.50f, left.bottomRight.x, 0.0001f)
        assertTrue(abs(left.topRight.x - left.bottomRight.x) < 0.2f)
        assertEquals(skewed.topLeft.y, left.topRight.y, 0.0001f)
        assertEquals(skewed.bottomLeft.y, left.bottomRight.y, 0.0001f)
    }
}
