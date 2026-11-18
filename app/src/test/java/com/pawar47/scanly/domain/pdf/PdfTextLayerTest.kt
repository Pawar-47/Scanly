package com.pawar47.scanly.domain.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfTextLayerTest {

    @Test
    fun `latin text can be carried by the built-in font`() {
        assertTrue(PdfTextLayer.isLatin("Invoice No: INV-2026-114"))
        assertTrue(PdfTextLayer.isLatin("Total 1,412.50 USD"))
        assertTrue(PdfTextLayer.isLatin("Café Müller"))
    }

    @Test
    fun `urdu, devanagari and CJK cannot`() {
        assertFalse(PdfTextLayer.isLatin("کل رقم 1,412.50"))
        assertFalse(PdfTextLayer.isLatin("कुल राशि"))
        assertFalse(PdfTextLayer.isLatin("合計金額"))
    }

    @Test
    fun `lines keeps order and drops blanks and non-Latin lines`() {
        val text = "Invoice\n\n  Total: 10.00  \nکل رقم\nPaid"
        assertEquals(listOf("Invoice", "Total: 10.00", "Paid"), PdfTextLayer.lines(text))
    }

    @Test
    fun `missing text yields no lines`() {
        assertTrue(PdfTextLayer.lines(null).isEmpty())
        assertTrue(PdfTextLayer.lines("").isEmpty())
        assertTrue(PdfTextLayer.lines("  \n   \n").isEmpty())
    }

    @Test
    fun `a page with only non-Latin text yields no layer`() {
        assertTrue(PdfTextLayer.lines("کل رقم\nادا شدہ").isEmpty())
    }
}
