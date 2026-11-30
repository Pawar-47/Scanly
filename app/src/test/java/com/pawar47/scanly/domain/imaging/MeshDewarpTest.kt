package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.core.imaging.ImageOps
import com.pawar47.scanly.domain.model.PointF2
import com.pawar47.scanly.domain.model.Quad
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * The curvature correction.
 *
 * The source is a vertical grey ramp — every row a distinct, exactly known level — so the sampled
 * source row can be read straight out of the output. That makes the bow model testable as
 * arithmetic instead of as "looks about right", which is the only kind of claim available here
 * without a device.
 */
class MeshDewarpTest {

    private val width = 41
    private val height = 81

    /** Row `n` is grey `n`, so a warped pixel tells us which source row it came from. */
    private fun ramp(): IntArray = IntArray(width * height) { index ->
        val row = index / width
        ImageOps.argb(row, row, row)
    }

    private fun sampledRow(pixels: IntArray, y: Int): Int = ImageOps.red(pixels[y * width])

    @Test
    fun `zero curl is exactly the plain perspective transform`() {
        val source = ramp()
        val quad = Quad(
            topLeft = PointF2(0.08f, 0.10f),
            topRight = PointF2(0.95f, 0.05f),
            bottomRight = PointF2(0.90f, 0.92f),
            bottomLeft = PointF2(0.05f, 0.88f),
        )

        val expected = PerspectiveTransform.warp(source, width, height, quad, 30, 40)
        val actual = MeshDewarp.warp(source, width, height, quad, 30, 40, curl = 0f)

        assertArrayEquals(expected, actual)
    }

    @Test
    fun `the page border stays exactly where the corners put it`() {
        val warped = MeshDewarp.warp(ramp(), width, height, Quad.FullFrame, width, height, curl = 1f)

        assertEquals(0, sampledRow(warped, 0))
        assertEquals(height - 1, sampledRow(warped, height - 1))
    }

    @Test
    fun `the middle row is untouched and the rows around it move outwards`() {
        val centre = (height - 1) / 2
        val warped = MeshDewarp.warp(ramp(), width, height, Quad.FullFrame, width, height, curl = 0.5f)

        assertEquals(centre, sampledRow(warped, centre))

        val quarter = height / 4
        val sampled = sampledRow(warped, quarter)
        assertTrue("output row $quarter read source row $sampled", sampled < quarter)

        // The bow is symmetric: the mirrored row reads the mirrored source row.
        assertEquals(height - 1 - sampled, sampledRow(warped, height - 1 - quarter))
    }

    @Test
    fun `a negative curl moves the rows the other way`() {
        val quarter = height / 4
        val warped = MeshDewarp.warp(ramp(), width, height, Quad.FullFrame, width, height, curl = -0.5f)

        assertTrue(sampledRow(warped, quarter) > quarter)
    }

    @Test
    fun `curl is bounded and never folds the page over itself`() {
        val warped = MeshDewarp.warp(ramp(), width, height, Quad.FullFrame, width, height, curl = 1f)

        var previous = -1
        for (y in 0 until height) {
            val sampled = sampledRow(warped, y)
            assertTrue("row $y went backwards", sampled >= previous)
            assertTrue("row $y moved more than a tenth of the page", abs(sampled - y) <= height / 10)
            previous = sampled
        }
    }

    @Test
    fun `a degenerate quad still produces a page`() {
        val collapsed = Quad(
            topLeft = PointF2(0.5f, 0.5f),
            topRight = PointF2(0.5f, 0.5f),
            bottomRight = PointF2(0.5f, 0.5f),
            bottomLeft = PointF2(0.5f, 0.5f),
        )

        val warped = MeshDewarp.warp(ramp(), width, height, collapsed, 16, 16, curl = 0.7f)

        assertEquals(16 * 16, warped.size)
    }

    @Test
    fun `a positive skew turns the page clockwise`() {
        val w = 121
        val h = 121
        // A black band across the middle of a white page: a horizontal feature whose ends can be
        // measured on either side of the centre.
        val source = IntArray(w * h) { index ->
            val y = index / w
            if (y in 55..65) ImageOps.argb(0, 0, 0) else ImageOps.argb(255, 255, 255)
        }

        val skewed = MeshDewarp.warp(
            source = source,
            srcWidth = w,
            srcHeight = h,
            quad = Quad.FullFrame,
            outWidth = w,
            outHeight = h,
            curl = 0f,
            skewDegrees = 6f,
        )

        val left = bandCentre(skewed, w, h, fromX = 20, toX = 40)
        val right = bandCentre(skewed, w, h, fromX = 80, toX = 100)

        // Clockwise: the right end of a horizontal feature sits lower than the left one.
        assertTrue("band centre at left $left, right $right", right > left + 2f)
    }

    @Test
    fun `a negative skew turns the page the other way`() {
        val w = 121
        val h = 121
        val source = IntArray(w * h) { index ->
            val y = index / w
            if (y in 55..65) ImageOps.argb(0, 0, 0) else ImageOps.argb(255, 255, 255)
        }

        val skewed = MeshDewarp.warp(
            source = source,
            srcWidth = w,
            srcHeight = h,
            quad = Quad.FullFrame,
            outWidth = w,
            outHeight = h,
            curl = 0f,
            skewDegrees = -6f,
        )

        val left = bandCentre(skewed, w, h, fromX = 20, toX = 40)
        val right = bandCentre(skewed, w, h, fromX = 80, toX = 100)

        assertTrue("band centre at left $left, right $right", left > right + 2f)
    }

    @Test
    fun `a skew beyond the limit is clamped rather than applied`() {
        val warped = MeshDewarp.warp(
            source = ramp(),
            srcWidth = width,
            srcHeight = height,
            quad = Quad.FullFrame,
            outWidth = width,
            outHeight = height,
            curl = 0f,
            skewDegrees = 45f,
        )

        assertEquals(width * height, warped.size)
    }

    /** Mean row of the dark band, measured between two columns. */
    private fun bandCentre(
        pixels: IntArray,
        w: Int,
        h: Int,
        fromX: Int,
        toX: Int,
    ): Float {
        var sum = 0f
        var count = 0
        for (y in 0 until h) {
            for (x in fromX until toX) {
                if (ImageOps.red(pixels[y * w + x]) < 64) {
                    sum += y
                    count++
                }
            }
        }
        return if (count == 0) Float.NaN else sum / count
    }
}
