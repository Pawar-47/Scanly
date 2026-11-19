package com.pawar47.scanly.domain.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrTextTest {

    @Test
    fun `clean normalises line endings and trims each line`() {
        val raw = "Hello  \r\nworld\t\r\n"
        assertEquals("Hello\nworld", OcrText.clean(raw))
    }

    @Test
    fun `clean collapses runs of blank lines to one`() {
        val raw = "one\n\n\n\ntwo\n\n"
        assertEquals("one\n\ntwo", OcrText.clean(raw))
    }

    @Test
    fun `clean removes leading blank lines but keeps the order of words`() {
        val raw = "\n\n  Alpha beta\nGamma"
        assertEquals("Alpha beta\nGamma", OcrText.clean(raw))
    }

    @Test
    fun `clean keeps text exactly as recognised apart from whitespace`() {
        val raw = "Invoice #A-12\nTotal: 1,250.00"
        assertEquals("Invoice #A-12\nTotal: 1,250.00", OcrText.clean(raw))
    }

    @Test
    fun `join skips empty pages and separates the rest`() {
        val joined = OcrText.join(listOf("first page", "   ", "", "second page"))
        assertEquals("first page\n\nsecond page", joined)
    }

    @Test
    fun `searchable flattens newlines so matches span lines`() {
        assertEquals("Total 1250.00 due", OcrText.searchable("Total\n  1250.00\t\ndue"))
    }

    @Test
    fun `preview cuts at a word boundary and marks the cut`() {
        val text = "The quick brown fox jumps over the lazy dog again and again"
        val preview = OcrText.preview(text, maxChars = 20)
        assertTrue(preview.endsWith("…"))
        assertTrue(preview.length <= 21)
        assertFalse(preview.contains("jumps over"))
    }

    @Test
    fun `preview leaves short text alone`() {
        assertEquals("Short text", OcrText.preview("Short\ntext", maxChars = 40))
    }

    @Test
    fun `arabic and urdu are supported through the adopted Tesseract engine`() {
        // Before Tesseract was adopted these were refused; ML Kit still has no model for them, so
        // they are routed to Tesseract instead and are now offered.
        assertTrue(OcrLanguage.Urdu.supported)
        assertTrue(OcrLanguage.Arabic.supported)
        assertEquals(
            listOf(
                OcrLanguage.Latin,
                OcrLanguage.Devanagari,
                OcrLanguage.Chinese,
                OcrLanguage.Japanese,
                OcrLanguage.Arabic,
                OcrLanguage.Urdu,
            ),
            OcrLanguage.supportedLanguages,
        )
    }
}
