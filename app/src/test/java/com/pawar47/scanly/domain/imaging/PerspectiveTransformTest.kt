package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.domain.model.PointF2
import com.pawar47.scanly.domain.model.Quad
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PerspectiveTransformTest {

    @Test
    fun `full frame warp copies every pixel exactly`() {
        val width = 8
        val height = 6
        val pixels = IntArray(width * height) { index ->
            (0xFF shl 24) or (index * 977)
        }

        val warped = PerspectiveTransform.warp(pixels, width, height, Quad.FullFrame, width, height)

        assertArrayEquals(pixels, warped)
    }

    @Test
    fun `homography maps destination corners onto the quad corners`() {
        val quad = Quad(
            topLeft = PointF2(0.2f, 0.1f),
            topRight = PointF2(0.9f, 0.15f),
            bottomRight = PointF2(0.85f, 0.95f),
            bottomLeft = PointF2(0.15f, 0.9f),
        )
        val srcWidth = 100
        val srcHeight = 120
        val outWidth = 40
        val outHeight = 50
        val h = PerspectiveTransform.solveDestToSource(quad, srcWidth, srcHeight, outWidth, outHeight)
        assertNotNull(h)
        requireNotNull(h)

        fun map(x: Double, y: Double): Pair<Double, Double> {
            val denominator = h[6] * x + h[7] * y + 1.0
            return Pair(
                (h[0] * x + h[1] * y + h[2]) / denominator,
                (h[3] * x + h[4] * y + h[5]) / denominator,
            )
        }

        val sx = (srcWidth - 1).toDouble()
        val sy = (srcHeight - 1).toDouble()
        val dx = (outWidth - 1).toDouble()
        val dy = (outHeight - 1).toDouble()

        val corners = listOf(
            Triple(0.0, 0.0, quad.topLeft),
            Triple(dx, 0.0, quad.topRight),
            Triple(dx, dy, quad.bottomRight),
            Triple(0.0, dy, quad.bottomLeft),
        )

        corners.forEach { (x, y, expected) ->
            val (u, v) = map(x, y)
            assertEquals(expected.x * sx, u, 0.01)
            assertEquals(expected.y * sy, v, 0.01)
        }
    }

    @Test
    fun `degenerate quads never throw and still return a full buffer`() {
        val width = 10
        val height = 10
        val pixels = IntArray(width * height) { -1 }
        val degenerate = Quad(
            topLeft = PointF2(0.5f, 0.5f),
            topRight = PointF2(0.5f, 0.5f),
            bottomRight = PointF2(0.5f, 0.5f),
            bottomLeft = PointF2(0.5f, 0.5f),
        )

        val warped = PerspectiveTransform.warp(pixels, width, height, degenerate, 6, 4)

        assertEquals(24, warped.size)
    }

    @Test
    fun `a zero size request is rejected`() {
        assertNull(PerspectiveTransform.solveDestToSource(Quad.FullFrame, 0, 10, 10, 10))
        assertNull(PerspectiveTransform.solveDestToSource(Quad.FullFrame, 10, 10, 0, 10))
    }

    @Test
    fun `bilinear sampling clamps outside the source to white`() {
        val width = 4
        val height = 4
        val pixels = IntArray(width * height) { (0xFF shl 24) or 0x808080 }
        assertEquals(-1, PerspectiveTransform.bilinear(pixels, width, height, -1f, 2f))
        assertEquals(-1, PerspectiveTransform.bilinear(pixels, width, height, 2f, 9f))
    }
}
