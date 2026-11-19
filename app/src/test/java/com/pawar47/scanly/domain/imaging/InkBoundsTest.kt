package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.domain.model.PointF2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class InkBoundsTest {

    @Test
    fun `bounds wrap every stroke with padding`() {
        val box = InkBounds.of(
            strokes = listOf(listOf(PointF2(10f, 10f), PointF2(50f, 30f))),
            padding = 4f,
            maxWidth = 100f,
            maxHeight = 100f,
        )

        assertNotNull(box)
        val value = requireNotNull(box)
        assertEquals(6f, value.left, 0.001f)
        assertEquals(6f, value.top, 0.001f)
        assertEquals(48f, value.width, 0.001f)
        assertEquals(28f, value.height, 0.001f)
    }

    @Test
    fun `bounds never run past the pad`() {
        val box = requireNotNull(
            InkBounds.of(
                strokes = listOf(listOf(PointF2(1f, 1f), PointF2(99f, 99f))),
                padding = 10f,
                maxWidth = 100f,
                maxHeight = 100f,
            ),
        )

        assertEquals(0f, box.left, 0.001f)
        assertEquals(0f, box.top, 0.001f)
        assertEquals(100f, box.width, 0.001f)
        assertEquals(100f, box.height, 0.001f)
    }

    @Test
    fun `no ink means no bounds`() {
        assertNull(InkBounds.of(emptyList(), 4f, 100f, 100f))
        assertNull(InkBounds.of(listOf(emptyList()), 4f, 100f, 100f))
    }

    @Test
    fun `a single tap still gives a usable box`() {
        val box = requireNotNull(
            InkBounds.of(listOf(listOf(PointF2(50f, 50f))), 2f, 100f, 100f),
        )

        assertEquals(48f, box.left, 0.001f)
        assertEquals(48f, box.top, 0.001f)
        assertEquals(4f, box.width, 0.001f)
        assertEquals(4f, box.height, 0.001f)
    }
}
