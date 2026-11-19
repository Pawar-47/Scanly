package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.core.imaging.ImageOps
import com.pawar47.scanly.domain.model.PageEdits
import com.pawar47.scanly.domain.model.PageEditsCodec
import com.pawar47.scanly.domain.model.SignaturePlacement
import org.junit.Assert.assertEquals
import org.junit.Test

class SignatureRotationTest {

    private val pageWidth = 20
    private val pageHeight = 20

    private fun whitePage(): IntArray = IntArray(pageWidth * pageHeight) {
        ImageOps.argb(255, 255, 255)
    }

    private fun pixel(page: IntArray, x: Int, y: Int): Int = page[y * pageWidth + x]

    @Test
    fun `a rotated signature leaves the corners of its box clear`() {
        val ink = ImageOps.argb(255, 0, 0)
        val stamped = SignatureStamp.apply(
            page = whitePage(),
            pageWidth = pageWidth,
            pageHeight = pageHeight,
            signature = IntArray(4) { ink },
            signatureWidth = 2,
            signatureHeight = 2,
            placement = SignaturePlacement(1, 0f, 0f, 1f, 1f, rotationDegrees = 45f),
        )

        assertEquals(ImageOps.argb(255, 255, 255), pixel(stamped, 0, 0))
        assertEquals(ink, pixel(stamped, 10, 10))
    }

    @Test
    fun `angles are normalised into minus 180 to 180`() {
        assertEquals(-90f, SignaturePlacement.normaliseAngle(270f), 0.001f)
        assertEquals(45f, SignaturePlacement.normaliseAngle(405f), 0.001f)
        assertEquals(-45f, SignaturePlacement.normaliseAngle(-45f), 0.001f)
        assertEquals(0f, SignaturePlacement.normaliseAngle(0f), 0.001f)
    }

    @Test
    fun `rotation survives an encode and decode round trip`() {
        val edits = PageEdits(
            signatures = listOf(
                SignaturePlacement(3, 0.1f, 0.2f, 0.3f, 0.1f, rotationDegrees = -35f),
            ),
        )

        val decoded = PageEditsCodec.decode(PageEditsCodec.encode(edits))

        assertEquals(-35f, decoded.signatures.first().rotationDegrees, 0.01f)
    }

    @Test
    fun `a placement written before rotation existed still decodes`() {
        val decoded = PageEditsCodec.decode(
            "v=1|rot=0|filter=Original|crop=0,0;1,0;1,1;0,1|adj=0,0,0,0|sig=5:0.1,0.2,0.3,0.1",
        )

        assertEquals(1, decoded.signatures.size)
        assertEquals(0f, decoded.signatures.first().rotationDegrees, 0.001f)
    }
}
