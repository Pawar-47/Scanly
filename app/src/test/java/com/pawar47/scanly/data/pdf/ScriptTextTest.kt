package com.pawar47.scanly.data.pdf

import com.ibm.icu.text.ArabicShaping
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Shaping of a right-to-left line for the searchable PDF.
 *
 * PDFBox draws the glyphs of a `showText` call in the order it is given, so the layer is only correct if
 * this produces presentation forms **in visual order**: isolated forms in reverse would be a page whose
 * selectable text is not the page. The ordering is asserted against ICU4J's own logical shaping, so the
 * test states the transform rather than guessing which form a letter takes.
 */
class ScriptTextTest {

    @Test
    fun `only a script the Latin font cannot encode needs shaping`() {
        assertFalse(ScriptText.needsShaping("INVOICE 42"))
        assertFalse(ScriptText.needsShaping("Café Ünïcode"))
        assertTrue(ScriptText.needsShaping("فاتورة"))
    }

    @Test
    fun `an arabic line comes out in presentation forms`() {
        val word = "فاتورة"

        val shaped = requireNotNull(ScriptText.shape(word)) { "the shaper refused an Arabic line" }

        assertEquals(word.length, shaped.length)
        assertTrue("expected only presentation forms, got $shaped", shaped.all { it.code in 0xFE70..0xFEFF })
    }

    @Test
    fun `an arabic line is laid out right to left`() {
        val word = "فاتورة"
        val logical = ArabicShaping(ArabicShaping.LETTERS_SHAPE).shape(word)

        // One right-to-left run at the base level: visual order is the logical order reversed, which is
        // exactly what a content stream drawing glyphs left to right needs.
        assertEquals(logical.reversed(), ScriptText.shape(word))
    }
}
