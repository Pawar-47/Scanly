package com.pawar47.scanly.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * The corner nudge the editor's button pad uses.
 *
 * The pad is the only way to set a crop without a drag, so this arithmetic is what a TalkBack or
 * keyboard user actually relies on: a step must move exactly one corner, and it must never push it
 * off the page, where the crop would be rejected and the page would silently lose the outline.
 */
class QuadNudgeTest {

    private val page = Quad(
        topLeft = PointF2(0.1f, 0.1f),
        topRight = PointF2(0.9f, 0.1f),
        bottomRight = PointF2(0.9f, 0.9f),
        bottomLeft = PointF2(0.1f, 0.9f),
    )

    @Test
    fun `a nudge moves one corner and leaves the other three`() {
        val moved = page.nudged(index = 0, dx = 0.01f, dy = -0.02f)

        assertEquals(0.11f, moved.topLeft.x, 0.0001f)
        assertEquals(0.08f, moved.topLeft.y, 0.0001f)
        assertEquals(page.topRight, moved.topRight)
        assertEquals(page.bottomRight, moved.bottomRight)
        assertEquals(page.bottomLeft, moved.bottomLeft)
    }

    @Test
    fun `every corner can be nudged`() {
        val moved = page
            .nudged(index = 1, dx = 0.01f, dy = 0f)
            .nudged(index = 2, dx = 0f, dy = 0.01f)
            .nudged(index = 3, dx = -0.01f, dy = 0f)

        assertEquals(0.91f, moved.topRight.x, 0.0001f)
        assertEquals(0.91f, moved.bottomRight.y, 0.0001f)
        assertEquals(0.09f, moved.bottomLeft.x, 0.0001f)
    }

    @Test
    fun `a nudge stops at the frame edge instead of leaving the page`() {
        val corner = Quad(
            topLeft = PointF2(0f, 0f),
            topRight = PointF2(1f, 0f),
            bottomRight = PointF2(1f, 1f),
            bottomLeft = PointF2(0f, 1f),
        )

        val out = corner
            .nudged(index = 0, dx = -0.5f, dy = -0.5f)
            .nudged(index = 2, dx = 0.5f, dy = 0.5f)

        assertEquals(0f, out.topLeft.x, 0.0001f)
        assertEquals(0f, out.topLeft.y, 0.0001f)
        assertEquals(1f, out.bottomRight.x, 0.0001f)
        assertEquals(1f, out.bottomRight.y, 0.0001f)
    }

    @Test
    fun `a zero nudge changes nothing and an unknown corner is ignored`() {
        assertEquals(page, page.nudged(index = 2, dx = 0f, dy = 0f))
        assertSame(page, page.nudged(index = 7, dx = 0.2f, dy = 0.2f))
    }
}
