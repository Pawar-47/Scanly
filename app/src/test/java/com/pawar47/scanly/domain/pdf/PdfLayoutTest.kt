package com.pawar47.scanly.domain.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PdfLayoutTest {

    @Test
    fun `A4 portrait capture stays on a portrait A4 page and is centred`() {
        val geometry = PdfLayout.geometry(1200, 1600, PdfPageSize.A4, margin = 18)

        assertEquals(PdfLayout.A4_WIDTH, geometry.pageWidth)
        assertEquals(PdfLayout.A4_HEIGHT, geometry.pageHeight)
        assertTrue(geometry.left >= 18)
        assertTrue(geometry.top >= 18)
        assertTrue(geometry.right <= PdfLayout.A4_WIDTH - 18)
        assertTrue(geometry.bottom <= PdfLayout.A4_HEIGHT - 18)
        assertTrue(abs(geometry.left - (geometry.pageWidth - geometry.right)) <= 1)
        assertTrue(abs(geometry.top - (geometry.pageHeight - geometry.bottom)) <= 1)
    }

    @Test
    fun `aspect ratio is preserved within a pixel`() {
        val cases = listOf(
            1200 to 1600,
            1600 to 1200,
            2480 to 3508,
            1000 to 1000,
        )
        cases.forEach { (width, height) ->
            val geometry = PdfLayout.geometry(width, height, PdfPageSize.A4)
            val sourceRatio = width.toFloat() / height.toFloat()
            val drawnRatio = geometry.width.toFloat() / geometry.height.toFloat()
            assertTrue(
                "ratio drifted for ${width}x$height: $drawnRatio vs $sourceRatio",
                abs(sourceRatio - drawnRatio) < 0.02f,
            )
        }
    }

    @Test
    fun `the image fills the margin box in the tighter direction`() {
        val wide = PdfLayout.geometry(2000, 500, PdfPageSize.A4, margin = 18)
        // Much wider than tall: the width is the limiting dimension.
        assertEquals(PdfLayout.A4_HEIGHT - 36, wide.width)
        assertTrue(wide.height < wide.width)

        val tall = PdfLayout.geometry(500, 2000, PdfPageSize.A4, margin = 18)
        assertEquals(PdfLayout.A4_HEIGHT - 36, tall.height)
    }

    @Test
    fun `landscape captures get a landscape sheet`() {
        val geometry = PdfLayout.geometry(1600, 1200, PdfPageSize.A4)
        assertEquals(PdfLayout.A4_HEIGHT, geometry.pageWidth)
        assertEquals(PdfLayout.A4_WIDTH, geometry.pageHeight)
    }

    @Test
    fun `Letter uses its own paper size`() {
        val geometry = PdfLayout.geometry(1200, 1600, PdfPageSize.Letter)
        assertEquals(PdfLayout.LETTER_WIDTH, geometry.pageWidth)
        assertEquals(PdfLayout.LETTER_HEIGHT, geometry.pageHeight)
    }

    @Test
    fun `fit to image drops the margin and keeps the capture shape`() {
        val geometry = PdfLayout.geometry(1000, 2000, PdfPageSize.FitToImage)

        assertEquals(0, geometry.left)
        assertEquals(0, geometry.top)
        assertEquals(geometry.pageWidth, geometry.width)
        assertEquals(geometry.pageHeight, geometry.height)
        assertEquals(PdfLayout.A4_HEIGHT, maxOf(geometry.pageWidth, geometry.pageHeight))
        assertEquals(2f, geometry.pageHeight.toFloat() / geometry.pageWidth.toFloat(), 0.02f)
    }

    @Test
    fun `degenerate sources never produce an empty page`() {
        val geometry = PdfLayout.geometry(0, 0, PdfPageSize.A4)
        assertTrue(geometry.pageWidth > 0)
        assertTrue(geometry.pageHeight > 0)
        assertTrue(geometry.width >= 1)
        assertTrue(geometry.height >= 1)
    }

    @Test
    fun `an absurd margin is clamped instead of collapsing the page`() {
        val geometry = PdfLayout.geometry(1200, 1600, PdfPageSize.A4, margin = 5000)
        assertTrue(geometry.width >= 1)
        assertTrue(geometry.height >= 1)
        assertTrue(geometry.left >= 0)
        assertTrue(geometry.right <= geometry.pageWidth)
    }

    @Test
    fun `compression levels trade detail for size in one direction`() {
        val high = PdfLayout.renderProfile(PdfQuality.High)
        val balanced = PdfLayout.renderProfile(PdfQuality.Balanced)
        val small = PdfLayout.renderProfile(PdfQuality.Small)

        assertTrue(high.renderDimension > balanced.renderDimension)
        assertTrue(balanced.renderDimension > small.renderDimension)
        assertTrue(high.jpegQuality > balanced.jpegQuality)
        assertTrue(balanced.jpegQuality > small.jpegQuality)
        assertTrue(small.renderDimension >= 1024)
        assertTrue(small.jpegQuality in 60..100)
    }
}
