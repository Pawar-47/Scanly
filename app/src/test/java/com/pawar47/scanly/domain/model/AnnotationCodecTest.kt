package com.pawar47.scanly.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
class AnnotationCodecTest {

    @Test
    fun `highlights, ink and notes survive a round trip`() {
        val edits = PageEdits(
            highlights = listOf(Highlight(left = 0.1f, top = 0.2f, width = 0.3f, height = 0.05f)),
            ink = listOf(
                InkStroke(points = listOf(PointF2(0.1f, 0.1f), PointF2(0.5f, 0.6f))),
            ),
            notes = listOf(TextNote(text = "Paid in full", left = 0.2f, top = 0.8f, size = 0.05f)),
        )

        val decoded = PageEditsCodec.decode(PageEditsCodec.encode(edits))

        assertEquals(1, decoded.highlights.size)
        assertEquals(0.1f, decoded.highlights[0].left, 0.01f)
        assertEquals(0.05f, decoded.highlights[0].height, 0.01f)
        assertEquals(1, decoded.ink.size)
        assertEquals(2, decoded.ink[0].points.size)
        assertEquals(0.5f, decoded.ink[0].points[1].x, 0.01f)
        assertEquals(1, decoded.notes.size)
        assertEquals("Paid in full", decoded.notes[0].text)
        assertEquals(0.05f, decoded.notes[0].size, 0.01f)
    }

    @Test
    fun `note text with separators and newlines survives`() {
        val text = "Gross: 1,250.00 | Total; 1,412.50\n\nNote: 50% discount"
        val decoded = PageEditsCodec.decode(
            PageEditsCodec.encode(PageEdits(notes = listOf(TextNote(text, 0.1f, 0.1f)))),
        )
        assertEquals(text, decoded.notes[0].text)
    }

    @Test
    fun `a redaction survives a round trip and makes the page non-neutral`() {
        val edits = PageEdits(
            redactions = listOf(Redaction(left = 0.3f, top = 0.4f, width = 0.2f, height = 0.1f)),
        )
        assertTrue(!edits.isNeutral)

        val decoded = PageEditsCodec.decode(PageEditsCodec.encode(edits))
        assertEquals(1, decoded.redactions.size)
        assertEquals(0.3f, decoded.redactions[0].left, 0.01f)
        assertEquals(0.1f, decoded.redactions[0].height, 0.01f)
    }

    @Test
    fun `a page with any annotation is not neutral`() {
        assertTrue(PageEdits().isNeutral)
        assertTrue(!PageEdits(highlights = listOf(Highlight(0f, 0f, 0.2f, 0.1f))).isNeutral)
        assertTrue(!PageEdits(ink = listOf(InkStroke(listOf(PointF2(0f, 0f), PointF2(1f, 1f))))).isNeutral)
        assertTrue(!PageEdits(notes = listOf(TextNote("hi", 0f, 0f))).isNeutral)
    }

    @Test
    fun `malformed annotations are dropped instead of throwing`() {
        val decoded = PageEditsCodec.decode(
            "v=1|rot=0|filter=Original|crop=0,0;1,0;1,1;0,1|adj=0,0,0,0|" +
                "hl=bad;1,2|ink=0.1:0.1;0.2:0.2|note=:,1,2;::|",
        )
        assertTrue(decoded.highlights.isEmpty())
        assertTrue(decoded.ink.isEmpty())
        assertTrue(decoded.notes.isEmpty())
    }

    @Test
    fun `an older page without annotations still decodes`() {
        val decoded = PageEditsCodec.decode(
            "v=1|rot=0|filter=Auto|crop=0,0;1,0;1,1;0,1|adj=0,0,0,0|sig=7:0.5,0.7,0.3,0.1",
        )
        assertEquals(FilterPreset.Auto, decoded.filter)
        assertEquals(1, decoded.signatures.size)
        assertTrue(decoded.highlights.isEmpty())
        assertTrue(decoded.notes.isEmpty())
    }
}
