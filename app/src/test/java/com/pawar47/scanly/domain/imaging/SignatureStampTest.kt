package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.core.imaging.ImageOps
import com.pawar47.scanly.domain.model.SignaturePlacement
import org.junit.Assert.assertEquals
import org.junit.Test

class SignatureStampTest {

    private val pageWidth = 10
    private val pageHeight = 10

    private fun whitePage(): IntArray = IntArray(pageWidth * pageHeight) {
        ImageOps.argb(255, 255, 255)
    }

    private fun solidSignature(argb: Int): IntArray = IntArray(4) { argb }

    private fun pixel(page: IntArray, x: Int, y: Int): Int = page[y * pageWidth + x]

    @Test
    fun `an opaque signature covers the placement and nothing else`() {
        val red = ImageOps.argb(255, 0, 0)
        val stamped = SignatureStamp.apply(
            page = whitePage(),
            pageWidth = pageWidth,
            pageHeight = pageHeight,
            signature = solidSignature(red),
            signatureWidth = 2,
            signatureHeight = 2,
            placement = SignaturePlacement(1, left = 0f, top = 0f, width = 0.5f, height = 0.5f),
        )

        assertEquals(red, pixel(stamped, 0, 0))
        assertEquals(red, pixel(stamped, 4, 4))
        assertEquals(
            ImageOps.argb(255, 255, 255),
            pixel(stamped, 5, 0),
        )
        assertEquals(
            ImageOps.argb(255, 255, 255),
            pixel(stamped, 0, 5),
        )
    }

    @Test
    fun `a fully transparent signature leaves the page untouched`() {
        val page = whitePage()
        val stamped = SignatureStamp.apply(
            page = page,
            pageWidth = pageWidth,
            pageHeight = pageHeight,
            signature = solidSignature(0),
            signatureWidth = 2,
            signatureHeight = 2,
            placement = SignaturePlacement(1, left = 0.1f, top = 0.1f, width = 0.5f, height = 0.5f),
        )
        assertEquals(page.toList(), stamped.toList())
    }

    @Test
    fun `half transparency lands between the page and the ink`() {
        val black = ImageOps.argb(0, 0, 0)
        val halfBlack = (128 shl 24) or 0
        val stamped = SignatureStamp.apply(
            page = whitePage(),
            pageWidth = pageWidth,
            pageHeight = pageHeight,
            signature = solidSignature(halfBlack),
            signatureWidth = 1,
            signatureHeight = 1,
            placement = SignaturePlacement(1, left = 0f, top = 0f, width = 1f, height = 1f),
        )
        val mixed = pixel(stamped, 5, 5)
        assertEquals(127, ImageOps.red(mixed))
        assertEquals(127, ImageOps.green(mixed))
        assertEquals(127, ImageOps.blue(mixed))
    }

    @Test
    fun `the caller's page buffer is never modified`() {
        val page = whitePage()
        val copy = page.copyOf()
        SignatureStamp.apply(
            page = page,
            pageWidth = pageWidth,
            pageHeight = pageHeight,
            signature = solidSignature(ImageOps.argb(0, 0, 255)),
            signatureWidth = 2,
            signatureHeight = 2,
            placement = SignaturePlacement(1, left = 0.2f, top = 0.2f, width = 0.4f, height = 0.4f),
        )
        assertEquals(copy.toList(), page.toList())
    }

    @Test
    fun `a placement outside the page is clamped instead of drawing nowhere`() {
        val blue = ImageOps.argb(0, 0, 255)
        val stamped = SignatureStamp.apply(
            page = whitePage(),
            pageWidth = pageWidth,
            pageHeight = pageHeight,
            signature = solidSignature(blue),
            signatureWidth = 2,
            signatureHeight = 2,
            placement = SignaturePlacement(1, left = 2f, top = 2f, width = 0.4f, height = 0.4f),
        )
        assertEquals(blue, pixel(stamped, 9, 9))
    }

    @Test
    fun `degenerate inputs return the page unchanged`() {
        val page = whitePage()
        assertEquals(
            page.toList(),
            SignatureStamp.apply(
                page = page,
                pageWidth = pageWidth,
                pageHeight = pageHeight,
                signature = IntArray(0),
                signatureWidth = 0,
                signatureHeight = 0,
                placement = SignaturePlacement(1, 0f, 0f, 0.2f, 0.2f),
            ).toList(),
        )
    }
}
