package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.core.imaging.GrayImage
import com.pawar47.scanly.core.imaging.ImageOps
import com.pawar47.scanly.domain.model.PointF2
import com.pawar47.scanly.domain.model.Quad
import kotlin.math.abs
import kotlin.math.max

/**
 * Finds the page in a camera frame.
 *
 * Approach: blur away noise, take the Sobel edge map, threshold it adaptively, then pick the
 * four extreme points of the remaining edge cloud by diagonal projection
 * (`min(x+y)`, `max(x-y)`, `max(x+y)`, `min(x-y)`). For a page photographed against a
 * contrasting surface those four points are its corners, which is the classic robust
 * alternative to shipping OpenCV for a quad fit.
 *
 * Deliberately returns `null` rather than a guess when the shape is implausible: a wrong
 * auto-crop silently destroys the document, a missing one just leaves manual capture in
 * charge.
 */
object DocumentDetector {

    data class Detection(
        val quad: Quad,
        /** 0..1. Combines how much of the frame the page fills with how much of its boundary
         *  actually sits on detected edges. */
        val confidence: Float,
    )

    fun detect(
        gray: GrayImage,
        minAreaFraction: Float = 0.12f,
        maxAreaFraction: Float = 0.985f,
    ): Detection? {
        if (gray.width < 24 || gray.height < 24) return null

        val blurred = ImageOps.boxBlur(gray, 1)
        val edges = ImageOps.sobelMagnitude(blurred)
        val mean = ImageOps.mean(edges.data)
        val deviation = ImageOps.standardDeviation(edges.data, mean)
        val threshold = (mean + deviation * 0.55f).coerceAtLeast(24f)

        val w = edges.width
        val h = edges.height
        var minSum = Float.MAX_VALUE
        var maxSum = -Float.MAX_VALUE
        var minDiff = Float.MAX_VALUE
        var maxDiff = -Float.MAX_VALUE
        var topLeft = -1
        var bottomRight = -1
        var bottomLeft = -1
        var topRight = -1
        var edgeCount = 0

        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                val value = edges.data[rowOffset + x].toInt() and 0xFF
                if (value < threshold) continue
                edgeCount++
                val sum = (x + y).toFloat()
                val diff = (x - y).toFloat()
                if (sum < minSum) {
                    minSum = sum
                    topLeft = rowOffset + x
                }
                if (sum > maxSum) {
                    maxSum = sum
                    bottomRight = rowOffset + x
                }
                if (diff < minDiff) {
                    minDiff = diff
                    bottomLeft = rowOffset + x
                }
                if (diff > maxDiff) {
                    maxDiff = diff
                    topRight = rowOffset + x
                }
            }
        }

        if (topLeft < 0 || topRight < 0 || bottomRight < 0 || bottomLeft < 0) return null
        // Too few edge pixels to describe a page.
        if (edgeCount < (w * h) / 200) return null

        val maxX = (w - 1).toFloat()
        val maxY = (h - 1).toFloat()
        fun pointOf(index: Int) = PointF2((index % w) / maxX, (index / w) / maxY)

        val quad = Quad(
            topLeft = pointOf(topLeft),
            topRight = pointOf(topRight),
            bottomRight = pointOf(bottomRight),
            bottomLeft = pointOf(bottomLeft),
        )

        val area = areaFraction(quad)
        if (area < minAreaFraction) return null
        if (area > maxAreaFraction && isNearlyFullFrame(quad)) return null
        if (!isPlausible(quad)) return null

        val support = edgeSupport(edges, quad, threshold * 0.6f)
        val areaScore = (area / 0.55f).coerceIn(0f, 1f)
        val confidence = (areaScore * 0.45f + support * 0.55f).coerceIn(0f, 1f)
        if (confidence < 0.25f) return null

        return Detection(ordered(quad), confidence)
    }

    /** Shoelace area of the quad, as a fraction of the frame. */
    fun areaFraction(quad: Quad): Float {
        val points = quad.points
        var sum = 0f
        for (i in points.indices) {
            val current = points[i]
            val next = points[(i + 1) % points.size]
            sum += current.x * next.y - next.x * current.y
        }
        return abs(sum) / 2f
    }

    /** Fraction of sampled boundary points that land on real edges. */
    private fun edgeSupport(edges: GrayImage, quad: Quad, threshold: Float): Float {
        val samplesPerSide = 24
        var hits = 0
        var total = 0
        val points = quad.points
        for (side in points.indices) {
            val from = points[side]
            val to = points[(side + 1) % points.size]
            for (step in 0 until samplesPerSide) {
                val t = step / (samplesPerSide - 1f)
                // Skip the last sample of each side: it duplicates the next corner.
                if (side > 0 && step == samplesPerSide - 1) continue
                val x = from.x + (to.x - from.x) * t
                val y = from.y + (to.y - from.y) * t
                val px = (x * (edges.width - 1)).toInt().coerceIn(0, edges.width - 1)
                val py = (y * (edges.height - 1)).toInt().coerceIn(0, edges.height - 1)
                var best = 0
                for (dy in -1..1) {
                    for (dx in -1..1) {
                        best = max(best, edges.grayAtClamped(px + dx, py + dy))
                    }
                }
                total++
                if (best >= threshold) hits++
            }
        }
        return if (total == 0) 0f else hits.toFloat() / total.toFloat()
    }

    private fun isNearlyFullFrame(quad: Quad): Boolean {
        val tolerance = 0.02f
        return quad.points.all { point ->
            (point.x < tolerance || point.x > 1f - tolerance) &&
                (point.y < tolerance || point.y > 1f - tolerance)
        }
    }

    /** Rejects self-intersecting, degenerate or heavily skewed shapes. */
    private fun isPlausible(quad: Quad): Boolean {
        val minSide = 0.08f
        val sides = listOf(
            distance(quad.topLeft, quad.topRight),
            distance(quad.topRight, quad.bottomRight),
            distance(quad.bottomRight, quad.bottomLeft),
            distance(quad.bottomLeft, quad.topLeft),
        )
        if (sides.any { it < minSide }) return false
        // A page's corners are ordered: left corner is left of right corner, top above bottom.
        if (quad.topLeft.x >= quad.topRight.x) return false
        if (quad.bottomLeft.x >= quad.bottomRight.x) return false
        if (quad.topLeft.y >= quad.bottomLeft.y) return false
        if (quad.topRight.y >= quad.bottomRight.y) return false
        // Reject the "whole frame" degenerate quad produced when every pixel looks like an edge.
        val widthSpan = distance(quad.topLeft, quad.topRight) + distance(quad.bottomLeft, quad.bottomRight)
        val heightSpan = distance(quad.topLeft, quad.bottomLeft) + distance(quad.topRight, quad.bottomRight)
        return widthSpan > 0.15f && heightSpan > 0.15f
    }

    private fun distance(a: PointF2, b: PointF2): Float {
        val dx = a.x - b.x
        val dy = a.y - b.y
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }

    /**
     * Guarantees corner ordering before the quad reaches the perspective transform: the
     * extreme-point method can return corners that are spatially correct but out of order.
     */
    private fun ordered(quad: Quad): Quad {
        val points = quad.points
        val sortedBySum = points.sortedBy { it.x + it.y }
        val topLeft = sortedBySum.first()
        val bottomRight = sortedBySum.last()
        val remaining = points - topLeft - bottomRight
        if (remaining.size != 2) return quad
        val (topRight, bottomLeft) = if (remaining[0].y <= remaining[1].y) {
            remaining[0] to remaining[1]
        } else {
            remaining[1] to remaining[0]
        }
        return Quad(topLeft = topLeft, topRight = topRight, bottomRight = bottomRight, bottomLeft = bottomLeft)
    }
}
