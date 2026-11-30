package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.core.imaging.GrayImage
import com.pawar47.scanly.core.imaging.ImageOps
import com.pawar47.scanly.domain.model.PointF2
import com.pawar47.scanly.domain.model.Quad

/**
 * Finds the gutter between the two pages of a spread, and expresses each half as a crop.
 *
 * A photograph of an open book, a fold-out or two sheets side by side is one capture and two pages.
 * The gutter is the column band that carries the least ink in the middle of the page: a spread has a
 * light line between two blocks of print, while an ordinary page does not — its ink runs to one side,
 * or fills the middle. The cut goes down the **middle** of that band, so neither half keeps the fold
 * as a strip of border.
 *
 * Two refusals keep this from splitting a normal page:
 *
 *  * the gutter column must carry less than [MAX_GUTTER_INK] of the ink an average column carries, so
 *    a mere margin between paragraphs is not a fold;
 *  * **both** halves must carry at least [MIN_HALF_INK] of the page's ink, so a left-aligned page is
 *    not cut in two.
 *
 * The answer is a fraction of the page's width, and [half] turns it into a [Quad] of the **original
 * capture**. That is what keeps a split non-destructive: each half is a crop parameter like any other,
 * re-rendered from the original whenever the page is edited.
 */
object PageSplitter {

    /** The gutter is searched only in the middle of the page; a fold cannot be at its edge. */
    const val SEARCH_LOW = 0.34f
    const val SEARCH_HIGH = 0.66f

    /** The gutter column must carry at most this share of the ink an average column carries. */
    const val MAX_GUTTER_INK = 0.30f

    /** Each half must carry at least this share of the page's ink. */
    const val MIN_HALF_INK = 0.12f

    /** Rows sampled: a gutter runs down the page, not across it. */
    private const val ROW_LOW = 0.10f
    private const val ROW_HIGH = 0.90f

    private const val PAPER_PERCENTILE = 0.75f
    private const val INK_RATIO = 0.72f

    /** Normalised x of the gutter, or null when the page is not a spread. */
    fun split(pixels: IntArray, width: Int, height: Int): Float? {
        if (width < 32 || height < 32 || pixels.size < width * height) return null
        val top = (height * ROW_LOW).toInt().coerceIn(0, height - 1)
        val bottom = (height * ROW_HIGH).toInt().coerceIn(top + 1, height)
        if (bottom - top < 8) return null

        val rows = bottom - top
        val luma = ByteArray(rows * width)
        var index = 0
        for (y in top until bottom) {
            val row = y * width
            for (x in 0 until width) luma[index++] = GrayImage.luminance(pixels[row + x]).toByte()
        }

        val paper = ImageOps.percentile(luma, PAPER_PERCENTILE)
        val inkLevel = (paper * INK_RATIO).toInt()
        val ink = IntArray(width)
        index = 0
        for (y in 0 until rows) {
            for (x in 0 until width) {
                if ((luma[index++].toInt() and 0xFF) < inkLevel) ink[x]++
            }
        }

        var total = 0
        for (count in ink) total += count
        if (total < rows) return null
        val mean = total.toDouble() / width

        val from = (width * SEARCH_LOW).toInt().coerceIn(1, width - 2)
        val until = (width * SEARCH_HIGH).toInt().coerceIn(from + 1, width - 1)

        var gutterX = -1
        var least = Int.MAX_VALUE
        for (x in from until until) {
            if (ink[x] < least) {
                least = ink[x]
                gutterX = x
            }
        }
        if (gutterX < 0) return null
        if (least > mean * MAX_GUTTER_INK) return null

        // A fold is a band, not a line. Every column that carries as little ink as the emptiest one
        // belongs to it, and the cut goes down the middle of that band: splitting at the emptiest
        // column alone would cut at the band's left edge, handing the whole fold to the left page as
        // a strip of border and leaving the right page without its own.
        val gutterLimit = mean * MAX_GUTTER_INK
        var gutterStart = gutterX
        while (gutterStart > from && ink[gutterStart - 1] <= gutterLimit) gutterStart--
        var gutterEnd = gutterX
        while (gutterEnd < until - 1 && ink[gutterEnd + 1] <= gutterLimit) gutterEnd++

        var left = 0
        for (x in 0 until gutterStart) left += ink[x]
        var right = 0
        for (x in gutterEnd + 1 until width) right += ink[x]
        val minimum = total * MIN_HALF_INK
        if (left < minimum || right < minimum) return null

        return (gutterStart + gutterEnd) / 2f / (width - 1)
    }

    /**
     * The half of [quad] on one side of [gutter], as a quad of the original capture.
     *
     * The gutter fraction is measured on the rectified page, where it is the same fraction of the
     * crop's width, so it is applied along the crop's own top and bottom edges. On a skewed crop
     * those edges are not level, which is why the top and bottom intersections are computed
     * separately rather than as one vertical line.
     */
    fun half(quad: Quad, gutter: Float, left: Boolean): Quad {
        val fraction = gutter.coerceIn(0.05f, 0.95f)
        // Both ends of the cut lie **on** the crop's own edges, so each is interpolated along its
        // edge in y as well as x: on a skewed crop the top and bottom edges are not level, and
        // taking a corner's y instead would put the cut off the paper at one end.
        val topX = quad.topLeft.x + (quad.topRight.x - quad.topLeft.x) * fraction
        val topY = quad.topLeft.y + (quad.topRight.y - quad.topLeft.y) * fraction
        val bottomX = quad.bottomLeft.x + (quad.bottomRight.x - quad.bottomLeft.x) * fraction
        val bottomY = quad.bottomLeft.y + (quad.bottomRight.y - quad.bottomLeft.y) * fraction
        return if (left) {
            Quad(
                topLeft = quad.topLeft,
                topRight = PointF2(topX, topY),
                bottomRight = PointF2(bottomX, bottomY),
                bottomLeft = quad.bottomLeft,
            )
        } else {
            Quad(
                topLeft = PointF2(topX, topY),
                topRight = quad.topRight,
                bottomRight = quad.bottomRight,
                bottomLeft = PointF2(bottomX, bottomY),
            )
        }
    }
}
