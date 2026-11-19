package com.pawar47.scanly.domain.pdf

/**
 * A page selection written the way a person writes one: `1-3,5`, `4`, `2-`, `all`.
 *
 * The result is a list of **0-based** page indices in the order written, so one parser serves both
 * "keep these pages" and "put the pages in this order". Duplicates are kept deliberately — `1,1,2`
 * is a page order someone may legitimately want, and silently dropping a repeat would write a
 * document they did not ask for.
 *
 * Pure Kotlin with no Android types, so the rules are unit-tested instead of hoped for.
 */
object PdfPageSelection {

    enum class Problem {
        /** Nothing was written. */
        Empty,

        /** Not a page number or range at all, or a range that runs backwards. */
        Malformed,

        /** A page number the file does not have. */
        OutOfRange,
    }

    sealed interface Result {
        /** 0-based indices, in output order. */
        data class Pages(val indices: List<Int>) : Result

        data class Invalid(val problem: Problem, val token: String) : Result
    }

    fun parse(spec: String, pageCount: Int): Result {
        val trimmed = spec.trim()
        if (trimmed.isEmpty()) return Result.Invalid(Problem.Empty, trimmed)
        if (pageCount <= 0) return Result.Invalid(Problem.OutOfRange, trimmed)
        if (trimmed.equals("all", ignoreCase = true) || trimmed == "*") {
            return Result.Pages((0 until pageCount).toList())
        }

        val indices = mutableListOf<Int>()
        for (raw in trimmed.split(',')) {
            val token = raw.trim()
            if (token.isEmpty()) return Result.Invalid(Problem.Malformed, token)
            when (val parsed = parseToken(token, pageCount)) {
                is Token.Pages -> indices += parsed.indices
                Token.Malformed -> return Result.Invalid(Problem.Malformed, token)
                Token.OutOfRange -> return Result.Invalid(Problem.OutOfRange, token)
            }
        }
        if (indices.isEmpty()) return Result.Invalid(Problem.Empty, trimmed)
        return Result.Pages(indices)
    }

    /**
     * PdfBox only accepts page rotations that are multiples of 90, so anything else is snapped to
     * the nearest quarter turn and normalised into 0..359 — a value outside that range would be
     * written into the PDF and read back as a broken page.
     */
    fun rotation(degrees: Int): Int {
        val normalised = ((degrees % 360) + 360) % 360
        return (((normalised + 45) / 90) * 90) % 360
    }

    private sealed interface Token {
        data class Pages(val indices: List<Int>) : Token
        data object Malformed : Token
        data object OutOfRange : Token
    }

    /** `n`, `n-m`, `n-` (to the end) and `-m` (from the start), all 1-based as written. */
    private fun parseToken(token: String, pageCount: Int): Token {
        val dash = token.indexOf('-')
        if (dash < 0) {
            val page = token.toIntOrNull() ?: return Token.Malformed
            if (page < 1 || page > pageCount) return Token.OutOfRange
            return Token.Pages(listOf(page - 1))
        }
        if (token.indexOf('-', dash + 1) >= 0) return Token.Malformed

        val startText = token.substring(0, dash).trim()
        val endText = token.substring(dash + 1).trim()
        val start = if (startText.isEmpty()) 1 else startText.toIntOrNull() ?: return Token.Malformed
        val end = if (endText.isEmpty()) pageCount else endText.toIntOrNull() ?: return Token.Malformed
        if (start < 1 || end < 1 || start > pageCount || end > pageCount) return Token.OutOfRange
        if (end < start) return Token.Malformed
        return Token.Pages((start - 1..end - 1).toList())
    }
}
