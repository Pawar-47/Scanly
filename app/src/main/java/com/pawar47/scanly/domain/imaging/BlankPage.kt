package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.core.imaging.GrayImage
import com.pawar47.scanly.core.imaging.ImageOps

/**
 * Detects a page that carries nothing.
 *
 * Two measurements, in order: a page with almost no luminance **structure** (a flat sheet, or a
 * shadow gradient across it) is blank whatever its ink coverage, and a page with structure but less
 * than [MAX_INK_COVERAGE] of ink is blank too. The second test is what separates a page of text
 * from a page with one stray mark on it, and the first keeps a uniformly shaded but empty sheet from
 * being read as "ink everywhere, therefore content".
 *
 * It is deliberately conservative in one direction: a page with a single line of print is **not**
 * called blank, because telling a user their page is empty when it is not is worse than showing no
 * notice. And it is a **notice, not a filter** — the page is kept either way, since a blank sheet
 * can be deliberate (a divider, a back side) and deleting a user's page is not a scanner's decision.
 *
 * No threshold here has been calibrated against real captures; they are reasoned and unit-tested, and
 * `docs/model-card.md` says so.
 */
object BlankPage {

    /** Below this fraction of ink, a page with structure carries nothing worth reading. */
    const val MAX_INK_COVERAGE = 0.004f

    /** Below this luminance standard deviation there is no structure to read at all. */
    const val MIN_CONTRAST = 28f

    /** Ink is anything below this share of the page's own paper level. */
    private const val INK_RATIO = 0.72f

    /** The luminance percentile taken as the paper's brightness. */
    private const val PAPER_PERCENTILE = 0.75f

    fun isBlank(pixels: IntArray, width: Int, height: Int): Boolean {
        if (width < 8 || height < 8 || pixels.size < width * height) return false

        val luma = ByteArray(width * height) { index ->
            GrayImage.luminance(pixels[index]).toByte()
        }
        val mean = ImageOps.mean(luma)
        if (ImageOps.standardDeviation(luma, mean) < MIN_CONTRAST) return true

        val paper = ImageOps.percentile(luma, PAPER_PERCENTILE)
        val inkLevel = (paper * INK_RATIO).toInt()
        var ink = 0
        for (value in luma) {
            if ((value.toInt() and 0xFF) < inkLevel) ink++
        }
        return ink.toFloat() / luma.size < MAX_INK_COVERAGE
    }
}
