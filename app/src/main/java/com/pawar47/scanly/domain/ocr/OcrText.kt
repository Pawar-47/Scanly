package com.pawar47.scanly.domain.ocr

/**
 * Scripts the app can recognise.
 *
 * ML Kit's bundled recognisers cover four scripts. Arabic and Urdu have no ML Kit model, so they
 * are read by the adopted Tesseract engine instead (Apache-2.0, bundled `ara`/`urd` models). Every
 * entry is offered only because an engine on the device can actually read it; accuracy per script
 * is reported in `docs/TESTING.md` rather than assumed.
 */
enum class OcrLanguage(val supported: Boolean) {
    Latin(true),
    Devanagari(true),
    Chinese(true),
    Japanese(true),
    Arabic(true),
    Urdu(true),
    ;

    companion object {
        /** The scripts a document can actually be recognised in. */
        val supportedLanguages: List<OcrLanguage> = entries.filter { it.supported }
    }
}

/**
 * Pure post-processing for recogniser output.
 *
 * Kept free of Android types so the rules that decide what a user sees — line breaks, blank
 * lines, search text, previews — are unit-tested rather than eyeballed.
 */
object OcrText {

    /**
     * Normalises line endings, trims trailing whitespace and collapses runs of blank lines to a
     * single empty line. Recognition output is otherwise left as the engine produced it: guessing
     * at word boundaries is how OCR results get silently corrupted.
     */
    fun clean(raw: String): String {
        val normalised = raw.replace("\r\n", "\n").replace('\r', '\n')
        val kept = mutableListOf<String>()
        var previousBlank = false
        normalised.split('\n').forEach { line ->
            if (line.isBlank()) {
                if (!previousBlank && kept.isNotEmpty()) kept += ""
                previousBlank = true
            } else {
                kept += line.trim()
                previousBlank = false
            }
        }
        return kept.joinToString("\n").trim()
    }

    /** Joins page texts for copy and share, skipping pages that produced nothing. */
    fun join(pages: List<String>): String = pages
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .joinToString("\n\n")

    /** Single-line form used for matching, so a search for "total" also finds it across lines. */
    fun searchable(text: String): String = text.replace(Regex("\\s+"), " ").trim()

    /** A short form for list rows and notices, cut at a word boundary where possible. */
    fun preview(text: String, maxChars: Int = 160): String {
        val single = searchable(text)
        if (single.length <= maxChars) return single
        val cut = single.take(maxChars)
        val lastSpace = cut.lastIndexOf(' ')
        val body = if (lastSpace > maxChars / 2) cut.take(lastSpace) else cut
        return "$body…"
    }
}
