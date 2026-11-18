package com.pawar47.scanly.core.imaging

import kotlin.math.max
import kotlin.math.sqrt

/** An 8-bit greyscale plane. Used for detection and for luminance-driven enhancement. */
class GrayImage(val width: Int, val height: Int, val data: ByteArray) {

    init {
        require(data.size == width * height) { "GrayImage data does not match its dimensions" }
    }

    fun grayAt(x: Int, y: Int): Int = data[y * width + x].toInt() and 0xFF

    fun grayAtClamped(x: Int, y: Int): Int =
        grayAt(x.coerceIn(0, width - 1), y.coerceIn(0, height - 1))

    companion object {
        fun luminance(argb: Int): Int {
            val r = (argb shr 16) and 0xFF
            val g = (argb shr 8) and 0xFF
            val b = argb and 0xFF
            return (r * 77 + g * 150 + b * 29) shr 8
        }
    }
}

/**
 * Pixel maths shared by detection and enhancement.
 *
 * Pure Kotlin on primitive arrays — no `android.graphics` — so every operation here is
 * covered by fast JVM unit tests and cannot accidentally touch the main thread's graphics
 * state.
 */
object ImageOps {

    fun argb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or ((r.coerceIn(0, 255)) shl 16) or
            ((g.coerceIn(0, 255)) shl 8) or b.coerceIn(0, 255)

    fun alpha(argb: Int): Int = (argb ushr 24) and 0xFF
    fun red(argb: Int): Int = (argb shr 16) and 0xFF
    fun green(argb: Int): Int = (argb shr 8) and 0xFF
    fun blue(argb: Int): Int = argb and 0xFF

    /**
     * Nearest-neighbour downsample into a greyscale plane no larger than [maxDimension].
     * Sampling (rather than averaging) keeps live camera analysis cheap.
     */
    fun grayFromArgb(pixels: IntArray, width: Int, height: Int, maxDimension: Int = 480): GrayImage {
        val longest = max(width, height)
        val step = max(1, (longest + maxDimension - 1) / maxDimension)
        val outWidth = max(1, width / step)
        val outHeight = max(1, height / step)
        val out = ByteArray(outWidth * outHeight)
        var index = 0
        for (y in 0 until outHeight) {
            val sourceRow = y * step
            val rowStart = sourceRow * width
            for (x in 0 until outWidth) {
                out[index++] = GrayImage.luminance(pixels[rowStart + x * step]).toByte()
            }
        }
        return GrayImage(outWidth, outHeight, out)
    }

    fun grayOf(pixels: IntArray, width: Int, height: Int): GrayImage {
        val out = ByteArray(width * height)
        for (i in pixels.indices) out[i] = GrayImage.luminance(pixels[i]).toByte()
        return GrayImage(width, height, out)
    }

    /** Separable box blur. Cheap, allocation-light and good enough for edge detection. */
    fun boxBlur(source: GrayImage, radius: Int): GrayImage {
        if (radius <= 0) return source
        val w = source.width
        val h = source.height
        val horizontal = ByteArray(w * h)
        val window = radius * 2 + 1
        for (y in 0 until h) {
            var sum = 0
            for (x in -radius..radius) sum += source.grayAtClamped(x, y)
            for (x in 0 until w) {
                horizontal[y * w + x] = (sum / window).toByte()
                sum -= source.grayAtClamped(x - radius, y)
                sum += source.grayAtClamped(x + radius + 1, y)
            }
        }
        val blurred = ByteArray(w * h)
        for (x in 0 until w) {
            var sum = 0
            for (y in -radius..radius) {
                sum += horizontal[y.coerceIn(0, h - 1) * w + x].toInt() and 0xFF
            }
            for (y in 0 until h) {
                blurred[y * w + x] = (sum / window).toByte()
                sum -= horizontal[(y - radius).coerceIn(0, h - 1) * w + x].toInt() and 0xFF
                sum += horizontal[(y + radius + 1).coerceIn(0, h - 1) * w + x].toInt() and 0xFF
            }
        }
        return GrayImage(w, h, blurred)
    }

    /** Sobel gradient magnitude, saturating at 255. */
    fun sobelMagnitude(source: GrayImage): GrayImage {
        val w = source.width
        val h = source.height
        val out = ByteArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val tl = source.grayAtClamped(x - 1, y - 1)
                val t = source.grayAtClamped(x, y - 1)
                val tr = source.grayAtClamped(x + 1, y - 1)
                val l = source.grayAtClamped(x - 1, y)
                val r = source.grayAtClamped(x + 1, y)
                val bl = source.grayAtClamped(x - 1, y + 1)
                val b = source.grayAtClamped(x, y + 1)
                val br = source.grayAtClamped(x + 1, y + 1)
                val gx = (tr + 2 * r + br) - (tl + 2 * l + bl)
                val gy = (bl + 2 * b + br) - (tl + 2 * t + tr)
                val magnitude = sqrt((gx * gx + gy * gy).toFloat()).toInt()
                out[y * w + x] = magnitude.coerceAtMost(255).toByte()
            }
        }
        return GrayImage(w, h, out)
    }

    fun mean(data: ByteArray): Float {
        if (data.isEmpty()) return 0f
        var sum = 0L
        for (value in data) sum += value.toInt() and 0xFF
        return sum.toFloat() / data.size
    }

    fun standardDeviation(data: ByteArray, mean: Float = mean(data)): Float {
        if (data.isEmpty()) return 0f
        var sum = 0.0
        for (value in data) {
            val delta = (value.toInt() and 0xFF) - mean
            sum += delta * delta
        }
        return sqrt(sum / data.size).toFloat()
    }

    /** Summed-area table for O(1) window means (adaptive thresholding). */
    fun integral(source: GrayImage): LongArray {
        val w = source.width
        val h = source.height
        val table = LongArray((w + 1) * (h + 1))
        for (y in 0 until h) {
            var rowSum = 0L
            for (x in 0 until w) {
                rowSum += source.grayAt(x, y)
                table[(y + 1) * (w + 1) + (x + 1)] = table[y * (w + 1) + (x + 1)] + rowSum
            }
        }
        return table
    }

    fun windowMean(
        table: LongArray,
        width: Int,
        height: Int,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
    ): Int {
        val l = left.coerceIn(0, width)
        val t = top.coerceIn(0, height)
        val r = right.coerceIn(0, width)
        val b = bottom.coerceIn(0, height)
        if (r <= l || b <= t) return 0
        val stride = width + 1
        val sum = table[b * stride + r] - table[t * stride + r] - table[b * stride + l] + table[t * stride + l]
        val count = (r - l) * (b - t)
        return (sum / count).toInt()
    }

    /** Histogram-based percentile (0..1) of 0..255 values. */
    fun percentile(data: ByteArray, fraction: Float): Int {
        val histogram = IntArray(256)
        for (value in data) histogram[value.toInt() and 0xFF]++
        val target = (data.size * fraction.coerceIn(0f, 1f)).toInt()
        var cumulative = 0
        for (value in 0..255) {
            cumulative += histogram[value]
            if (cumulative >= target) return value
        }
        return 255
    }

    /** Linear map of [lo]..[hi] onto 0..255, clamping everything else. */
    fun stretch(value: Int, lo: Int, hi: Int): Int {
        if (hi <= lo) return value.coerceIn(0, 255)
        val scaled = ((value - lo) * 255) / (hi - lo)
        return scaled.coerceIn(0, 255)
    }

    /** An ARGB buffer with its dimensions, returned by geometric operations. */
    data class ArgbImage(val width: Int, val height: Int, val pixels: IntArray)

    /**
     * Rotates an ARGB buffer clockwise by a multiple of 90 degrees.
     *
     * Used by the editor for the rotate control: rotation is a pixel operation on the already
     * perspective-corrected page, so it must not go through the bitmap layer.
     */
    fun rotateArgb(pixels: IntArray, width: Int, height: Int, degrees: Int): ArgbImage {
        val normalised = ((degrees % 360) + 360) % 360
        if (normalised == 0) return ArgbImage(width, height, pixels)
        return when (normalised) {
            90 -> {
                // dst(x, y) = src(x = y, y = height - 1 - x); the output is height wide.
                val outWidth = height
                val out = IntArray(width * height)
                for (y in 0 until height) {
                    for (x in 0 until width) {
                        out[x * outWidth + (height - 1 - y)] = pixels[y * width + x]
                    }
                }
                ArgbImage(width = outWidth, height = width, pixels = out)
            }
            180 -> {
                val out = IntArray(width * height)
                for (y in 0 until height) {
                    for (x in 0 until width) {
                        out[(height - 1 - y) * width + (width - 1 - x)] = pixels[y * width + x]
                    }
                }
                ArgbImage(width, height, out)
            }
            else -> {
                // dst(x, y) = src(x = width - 1 - y, y = x); the output is height wide.
                val outWidth = height
                val out = IntArray(width * height)
                for (y in 0 until height) {
                    for (x in 0 until width) {
                        out[(width - 1 - x) * outWidth + y] = pixels[y * width + x]
                    }
                }
                ArgbImage(width = outWidth, height = width, pixels = out)
            }
        }
    }

    /**
     * Rotates a greyscale plane by a multiple of 90 degrees (clockwise).
     *
     * Camera analysis frames arrive in sensor orientation; rotating them upright before
     * detection means detected quads can be applied straight to the saved, already-upright
     * JPEG.
     */
    fun rotated(source: GrayImage, degrees: Int): GrayImage {
        val normalised = ((degrees % 360) + 360) % 360
        if (normalised == 0) return source
        val w = source.width
        val h = source.height
        return when (normalised) {
            90 -> {
                val out = ByteArray(w * h)
                for (y in 0 until h) {
                    for (x in 0 until w) {
                        val sourceX = x
                        val sourceY = h - 1 - y
                        // Output is h wide, w tall.
                        out[x * h + y] = source.data[sourceY * w + sourceX]
                    }
                }
                GrayImage(h, w, out)
            }
            180 -> {
                val out = ByteArray(w * h)
                for (y in 0 until h) {
                    for (x in 0 until w) {
                        out[y * w + x] = source.data[(h - 1 - y) * w + (w - 1 - x)]
                    }
                }
                GrayImage(w, h, out)
            }
            else -> {
                val out = ByteArray(w * h)
                for (y in 0 until h) {
                    for (x in 0 until w) {
                        val sourceX = w - 1 - x
                        val sourceY = y
                        out[x * h + y] = source.data[sourceY * w + sourceX]
                    }
                }
                GrayImage(h, w, out)
            }
        }
    }
}
