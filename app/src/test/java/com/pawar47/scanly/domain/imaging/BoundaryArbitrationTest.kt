package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.domain.model.PointF2
import com.pawar47.scanly.domain.model.Quad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The rule that chooses between two detectors.
 *
 * Each case is a situation the app actually meets: the model is absent (a build without it, or a
 * device where it failed to load), the model finds a page the classical detector misses, the two
 * agree, and the two disagree on a page the classical detector is sure about.
 */
class BoundaryArbitrationTest {

    private fun quad(left: Float, top: Float, size: Float = 0.7f): Quad = Quad(
        topLeft = PointF2(left, top),
        topRight = PointF2(left + size, top),
        bottomRight = PointF2(left + size, top + size),
        bottomLeft = PointF2(left, top + size),
    )

    private val classical = quad(0.1f, 0.1f)
    private val modelNear = quad(0.12f, 0.11f)
    private val modelFar = quad(0.3f, 0.3f, size = 0.4f)

    @Test
    fun `without a model the classical answer is used`() {
        assertSame(classical, BoundaryArbitration.choose(classical, 0.6f, null))
    }

    @Test
    fun `a model answer stands in when the classical detector found nothing`() {
        assertSame(modelFar, BoundaryArbitration.choose(null, 0f, modelFar))
    }

    @Test
    fun `nothing from either detector is still no page`() {
        assertNull(BoundaryArbitration.choose(null, 0f, null))
    }

    @Test
    fun `when the two agree the model is used`() {
        assertSame(modelNear, BoundaryArbitration.choose(classical, 0.9f, modelNear))
    }

    @Test
    fun `a strong classical answer beats a model that disagrees`() {
        assertSame(
            classical,
            BoundaryArbitration.choose(classical, DocumentDetector.ARBITRATION_CONFIDENCE, modelFar),
        )
    }

    @Test
    fun `the arbitration threshold is its own, not the shutter's`() {
        // Enough confidence to fire the shutter is not automatically enough to overrule the model:
        // the two numbers answer different questions, so they are asserted apart.
        assertTrue(
            DocumentDetector.ARBITRATION_CONFIDENCE > DocumentDetector.AUTO_CAPTURE_CONFIDENCE,
        )
        val between = (
            DocumentDetector.AUTO_CAPTURE_CONFIDENCE + DocumentDetector.ARBITRATION_CONFIDENCE
            ) / 2f

        assertSame(modelFar, BoundaryArbitration.choose(classical, between, modelFar))
    }

    @Test
    fun `a weak classical answer yields to a model that disagrees`() {
        assertSame(modelFar, BoundaryArbitration.choose(classical, 0.5f, modelFar))
    }

    @Test
    fun `corner distance is the largest single corner movement`() {
        val shifted = Quad(
            topLeft = PointF2(classical.topLeft.x + 0.05f, classical.topLeft.y),
            topRight = classical.topRight,
            bottomRight = classical.bottomRight,
            bottomLeft = classical.bottomLeft,
        )

        assertEquals(0.05f, BoundaryArbitration.maxCornerDelta(classical, shifted), 0.0001f)
        assertEquals(0f, BoundaryArbitration.maxCornerDelta(classical, classical), 0.0001f)
    }
}
