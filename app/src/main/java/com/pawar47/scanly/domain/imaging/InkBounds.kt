package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.domain.model.PointF2

/**
 * The tight box around drawn ink, used to crop a signature to what was actually drawn.
 *
 * Without it a saved signature is mostly transparent margin, so placing it on a page means
 * guessing where the ink is inside the box. Works in whatever coordinate space the caller uses
 * (the signature pad passes pixels). Pure maths, so it is unit-tested rather than eyeballed.
 */
object InkBounds {

    data class Box(
        val left: Float,
        val top: Float,
        val width: Float,
        val height: Float,
    )

    fun of(
        strokes: List<List<PointF2>>,
        padding: Float,
        maxWidth: Float,
        maxHeight: Float,
    ): Box? {
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        var found = false

        strokes.forEach { stroke ->
            stroke.forEach { point ->
                found = true
                if (point.x < minX) minX = point.x
                if (point.x > maxX) maxX = point.x
                if (point.y < minY) minY = point.y
                if (point.y > maxY) maxY = point.y
            }
        }
        if (!found) return null

        val pad = if (padding > 0f) padding else 0f
        val left = (minX - pad).coerceAtLeast(0f)
        val top = (minY - pad).coerceAtLeast(0f)
        val right = (maxX + pad).coerceAtMost(if (maxWidth > 0f) maxWidth else maxX + pad)
        val bottom = (maxY + pad).coerceAtMost(if (maxHeight > 0f) maxHeight else maxY + pad)

        return Box(
            left = left,
            top = top,
            width = (right - left).coerceAtLeast(1f),
            height = (bottom - top).coerceAtLeast(1f),
        )
    }
}
