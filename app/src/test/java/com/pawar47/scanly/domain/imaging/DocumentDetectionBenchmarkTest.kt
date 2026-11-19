package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.core.imaging.GrayImage
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A measured detection benchmark over the scenarios the audit names, with exact ground truth.
 *
 * The first version invented its own frames, gated on a 0.70 recall figure nothing supported, and
 * put its ground truth in **pixels** while the detector reports **normalised** corners, so every
 * positive counted as a miss. It then failed ten consecutive CI runs for a third reason entirely:
 * `"a %.3f " + "b %d".format(args)` binds `format` to the second literal alone, so `%d` received a
 * Double and the throw happened before a single frame was measured.
 *
 * This version fixes all three. It measures **families**, not one shape repeated, because a
 * benchmark whose twelve positives are the same rectangle cannot say anything about a page held at
 * an angle, printed faintly, or lying half in shadow — which are exactly the cases the audit asks
 * about:
 *
 *  - a page on a dark desk, the shape `DocumentDetectorTest` already proves;
 *  - the tilted page from that test's perspective case;
 *  - a page rotated eight degrees, the ordinary "held at an angle" photo;
 *  - a low-contrast page on a grey desk (55 levels apart, not 190);
 *  - a page with a shadow gradient across it;
 *  - a narrow receipt, and a card in landscape — two paper shapes the square-ish page does not cover.
 *
 * Each family prints its own hit count, so a failure names a scenario instead of "the benchmark".
 *
 * Still **synthetic**: it says nothing about photographs, and the brief's real-capture figure stays
 * unmeasured until a device and a labelled photo set exist. No unit test here is offered as a
 * substitute for the manual checklist in `TESTING.md`.
 */
class DocumentDetectionBenchmarkTest {

    private class Positive(val frame: GrayImage, val truth: FloatArray)

    private class Family(val name: String, val render: (Random) -> Positive)

    @Test
    fun `synthetic benchmark reports recall, precision and false positives`() {
        val report = mutableListOf<String>()
        val familyLines = mutableListOf<String>()
        var hits = 0
        var positives = 0

        families().forEachIndexed { familyIndex, family ->
            // One seed per family, so a change in one family cannot shift the frames of another.
            val random = Random(SEED + familyIndex)
            var familyHits = 0

            repeat(SAMPLES_PER_FAMILY) { sample ->
                val positive = family.render(random)
                positives++
                // The detector reports the gate that refused a candidate, so a miss names its
                // cause instead of printing "no page" and leaving the reason to guesswork.
                val trace = mutableListOf<String>()
                val detection = DocumentDetector.detect(positive.frame) { trace += it }
                val error = detection?.let { found ->
                    cornerError(found.quad.points.map { it.x to it.y }, positive.truth)
                }
                val hit = error != null && error <= CORNER_TOLERANCE
                if (hit) {
                    hits++
                    familyHits++
                }
                report += "  %s #%d: %s".format(
                    family.name,
                    sample,
                    when {
                        detection == null -> "no page (${trace.distinct().joinToString("; ")})"
                        hit -> "hit, corner error %.3f".format(error!!)
                        else -> "MISS, corner error %.3f".format(error!!)
                    },
                )
            }
            familyLines += "  family %-22s %d/%d".format(
                family.name,
                familyHits,
                SAMPLES_PER_FAMILY,
            )
        }

        var falsePositives = 0
        val structuredFalseCaptures = mutableListOf<String>()
        val negatives = (0 until NEGATIVE_COUNT).map { index ->
            renderNegative(Random(SEED + 100), index)
        }
        negatives.forEachIndexed { index, frame ->
            val detection = DocumentDetector.detect(frame)
            if (detection == null) {
                report += "  negative $index: refused"
            } else {
                falsePositives++
                val line = "  negative $index%s: FALSE CAPTURE at confidence %.3f".format(
                    if (index == NOISE_NEGATIVE) " (noise, measured)" else "",
                    detection.confidence,
                )
                report += line
                if (index != NOISE_NEGATIVE) structuredFalseCaptures += line
            }
        }

        val recall = hits.toDouble() / positives
        val falsePositiveRate = falsePositives.toDouble() / negatives.size
        val precision = if (hits + falsePositives == 0) {
            0.0
        } else {
            hits.toDouble() / (hits + falsePositives)
        }

        // One literal, then format: `"a " + "b".format(...)` binds format to "b" alone.
        val summary = "Document detection (synthetic): recall=%.3f precision=%.3f " +
            "false-positive-rate=%.3f on %d positives and %d negatives"
        println(summary.format(recall, precision, falsePositiveRate, positives, negatives.size))
        familyLines.forEach { println(it) }
        report.forEach { println(it) }

        assertTrue(
            "recall was $recall over $positives synthetic pages\n" +
                familyLines.joinToString("\n") + "\n" + report.joinToString("\n"),
            recall >= 0.90,
        )
        assertTrue(
            "structured false captures:\n${structuredFalseCaptures.joinToString("\n")}",
            structuredFalseCaptures.isEmpty(),
        )
    }

    /** One entry per audit scenario that can be drawn honestly as a flat greyscale frame. */
    private fun families(): List<Family> = listOf(
        Family("page on a dark desk") { random ->
            renderPage(PAGE_ON_DESK, PAGE_LUMA, DESK_LUMA, random)
        },
        Family("tilted page") { random ->
            renderPage(TILTED_PAGE, PAGE_LUMA, DESK_LUMA, random)
        },
        Family("page at eight degrees") { random ->
            renderPage(rotatedCorners(120f, 160f, 85f, 105f, 8f), PAGE_LUMA, DESK_LUMA, random)
        },
        Family("low contrast page") { random ->
            renderPage(PAGE_ON_DESK, 205, 150, random)
        },
        Family("page in shadow") { random ->
            renderPage(
                PAGE_ON_DESK,
                PAGE_LUMA,
                SHADOW_DESK_LUMA,
                random,
                shade = { t -> 235f - 105f * t.coerceIn(0f, 1f) },
            )
        },
        Family("receipt") { random ->
            renderPage(RECEIPT, PAGE_LUMA, DESK_LUMA, random)
        },
        Family("card in landscape") { random ->
            renderPage(CARD_LANDSCAPE, PAGE_LUMA, DESK_LUMA, random)
        },
    )

    /**
     * Fills [corners] (pixel space, TL, TR, BR, BL) with the page value over the desk value and
     * adds sensor noise. [shade] receives the horizontal position within the page, 0 at its left
     * edge and 1 at its right, so a family can paint a shadow across it.
     */
    private fun renderPage(
        corners: FloatArray,
        pageLuma: Int,
        deskLuma: Int,
        random: Random,
        noise: Int = SENSOR_NOISE,
        shade: (Float) -> Float = { pageLuma.toFloat() },
    ): Positive {
        val width = FRAME_WIDTH
        val height = FRAME_HEIGHT
        val left = corners[0]
        val span = max(1f, corners[4] - corners[0])
        val data = ByteArray(width * height)

        for (y in 0 until height) {
            for (x in 0 until width) {
                val inside = pointInQuad(x + 0.5f, y + 0.5f, corners)
                val base = if (inside) {
                    shade(((x + 0.5f) - left) / span)
                } else {
                    deskLuma.toFloat()
                }
                val value = base.toInt() + random.nextInt(-noise, noise + 1)
                data[y * width + x] = value.coerceIn(0, 255).toByte()
            }
        }

        val truth = FloatArray(8) { index ->
            if (index % 2 == 0) corners[index] / width else corners[index] / height
        }
        return Positive(GrayImage(width, height, data), truth)
    }

    /** The four corners of a rectangle turned by [degrees] about its centre, as TL, TR, BR, BL. */
    private fun rotatedCorners(
        centreX: Float,
        centreY: Float,
        halfWidth: Float,
        halfHeight: Float,
        degrees: Float,
    ): FloatArray {
        val radians = degrees * (PI / 180.0)
        val cosine = cos(radians).toFloat()
        val sine = sin(radians).toFloat()
        val local = floatArrayOf(
            -halfWidth, -halfHeight,
            halfWidth, -halfHeight,
            halfWidth, halfHeight,
            -halfWidth, halfHeight,
        )
        val out = FloatArray(8)
        for (index in 0 until 4) {
            val x = local[index * 2]
            val y = local[index * 2 + 1]
            out[index * 2] = centreX + x * cosine - y * sine
            out[index * 2 + 1] = centreY + x * sine + y * cosine
        }
        return out
    }

    private fun renderNegative(random: Random, index: Int): GrayImage {
        val width = FRAME_WIDTH
        val height = FRAME_HEIGHT
        val data = ByteArray(width * height)
        when (index) {
            // The single boundary across the frame that DocumentDetectorTest already refuses.
            0 -> for (y in 0 until height) {
                for (x in 0 until width) {
                    data[y * width + x] = if (x < width / 2) 34.toByte() else 218.toByte()
                }
            }
            // A band: two long edges, no closed outline.
            1 -> for (y in 0 until height) {
                val band = y in height / 3 until (2 * height) / 3
                for (x in 0 until width) {
                    data[y * width + x] = if (band) 210.toByte() else 60.toByte()
                }
            }
            // A flat wall.
            2 -> for (position in data.indices) data[position] = 150.toByte()
            // A lit wall falling off into shadow: a gradient, not a page.
            3 -> for (y in 0 until height) {
                for (x in 0 until width) {
                    val value = 40 + (x * 200) / width
                    data[y * width + x] = (value + random.nextInt(-3, 4)).coerceIn(0, 255).toByte()
                }
            }
            // Dark furniture on a bright wall: a rectangle, but darker than its surroundings.
            4 -> for (y in 0 until height) {
                for (x in 0 until width) {
                    val inside = x in 40 until 200 && y in 60 until 260
                    data[y * width + x] = if (inside) 45.toByte() else 225.toByte()
                }
            }
            // Crossing scratches on a mid-grey frame.
            5 -> {
                for (position in data.indices) data[position] = 95.toByte()
                for (step in 0 until minOf(width, height)) {
                    data[step * width + step] = 235.toByte()
                    data[step * width + (width - 1 - step)] = 235.toByte()
                }
            }
            // Textured fabric: no straight sides anywhere. Measured, not asserted.
            6 -> for (position in data.indices) data[position] = random.nextInt(40, 220).toByte()
            // A page running off the frame: its corners are not all visible, so it must be refused.
            else -> for (y in 0 until height) {
                for (x in 0 until width) {
                    val inside = x in 10 until width - 10 && y in 10 until height - 10
                    data[y * width + x] = if (inside) 235.toByte() else 50.toByte()
                }
            }
        }
        return GrayImage(width, height, data)
    }

    /** Even-odd test; [x] and [y] are in the same space as [corners]. */
    private fun pointInQuad(x: Float, y: Float, corners: FloatArray): Boolean {
        var result = false
        var previous = 3
        for (current in 0 until 4) {
            val currentX = corners[current * 2]
            val currentY = corners[current * 2 + 1]
            val previousX = corners[previous * 2]
            val previousY = corners[previous * 2 + 1]
            if ((currentY > y) != (previousY > y) &&
                x < (previousX - currentX) * (y - currentY) / (previousY - currentY) + currentX
            ) {
                result = !result
            }
            previous = current
        }
        return result
    }

    /** Largest corner distance between a detection and the truth, in frame fractions. */
    private fun cornerError(detected: List<Pair<Float, Float>>, truth: FloatArray): Float {
        if (detected.size != 4) return Float.MAX_VALUE
        var worst = 0f
        for (index in 0 until 4) {
            val dx = detected[index].first - truth[index * 2]
            val dy = detected[index].second - truth[index * 2 + 1]
            worst = max(worst, sqrt(dx * dx + dy * dy))
        }
        return abs(worst)
    }

    private companion object {
        const val SEED = 20260504
        const val FRAME_WIDTH = 240
        const val FRAME_HEIGHT = 320
        const val SAMPLES_PER_FAMILY = 4
        const val NEGATIVE_COUNT = 8
        const val NOISE_NEGATIVE = 6
        const val CORNER_TOLERANCE = 0.06f

        /** Sensor noise, far below the detector's edge threshold. */
        const val SENSOR_NOISE = 4

        const val PAGE_LUMA = 230
        const val DESK_LUMA = 40
        const val SHADOW_DESK_LUMA = 45

        /** The page shape `DocumentDetectorTest.pageOnDesk` proves: 30..210 by 40..280. */
        val PAGE_ON_DESK = floatArrayOf(30f, 40f, 210f, 40f, 210f, 280f, 30f, 280f)

        /** The polygon from `DocumentDetectorTest`'s perspective case. */
        val TILTED_PAGE = floatArrayOf(50f, 70f, 190f, 55f, 200f, 250f, 40f, 265f)

        /** A 70 by 240 receipt: narrow enough that a square-ish page test cannot cover it. */
        val RECEIPT = floatArrayOf(85f, 50f, 155f, 50f, 155f, 290f, 85f, 290f)

        /** A card photographed in landscape. */
        val CARD_LANDSCAPE = floatArrayOf(20f, 100f, 220f, 100f, 220f, 220f, 20f, 220f)
    }
}
