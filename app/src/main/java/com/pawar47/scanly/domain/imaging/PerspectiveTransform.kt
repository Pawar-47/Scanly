package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.domain.model.Quad
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Perspective correction.
 *
 * Solves the 3x3 homography that maps the destination rectangle back onto the user's quad,
 * then resamples with bilinear filtering. Doing the maths directly (rather than pulling in
 * OpenCV) keeps the APK small and lets the whole thing be verified by JVM tests.
 */
object PerspectiveTransform {

    /**
     * Returns the eight homography coefficients mapping destination pixel coordinates to
     * source pixel coordinates, or null when the quad is degenerate.
     */
    fun solveDestToSource(
        quad: Quad,
        srcWidth: Int,
        srcHeight: Int,
        outWidth: Int,
        outHeight: Int,
    ): DoubleArray? {
        if (srcWidth < 2 || srcHeight < 2 || outWidth < 2 || outHeight < 2) return null

        val sx = (srcWidth - 1).toDouble()
        val sy = (srcHeight - 1).toDouble()
        val dx = (outWidth - 1).toDouble()
        val dy = (outHeight - 1).toDouble()

        val destination = doubleArrayOf(0.0, 0.0, dx, 0.0, dx, dy, 0.0, dy)
        val source = doubleArrayOf(
            quad.topLeft.x * sx, quad.topLeft.y * sy,
            quad.topRight.x * sx, quad.topRight.y * sy,
            quad.bottomRight.x * sx, quad.bottomRight.y * sy,
            quad.bottomLeft.x * sx, quad.bottomLeft.y * sy,
        )

        val matrix = Array(8) { DoubleArray(9) }
        for (corner in 0 until 4) {
            val x = destination[corner * 2]
            val y = destination[corner * 2 + 1]
            val u = source[corner * 2]
            val v = source[corner * 2 + 1]

            matrix[corner * 2] = doubleArrayOf(x, y, 1.0, 0.0, 0.0, 0.0, -x * u, -y * u, u)
            matrix[corner * 2 + 1] = doubleArrayOf(0.0, 0.0, 0.0, x, y, 1.0, -x * v, -y * v, v)
        }

        return gaussJordan(matrix, 8)
    }

    fun warp(
        source: IntArray,
        srcWidth: Int,
        srcHeight: Int,
        quad: Quad,
        outWidth: Int,
        outHeight: Int,
    ): IntArray {
        val output = IntArray(outWidth * outHeight)
        val h = solveDestToSource(quad, srcWidth, srcHeight, outWidth, outHeight)
        if (h == null) {
            // Degenerate crop: fall back to a plain copy so the user never loses the page.
            val copyWidth = min(outWidth, srcWidth)
            val copyHeight = min(outHeight, srcHeight)
            for (y in 0 until copyHeight) {
                val sourceRow = y * srcWidth
                val targetRow = y * outWidth
                System.arraycopy(source, sourceRow, output, targetRow, copyWidth)
            }
            return output
        }

        val h0 = h[0]
        val h1 = h[1]
        val h2 = h[2]
        val h3 = h[3]
        val h4 = h[4]
        val h5 = h[5]
        val h6 = h[6]
        val h7 = h[7]

        for (y in 0 until outHeight) {
            val yDouble = y.toDouble()
            val rowOffset = y * outWidth
            for (x in 0 until outWidth) {
                val xDouble = x.toDouble()
                val denominator = h6 * xDouble + h7 * yDouble + 1.0
                if (abs(denominator) < 1e-12) {
                    output[rowOffset + x] = WHITE
                    continue
                }
                val u = ((h0 * xDouble + h1 * yDouble + h2) / denominator).toFloat()
                val v = ((h3 * xDouble + h4 * yDouble + h5) / denominator).toFloat()
                output[rowOffset + x] = bilinear(source, srcWidth, srcHeight, u, v)
            }
        }
        return output
    }

    fun bilinear(source: IntArray, width: Int, height: Int, u: Float, v: Float): Int {
        if (u < 0f || v < 0f || u > width - 1f || v > height - 1f) return WHITE
        val x0 = u.toInt()
        val y0 = v.toInt()
        val x1 = min(x0 + 1, width - 1)
        val y1 = min(y0 + 1, height - 1)
        val fx = u - x0
        val fy = v - y0

        val p00 = source[y0 * width + x0]
        val p10 = source[y0 * width + x1]
        val p01 = source[y1 * width + x0]
        val p11 = source[y1 * width + x1]

        val topR = lerp(((p00 shr 16) and 0xFF).toFloat(), ((p10 shr 16) and 0xFF).toFloat(), fx)
        val topG = lerp(((p00 shr 8) and 0xFF).toFloat(), ((p10 shr 8) and 0xFF).toFloat(), fx)
        val topB = lerp((p00 and 0xFF).toFloat(), (p10 and 0xFF).toFloat(), fx)
        val bottomR = lerp(((p01 shr 16) and 0xFF).toFloat(), ((p11 shr 16) and 0xFF).toFloat(), fx)
        val bottomG = lerp(((p01 shr 8) and 0xFF).toFloat(), ((p11 shr 8) and 0xFF).toFloat(), fx)
        val bottomB = lerp((p01 and 0xFF).toFloat(), (p11 and 0xFF).toFloat(), fx)

        val r = lerp(topR, bottomR, fy).roundToInt().coerceIn(0, 255)
        val g = lerp(topG, bottomG, fy).roundToInt().coerceIn(0, 255)
        val b = lerp(topB, bottomB, fy).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun lerp(from: Float, to: Float, fraction: Float): Float =
        from + (to - from) * fraction

    /** Gauss-Jordan elimination with partial pivoting on an n x (n+1) augmented matrix. */
    private fun gaussJordan(matrix: Array<DoubleArray>, n: Int): DoubleArray? {
        for (column in 0 until n) {
            var pivot = column
            for (row in column + 1 until n) {
                if (abs(matrix[row][column]) > abs(matrix[pivot][column])) pivot = row
            }
            if (abs(matrix[pivot][column]) < 1e-10) return null
            if (pivot != column) {
                val swap = matrix[column]
                matrix[column] = matrix[pivot]
                matrix[pivot] = swap
            }
            val divisor = matrix[column][column]
            for (j in column..n) matrix[column][j] /= divisor
            for (row in 0 until n) {
                if (row == column) continue
                val factor = matrix[row][column]
                if (factor == 0.0) continue
                for (j in column..n) matrix[row][j] -= factor * matrix[column][j]
            }
        }
        return DoubleArray(n) { matrix[it][n] }
    }

    private const val WHITE = -1 // 0xFFFFFFFF
}
