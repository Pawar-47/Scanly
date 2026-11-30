package com.pawar47.scanly.domain.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Which recognised line a tap on the page selects.
 *
 * The rule that matters is the overlap: a small box inside a larger one must win, because the most specific
 * thing under the finger is what a tap means. A tap on paper with no text answers nothing rather than the
 * nearest line, which would copy a word the user did not touch.
 */
class OcrLineAtTest {

    private val first = OcrLine("first line", 0.1f, 0.1f, 0.8f, 0.18f, 0.9f)
    private val second = OcrLine("second line", 0.1f, 0.2f, 0.8f, 0.28f, 0.8f)
    private val word = OcrLine("word", 0.4f, 0.21f, 0.55f, 0.27f, 0.95f)

    @Test
    fun `a tap inside a line selects it`() {
        assertEquals(first, OcrLine.at(listOf(first, second), 0.5f, 0.14f))
        assertEquals(second, OcrLine.at(listOf(first, second), 0.2f, 0.24f))
    }

    @Test
    fun `the smallest containing box wins`() {
        assertEquals(word, OcrLine.at(listOf(first, second, word), 0.45f, 0.24f))
    }

    @Test
    fun `a tap on bare paper selects nothing`() {
        assertNull(OcrLine.at(listOf(first, second), 0.5f, 0.5f))
        assertNull(OcrLine.at(emptyList(), 0.5f, 0.5f))
    }

    @Test
    fun `a line with no box is never selected`() {
        val empty = OcrLine("   ", 0.1f, 0.1f, 0.9f, 0.9f, 0.5f)

        assertNull(OcrLine.at(listOf(empty), 0.5f, 0.5f))
    }

    @Test
    fun `the box edge counts as inside the line`() {
        assertEquals(first, OcrLine.at(listOf(first), 0.1f, 0.1f))
        assertEquals(first, OcrLine.at(listOf(first), 0.8f, 0.18f))
    }
}
