package com.pawar47.scanly.domain.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CaptureGuideTest {

    private val portraitFrame = 0.75f
    private val landscapeFrame = 4f / 3f

    private fun aspect(box: CaptureGuide.Box, frameAspect: Float): Float =
        (box.width * frameAspect) / box.height

    @Test
    fun `every guide keeps its shape inside both frame orientations`() {
        CaptureMode.entries.forEach { mode ->
            listOf(portraitFrame, landscapeFrame, 1f).forEach { frame ->
                val box = CaptureGuide.box(mode, frame)
                assertEquals(
                    "shape drifted for ${mode.name} in frame $frame",
                    mode.guideAspect,
                    aspect(box, frame),
                    0.02f,
                )
            }
        }
    }

    @Test
    fun `the guide stays inside the frame`() {
        CaptureMode.entries.forEach { mode ->
            listOf(portraitFrame, landscapeFrame).forEach { frame ->
                val box = CaptureGuide.box(mode, frame)
                assertTrue(box.left >= 0f)
                assertTrue(box.top >= 0f)
                assertTrue(box.right <= 1f)
                assertTrue(box.bottom <= 1f)
                assertTrue(box.width > 0f)
                assertTrue(box.height > 0f)
            }
        }
    }

    @Test
    fun `the guide is centred`() {
        CaptureMode.entries.forEach { mode ->
            val box = CaptureGuide.box(mode, portraitFrame)
            assertTrue(abs(box.left - (1f - box.right)) < 0.001f)
            assertTrue(abs(box.top - (1f - box.bottom)) < 0.001f)
        }
    }

    @Test
    fun `coverage limits the guide in the tighter direction`() {
        // A wider-than-tall guide in a tall frame: width is the limiting dimension.
        // The box is normalised to the frame, so a width fraction is in units of frame width.
        val wide = CaptureGuide.box(CaptureMode.Whiteboard, frameAspect = 0.75f, coverage = 0.5f)
        assertEquals(0.5f, wide.width, 0.001f)
        assertEquals(
            0.5f * 0.75f / CaptureMode.Whiteboard.guideAspect,
            wide.height,
            0.001f,
        )

        // A taller-than-wide guide in a wide frame: height is the limiting dimension.
        val tall = CaptureGuide.box(CaptureMode.Receipt, frameAspect = 4f / 3f, coverage = 0.5f)
        assertEquals(0.5f, tall.height, 0.001f)
        assertEquals(
            0.5f * CaptureMode.Receipt.guideAspect / (4f / 3f),
            tall.width,
            0.001f,
        )
    }

    @Test
    fun `an invalid frame falls back to the whole frame`() {
        val box = CaptureGuide.box(CaptureMode.Receipt, 0f)
        assertEquals(0f, box.left, 0f)
        assertEquals(0f, box.top, 0f)
        assertEquals(1f, box.right, 0f)
        assertEquals(1f, box.bottom, 0f)
    }

    @Test
    fun `modes carry the preset and title they claim`() {
        assertEquals("Scan", CaptureMode.Document.titlePrefix)
        assertEquals("ID card", CaptureMode.IdCard.titlePrefix)
        assertEquals("Receipt", CaptureMode.Receipt.titlePrefix)
        assertEquals("Whiteboard", CaptureMode.Whiteboard.titlePrefix)
        assertTrue(CaptureMode.IdCard.guideAspect > 1f)
        assertTrue(CaptureMode.Receipt.guideAspect < 1f)
    }
}
