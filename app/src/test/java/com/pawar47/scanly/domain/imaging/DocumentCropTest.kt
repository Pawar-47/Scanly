package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.domain.model.PointF2
import com.pawar47.scanly.domain.model.Quad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentCropTest {

    private fun quad(
        left: Float = 0.2f,
        top: Float = 0.2f,
        right: Float = 0.8f,
        bottom: Float = 0.8f,
    ): Quad = Quad(
        topLeft = PointF2(left, top),
        topRight = PointF2(right, top),
        bottomRight = PointF2(right, bottom),
        bottomLeft = PointF2(left, bottom),
    )

    @Test
    fun `expanding grows the outline away from its centre`() {
        val expanded = DocumentCrop.expand(quad(), fraction = 0.01f)

        assertTrue("topLeft.x was ${expanded.topLeft.x}", expanded.topLeft.x < 0.2f)
        assertTrue("topLeft.y was ${expanded.topLeft.y}", expanded.topLeft.y < 0.2f)
        assertTrue("bottomRight.x was ${expanded.bottomRight.x}", expanded.bottomRight.x > 0.8f)
        assertTrue("bottomRight.y was ${expanded.bottomRight.y}", expanded.bottomRight.y > 0.8f)
        // Centre is unchanged, so the crop stays on the same page.
        val centreX = expanded.points.sumOf { it.x.toDouble() } / 4.0
        assertEquals(0.5, centreX, 0.0001)
    }

    @Test
    fun `expanding is clamped to the frame and never folds`() {
        // Already against the right and bottom edges, so the margin can only be clamped.
        val edge = quad(left = 0.02f, top = 0.02f, right = 1f, bottom = 0.98f)

        val expanded = DocumentCrop.expand(edge, fraction = 0.05f)

        for (point in expanded.points) {
            assertTrue("point off the frame: ${point.x}, ${point.y}", point.x in 0f..1f)
            assertTrue("point off the frame: ${point.x}, ${point.y}", point.y in 0f..1f)
        }
        // The margin is still applied on the side that had room.
        assertTrue("left did not grow: ${expanded.topLeft.x}", expanded.topLeft.x < 0.02f)
        assertTrue(DocumentCrop.isUsable(expanded))
    }

    @Test
    fun `a full frame crop stays full frame`() {
        assertEquals(Quad.FullFrame, DocumentCrop.expand(Quad.FullFrame))
    }

    @Test
    fun `zero margin is the identity`() {
        val original = quad()
        val unchanged = DocumentCrop.expand(original, fraction = 0f)

        assertEquals(original.topLeft.x, unchanged.topLeft.x, 0.0001f)
        assertEquals(original.bottomRight.y, unchanged.bottomRight.y, 0.0001f)
    }

    @Test
    fun `a normal page outline is usable`() {
        assertTrue(DocumentCrop.isUsable(quad()))
        assertTrue(DocumentCrop.isUsable(Quad.FullFrame))
    }

    @Test
    fun `a speck is not a page`() {
        assertFalse(DocumentCrop.isUsable(quad(left = 0.5f, top = 0.5f, right = 0.52f, bottom = 0.52f)))
    }

    @Test
    fun `geometry outside the frame is rejected`() {
        assertFalse(DocumentCrop.isUsable(quad(left = -0.1f, right = 0.8f)))
        assertFalse(DocumentCrop.isUsable(quad(top = -0.1f, bottom = 1.1f)))
    }

    @Test
    fun `a folded quad is rejected`() {
        val folded = Quad(
            topLeft = PointF2(0.8f, 0.2f),
            topRight = PointF2(0.2f, 0.2f),
            bottomRight = PointF2(0.2f, 0.8f),
            bottomLeft = PointF2(0.8f, 0.8f),
        )

        assertFalse(DocumentCrop.isUsable(folded))
    }
}
