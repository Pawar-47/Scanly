package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.domain.model.PointF2
import com.pawar47.scanly.domain.model.Quad

/**
 * Validation and safety margin for a document outline that is about to be used as a crop.
 *
 * The detector returns the extreme points of the page's edge, which sits *on* the boundary. Warping
 * exactly to that line samples the last row of page pixels and no more, so a single missing pixel of
 * edge coverage clips a line of text. [expand] gives the crop a hair of margin instead.
 *
 * [isUsable] is the last check before a quad is baked into a saved page. It is not a second
 * detector: it rejects geometry that cannot be a page whatever the detector thought — a quad that
 * is degenerate, unreadably small, or already outside the frame — so a bad crop becomes "no crop and
 * adjust it yourself" rather than a page with its edges sliced off.
 */
object DocumentCrop {

    /** Outward margin applied to a detected outline, as a fraction of the quad's own size. */
    const val DEFAULT_MARGIN = 0.006f

    /** Below this the quad is a speck, not a document. */
    const val MIN_AREA_FRACTION = 0.04f

    /**
     * Grows [quad] away from its centre by [fraction], clamped to the frame.
     *
     * Points are clamped individually, which can only ever make the quad smaller at a frame edge —
     * never inverted, because a clamped corner stays on the same side of the centre.
     */
    fun expand(quad: Quad, fraction: Float = DEFAULT_MARGIN): Quad {
        if (quad.isFullFrame) return quad
        val safeFraction = fraction.coerceIn(0f, 0.1f)
        if (safeFraction == 0f) return quad

        var centreX = 0f
        var centreY = 0f
        for (point in quad.points) {
            centreX += point.x
            centreY += point.y
        }
        centreX /= 4f
        centreY /= 4f

        val scale = 1f + safeFraction * 2f
        return Quad(
            topLeft = grow(quad.topLeft, centreX, centreY, scale),
            topRight = grow(quad.topRight, centreX, centreY, scale),
            bottomRight = grow(quad.bottomRight, centreX, centreY, scale),
            bottomLeft = grow(quad.bottomLeft, centreX, centreY, scale),
        )
    }

    /** True when [quad] can be used as a crop of a frame. */
    fun isUsable(quad: Quad): Boolean {
        if (quad.isFullFrame) return true
        if (DocumentDetector.areaFraction(quad) < MIN_AREA_FRACTION) return false

        val points = quad.points
        for (point in points) {
            if (point.x.isNaN() || point.y.isNaN()) return false
            if (point.x < 0f || point.x > 1f || point.y < 0f || point.y > 1f) return false
        }
        // Top edge above the bottom edge, left edge left of the right edge: a quad that fails
        // either test is folded over itself and would produce a mirrored or empty page.
        if (quad.topLeft.y >= quad.bottomLeft.y) return false
        if (quad.topRight.y >= quad.bottomRight.y) return false
        if (quad.topLeft.x >= quad.topRight.x) return false
        if (quad.bottomLeft.x >= quad.bottomRight.x) return false
        return true
    }

    private fun grow(point: PointF2, centreX: Float, centreY: Float, scale: Float): PointF2 =
        PointF2(
            x = (centreX + (point.x - centreX) * scale).coerceIn(0f, 1f),
            y = (centreY + (point.y - centreY) * scale).coerceIn(0f, 1f),
        )
}
