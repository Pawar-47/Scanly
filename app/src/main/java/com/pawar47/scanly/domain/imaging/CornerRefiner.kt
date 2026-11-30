package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.core.imaging.GrayImage
import com.pawar47.scanly.core.imaging.ImageOps
import com.pawar47.scanly.domain.model.PointF2
import com.pawar47.scanly.domain.model.Quad
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Pulls a detected outline onto the edges that are actually in the picture.
 *
 * The detector works on a connected edge component: it finds the extreme points of one closed loop
 * and treats them as the corners. Because the mask is dilated and sampled at integer pixels, those
 * points sit a pixel or two outside the boundary the user can see, and on a tilted page the error
 * lands on different sides at different corners. Cropping to them directly is how a page loses its
 * last line or keeps a sliver of desk along one edge.
 *
 * This is a local refinement, not a second detector: each corner searches a small window for the
 * position where the two edges meeting there have the most support, and it is rejected unless the
 * quad stays valid and no corner moves further than [MAX_SHIFT]. That guard is the important half —
 * an unguarded search will happily snap a corner onto a table edge, a shadow or a page of print, so
 * "no better evidence found" has to mean "leave the corner where the detector put it".
 */
object CornerRefiner {

    /** Half-width of the search window, in pixels of the plane being refined. */
    const val SEARCH_RADIUS = 4

    /** A corner may not move further than this, as a fraction of the frame. */
    const val MAX_SHIFT = 0.02f

    /** Points sampled along each of the two edges that meet at a corner. */
    private const val SUPPORT_SAMPLES = 7

    /** How much of each edge is searched: enough to be an edge, short enough to stay near the corner. */
    private const val EDGE_FRACTION = 0.25f

    /**
     * Returns [quad] with its corners moved onto the strongest nearby edge evidence.
     *
     * The input quad is returned unchanged when the frame is too small, when the quad is not a
     * usable crop in the first place, when no corner finds better evidence than where it already
     * is, or when the refined quad fails validation.
     */
    fun refine(gray: GrayImage, quad: Quad): Quad {
        if (gray.width < 16 || gray.height < 16) return quad
        if (!DocumentCrop.isUsable(quad)) return quad

        val edges = ImageOps.sobelMagnitude(ImageOps.boxBlur(gray, 1))
        val maxX = (gray.width - 1).toFloat()
        val maxY = (gray.height - 1).toFloat()
        val points = quad.points

        val refined = ArrayList<PointF2>(4)
        for (index in 0 until 4) {
            val corner = points[index]
            val previous = points[(index + 3) % 4]
            val next = points[(index + 1) % 4]

            val baseX = corner.x * maxX
            val baseY = corner.y * maxY
            var bestX = baseX
            var bestY = baseY
            // Seeded with the current position so a tie, or a frame with no edges at all, leaves
            // the corner exactly where it was.
            var bestScore = support(edges, baseX, baseY, previous, next, maxX, maxY)

            for (dy in -SEARCH_RADIUS..SEARCH_RADIUS) {
                for (dx in -SEARCH_RADIUS..SEARCH_RADIUS) {
                    if (dx == 0 && dy == 0) continue
                    val x = (baseX + dx).coerceIn(0f, maxX)
                    val y = (baseY + dy).coerceIn(0f, maxY)
                    val score = support(edges, x, y, previous, next, maxX, maxY)
                    if (score > bestScore) {
                        bestScore = score
                        bestX = x
                        bestY = y
                    }
                }
            }

            val moved = PointF2(bestX / maxX, bestY / maxY)
            val shift = maxOf(abs(moved.x - corner.x), abs(moved.y - corner.y))
            refined.add(if (shift > MAX_SHIFT) corner else moved)
        }

        val candidate = Quad(refined[0], refined[1], refined[2], refined[3])
        return if (DocumentCrop.isUsable(candidate)) candidate else quad
    }

    /** Total edge response along the two sides that meet at [x], [y]. */
    private fun support(
        edges: GrayImage,
        x: Float,
        y: Float,
        previous: PointF2,
        next: PointF2,
        maxX: Float,
        maxY: Float,
    ): Double {
        val first = alongEdge(edges, x, y, previous.x * maxX, previous.y * maxY)
        val second = alongEdge(edges, x, y, next.x * maxX, next.y * maxY)
        return first + second
    }

    /**
     * Edge response along the first [EDGE_FRACTION] of the line from the corner towards another,
     * taking the strongest pixel in a 3x3 neighbourhood at each sample. The neighbourhood matters:
     * an edge is a ridge one or two pixels wide, and a single-pixel sample of it is a coin toss.
     */
    private fun alongEdge(
        edges: GrayImage,
        fromX: Float,
        fromY: Float,
        toX: Float,
        toY: Float,
    ): Double {
        val dx = toX - fromX
        val dy = toY - fromY
        val length = sqrt(dx * dx + dy * dy)
        if (length < 4f) return 0.0

        val unitX = dx / length
        val unitY = dy / length
        val reach = (length * EDGE_FRACTION).coerceAtLeast(6f)

        var sum = 0.0
        for (sample in 0 until SUPPORT_SAMPLES) {
            val distance = reach * sample / (SUPPORT_SAMPLES - 1f)
            val px = (fromX + unitX * distance).toInt()
            val py = (fromY + unitY * distance).toInt()
            var strongest = 0
            for (oy in -1..1) {
                for (ox in -1..1) {
                    val value = edges.grayAtClamped(px + ox, py + oy)
                    if (value > strongest) strongest = value
                }
            }
            sum += strongest
        }
        return sum
    }
}
