package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.core.imaging.ImageOps
import com.pawar47.scanly.domain.model.PointF2
import com.pawar47.scanly.domain.model.Quad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Corner refinement, on a page whose edges are known to the pixel.
 *
 * The case that matters is a corner the detector got *wrong*: given an outline drifted three pixels
 * outward, refinement has to bring it back onto the page rather than merely staying plausible. The
 * other half is the refusal: with no edge to find, a corner must not wander.
 */
class CornerRefinerTest {

    private val width = 480
    private val height = 360

    /** A white page on a dark desk, from (60, 50) to (420, 300). */
    private fun page(): IntArray = IntArray(width * height) { index ->
        val x = index % width
        val y = index / width
        val inside = x in 60..420 && y in 50..300
        val shade = if (inside) 205 else 30
        ImageOps.argb(shade, shade, shade)
    }

    private fun normalised(x: Float, y: Float) = PointF2(x / (width - 1f), y / (height - 1f))

    private val truth = Quad(
        topLeft = normalised(60f, 50f),
        topRight = normalised(420f, 50f),
        bottomRight = normalised(420f, 300f),
        bottomLeft = normalised(60f, 300f),
    )

    /** The truth, pulled three pixels outward on every side — what a dilated mask produces. */
    private val drifted = Quad(
        topLeft = normalised(57f, 47f),
        topRight = normalised(423f, 47f),
        bottomRight = normalised(423f, 303f),
        bottomLeft = normalised(57f, 303f),
    )

    @Test
    fun `corners snap back onto the page edges`() {
        val refined = CornerRefiner.refine(ImageOps.grayOf(page(), width, height), drifted)

        refined.points.zip(truth.points).forEach { (found, expected) ->
            val dx = abs(found.x - expected.x) * (width - 1)
            val dy = abs(found.y - expected.y) * (height - 1)
            assertTrue("corner landed ${dx}px, ${dy}px from the page edge", dx <= 1.5f && dy <= 1.5f)
        }
    }

    @Test
    fun `the refined quad is still a usable crop`() {
        val refined = CornerRefiner.refine(ImageOps.grayOf(page(), width, height), drifted)

        assertTrue(DocumentCrop.isUsable(refined))
    }

    @Test
    fun `a frame with no edges leaves the outline alone`() {
        val flat = IntArray(width * height) { ImageOps.argb(150, 150, 150) }

        val refined = CornerRefiner.refine(ImageOps.grayOf(flat, width, height), drifted)

        assertEquals(drifted, refined)
    }

    @Test
    fun `an unusable outline is returned untouched instead of repaired`() {
        val folded = Quad(
            topLeft = normalised(400f, 300f),
            topRight = normalised(60f, 300f),
            bottomRight = normalised(60f, 50f),
            bottomLeft = normalised(400f, 50f),
        )

        val refined = CornerRefiner.refine(ImageOps.grayOf(page(), width, height), folded)

        assertEquals(folded, refined)
    }

    @Test
    fun `a quad that already sits on the edges is left where it is`() {
        val refined = CornerRefiner.refine(ImageOps.grayOf(page(), width, height), truth)

        refined.points.zip(truth.points).forEach { (found, expected) ->
            assertTrue(abs(found.x - expected.x) * (width - 1) <= 1.5f)
            assertTrue(abs(found.y - expected.y) * (height - 1) <= 1.5f)
        }
    }
}
