package com.pawar47.scanly.domain.ocr

/**
 * One recognised line: its text, its box on the page and its confidence.
 *
 * The box is what lets the searchable PDF draw a word where the word actually is, instead of on a row of
 * its own — and it is what a future selectable-text region would need. [confidence] is ML Kit's own
 * figure; [UNMEASURED] means the recogniser did not report one (a bundled model older than Play services
 * 22.30, or an engine that cannot report confidence at all), which is different from "zero confidence".
 */
data class OcrLine(
    val text: String,
    /** Normalised to the page: 0,0 is the top-left corner, 1,1 the bottom-right. */
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val confidence: Float = UNMEASURED,
) {
    /** True when there is nothing to place: no text, or a box with no area. */
    val isEmpty: Boolean
        get() = text.isBlank() || right <= left || bottom <= top

    /** Keeps the box inside the page and the confidence in its own range. */
    fun clamped(): OcrLine {
        val safeLeft = left.coerceIn(0f, 1f)
        val safeTop = top.coerceIn(0f, 1f)
        val safeRight = right.coerceIn(safeLeft, 1f)
        val safeBottom = bottom.coerceIn(safeTop, 1f)
        return copy(
            text = text.replace('\n', ' ').replace('\r', ' ').trim(),
            left = safeLeft,
            top = safeTop,
            right = safeRight,
            bottom = safeBottom,
            confidence = if (confidence < 0f) UNMEASURED else confidence.coerceAtMost(1f),
        )
    }

    companion object {
        /** Reported when the recogniser has no confidence for a line. */
        const val UNMEASURED = -1f

        /**
         * The line whose box contains the normalised point, or null.
         *
         * The **smallest** containing box wins, because boxes can overlap (a line inside a paragraph,
         * a word inside a line): the smallest is the most specific thing under the finger, which is what a
         * tap means.
         */
        fun at(lines: List<OcrLine>, x: Float, y: Float): OcrLine? {
            var best: OcrLine? = null
            var bestArea = Float.MAX_VALUE
            for (line in lines) {
                if (line.isEmpty) continue
                if (x < line.left || x > line.right) continue
                if (y < line.top || y > line.bottom) continue
                val area = (line.right - line.left) * (line.bottom - line.top)
                if (area < bestArea) {
                    bestArea = area
                    best = line
                }
            }
            return best
        }
    }
}

/**
 * Serialises line boxes for the side-car file beside a page.
 *
 * One entry per line, `left,top,right,bottom,confidence|text`, with the numbers rounded to three
 * decimals and the text kept last so its own punctuation cannot split the fields. Kept out of the database
 * on purpose: OCR output is stored separately from the page row and the image, so re-running recognition is
 * a file swap with no schema change, and an entry this codec cannot read is skipped rather than thrown.
 */
object OcrLineCodec {

    private const val SEPARATOR = '|'

    fun encode(lines: List<OcrLine>): String = lines
        .map { it.clamped() }
        .filterNot { it.isEmpty }
        .joinToString("\n") { line ->
            buildString {
                append(round(line.left))
                append(',')
                append(round(line.top))
                append(',')
                append(round(line.right))
                append(',')
                append(round(line.bottom))
                append(',')
                append(round(line.confidence))
                append(SEPARATOR)
                append(line.text)
            }
        }

    fun decode(spec: String?): List<OcrLine> {
        if (spec.isNullOrBlank()) return emptyList()
        val lines = ArrayList<OcrLine>()
        for (entry in spec.split('\n')) {
            if (entry.isBlank()) continue
            val separator = entry.indexOf(SEPARATOR)
            if (separator <= 0) continue
            val numbers = entry.substring(0, separator).split(',')
            if (numbers.size != 5) continue
            val left = numbers[0].toFloatOrNull() ?: continue
            val top = numbers[1].toFloatOrNull() ?: continue
            val right = numbers[2].toFloatOrNull() ?: continue
            val bottom = numbers[3].toFloatOrNull() ?: continue
            val confidence = numbers[4].toFloatOrNull() ?: OcrLine.UNMEASURED
            val text = entry.substring(separator + 1)
            if (text.isBlank()) continue
            lines += OcrLine(text, left, top, right, bottom, confidence).clamped()
        }
        return lines
    }

    private fun round(value: Float): String {
        if (value.isNaN()) return "0.0"
        return (kotlin.math.round(value * 1000f) / 1000f).toString()
    }
}
