package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.domain.model.Quad
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Curvature-aware correction: the perspective homography, plus a bow along the page.
 *
 * A single homography maps four corners onto a rectangle, which is exact for a flat sheet and
 * wrong for anything that curves away from the camera — a receipt lying over the edge of a desk, a
 * page held by hand, the near half of a book. Their content is magnified towards the middle and
 * compressed at the ends, and no projective map can express that because it is not projective.
 *
 * The model here is a **symmetric bow along the page's vertical axis**, which is the common shape
 * of a sheet that curls as it is photographed from above: the middle of the page is nearer the lens
 * and so occupies more pixels than the ends. Correcting it means sampling the middle of the output
 * from further away in the source, which is what [MAX_CURL] bounds.
 *
 * It maps the destination page back to the source, in page space:
 *
 *     v' = cy + (v - cy) * (1 + curl * MAX_CURL * bow(t))
 *     bow(t) = 4t(1 - t),  t = y / (outHeight - 1)
 *
 * `bow` is zero at both ends of the page and one at its middle, so the **border stays exactly where
 * the corners put it** — a bow that moved the edges would leave the crop looking warped at its own
 * outline. [curl] is positive when the middle of the page bows toward the camera.
 *
 * What this deliberately does not model: a book spine, which bows asymmetrically towards one edge,
 * and multi-fold pages such as a letter folded in three. Those need a displacement field predicted
 * from the image (a mesh regressor) or a manual mesh editor, and neither is built. The doc comment
 * on `PageEdits.curl` and the feature matrix say so.
 */
object MeshDewarp {

    /**
     * Largest magnification the bow may apply.
     *
     * Bounded on purpose: the maximum vertical displacement ends up around four per cent of the
     * page height, so a wrong setting softens the page rather than tearing it. A correction the
     * user can see is wrong is one they can undo; a large one they cannot.
     */
    const val MAX_CURL = 0.22f

    /** Largest straightening angle accepted, in degrees. Mirrors the bound on `PageEdits.skew`. */
    const val MAX_SKEW = 8f

    /**
     * Warps [source] through [quad] into an [outWidth] x [outHeight] page, flattening a symmetric
     * bow of [curl] (-1..1) and turning the page by [skewDegrees] on the way.
     *
     * [skewDegrees] is a **clockwise** rotation of the page content about its centre — the direction
     * `SkewEstimator` reports, so its answer can be applied directly. Straightening is a rotation of
     * the sampling grid rather than a second pass over the pixels, so perspective, curvature and
     * skew cost one resampling between them and the output is never softened twice.
     *
     * With both at zero this is exactly [PerspectiveTransform.warp] — same coefficients, same
     * resampling, same pixels — so choosing the flat path cannot change an existing page.
     */
    fun warp(
        source: IntArray,
        srcWidth: Int,
        srcHeight: Int,
        quad: Quad,
        outWidth: Int,
        outHeight: Int,
        curl: Float,
        skewDegrees: Float = 0f,
    ): IntArray {
        val skew = if (skewDegrees.isNaN()) 0f else skewDegrees.coerceIn(-MAX_SKEW, MAX_SKEW)
        val flat = (curl.isNaN() || curl == 0f) && skew == 0f
        if (flat || srcWidth < 2 || srcHeight < 2 || outWidth < 2 || outHeight < 2) {
            return PerspectiveTransform.warp(source, srcWidth, srcHeight, quad, outWidth, outHeight)
        }

        val h = PerspectiveTransform.solveDestToSource(quad, srcWidth, srcHeight, outWidth, outHeight)
            ?: return PerspectiveTransform.warp(source, srcWidth, srcHeight, quad, outWidth, outHeight)

        val clamped = curl.coerceIn(-1f, 1f)
        val centreY = pageCentreY(quad, srcHeight)
        val lastSourceRow = (srcHeight - 1).toFloat()
        val lastOutputRow = (outHeight - 1).toFloat()
        val output = IntArray(outWidth * outHeight)

        val radians = Math.toRadians(skew.toDouble())
        val cosSkew = cos(radians)
        val sinSkew = sin(radians)
        val outputCentreX = (outWidth - 1) / 2.0
        val outputCentreY = (outHeight - 1) / 2.0

        val h0 = h[0]
        val h1 = h[1]
        val h2 = h[2]
        val h3 = h[3]
        val h4 = h[4]
        val h5 = h[5]
        val h6 = h[6]
        val h7 = h[7]

        for (y in 0 until outHeight) {
            val t = if (lastOutputRow <= 0f) 0.5f else y / lastOutputRow
            val bow = 4f * t * (1f - t)
            val scale = 1f + clamped * MAX_CURL * bow
            val rowOffset = y * outWidth
            val offsetY = y - outputCentreY
            for (x in 0 until outWidth) {
                // Rotation of the sampling position, not of the pixels: a positive angle asks for
                // the source a little clockwise of where the flat page would put it, which turns
                // the content clockwise on screen.
                val offsetX = x - outputCentreX
                val samplingX = outputCentreX + offsetX * cosSkew + offsetY * sinSkew
                val samplingY = outputCentreY - offsetX * sinSkew + offsetY * cosSkew
                val denominator = h6 * samplingX + h7 * samplingY + 1.0
                if (abs(denominator) < 1e-12) {
                    output[rowOffset + x] = WHITE
                    continue
                }
                val u = ((h0 * samplingX + h1 * samplingY + h2) / denominator).toFloat()
                val v = ((h3 * samplingX + h4 * samplingY + h5) / denominator).toFloat()
                // Only the vertical coordinate is bent. Clamping it to the source keeps the bow
                // from punching a white band into a page that fills the frame; the horizontal
                // coordinate is left alone, so a quad that runs off the edge still reports white
                // the way it always did.
                val bowed = (centreY + (v - centreY) * scale).coerceIn(0f, lastSourceRow)
                output[rowOffset + x] = PerspectiveTransform.bilinear(
                    source = source,
                    width = srcWidth,
                    height = srcHeight,
                    u = u,
                    v = bowed,
                )
            }
        }
        return output
    }

    /** Vertical centre of the page in source pixels: the axis a symmetric bow bends about. */
    private fun pageCentreY(quad: Quad, srcHeight: Int): Float {
        var sum = 0f
        for (point in quad.points) sum += point.y
        return (sum / 4f) * (srcHeight - 1)
    }

    private const val WHITE = -1 // 0xFFFFFFFF
}
