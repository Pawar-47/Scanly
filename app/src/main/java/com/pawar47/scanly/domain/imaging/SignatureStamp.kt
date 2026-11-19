package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.core.imaging.ImageOps
import com.pawar47.scanly.domain.model.SignaturePlacement
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Draws a saved signature onto a page's pixels.
 *
 * Pure Kotlin on `IntArray`s, so the arithmetic that decides where a signature lands and how
 * its transparency blends is unit-tested rather than only seen on a screen. A fully
 * transparent pixel of the signature leaves the page untouched.
 */
object SignatureStamp {

    fun apply(
        page: IntArray,
        pageWidth: Int,
        pageHeight: Int,
        signature: IntArray,
        signatureWidth: Int,
        signatureHeight: Int,
        placement: SignaturePlacement,
        opacity: Float = 1f,
    ): IntArray {
        if (pageWidth <= 0 || pageHeight <= 0) return page
        if (signatureWidth <= 0 || signatureHeight <= 0) return page
        if (signature.size < signatureWidth * signatureHeight) return page
        if (page.size < pageWidth * pageHeight) return page

        val clamped = placement.clamped()
        val left = (clamped.left * pageWidth).toInt().coerceIn(0, pageWidth - 1)
        val top = (clamped.top * pageHeight).toInt().coerceIn(0, pageHeight - 1)
        val right = ((clamped.left + clamped.width) * pageWidth)
            .toInt()
            .coerceIn(left + 1, pageWidth)
        val bottom = ((clamped.top + clamped.height) * pageHeight)
            .toInt()
            .coerceIn(top + 1, pageHeight)

        val strength = opacity.coerceIn(0f, 1f)
        if (strength <= 0f) return page

        val spanX = (right - left).coerceAtLeast(1)
        val spanY = (bottom - top).coerceAtLeast(1)
        val out = page.copyOf()
        val angle = placement.rotationDegrees

        if (abs(angle) < 0.01f) {
            for (y in top until bottom) {
                val sourceY = ((y - top) * signatureHeight / spanY)
                    .coerceIn(0, signatureHeight - 1)
                for (x in left until right) {
                    val sourceX = ((x - left) * signatureWidth / spanX)
                        .coerceIn(0, signatureWidth - 1)
                    val source = signature[sourceY * signatureWidth + sourceX]
                    val alpha = (ImageOps.alpha(source) * strength).toInt()
                    if (alpha <= 0) continue
                    val index = y * pageWidth + x
                    out[index] = blend(out[index], source, alpha)
                }
            }
            return out
        }

        // Rotated: walk the box and sample the signature through the inverse rotation about the
        // box centre. Whatever the turn leaves uncovered stays page, so a rotated signature is
        // placed in its box rather than growing one.
        val radians = Math.toRadians((-angle).toDouble())
        val cosine = cos(radians).toFloat()
        val sine = sin(radians).toFloat()
        val centreX = (left + right) / 2f
        val centreY = (top + bottom) / 2f

        for (y in top until bottom) {
            for (x in left until right) {
                val u = (x + 0.5f - centreX) / spanX
                val v = (y + 0.5f - centreY) / spanY
                val rotatedU = u * cosine - v * sine
                val rotatedV = u * sine + v * cosine
                if (rotatedU < -0.5f || rotatedU > 0.5f ||
                    rotatedV < -0.5f || rotatedV > 0.5f
                ) {
                    continue
                }
                val sourceX = ((rotatedU + 0.5f) * signatureWidth)
                    .toInt()
                    .coerceIn(0, signatureWidth - 1)
                val sourceY = ((rotatedV + 0.5f) * signatureHeight)
                    .toInt()
                    .coerceIn(0, signatureHeight - 1)
                val source = signature[sourceY * signatureWidth + sourceX]
                val alpha = (ImageOps.alpha(source) * strength).toInt()
                if (alpha <= 0) continue
                val index = y * pageWidth + x
                out[index] = blend(out[index], source, alpha)
            }
        }
        return out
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
