package com.pawar47.scanly.domain.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The OCR line-box codec.
 *
 * Boxes are written to a side-car file beside a page, so this format is read back by the searchable
 * exporter: a malformed entry must be skipped rather than throw, and a box outside the page must be
 * clamped rather than placed off the page.
 */
class OcrLineCodecTest {

    @Test
    fun `line boxes round trip through the file format`() {
        val lines = listOf(
            OcrLine("INVOICE 42", 0.12f, 0.08f, 0.62f, 0.14f, 0.93f),
            OcrLine("Total 120.00", 0.4f, 0.72f, 0.9f, 0.79f, 0.81f),
        )

        val decoded = OcrLineCodec.decode(OcrLineCodec.encode(lines))

        assertEquals(2, decoded.size)
        assertEquals("INVOICE 42", decoded[0].text)
        assertEquals(0.12f, decoded[0].left, 0.002f)
        assertEquals(0.62f, decoded[0].right, 0.002f)
        assertEquals(0.14f, decoded[0].bottom, 0.002f)
        assertEquals(0.93f, decoded[0].confidence, 0.002f)
        assertEquals("Total 120.00", decoded[1].text)
    }

    @Test
    fun `a text with the separator in it survives`() {
        val line = OcrLine("a|b, c", 0.1f, 0.1f, 0.5f, 0.2f, 0.5f)

        val decoded = OcrLineCodec.decode(OcrLineCodec.encode(listOf(line)))

        assertEquals(1, decoded.size)
        assertEquals("a|b, c", decoded[0].text)
    }

    @Test
    fun `malformed entries are skipped rather than thrown`() {
        val spec = listOf(
            "garbage",
            "0.1,0.2,0.3|only four numbers",
            "0.1,0.2,0.3,0.4,0.5|",
            "0.1,0.2,0.3,0.4,0.5|good line",
            "",
        ).joinToString("\n")

        val decoded = OcrLineCodec.decode(spec)

        assertEquals(1, decoded.size)
        assertEquals("good line", decoded[0].text)
        assertEquals(emptyList<OcrLine>(), OcrLineCodec.decode(null))
    }

    @Test
    fun `a box outside the page is clamped into it`() {
        val decoded = OcrLineCodec.decode("-0.4,-0.2,1.6,1.9,2.0|clamped")

        assertEquals(1, decoded.size)
        assertTrue(decoded[0].left in 0f..1f)
        assertTrue(decoded[0].right in decoded[0].left..1f)
        assertTrue(decoded[0].bottom in decoded[0].top..1f)
        assertEquals(1f, decoded[0].confidence, 0.0001f)
    }

    @Test
    fun `an unmeasured confidence survives the round trip`() {
        val line = OcrLine("unmeasured", 0.1f, 0.1f, 0.4f, 0.2f)

        val decoded = OcrLineCodec.decode(OcrLineCodec.encode(listOf(line)))

        assertEquals(OcrLine.UNMEASURED, decoded[0].confidence, 0.0001f)
    }

    @Test
    fun `empty text and empty boxes are not written`() {
        val lines = listOf(
            OcrLine("kept", 0.1f, 0.1f, 0.4f, 0.2f),
            OcrLine("   ", 0.1f, 0.1f, 0.4f, 0.2f),
            OcrLine("no area", 0.5f, 0.5f, 0.5f, 0.9f),
        )

        val decoded = OcrLineCodec.decode(OcrLineCodec.encode(lines))

        assertEquals(1, decoded.size)
        assertEquals("kept", decoded[0].text)
    }
}
