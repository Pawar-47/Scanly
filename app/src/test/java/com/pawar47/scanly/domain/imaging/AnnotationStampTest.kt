package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.core.imaging.ImageOps
import com.pawar47.scanly.domain.model.Highlight
import com.pawar47.scanly.domain.model.InkStroke
import com.pawar47.scanly.domain.model.PointF2
import com.pawar47.scanly.domain.model.Redaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnnotationStampTest {

    private val width = 12
    private val height = 12

    private fun whitePage(): IntArray = IntArray(width * height) {
        ImageOps.argb(255, 255, 255)
    }

    private fun pixel(page: IntArray, x: Int, y: Int): Int = page[y * width + x]

    @Test
    fun `a highlight tints its rectangle and leaves the rest alone`() {
        val page = whitePage()
        val stamped = AnnotationStamp.applyHighlights(
            page = page,
            pageWidth = width,
            pageHeight = height,
            highlights = listOf(Highlight(left = 0f, top = 0f, width = 0.5f, height = 0.5f)),
        )

        val inside = pixel(stamped, 1, 1)
        assertNotEquals(ImageOps.argb(255, 255, 255), inside)
        assertTrue("green should stay high", ImageOps.green(inside) > 200)
        assertTrue("blue should drop under a yellow wash", ImageOps.blue(inside) < 250)

        assertEquals(ImageOps.argb(255, 255, 255), pixel(stamped, 9, 9))
    }

    @Test
    fun `a zero-alpha highlight changes nothing`() {
        val page = whitePage()
        assertEquals(
            page.toList(),
            AnnotationStamp.applyHighlights(
                page = page,
                pageWidth = width,
                pageHeight = height,
                highlights = listOf(Highlight(0f, 0f, 1f, 1f)),
                alpha = 0,
            ).toList(),
        )
    }

    @Test
    fun `ink paints on the stroke and not beside it`() {
        val stamped = AnnotationStamp.applyInk(
            page = whitePage(),
            pageWidth = width,
            pageHeight = height,
            strokes = listOf(
                InkStroke(
                    points = listOf(PointF2(0.1f, 0.1f), PointF2(0.9f, 0.1f)),
                    width = 0.02f,
                ),
            ),
        )

        assertEquals(AnnotationStamp.INK_COLOUR, pixel(stamped, 6, 1))
        assertEquals(ImageOps.argb(255, 255, 255), pixel(stamped, 6, 9))
    }

    @Test
    fun `a one-point stroke draws nothing`() {
        val page = whitePage()
        assertEquals(
            page.toList(),
            AnnotationStamp.applyInk(
                page = page,
                pageWidth = width,
                pageHeight = height,
                strokes = listOf(InkStroke(points = listOf(PointF2(0.5f, 0.5f)))),
            ).toList(),
        )
    }

    @Test
    fun `the caller's buffer is never modified`() {
        val page = whitePage()
        val copy = page.copyOf()
        AnnotationStamp.applyInk(
            page = page,
            pageWidth = width,
            pageHeight = height,
            strokes = listOf(InkStroke(listOf(PointF2(0f, 0f), PointF2(1f, 1f)))),
        )
        AnnotationStamp.applyHighlights(
            page = page,
            pageWidth = width,
            pageHeight = height,
            highlights = listOf(Highlight(0.2f, 0.2f, 0.4f, 0.4f)),
        )
        assertEquals(copy.toList(), page.toList())
    }

    @Test
    fun `a redaction replaces the pixels under it with solid black`() {
        val stamped = AnnotationStamp.applyRedactions(
            page = whitePage(),
            pageWidth = width,
            pageHeight = height,
            redactions = listOf(Redaction(left = 0.25f, top = 0.25f, width = 0.5f, height = 0.5f)),
        )

        for (y in 3..8) {
            for (x in 3..8) {
                assertEquals(ImageOps.argb(0, 0, 0), pixel(stamped, x, y))
            }
        }
        assertEquals(ImageOps.argb(255, 255, 255), pixel(stamped, 0, 0))
        assertEquals(ImageOps.argb(255, 255, 255), pixel(stamped, 11, 11))
    }

    @Test
    fun `a redaction outside the page is clamped and still lands`() {
        val stamped = AnnotationStamp.applyRedactions(
            page = whitePage(),
            pageWidth = width,
            pageHeight = height,
            redactions = listOf(Redaction(left = 0.9f, top = 0.9f, width = 0.5f, height = 0.5f)),
        )
        assertEquals(ImageOps.argb(0, 0, 0), pixel(stamped, 11, 11))
    }

    @Test
    fun `marks outside the page are clamped inside it`() {
        val stamped = AnnotationStamp.applyHighlights(
            page = whitePage(),
            pageWidth = width,
            pageHeight = height,
            highlights = listOf(Highlight(left = 0.75f, top = 0.75f, width = 0.6f, height = 0.6f)),
        )
        assertNotEquals(ImageOps.argb(255, 255, 255), pixel(stamped, 11, 11))
    }

    @Test
    fun `degenerate pages return unchanged`() {
        val page = whitePage()
        assertEquals(
            page.toList(),
            AnnotationStamp.applyHighlights(
                page = page,
                pageWidth = 0,
                pageHeight = 0,
                highlights = listOf(Highlight(0f, 0f, 1f, 1f)),
            ).toList(),
        )
    }
}
