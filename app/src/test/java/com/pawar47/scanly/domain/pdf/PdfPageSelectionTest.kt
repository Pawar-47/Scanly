package com.pawar47.scanly.domain.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfPageSelectionTest {

    private fun pages(spec: String, count: Int): List<Int> {
        val result = PdfPageSelection.parse(spec, count)
        assertTrue("expected pages for '$spec', got $result", result is PdfPageSelection.Result.Pages)
        return (result as PdfPageSelection.Result.Pages).indices
    }

    private fun problem(spec: String, count: Int): PdfPageSelection.Problem {
        val result = PdfPageSelection.parse(spec, count)
        assertTrue("expected a refusal for '$spec', got $result", result is PdfPageSelection.Result.Invalid)
        return (result as PdfPageSelection.Result.Invalid).problem
    }

    @Test
    fun `a single page becomes a zero based index`() {
        assertEquals(listOf(3), pages("4", 6))
        assertEquals(listOf(0), pages("1", 1))
    }

    @Test
    fun `ranges expand in the order written`() {
        assertEquals(listOf(0, 1, 2, 4), pages("1-3,5", 6))
        assertEquals(listOf(2, 0), pages("3,1", 3))
    }

    @Test
    fun `an open ended range runs to the file`() {
        assertEquals(listOf(1, 2, 3), pages("2-", 4))
        assertEquals(listOf(0, 1), pages("-2", 4))
    }

    @Test
    fun `all and star select the whole file`() {
        assertEquals(listOf(0, 1, 2), pages("all", 3))
        assertEquals(listOf(0, 1, 2), pages("ALL", 3))
        assertEquals(listOf(0, 1, 2), pages("*", 3))
    }

    @Test
    fun `a repeated page is kept, because this is a page order`() {
        assertEquals(listOf(0, 0, 1), pages("1,1,2", 2))
    }

    @Test
    fun `a page the file does not have is refused`() {
        assertEquals(PdfPageSelection.Problem.OutOfRange, problem("9", 3))
        assertEquals(PdfPageSelection.Problem.OutOfRange, problem("0", 3))
        assertEquals(PdfPageSelection.Problem.OutOfRange, problem("2-9", 3))
        assertEquals(PdfPageSelection.Problem.OutOfRange, problem("5", 0))
    }

    @Test
    fun `a backwards range and junk are refused`() {
        assertEquals(PdfPageSelection.Problem.Malformed, problem("3-1", 5))
        assertEquals(PdfPageSelection.Problem.Malformed, problem("abc", 5))
        assertEquals(PdfPageSelection.Problem.Malformed, problem("1-2-3", 5))
        assertEquals(PdfPageSelection.Problem.Malformed, problem("1,,2", 5))
        assertEquals(PdfPageSelection.Problem.Malformed, problem("2.5", 5))
    }

    @Test
    fun `nothing written is refused`() {
        assertEquals(PdfPageSelection.Problem.Empty, problem("", 5))
        assertEquals(PdfPageSelection.Problem.Empty, problem("   ", 5))
    }

    @Test
    fun `rotation is snapped to a quarter turn and normalised`() {
        assertEquals(0, PdfPageSelection.rotation(0))
        assertEquals(90, PdfPageSelection.rotation(90))
        assertEquals(180, PdfPageSelection.rotation(180))
        assertEquals(270, PdfPageSelection.rotation(-90))
        assertEquals(90, PdfPageSelection.rotation(450))
        assertEquals(0, PdfPageSelection.rotation(360))
        assertEquals(0, PdfPageSelection.rotation(44))
        assertEquals(90, PdfPageSelection.rotation(46))
        // Exactly halfway between 270 and a full turn snaps up, which is 0.
        assertEquals(0, PdfPageSelection.rotation(-45))
    }
}
