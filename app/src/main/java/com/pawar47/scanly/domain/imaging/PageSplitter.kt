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
 * or fills the middle.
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

        var left = 0
        for (x in 0 until gutterX) left += ink[x]
        var right = 0
        for (x in gutterX + 1 until width) right += ink[x]
        val minimum = total * MIN_HALF_INK
        if (left < minimum || right < minimum) return null

        return gutterX.toFloat() / (width - 1)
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
        val topX = quad.topLeft.x + (quad.topRight.x - quad.topLeft.x) * fraction
        val bottomX = quad.bottomLeft.x + (quad.bottomRight.x - quad.bottomLeft.x) * fraction
        return if (left) {
            Quad(
                topLeft = quad.topLeft,
                topRight = PointF2(topX, quad.topRight.y),
                bottomRight = PointF2(bottomX, quad.bottomRight.y),
                bottomLeft = quad.bottomLeft,
            )
        } else {
            Quad(
                topLeft = PointF2(topX, quad.topLeft.y),
                topRight = quad.topRight,
                bottomRight = quad.bottomRight,
                bottomLeft = PointF2(bottomX, quad.bottomLeft.y),
            )
        }
    }
}
