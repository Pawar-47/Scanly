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

    /** Paper brightness the document path aims for: white enough to read as a scan, not blown out. */
    private const val AUTO_PAPER_TARGET = 232

    /** Target used by the explicit Shadow-free preset, kept where it always was. */
    private const val SHADOW_PAPER_TARGET = 205

    /** A pixel darker than this fraction of its local mean is ink. */
    private const val INK_RATIO = 0.86f

    /** Narrower than this, a luminance range is paper texture rather than ink against paper. */
    private const val MIN_STRETCH_RANGE = 32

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
            // Auto is the document path, not the vivid one. It is what every capture gets unless
            // the user chooses otherwise, so it flattens the lighting and makes the paper white
            // rather than lifting saturation.
            FilterPreset.Auto -> autoDocument(pixels, width, height)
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
                // Bradley's ratio rather than a fixed offset: ink is anything below 86% of its
                // local mean. A constant offset (the previous `mean - 8`) printed faint grey text
                // as white and speckled the paper wherever the local mean drifted.
                val threshold = (mean * INK_RATIO).toInt().coerceIn(1, 254)
                val value = if (luma > threshold) 255 else 0
                output[rowOffset + x] = ImageOps.argb(value, value, value)
            }
        }
        return removeSpecks(output, width, height)
    }

    /** Luminance at or above this counts as white; below it, as ink. */
    private const val INK_THRESHOLD = 128

    /**
     * Removes single-pixel specks and pinholes from a black-and-white page.
     *
     * Adaptive thresholding leaves salt-and-pepper noise wherever the local mean lands near the ink
     * ratio: a blown pixel of paper becomes a black dot, and a dark pixel inside a letter becomes a
     * white hole. The rule is deliberately the *isolated* pixel only — a black pixel with no black
     * neighbour turns white, and a white pixel whose eight neighbours are all black turns black.
     *
     * That is narrower than the usual majority filter, and deliberately so: a majority filter eats
     * one-pixel-wide print and the tail of a hand-drawn stroke, while a pixel that is genuinely
     * alone cannot be part of any glyph.
     */
    fun removeSpecks(pixels: IntArray, width: Int, height: Int): IntArray {
        if (width < 3 || height < 3 || pixels.size < width * height) return pixels
        val output = pixels.copyOf()
        for (y in 1 until height - 1) {
            val row = y * width
            for (x in 1 until width - 1) {
                val index = row + x
                val black = GrayImage.luminance(pixels[index]) < INK_THRESHOLD
                var blackNeighbours = 0
                for (dy in -1..1) {
                    for (dx in -1..1) {
                        if (dx == 0 && dy == 0) continue
                        val neighbour = pixels[index + dy * width + dx]
                        if (GrayImage.luminance(neighbour) < INK_THRESHOLD) blackNeighbours++
                    }
                }
                if (black && blackNeighbours == 0) {
                    output[index] = ImageOps.argb(255, 255, 255)
                } else if (!black && blackNeighbours == 8) {
                    output[index] = ImageOps.argb(0, 0, 0)
                }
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
        val balanced = applyGains(pixels, greyWorldGains(pixels, clampedStrength))

        // Contrast stretch from the luminance histogram, so no single bright pixel skews it.
        val lumaPlane = ByteArray(pixels.size) { index ->
            GrayImage.luminance(balanced[index]).toByte()
        }
        val low = ImageOps.percentile(lumaPlane, 0.02f)
        val high = ImageOps.percentile(lumaPlane, 0.98f)

        val output = IntArray(pixels.size)
        for (i in pixels.indices) {
            val luma = GrayImage.luminance(balanced[i])
            val stretched = ImageOps.stretch(luma, low, high)
            val ratio = if (luma < 1) 1f else stretched.toFloat() / luma.toFloat()

            var outR = (ImageOps.red(balanced[i]) * ratio).toInt()
            var outG = (ImageOps.green(balanced[i]) * ratio).toInt()
            var outB = (ImageOps.blue(balanced[i]) * ratio).toInt()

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
        val flattened = flattenIllumination(pixels, width, height, SHADOW_PAPER_TARGET)
        return applyAdjustments(
            flattened,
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
     * The automatic document treatment, in the order a flatbed scanner effectively applies it:
     * flatten the lighting, neutralise the paper colour, stretch ink against paper, soften sensor
     * noise, then sharpen what is left.
     *
     * There is deliberately no saturation lift here. [magicColor] is the vivid option somebody
     * picks on purpose; making a document scanner's *default* more colourful is how white paper
     * comes out with a tint and a printed logo turns neon.
     */
    fun autoDocument(pixels: IntArray, width: Int, height: Int): IntArray {
        if (pixels.isEmpty() || width <= 0 || height <= 0) return pixels
        if (pixels.size < width * height) return pixels
        val flattened = flattenIllumination(pixels, width, height, AUTO_PAPER_TARGET)
        val balanced = applyGains(flattened, greyWorldGains(flattened, strength = 0.85f))
        val stretched = contrastStretch(balanced, 0.01f, 0.99f)
        val cleaned = denoise(stretched, width, height)
        return applyAdjustments(cleaned, width, height, Adjustments(sharpness = 0.22f))
    }

    /**
     * Divides the page by a heavily blurred copy of itself. The blur estimates the paper brightness
     * locally, so dividing by it removes a shadow or a desk lamp's falloff while leaving the ink
     * where it is — which is what makes unevenly lit paper come out evenly white.
     */
    private fun flattenIllumination(
        pixels: IntArray,
        width: Int,
        height: Int,
        paperTarget: Int,
    ): IntArray {
        val gray = ImageOps.grayOf(pixels, width, height)
        val radius = max(6, max(width, height) / 18)
        val illumination = ImageOps.boxBlur(gray, radius)
        val output = IntArray(pixels.size)
        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width) {
                val luma = gray.grayAt(x, y)
                val background = illumination.grayAt(x, y).coerceAtLeast(8)
                val normalised = (luma * paperTarget) / background
                val ratio = if (luma < 1) 1f else normalised.toFloat() / luma.toFloat()
                val pixel = pixels[rowOffset + x]
                output[rowOffset + x] = ImageOps.argb(
                    (ImageOps.red(pixel) * ratio).toInt(),
                    (ImageOps.green(pixel) * ratio).toInt(),
                    (ImageOps.blue(pixel) * ratio).toInt(),
                )
            }
        }
        return output
    }

    /**
     * Grey-world gains: bring the three channel averages together, which turns paper photographed
     * under tungsten light from yellow back to white.
     */
    private fun greyWorldGains(pixels: IntArray, strength: Float): FloatArray {
        if (pixels.isEmpty()) return floatArrayOf(1f, 1f, 1f)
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
        val clamped = strength.coerceIn(0f, 1f)
        return floatArrayOf(
            if (meanR < 1.0) 1f else (1.0 + (overall / meanR - 1.0) * clamped).toFloat(),
            if (meanG < 1.0) 1f else (1.0 + (overall / meanG - 1.0) * clamped).toFloat(),
            if (meanB < 1.0) 1f else (1.0 + (overall / meanB - 1.0) * clamped).toFloat(),
        )
    }

    private fun applyGains(pixels: IntArray, gains: FloatArray): IntArray {
        val gainR = gains[0]
        val gainG = gains[1]
        val gainB = gains[2]
        if (gainR == 1f && gainG == 1f && gainB == 1f) return pixels
        val output = IntArray(pixels.size)
        for (i in pixels.indices) {
            val pixel = pixels[i]
            output[i] = ImageOps.argb(
                (ImageOps.red(pixel) * gainR).toInt(),
                (ImageOps.green(pixel) * gainG).toInt(),
                (ImageOps.blue(pixel) * gainB).toInt(),
            )
        }
        return output
    }

    /**
     * Maps the low..high percentile of luminance onto the full range, keeping each pixel's colour
     * ratio. The ratio is capped so a nearly black pixel cannot be amplified into a coloured blot.
     */
    private fun contrastStretch(
        pixels: IntArray,
        lowFraction: Float,
        highFraction: Float,
    ): IntArray {
        if (pixels.isEmpty()) return pixels
        val lumaPlane = ByteArray(pixels.size) { index ->
            GrayImage.luminance(pixels[index]).toByte()
        }
        val low = ImageOps.percentile(lumaPlane, lowFraction)
        val high = ImageOps.percentile(lumaPlane, highFraction)
        // A page with no ink has a narrow luminance range. Stretching that would turn paper
        // texture into a grey gradient, so the stretch only runs when there is real ink-versus-
        // paper separation to work with.
        if (high - low < MIN_STRETCH_RANGE) return pixels

        val output = IntArray(pixels.size)
        for (i in pixels.indices) {
            val luma = GrayImage.luminance(pixels[i])
            val stretched = ImageOps.stretch(luma, low, high)
            val ratio = if (luma < 1) 1f else (stretched.toFloat() / luma.toFloat()).coerceIn(0f, 4f)
            output[i] = ImageOps.argb(
                (ImageOps.red(pixels[i]) * ratio).toInt(),
                (ImageOps.green(pixels[i]) * ratio).toInt(),
                (ImageOps.blue(pixels[i]) * ratio).toInt(),
            )
        }
        return output
    }

    /**
     * Removes single-pixel sensor noise without softening text: a five-point median of the
     * luminance plane (the pixel and its four neighbours), with each pixel's colour kept by scaling
     * it to that median.
     *
     * The shape matters. A full 3x3 block erases a two-pixel stroke, which is exactly what small
     * print looks like at capture resolution; a cross still removes a hot pixel, because an isolated
     * bright pixel is outvoted four to one by its neighbours.
     */
    fun denoise(pixels: IntArray, width: Int, height: Int): IntArray {
        if (pixels.isEmpty() || width < 3 || height < 3) return pixels
        if (pixels.size < width * height) return pixels
        val gray = ImageOps.grayOf(pixels, width, height)
        val output = IntArray(pixels.size)
        val window = IntArray(5)
        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width) {
                val luma = gray.grayAt(x, y)
                window[0] = luma
                window[1] = gray.grayAtClamped(x - 1, y)
                window[2] = gray.grayAtClamped(x + 1, y)
                window[3] = gray.grayAtClamped(x, y - 1)
                window[4] = gray.grayAtClamped(x, y + 1)
                window.sort()
                val median = window[2]
                val pixel = pixels[rowOffset + x]
                output[rowOffset + x] = if (luma == median) {
                    pixel
                } else {
                    val ratio = if (luma < 1) 1f else median.toFloat() / luma.toFloat()
                    ImageOps.argb(
                        (ImageOps.red(pixel) * ratio).toInt(),
                        (ImageOps.green(pixel) * ratio).toInt(),
                        (ImageOps.blue(pixel) * ratio).toInt(),
                    )
                }
            }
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
