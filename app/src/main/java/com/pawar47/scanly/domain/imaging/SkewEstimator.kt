package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.core.imaging.GrayImage
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Estimates how far a page's text lines are off horizontal.
 *
 * The detector returns four edges, and the homography maps them onto a rectangle — but a rectangle
 * is only as level as the edges it was fitted to. A page that was photographed a couple of degrees
 * off, or a receipt held slightly askew, comes out with its text sloping, which reads as a badly
 * scanned page even when every pixel is sharp.
 *
 * The measure is the classic projection profile: ink is projected onto an axis perpendicular to the
 * candidate angle, and the angle whose projection is **sharpest** — the one where text lines pile
 * into a few rows instead of smearing across many — is the angle the lines sit at. Summing squared
 * bin counts is the concentratedness measure, which is scale-free and needs no threshold tuning.
 *
 * Two honest limits:
 *  * it needs text lines, so a photo of a picture, a blank page or a page of large sparse graphics
 *    produces no reliable peak and [estimate] answers zero;
 *  * it cannot tell a deliberately slanted page (a tilted table in a photograph) from a bad capture,
 *    so the correction is a parameter the user can set back to zero rather than a silent bake-in.
 */
object SkewEstimator {

    /** The largest correction this will ever report, in degrees. */
    const val MAX_DEGREES = 8f

    /** Candidate angles are tried at this spacing. */
    private const val STEP_DEGREES = 0.25f

    /** Long side the estimate is measured at: enough for text lines, cheap enough to run on a tap. */
    private const val WORK_DIMENSION = 420

    /** A frame darker than this is not a lit page and has no usable ink. */
    private const val MIN_MEAN_LUMA = 40.0

    /** Below this fraction of ink there is nothing to measure. */
    private const val MIN_INK_FRACTION = 0.002

    /** Ink is anything darker than this share of the frame's mean luminance. */
    private const val INK_RATIO = 0.72

    /**
     * How much sharper than the level projection the winner must be before it is believed. A peak
     * that only just wins is noise, and rounding it into a rotation would tilt a straight page.
     */
    private const val MIN_CONFIDENCE = 1.04

    /**
     * How far the page must turn **clockwise**, in degrees, to make its text lines level.
     *
     * Zero when there is no clear answer, which is why every caller may apply the result
     * unconditionally.
     */
    fun estimate(gray: GrayImage): Float {
        if (gray.width < 32 || gray.height < 32) return 0f
        val work = downscale(gray, WORK_DIMENSION)
        val ink = inkPoints(work) ?: return 0f
        if (ink.size / 2 < 32) return 0f

        val span = max(work.width, work.height)
        val bins = (span * 2.6).toInt() + 8
        val offset = span * 1.3

        var bestAngle = 0f
        var bestScore = -1.0
        var levelScore = 0.0
        var angle = -MAX_DEGREES
        while (angle <= MAX_DEGREES + 1e-4f) {
            val radians = Math.toRadians(angle.toDouble())
            val cosine = cos(radians)
            val sine = sin(radians)
            val histogram = IntArray(bins)

            var index = 0
            while (index < ink.size) {
                val x = ink[index].toDouble()
                val y = ink[index + 1].toDouble()
                // Projection onto the direction perpendicular to a line at `angle`: a line at
                // exactly that angle collapses to a single bin.
                val projected = (-x * sine + y * cosine) + offset
                val bin = projected.toInt()
                if (bin in 0 until bins) histogram[bin]++
                index += 2
            }

            var score = 0.0
            for (count in histogram) score += count.toDouble() * count
            if (abs(angle) < 1e-4f) levelScore = score
            if (score > bestScore) {
                bestScore = score
                bestAngle = angle
            }
            angle += STEP_DEGREES
        }

        if (levelScore <= 0.0 || bestScore < levelScore * MIN_CONFIDENCE) return 0f
        // `bestAngle` is how far the text lines descend to the right; straightening turns the other
        // way, so the answer is negated.
        return (-bestAngle).coerceIn(-MAX_DEGREES, MAX_DEGREES)
    }

    /** Nearest-neighbour downsample; the projection profile does not need anything finer. */
    private fun downscale(source: GrayImage, maxDimension: Int): GrayImage {
        val longest = max(source.width, source.height)
        val step = max(1, (longest + maxDimension - 1) / maxDimension)
        if (step == 1) return source
        val outWidth = max(1, source.width / step)
        val outHeight = max(1, source.height / step)
        val out = ByteArray(outWidth * outHeight)
        var index = 0
        for (y in 0 until outHeight) {
            val row = y * step * source.width
            for (x in 0 until outWidth) {
                out[index++] = source.data[row + x * step]
            }
        }
        return GrayImage(outWidth, outHeight, out)
    }

    /** Ink pixels as flattened x, y pairs, or null when the frame has none worth measuring. */
    private fun inkPoints(gray: GrayImage): IntArray? {
        var sum = 0.0
        for (value in gray.data) sum += value.toInt() and 0xFF
        val mean = sum / gray.data.size
        if (mean < MIN_MEAN_LUMA) return null

        val threshold = mean * INK_RATIO
        var count = 0
        for (value in gray.data) {
            if ((value.toInt() and 0xFF) < threshold) count++
        }
        if (count < gray.data.size * MIN_INK_FRACTION) return null

        val points = IntArray(count * 2)
        var index = 0
        for (y in 0 until gray.height) {
            val row = y * gray.width
            for (x in 0 until gray.width) {
                if ((gray.data[row + x].toInt() and 0xFF) < threshold) {
                    points[index++] = x
                    points[index++] = y
                }
            }
        }
        return points
    }
}
