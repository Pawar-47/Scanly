package com.pawar47.scanly.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SignaturePlacementCodecTest {

    @Test
    fun `placements survive an encode and decode round trip`() {
        val edits = PageEdits(
            signatures = listOf(
                SignaturePlacement(signatureId = 7, left = 0.55f, top = 0.78f, width = 0.4f, height = 0.14f),
                SignaturePlacement(signatureId = 9, left = 0.1f, top = 0.2f, width = 0.2f, height = 0.08f),
            ),
        )

        val decoded = PageEditsCodec.decode(PageEditsCodec.encode(edits))

        assertEquals(2, decoded.signatures.size)
        assertEquals(7L, decoded.signatures[0].signatureId)
        assertEquals(0.55f, decoded.signatures[0].left, 0.01f)
        assertEquals(0.78f, decoded.signatures[0].top, 0.01f)
        assertEquals(0.4f, decoded.signatures[0].width, 0.01f)
        assertEquals(9L, decoded.signatures[1].signatureId)
    }

    @Test
    fun `a page with a placement is never neutral`() {
        val plain = PageEdits()
        assertTrue(plain.isNeutral)

        val signed = plain.copy(
            signatures = listOf(
                SignaturePlacement(1, 0.5f, 0.5f, 0.3f, 0.1f),
            ),
        )
        assertTrue(!signed.isNeutral)
    }

    @Test
    fun `malformed placements are dropped instead of throwing`() {
        val decoded = PageEditsCodec.decode(
            "v=1|rot=0|filter=Original|crop=0,0;1,0;1,1;0,1|adj=0,0,0,0|sig=abc;3:x,y,1,1;4:0.1,0.2,0.3,0.1",
        )
        assertEquals(1, decoded.signatures.size)
        assertEquals(4L, decoded.signatures.first().signatureId)
    }

    @Test
    fun `placements are clamped inside the page on decode`() {
        val decoded = PageEditsCodec.decode(
            "v=1|rot=0|filter=Original|crop=0,0;1,0;1,1;0,1|adj=0,0,0,0|sig=5:0.9,0.9,0.5,0.5",
        )
        val placement = decoded.signatures.first()
        assertTrue(placement.left + placement.width <= 1.001f)
        assertTrue(placement.top + placement.height <= 1.001f)
        assertEquals(0.5f, placement.width, 0.001f)
    }

    @Test
    fun `an old page without placements still decodes`() {
        val decoded = PageEditsCodec.decode("v=1|rot=90|filter=Grayscale|crop=0,0;1,0;1,1;0,1|adj=0,0,0,0")
        assertEquals(90, decoded.rotationDegrees)
        assertEquals(FilterPreset.Grayscale, decoded.filter)
        assertTrue(decoded.signatures.isEmpty())
    }
}
