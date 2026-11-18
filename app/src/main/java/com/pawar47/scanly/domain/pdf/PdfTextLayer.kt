package com.pawar47.scanly.domain.pdf

/**
 * What an invisible text layer can carry.
 *
 * The writer uses the built-in Helvetica font, which only encodes Latin-1: a line in Urdu,
 * Devanagari or CJK cannot be written with it, and trying would either throw or produce
 * mojibake. Such lines are therefore left out, and the page keeps its image without a layer
 * instead of pretending to be searchable. Pure, so the rule is unit-tested.
 */
object PdfTextLayer {

    /** True when every character can be encoded by Helvetica (printable Latin-1). */
    fun isLatin(text: String): Boolean = text.all { it.code in 32..255 }

    /** The lines a layer can actually carry, in page order, without blank lines. */
    fun lines(text: String?): List<String> = text
        ?.split('\n')
        ?.map { it.trim() }
        ?.filter { it.isNotEmpty() && isLatin(it) }
        ?: emptyList()
}
