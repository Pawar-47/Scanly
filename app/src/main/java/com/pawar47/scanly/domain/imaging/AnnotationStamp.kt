package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.core.imaging.ImageOps
import com.pawar47.scanly.domain.model.Highlight
import com.pawar47.scanly.domain.model.InkStroke
import com.pawar47.scanly.domain.model.Redaction
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max

/**
 * Draws highlights and pen strokes onto a page's pixels.
 *
 * Pure Kotlin on `IntArray`s, so what a highlight covers and how thick a pen stroke is are
 * unit-tested instead of only seen. The caller's buffer is never modified, and a zero-alpha
 * highlight or a one-point stroke leaves the page exactly as it was.
 */
object AnnotationStamp {

    /** Warm highlighter yellow; drawn at partial alpha so the text underneath still reads. */
    val HIGHLIGHT_COLOUR: Int = ImageOps.argb(255, 235, 59)
    const val HIGHLIGHT_ALPHA = 72

    /** Ink that reads on a white page and on a grey scan alike. */
    val INK_COLOUR: Int = ImageOps.argb(16, 40, 120)

    fun applyHighlights(
        page: IntArray,
        pageWidth: Int,
        pageHeight: Int,
        highlights: List<Highlight>,
        colour: Int = HIGHLIGHT_COLOUR,
        alpha: Int = HIGHLIGHT_ALPHA,
    ): IntArray {
        if (pageWidth <= 0 || pageHeight <= 0 || highlights.isEmpty()) return page
        if (page.size < pageWidth * pageHeight) return page
        val strength = alpha.coerceIn(0, 255)
        if (strength == 0) return page

        val out = page.copyOf()
        highlights.forEach { highlight ->
            val clamped = highlight.clamped()
            val left = (clamped.left * pageWidth).toInt().coerceIn(0, pageWidth - 1)
            val top = (clamped.top * pageHeight).toInt().coerceIn(0, pageHeight - 1)
            val right = ((clamped.left + clamped.width) * pageWidth)
                .toInt()
                .coerceIn(left + 1, pageWidth)
            val bottom = ((clamped.top + clamped.height) * pageHeight)
                .toInt()
                .coerceIn(top + 1, pageHeight)
            for (y in top until bottom) {
                for (x in left until right) {
                    val index = y * pageWidth + x
                    out[index] = blend(out[index], colour, strength)
                }
            }
        }
        return out
    }

    /** Solid black; a redaction replaces pixels rather than covering them with ink on top. */
    val REDACTION_COLOUR: Int = ImageOps.argb(0, 0, 0)

    /**
     * Burns the region to solid black.
     *
     * This is genuine content removal for the pages this app stores: a derivative is written as a
     * JPEG with no text layer, so whatever was under the rectangle is gone from the saved file.
     * It is redaction of a page image, not of a PDF file: a black rectangle drawn on a PDF that
     * still carries its text would not be redaction, and the app does not offer that.
     */
    fun applyRedactions(
        page: IntArray,
        pageWidth: Int,
        pageHeight: Int,
        redactions: List<Redaction>,
        colour: Int = REDACTION_COLOUR,
    ): IntArray {
        if (pageWidth <= 0 || pageHeight <= 0 || redactions.isEmpty()) return page
        if (page.size < pageWidth * pageHeight) return page

        val out = page.copyOf()
        redactions.forEach { redaction ->
            val clamped = redaction.clamped()
            val left = (clamped.left * pageWidth).toInt().coerceIn(0, pageWidth - 1)
            val top = (clamped.top * pageHeight).toInt().coerceIn(0, pageHeight - 1)
            val right = ((clamped.left + clamped.width) * pageWidth)
                .toInt()
                .coerceIn(left + 1, pageWidth)
            val bottom = ((clamped.top + clamped.height) * pageHeight)
                .toInt()
                .coerceIn(top + 1, pageHeight)
            for (y in top until bottom) {
                val row = y * pageWidth
                for (x in left until right) {
                    out[row + x] = colour
                }
            }
        }
        return out
    }

    fun applyInk(
        page: IntArray,
        pageWidth: Int,
        pageHeight: Int,
        strokes: List<InkStroke>,
        colour: Int = INK_COLOUR,
    ): IntArray {
        if (pageWidth <= 0 || pageHeight <= 0 || strokes.isEmpty()) return page
        if (page.size < pageWidth * pageHeight) return page

        val out = page.copyOf()
        val minSide = minOf(pageWidth, pageHeight)
        strokes.forEach { stroke ->
            val clamped = stroke.clamped()
            if (clamped.points.size < 2) return@forEach
            val radius = (clamped.width * minSide / 2f).coerceAtLeast(0.75f)
            for (index in 1 until clamped.points.size) {
                val from = clamped.points[index - 1]
                val to = clamped.points[index]
                val x0 = from.x * pageWidth
                val y0 = from.y * pageHeight
                val x1 = to.x * pageWidth
                val y1 = to.y * pageHeight
                val steps = max(1, (hypot(x1 - x0, y1 - y0) * 2f).toInt())
                for (step in 0..steps) {
                    val fraction = step.toFloat() / steps
                    stampDisc(
                        out,
                        pageWidth,
                        pageHeight,
                        x0 + (x1 - x0) * fraction,
                        y0 + (y1 - y0) * fraction,
                        radius,
                        colour,
                    )
                }
            }
        }
        return out
    }

    private fun stampDisc(
        page: IntArray,
        pageWidth: Int,
        pageHeight: Int,
        centreX: Float,
        centreY: Float,
        radius: Float,
        colour: Int,
    ) {
        val minX = floor(centreX - radius).toInt().coerceAtLeast(0)
        val maxX = ceil(centreX + radius).toInt().coerceAtMost(pageWidth - 1)
        val minY = floor(centreY - radius).toInt().coerceAtLeast(0)
        val maxY = ceil(centreY + radius).toInt().coerceAtMost(pageHeight - 1)
        val radiusSquared = radius * radius
        for (y in minY..maxY) {
            for (x in minX..maxX) {
                val dx = x + 0.5f - centreX
                val dy = y + 0.5f - centreY
                if (dx * dx + dy * dy <= radiusSquared) {
                    page[y * pageWidth + x] = colour
                }
            }
        }
    }

    private fun blend(target: Int, source: Int, alpha: Int): Int {
        val inverse = 255 - alpha
        return ImageOps.argb(
            (ImageOps.red(source) * alpha + ImageOps.red(target) * inverse) / 255,
            (ImageOps.green(source) * alpha + ImageOps.green(target) * inverse) / 255,
            (ImageOps.blue(source) * alpha + ImageOps.blue(target) * inverse) / 255,
        )
    }
}
