package com.pawar47.scanly.data.pdf

import android.icu.text.ArabicShaping
import android.icu.text.Bidi

/**
 * Shapes right-to-left text for a PDF content stream.
 *
 * PDFBox writes the glyphs of a `showText` call **in the order it is given**, with no complex-text layout
 * at all: no contextual forms, no ligatures, no bidi reordering. Feeding it logical Arabic or Urdu text
 * therefore produces isolated forms in reverse order — wrong output, not merely poor output. That is why the
 * searchable layer was Latin-only rather than pretending.
 *
 * The platform's own ICU does both jobs, so no dependency is added: [ArabicShaping] turns each letter into
 * the presentation form its neighbours imply, and [Bidi] reorders the line into visual order. The result is
 * drawn with a bundled font whose character map contains those presentation forms.
 *
 * Honest limits: this is one line at a time and does not run full paragraph bidi, so a line that mixes a
 * right-to-left script with a long Latin run inside it may order its parts imperfectly. The shaping is done
 * by the platform, so it is covered by an instrumented test rather than a JVM one.
 */
object ScriptText {

    /** True when the line contains a character the built-in Latin font cannot encode. */
    fun needsShaping(text: String): Boolean = text.any { it.code !in 32..255 }

    /**
     * Presentation forms of [text] in visual order, or null when the platform shaper refuses it.
     *
     * `null` means "do not draw this line": a layer with a mis-shaped line would be worse than a page
     * without one, because a reader would select text that is not what the page says.
     */
    fun shape(text: String): String? = runCatching {
        val presentation = ArabicShaping(ArabicShaping.LETTERS_SHAPE).shape(text)
        val bidi = Bidi(presentation, Bidi.DIRECTION_DEFAULT_RIGHT_TO_LEFT)
        String(bidi.writeReordered(Bidi.DO_MIRRORING))
    }.getOrNull()
}
