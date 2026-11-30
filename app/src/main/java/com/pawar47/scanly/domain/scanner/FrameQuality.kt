package com.pawar47.scanly.domain.scanner

import com.pawar47.scanly.core.imaging.GrayImage
import kotlin.math.sqrt

/**
 * How good the frame in front of the camera is, as far as the shutter is concerned.
 *
 * The capture gate used to judge a page by its outline alone: still, confident, capture. A page
 * can satisfy all of that and still be a bad capture — out of focus, too dark to read, or hidden
 * behind a specular highlight — which is why a professional scanner looks at the frame and not
 * just at the shape in it.
 *
 * Everything here is measured on the same upright greyscale plane the detector sees, so "a page
 * was found", "it is sharp" and "it is lit" always describe one frame rather than three.
 *
 * The thresholds are deliberately loose. This is a veto on frames that are clearly unusable, not a
 * scoring system: a scanner that refuses to capture a readable page because its focus measure fell
 * a little short is worse than one that occasionally takes a soft photo, which the user can see
 * and retake. No value here has been calibrated against real captures on a device yet.
 */
data class FrameQuality(
    /** 0..1. Standard deviation of the Laplacian, divided by 255. Zero on any flat area. */
    val sharpness: Float,
    /** 0..1. Mean luminance of the frame. */
    val brightness: Float,
    /** 0..1. Fraction of pixels at or above [GLARE_LEVEL] — a highlight on glossy paper. */
    val glare: Float,
) {
    val isSharp: Boolean get() = sharpness >= MIN_SHARPNESS

    val isWellLit: Boolean get() = brightness in MIN_BRIGHTNESS..MAX_BRIGHTNESS

    val hasGlare: Boolean get() = glare > MAX_GLARE

    /** True when nothing about this frame should hold the automatic shutter back. */
    val isUsable: Boolean get() = isSharp && isWellLit && !hasGlare

    companion object {
        /**
         * Below this the frame has too little detail for the text on the page to survive. Around
         * one twentieth of the range a sharp text page produces, which is well inside motion blur
         * and outside ordinary softness.
         */
        const val MIN_SHARPNESS = 0.03f

        /** Darker than this and the page cannot be recovered by the enhancement presets. */
        const val MIN_BRIGHTNESS = 0.10f

        /** Brighter than this the paper is already blown out, so nothing is left to correct. */
        const val MAX_BRIGHTNESS = 0.97f

        /**
         * Above this fraction of blown pixels a highlight is covering real content.
         *
         * Moved from 0.10 at 250 to 0.12 at 254: a white page under a lamp reaches 250 on a large
         * part of the frame on its own, so the old pair vetoed the frame the user was told to fill
         * with paper. A specular highlight clips at 254-255, which is what this now counts.
         */
        const val MAX_GLARE = 0.12f

        /** Luminance at or above this counts as a blown pixel. */
        const val GLARE_LEVEL = 254

        /** "No opinion". Used when a frame is too small to measure, so nothing is vetoed. */
        val Unknown = FrameQuality(sharpness = 1f, brightness = 0.5f, glare = 0f)

        fun of(gray: GrayImage): FrameQuality {
            if (gray.width < 8 || gray.height < 8) return Unknown

            var sum = 0L
            var blown = 0L
            for (index in gray.data.indices) {
                val value = gray.data[index].toInt() and 0xFF
                sum += value
                if (value >= GLARE_LEVEL) blown++
            }
            val count = gray.data.size.toFloat()
            if (count <= 0f) return Unknown

            return FrameQuality(
                sharpness = sharpnessOf(gray),
                brightness = (sum / count / 255f).coerceIn(0f, 1f),
                glare = (blown / count).coerceIn(0f, 1f),
            )
        }

        /**
         * Standard deviation of the four-neighbour Laplacian, over 255.
         *
         * A Laplacian is the cheapest focus measure that is not fooled by brightness: it is zero
         * on any flat area whatever its level, and large only where detail is present. Dividing by
         * 255 makes the number comparable between a preview frame and a still.
         */
        private fun sharpnessOf(gray: GrayImage): Float {
            val width = gray.width
            val height = gray.height
            var sum = 0.0
            var sumOfSquares = 0.0
            var samples = 0
            for (y in 1 until height - 1) {
                for (x in 1 until width - 1) {
                    val centre = gray.grayAt(x, y)
                    val laplacian = 4 * centre -
                        gray.grayAt(x - 1, y) - gray.grayAt(x + 1, y) -
                        gray.grayAt(x, y - 1) - gray.grayAt(x, y + 1)
                    val value = laplacian.toDouble()
                    sum += value
                    sumOfSquares += value * value
                    samples++
                }
            }
            if (samples == 0) return 0f
            val mean = sum / samples
            val variance = (sumOfSquares / samples) - mean * mean
            if (variance <= 0.0) return 0f
            return (sqrt(variance) / 255.0).toFloat()
        }
    }
}

/** The single thing the capture screen should ask the user to do next. */
enum class Coaching {
    /** Nothing worth saying. */
    Idle,

    /** No page in the frame. */
    NoPage,

    /** Something page-shaped is there, but not confidently enough to be taken. */
    Align,

    /** A confident page that has not been still long enough. */
    HoldSteady,

    /** Capture is about to happen. */
    Ready,

    TooDark,
    TooBright,
    Glare,

    /** A confident page, but too soft to read. */
    Blurred,
}

/**
 * Turns the frame's quality and the capture gate's state into one instruction.
 *
 * One line, not a list: the capture screen is a viewfinder, and four simultaneous hints read the
 * same as none. Lighting and glare come before shape because they are actionable from any
 * position, while "align the page" is meaningless advice in the dark.
 */
object CaptureCoach {

    fun advise(
        hasPage: Boolean,
        confident: Boolean,
        stable: Boolean,
        quality: FrameQuality?,
    ): Coaching {
        // An unmeasured frame is not a bad frame: only the detector's answer is left to go on.
        if (quality == null) return if (hasPage) Coaching.Align else Coaching.NoPage

        if (!quality.isWellLit) {
            return if (quality.brightness < FrameQuality.MIN_BRIGHTNESS) {
                Coaching.TooDark
            } else {
                Coaching.TooBright
            }
        }
        if (hasPage && quality.hasGlare) return Coaching.Glare
        // Softness is only worth reporting once a page has been found: a wall out of focus is not
        // something the user can do anything about.
        if (hasPage && confident && !quality.isSharp) return Coaching.Blurred

        if (!hasPage) return Coaching.NoPage
        if (stable) return Coaching.Ready
        if (confident) return Coaching.HoldSteady
        return Coaching.Align
    }
}
