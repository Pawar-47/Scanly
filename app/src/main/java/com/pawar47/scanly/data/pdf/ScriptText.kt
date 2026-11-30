package com.pawar47.scanly.data.pdf

import com.ibm.icu.text.ArabicShaping
import com.ibm.icu.text.Bidi

/**
 * Shapes right-to-left text for a PDF content stream.
 *
 * PDFBox writes the glyphs of a `showText` call **in the order it is given**, with no complex-text layout
 * at all: no contextual forms, no ligatures, no bidi reordering. Feeding it logical Arabic or Urdu text
 * therefore produces isolated forms in reverse order — wrong output, not merely poor output. That is why the
 * searchable layer was Latin-only rather than pretending.
 *
 * The shaper is ICU4J rather than `android.icu`: the platform exposes `Bidi` but **not**
 * `ArabicShaping`, which is the half that produces the contextual forms. ICU4J is the same library, is
 * licensed under the Unicode licence, and is the only on-device option short of shipping HarfBuzz through
 * the NDK. It is large, so it is documented in `docs/DEPENDENCIES.md` as the cost of correct
 * right-to-left output.
 *
 * Honest limits: this is one line at a time and does not run full paragraph bidi, so a line that mixes a
 * right-to-left script with a long Latin run inside it may order its parts imperfectly. ICU4J is pure Java,
 * so the shaping is covered by a JVM test (`ScriptTextTest`) rather than an instrumented one.
 */
object ScriptText {

    /** True when the line contains a character the built-in Latin font cannot encode. */
    fun needsShaping(text: String): Boolean = text.any { it.code !in 32..255 }

    /**
     * Presentation forms of [text] in visual order, or null when the shaper refuses it.
     *
     * `null` means "do not draw this line": a layer with a mis-shaped line would be worse than a page
     * without one, because a reader would select text that is not what the page says.
     */
    fun shape(text: String): String? = runCatching {
        val presentation = ArabicShaping(ArabicShaping.LETTERS_SHAPE).shape(text)
        // `writeReordered` returns the reordered text itself, so it is used as it comes: Kotlin's
        // `String` constructors take a CharArray, not a String, so wrapping the result builds nothing.
        // `DO_MIRRORING` is a `short` and Kotlin does not widen it to the `int` the call wants.
        val bidi = Bidi(presentation, Bidi.DIRECTION_DEFAULT_RIGHT_TO_LEFT)
        bidi.writeReordered(Bidi.DO_MIRRORING.toInt())
    }.getOrNull()
}
