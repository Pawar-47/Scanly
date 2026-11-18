package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.core.imaging.GrayImage
import com.pawar47.scanly.core.imaging.ImageOps
import com.pawar47.scanly.domain.model.Adjustments
import com.pawar47.scanly.domain.model.FilterPreset
import kotlin.math.max
import kotlin.math.pow

/**
 * The enhancement engine behind every filter in the app.
 *
 * All presets are deterministic pixel maths on an ARGB array, and the original capture is
 * never modified — the editor re-runs this from the source whenever the user changes a
 * parameter.
 */
object Enhancer {

    fun apply(
        pixels: IntArray,
        width: Int,
        height: Int,
        preset: FilterPreset,
        adjustments: Adjustments = Adjustments(),
    ): IntArray {
        val base = when (preset) {
            FilterPreset.Original -> pixels
            FilterPreset.Grayscale -> grayscale(pixels)
            FilterPreset.BlackAndWhite -> binarize(pixels, width, height)
            FilterPreset.MagicColor -> magicColor(pixels, width, height, strength = 1f)
            FilterPreset.Auto -> magicColor(pixels, width, height, strength = 0.55f)
            FilterPreset.ShadowFree -> shadowFree(pixels, width, height)
            FilterPreset.Brighten -> brighten(pixels, 1.18f)
        }
        return if (adjustments.isNeutral) base else applyAdjustments(base, width, height, adjustments)
    }

    fun grayscale(pixels: IntArray): IntArray {
        val output = IntArray(pixels.size)
        for (i in pixels.indices) {
            val luma = GrayImage.luminance(pixels[i])
            output[i] = ImageOps.argb(luma, luma, luma)
        }
        return output
    }

    /**
     * Bradley adaptive threshold: each pixel is compared with the mean of a local window
     * taken from a summed-area table, which keeps text legible under uneven lighting.
     */
    fun binarize(pixels: IntArray, width: Int, height: Int): IntArray {
        val gray = ImageOps.grayOf(pixels, width, height)
        val table = ImageOps.integral(gray)
        val window = max(8, max(width, height) / 24)
        val output = IntArray(pixels.size)
        for (y in 0 until height) {
            val top = y - window
            val bottom = y + window
            val rowOffset = y * width
            for (x in 0 until width) {
                val mean = ImageOps.windowMean(table, width, height, x - window, top, x + window, bottom)
                val luma = gray.grayAt(x, y)
                val value = if (luma > mean - 8) 255 else 0
                output[rowOffset + x] = ImageOps.argb(value, value, value)
            }
        }
        return output
    }

    /**
     * Grey-world white balance, percentile contrast stretch, then a gentle saturation lift.
     * This is the workhorse "make a phone photo look scanned" filter.
     */
    fun magicColor(pixels: IntArray, width: Int, height: Int, strength: Float): IntArray {
        if (pixels.isEmpty()) return pixels
        val clampedStrength = strength.coerceIn(0f, 1f)

        var sumR = 0.0
        var sumG = 0.0
        var sumB = 0.0
        for (pixel in pixels) {
            sumR += ImageOps.red(pixel)
            sumG += ImageOps.green(pixel)
            sumB += ImageOps.blue(pixel)
        }
        val count = pixels.size.toDouble()
        val meanR = sumR / count
        val meanG = sumG / count
        val meanB = sumB / count
        val overall = (meanR + meanG + meanB) / 3.0
        val gainR = if (meanR < 1.0) 1.0 else 1.0 + (overall / meanR - 1.0) * clampedStrength
        val gainG = if (meanG < 1.0) 1.0 else 1.0 + (overall / meanG - 1.0) * clampedStrength
        val gainB = if (meanB < 1.0) 1.0 else 1.0 + (overall / meanB - 1.0) * clampedStrength

        // Contrast stretch from the luminance histogram, so no single bright pixel skews it.
        val lumaPlane = ByteArray(pixels.size) { index ->
            GrayImage.luminance(pixels[index]).toByte()
        }
        val low = ImageOps.percentile(lumaPlane, 0.02f)
        val high = ImageOps.percentile(lumaPlane, 0.98f)

        val output = IntArray(pixels.size)
        for (i in pixels.indices) {
            val r = (ImageOps.red(pixels[i]) * gainR).toInt()
            val g = (ImageOps.green(pixels[i]) * gainG).toInt()
            val b = (ImageOps.blue(pixels[i]) * gainB).toInt()
            val balanced = ImageOps.argb(r, g, b)

            val luma = GrayImage.luminance(balanced)
            val stretched = ImageOps.stretch(luma, low, high)
            val ratio = if (luma < 1) 1f else stretched.toFloat() / luma.toFloat()

            var outR = (ImageOps.red(balanced) * ratio).toInt()
            var outG = (ImageOps.green(balanced) * ratio).toInt()
            var outB = (ImageOps.blue(balanced) * ratio).toInt()

            if (clampedStrength > 0f) {
                val stretchedLuma = GrayImage.luminance(ImageOps.argb(outR, outG, outB))
                val saturation = 1f + 0.18f * clampedStrength
                outR = (stretchedLuma + (outR - stretchedLuma) * saturation).toInt()
                outG = (stretchedLuma + (outG - stretchedLuma) * saturation).toInt()
                outB = (stretchedLuma + (outB - stretchedLuma) * saturation).toInt()
            }

            output[i] = ImageOps.argb(outR, outG, outB)
        }
        return output
    }

    /**
     * Removes the lighting gradient by dividing each pixel by a heavily blurred copy of the
     * page, which is what makes shadowed phone photos of paper come out evenly white.
     */
    fun shadowFree(pixels: IntArray, width: Int, height: Int): IntArray {
        if (pixels.isEmpty()) return pixels
        val gray = ImageOps.grayOf(pixels, width, height)
        val radius = max(6, max(width, height) / 18)
        val illumination = ImageOps.boxBlur(gray, radius)
        val output = IntArray(pixels.size)
        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width) {
                val luma = gray.grayAt(x, y)
                val background = illumination.grayAt(x, y).coerceAtLeast(8)
                val normalised = (luma * 205) / background
                val ratio = if (luma < 1) 1f else normalised.toFloat() / luma.toFloat()
                val pixel = pixels[rowOffset + x]
                output[rowOffset + x] = ImageOps.argb(
                    (ImageOps.red(pixel) * ratio).toInt(),
                    (ImageOps.green(pixel) * ratio).toInt(),
                    (ImageOps.blue(pixel) * ratio).toInt(),
                )
            }
        }
        return applyAdjustments(
            output,
            width,
            height,
            Adjustments(brightness = 0.04f, contrast = 0.12f),
        )
    }

    fun brighten(pixels: IntArray, factor: Float): IntArray {
        val output = IntArray(pixels.size)
        for (i in pixels.indices) {
            val pixel = pixels[i]
            output[i] = ImageOps.argb(
                (ImageOps.red(pixel) * factor).toInt(),
                (ImageOps.green(pixel) * factor).toInt(),
                (ImageOps.blue(pixel) * factor).toInt(),
            )
        }
        return output
    }

    /**
     * Manual adjustments: exposure in stops, brightness, contrast around mid-grey, and an
     * unsharp mask for sharpening.
     */
    fun applyAdjustments(
        pixels: IntArray,
        width: Int,
        height: Int,
        adjustments: Adjustments,
    ): IntArray {
        if (pixels.isEmpty() || adjustments.isNeutral) return pixels
        val exposureGain = 2.0.pow(adjustments.exposure.coerceIn(-2f, 2f).toDouble()).toFloat()
        val brightnessOffset = adjustments.brightness.coerceIn(-1f, 1f) * 70f
        val contrastFactor = (1f + adjustments.contrast.coerceIn(-1f, 1f) * 0.9f).coerceAtLeast(0.1f)

        val adjusted = IntArray(pixels.size)
        for (i in pixels.indices) {
            val pixel = pixels[i]
            val r = ((ImageOps.red(pixel) * exposureGain + brightnessOffset - 128f) * contrastFactor + 128f)
            val g = ((ImageOps.green(pixel) * exposureGain + brightnessOffset - 128f) * contrastFactor + 128f)
            val b = ((ImageOps.blue(pixel) * exposureGain + brightnessOffset - 128f) * contrastFactor + 128f)
            adjusted[i] = ImageOps.argb(r.toInt(), g.toInt(), b.toInt())
        }

        val sharpness = adjustments.sharpness.coerceIn(0f, 1f)
        if (sharpness <= 0.01f) return adjusted

        val gray = ImageOps.grayOf(adjusted, width, height)
        val blurred = ImageOps.boxBlur(gray, 1)
        val output = IntArray(adjusted.size)
        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width) {
                val index = rowOffset + x
                val detail = gray.grayAt(x, y) - blurred.grayAt(x, y)
                val delta = (detail * sharpness * 1.6f).toInt()
                val pixel = adjusted[index]
                output[index] = ImageOps.argb(
                    ImageOps.red(pixel) + delta,
                    ImageOps.green(pixel) + delta,
                    ImageOps.blue(pixel) + delta,
                )
            }
        }
        return output
    }

    /** Output size for a cropped page: preserves the aspect ratio of the corrected quad. */
    fun targetSize(quad: com.pawar47.scanly.domain.model.Quad, srcWidth: Int, srcHeight: Int, maxDimension: Int = 2400): Pair<Int, Int> {
        val topWidth = distance(
            quad.topLeft.x * srcWidth, quad.topLeft.y * srcHeight,
            quad.topRight.x * srcWidth, quad.topRight.y * srcHeight,
        )
        val bottomWidth = distance(
            quad.bottomLeft.x * srcWidth, quad.bottomLeft.y * srcHeight,
            quad.bottomRight.x * srcWidth, quad.bottomRight.y * srcHeight,
        )
        val leftHeight = distance(
            quad.topLeft.x * srcWidth, quad.topLeft.y * srcHeight,
            quad.bottomLeft.x * srcWidth, quad.bottomLeft.y * srcHeight,
        )
        val rightHeight = distance(
            quad.topRight.x * srcWidth, quad.topRight.y * srcHeight,
            quad.bottomRight.x * srcWidth, quad.bottomRight.y * srcHeight,
        )
        val width = max(topWidth, bottomWidth).coerceAtLeast(1f)
        val height = max(leftHeight, rightHeight).coerceAtLeast(1f)
        val longest = max(width, height)
        val scale = if (longest > maxDimension) maxDimension / longest else 1f
        return Pair(
            (width * scale).toInt().coerceAtLeast(2),
            (height * scale).toInt().coerceAtLeast(2),
        )
    }

    private fun distance(x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val dx = x1 - x2
        val dy = y1 - y2
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }
}
