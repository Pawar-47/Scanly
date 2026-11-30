package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.core.imaging.GrayImage
import com.pawar47.scanly.core.imaging.ImageOps
import com.pawar47.scanly.domain.model.PointF2
import com.pawar47.scanly.domain.model.Quad
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Finds a document page in a camera frame.
 *
 * The previous version took the four extreme points of *every* edge pixel in the frame. That
 * makes any scene with edges look like a page — a wall, a door, a floor, a curtain — because the
 * extreme points of an unconstrained edge cloud always land near the frame corners, producing a
 * "detection" that is really just the frame. Auto capture then fired on anything.
 *
 * This version works on **connected edge components** instead:
 *
 *  1. blur, Sobel, threshold → binary edge map;
 *  2. dilate to bridge small gaps, then label 4-connected components;
 *  3. take the four extreme points of *one component*, which for a page is exactly its corners
 *     because the page's outline is a single closed loop;
 *  4. reject anything that is not a page-shaped closed quad, and score what survives.
 *
 * The rejection rules are the point of it. A candidate is refused unless it is inset from the
 * frame on every side, convex, near-rectangular in *pixel* space (not in normalised space, which
 * would distort angles by the frame's aspect), has four sides that each sit on real edges, and is
 * not darker than the surface around it. Ordinary objects fail at least one of those.
 *
 * It is a classical geometric detector, not a trained classifier: a large, bright, crisp
 * rectangle filling much of the frame *is* indistinguishable from a sheet of paper without a
 * model. That is why [AUTO_CAPTURE_CONFIDENCE] is deliberately much stricter than
 * [DISPLAY_CONFIDENCE], and why manual capture is always available.
 */
object DocumentDetector {

    data class Detection(
        val quad: Quad,
        /** 0..1. Shape, edge support, area and brightness, combined. */
        val confidence: Float,
    )

    /** Confidence needed before the outline is drawn on the preview. */
    const val DISPLAY_CONFIDENCE = 0.45f

    /**
     * Confidence needed before the shutter fires on its own.
     *
     * It was 0.75, which the combined score does not reach on a real frame: the score is
     * 0.30·area + 0.45·weakest-side + 0.15·angle + 0.10·brightness, measured on pixels, and a page
     * on a desk that a person would call perfectly aligned lands around 0.65. A gate nothing can pass
     * is not a gate but a shutter that never fires — the outline appeared and the photo was never
     * taken, which is exactly what a device reported. What keeps a wall from being captured is the
     * geometry above (one closed, page-shaped, edge-supported, brighter-than-its-surroundings outline),
     * not this number.
     */
    const val AUTO_CAPTURE_CONFIDENCE = 0.60f

    /**
     * Confidence at which a classical answer outranks a disagreeing model.
     *
     * Kept where the auto-capture gate used to be. That is a rule about *which engine to believe*,
     * not about when to fire the shutter, and moving one should never move the other.
     */
    const val ARBITRATION_CONFIDENCE = 0.75f

    /**
     * The still-image crop accepts the same minimum confidence as the visible preview outline.
     * A higher crop threshold made a clearly visible, geometrically accepted page outline disappear
     * from the saved result, leaving an uncropped full-frame page after the shutter.
     */
    const val CROP_CONFIDENCE = DISPLAY_CONFIDENCE

    private const val DILATE_RADIUS = 2
    private const val CORNER_MARGIN = 0.015f
    private const val MAX_EXTENT = 0.90f
    private const val MIN_SUPPORT = 0.60f
    private const val MIN_ANGLE = 55f
    private const val MAX_ANGLE = 125f
    private const val MIN_OPPOSITE_RATIO = 0.55f
    private const val MIN_PIXEL_ASPECT = 0.25f
    private const val MAX_PIXEL_ASPECT = 4f

    fun detect(
        gray: GrayImage,
        minAreaFraction: Float = 0.10f,
        maxAreaFraction: Float = 0.82f,
        /**
         * Optional diagnostic sink. Every candidate that is refused is reported with the gate that
         * refused it, and the reason a run produced nothing at all is reported when it does.
         *
         * A geometric detector answering "no page" is worth nothing to whoever has to decide
         * whether the frame was wrong or the gate was: this is how `DocumentDetectionBenchmarkTest`
         * names the gate instead of printing "no page" and leaving the cause to guesswork.
         */
        trace: ((String) -> Unit)? = null,
    ): Detection? {
        val width = gray.width
        val height = gray.height
        if (width < 24 || height < 24) {
            trace?.invoke("frame too small: ${width}x$height")
            return null
        }

        val blurred = ImageOps.boxBlur(gray, 1)
        val edges = ImageOps.sobelMagnitude(blurred)
        val mean = ImageOps.mean(edges.data)
        val deviation = ImageOps.standardDeviation(edges.data, mean)
        val threshold = (mean + deviation * 0.55f).coerceAtLeast(24f)

        val binary = BooleanArray(width * height)
        for (index in binary.indices) {
            binary[index] = (edges.data[index].toInt() and 0xFF) >= threshold
        }
        val mask = dilate(binary, width, height, DILATE_RADIUS)
        val supportThreshold = threshold * 0.6f

        val visited = BooleanArray(width * height)
        val queue = IntArray(width * height)
        val minPixels = max(24, (width * height) / 3000)

        var best: Detection? = null
        var bestScore = 0f

        for (start in 0 until width * height) {
            if (!mask[start] || visited[start]) continue

            var head = 0
            var tail = 0
            queue[tail++] = start
            visited[start] = true

            var size = 0
            var minSum = Int.MAX_VALUE
            var maxSum = Int.MIN_VALUE
            var minDiff = Int.MAX_VALUE
            var maxDiff = Int.MIN_VALUE
            var topLeftIndex = -1
            var bottomRightIndex = -1
            var bottomLeftIndex = -1
            var topRightIndex = -1

            while (head < tail) {
                val index = queue[head++]
                size++
                val x = index % width
                val y = index / width
                val sum = x + y
                val diff = x - y
                if (sum < minSum) {
                    minSum = sum
                    topLeftIndex = index
                }
                if (sum > maxSum) {
                    maxSum = sum
                    bottomRightIndex = index
                }
                if (diff < minDiff) {
                    minDiff = diff
                    bottomLeftIndex = index
                }
                if (diff > maxDiff) {
                    maxDiff = diff
                    topRightIndex = index
                }
                if (x > 0 && mask[index - 1] && !visited[index - 1]) {
                    visited[index - 1] = true
                    queue[tail++] = index - 1
                }
                if (x < width - 1 && mask[index + 1] && !visited[index + 1]) {
                    visited[index + 1] = true
                    queue[tail++] = index + 1
                }
                if (y > 0 && mask[index - width] && !visited[index - width]) {
                    visited[index - width] = true
                    queue[tail++] = index - width
                }
                if (y < height - 1 && mask[index + width] && !visited[index + width]) {
                    visited[index + width] = true
                    queue[tail++] = index + width
                }
            }

            if (size < minPixels) continue
            if (topLeftIndex < 0 || topRightIndex < 0 ||
                bottomRightIndex < 0 || bottomLeftIndex < 0
            ) {
                continue
            }

            val quad = ordered(
                Quad(
                    topLeft = pointOf(topLeftIndex, width, height),
                    topRight = pointOf(topRightIndex, width, height),
                    bottomRight = pointOf(bottomRightIndex, width, height),
                    bottomLeft = pointOf(bottomLeftIndex, width, height),
                ),
            )

            val score = score(
                edges = edges,
                gray = blurred,
                quad = quad,
                width = width,
                height = height,
                supportThreshold = supportThreshold,
                minArea = minAreaFraction,
                maxArea = maxAreaFraction,
                trace = trace,
            )
            if (score > bestScore) {
                bestScore = score
                best = Detection(quad, score)
            }
        }

        val chosen = best
        if (chosen == null) {
            trace?.invoke("no component formed a candidate")
        } else if (bestScore < DISPLAY_CONFIDENCE) {
            trace?.invoke(
                "best candidate scored %.3f, below the %.2f display gate"
                    .format(bestScore, DISPLAY_CONFIDENCE),
            )
        }
        return chosen?.takeIf { bestScore >= DISPLAY_CONFIDENCE }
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

    /** 0 when the candidate is not page-shaped at all, otherwise its combined score. */
    private fun score(
        edges: GrayImage,
        gray: GrayImage,
        quad: Quad,
        width: Int,
        height: Int,
        supportThreshold: Float,
        minArea: Float,
        maxArea: Float,
        trace: ((String) -> Unit)? = null,
    ): Float {
        val area = areaFraction(quad)
        if (area < minArea || area > maxArea) {
            return reject(trace, "area %.3f outside %.2f..%.2f".format(area, minArea, maxArea))
        }
        if (!insideFrame(quad)) {
            return reject(trace, "outline too close to the frame edge or too large")
        }
        if (!isPlausible(quad)) return reject(trace, "not a plausible quad")
        val corners = pixelCorners(quad, width, height)
        if (!isConvex(corners)) return reject(trace, "not convex")

        val angles = cornerAngles(corners)
        for (angle in angles) {
            if (angle < MIN_ANGLE || angle > MAX_ANGLE) {
                return reject(trace, "corner angle %.0f° outside %d°..%d°".format(
                    angle,
                    MIN_ANGLE.toInt(),
                    MAX_ANGLE.toInt(),
                ))
            }
        }

        val sides = sideLengths(corners)
        val opposite = oppositeRatio(sides)
        if (opposite < MIN_OPPOSITE_RATIO) {
            return reject(trace, "opposite sides differ: ratio %.2f".format(opposite))
        }

        val aspect = pixelAspect(sides)
        if (aspect < MIN_PIXEL_ASPECT || aspect > MAX_PIXEL_ASPECT) {
            return reject(trace, "aspect %.2f outside %.2f..%.2f".format(
                aspect,
                MIN_PIXEL_ASPECT,
                MAX_PIXEL_ASPECT,
            ))
        }

        val support = sideSupport(edges, quad, supportThreshold)
        val weakestSide = smallest(support)
        if (weakestSide < MIN_SUPPORT) {
            return reject(trace, "weakest side supported %.2f".format(weakestSide))
        }

        val interior = interiorLuma(gray, quad)
        val exterior = exteriorLuma(gray, quad)
        if (!exterior.isNaN() && interior < exterior - 25f) {
            return reject(trace, "darker than its surroundings: %.0f vs %.0f".format(
                interior,
                exterior,
            ))
        }

        val areaScore = ((area - minArea) / 0.35f).coerceIn(0f, 1f)
        val angleScore = 1f - (maxDeviation(angles) / 45f).coerceIn(0f, 1f)
        val brightnessScore = if (exterior.isNaN()) {
            0.5f
        } else {
            ((interior - exterior) / 50f).coerceIn(0f, 1f)
        }

        return 0.30f * areaScore + 0.45f * weakestSide + 0.15f * angleScore +
            0.10f * brightnessScore
    }

    /** Reports the gate that refused a candidate and scores it zero. */
    private fun reject(trace: ((String) -> Unit)?, reason: String): Float {
        trace?.invoke("rejected: $reason")
        return 0f
    }

    /** Every corner must sit inside the frame, and the page must not span almost all of it. */
    private fun insideFrame(quad: Quad): Boolean {
        var minX = 1f
        var maxX = 0f
        var minY = 1f
        var maxY = 0f
        for (point in quad.points) {
            if (point.x < CORNER_MARGIN || point.x > 1f - CORNER_MARGIN) return false
            if (point.y < CORNER_MARGIN || point.y > 1f - CORNER_MARGIN) return false
            if (point.x < minX) minX = point.x
            if (point.x > maxX) maxX = point.x
            if (point.y < minY) minY = point.y
            if (point.y > maxY) maxY = point.y
        }
        return (maxX - minX) <= MAX_EXTENT && (maxY - minY) <= MAX_EXTENT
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
        if (quad.topLeft.x >= quad.topRight.x) return false
        if (quad.bottomLeft.x >= quad.bottomRight.x) return false
        if (quad.topLeft.y >= quad.bottomLeft.y) return false
        if (quad.topRight.y >= quad.bottomRight.y) return false
        val widthSpan = distance(quad.topLeft, quad.topRight) + distance(quad.bottomLeft, quad.bottomRight)
        val heightSpan = distance(quad.topLeft, quad.bottomLeft) + distance(quad.topRight, quad.bottomRight)
        return widthSpan > 0.15f && heightSpan > 0.15f
    }

    /** Corners in pixel space, as x0, y0, x1, y1, … — angles must not be measured in normalised space. */
    private fun pixelCorners(quad: Quad, width: Int, height: Int): FloatArray {
        val points = quad.points
        val out = FloatArray(8)
        for (index in 0 until 4) {
            out[index * 2] = points[index].x * width
            out[index * 2 + 1] = points[index].y * height
        }
        return out
    }

    private fun isConvex(corners: FloatArray): Boolean {
        var positive = false
        var negative = false
        for (index in 0 until 4) {
            val ax = corners[index * 2]
            val ay = corners[index * 2 + 1]
            val bx = corners[((index + 1) % 4) * 2]
            val by = corners[((index + 1) % 4) * 2 + 1]
            val cx = corners[((index + 2) % 4) * 2]
            val cy = corners[((index + 2) % 4) * 2 + 1]
            val cross = (bx - ax) * (cy - by) - (by - ay) * (cx - bx)
            if (cross > 1e-4f) positive = true
            if (cross < -1e-4f) negative = true
            if (positive && negative) return false
        }
        return positive || negative
    }

    private fun cornerAngles(corners: FloatArray): FloatArray {
        val out = FloatArray(4)
        for (index in 0 until 4) {
            val currentX = corners[index * 2]
            val currentY = corners[index * 2 + 1]
            val previousX = corners[((index + 3) % 4) * 2]
            val previousY = corners[((index + 3) % 4) * 2 + 1]
            val nextX = corners[((index + 1) % 4) * 2]
            val nextY = corners[((index + 1) % 4) * 2 + 1]
            val ax = previousX - currentX
            val ay = previousY - currentY
            val bx = nextX - currentX
            val by = nextY - currentY
            val lengthA = sqrt(ax * ax + ay * ay)
            val lengthB = sqrt(bx * bx + by * by)
            out[index] = if (lengthA < 1e-4f || lengthB < 1e-4f) {
                0f
            } else {
                val cosine = ((ax * bx + ay * by) / (lengthA * lengthB)).coerceIn(-1f, 1f)
                acos(cosine) * (180f / Math.PI.toFloat())
            }
        }
        return out
    }

    private fun sideLengths(corners: FloatArray): FloatArray {
        val out = FloatArray(4)
        for (index in 0 until 4) {
            val ax = corners[index * 2]
            val ay = corners[index * 2 + 1]
            val bx = corners[((index + 1) % 4) * 2]
            val by = corners[((index + 1) % 4) * 2 + 1]
            val dx = bx - ax
            val dy = by - ay
            out[index] = sqrt(dx * dx + dy * dy)
        }
        return out
    }

    /** Closest ratio between opposite sides; 1 is a perfect parallelogram. */
    private fun oppositeRatio(sides: FloatArray): Float {
        val horizontal = ratio(sides[0], sides[2])
        val vertical = ratio(sides[3], sides[1])
        return min(horizontal, vertical)
    }

    private fun ratio(first: Float, second: Float): Float {
        val larger = max(first, second)
        if (larger <= 0f) return 0f
        return min(first, second) / larger
    }

    private fun pixelAspect(sides: FloatArray): Float {
        val across = (sides[0] + sides[2]) / 2f
        val down = (sides[1] + sides[3]) / 2f
        return if (down <= 0f) 0f else across / down
    }

    /**
     * Fraction of sampled points on each side that land on a real edge.
     *
     * The search reach is [DILATE_RADIUS] + 2 rather than a round number chosen by feel: a quad's
     * corners are the extreme points of a mask that was **dilated** by [DILATE_RADIUS], so every
     * side sits up to that many pixels outside the edge it is supposed to trace, and sampling the
     * side line at integer pixels adds one more. A reach of 2 put the real edge exactly on the
     * boundary of the window, which is why a page whose sides landed there could be scored as
     * unsupported and refused outright while a slightly different geometry passed.
     */
    private fun sideSupport(edges: GrayImage, quad: Quad, threshold: Float): FloatArray {
        val samples = 20
        val reach = DILATE_RADIUS + 2
        val out = FloatArray(4)
        val points = quad.points
        for (side in 0 until 4) {
            val from = points[side]
            val to = points[(side + 1) % 4]
            var hits = 0
            for (step in 0 until samples) {
                val t = step / (samples - 1f)
                val x = from.x + (to.x - from.x) * t
                val y = from.y + (to.y - from.y) * t
                val px = (x * (edges.width - 1)).toInt().coerceIn(0, edges.width - 1)
                val py = (y * (edges.height - 1)).toInt().coerceIn(0, edges.height - 1)
                var best = 0
                for (dy in -reach..reach) {
                    for (dx in -reach..reach) {
                        val value = edges.grayAtClamped(px + dx, py + dy)
                        if (value > best) best = value
                    }
                }
                if (best >= threshold) hits++
            }
            out[side] = hits / samples.toFloat()
        }
        return out
    }

    private fun smallest(values: FloatArray): Float {
        var result = values[0]
        for (value in values) {
            if (value < result) result = value
        }
        return result
    }

    private fun maxDeviation(angles: FloatArray): Float {
        var result = 0f
        for (angle in angles) {
            val clamped = if (angle.isNaN()) 90f else angle
            val deviation = abs(clamped - 90f)
            if (deviation > result) result = deviation
        }
        return result
    }

    private fun interiorLuma(gray: GrayImage, quad: Quad): Float {
        var centreX = 0f
        var centreY = 0f
        for (point in quad.points) {
            centreX += point.x
            centreY += point.y
        }
        centreX /= 4f
        centreY /= 4f

        var sum = lumaAt(gray, centreX, centreY)
        var count = 1
        for (point in quad.points) {
            sum += lumaAt(
                gray,
                centreX + (point.x - centreX) * 0.55f,
                centreY + (point.y - centreY) * 0.55f,
            )
            count++
        }
        return sum / count
    }

    /** Mean brightness just outside the quad, or NaN when the page fills the frame. */
    private fun exteriorLuma(gray: GrayImage, quad: Quad): Float {
        var centreX = 0f
        var centreY = 0f
        for (point in quad.points) {
            centreX += point.x
            centreY += point.y
        }
        centreX /= 4f
        centreY /= 4f

        var sum = 0f
        var count = 0
        for (index in 0 until 4) {
            val from = quad.points[index]
            val to = quad.points[(index + 1) % 4]
            val midX = (from.x + to.x) / 2f
            val midY = (from.y + to.y) / 2f
            var normalX = midX - centreX
            var normalY = midY - centreY
            val length = sqrt(normalX * normalX + normalY * normalY)
            if (length < 1e-4f) continue
            normalX /= length
            normalY /= length
            val x = midX + normalX * 0.06f
            val y = midY + normalY * 0.06f
            if (x < 0f || x > 1f || y < 0f || y > 1f) continue
            sum += lumaAt(gray, x, y)
            count++
        }
        return if (count < 2) Float.NaN else sum / count
    }

    private fun lumaAt(gray: GrayImage, x: Float, y: Float): Float = gray.grayAtClamped(
        (x * (gray.width - 1)).toInt(),
        (y * (gray.height - 1)).toInt(),
    ).toFloat()

    /** Greyscale square dilation, separable so it stays O(pixels). */
    private fun dilate(
        source: BooleanArray,
        width: Int,
        height: Int,
        radius: Int,
    ): BooleanArray {
        if (radius <= 0) return source

        val horizontal = BooleanArray(width * height)
        val horizontalReach = min(radius, width - 1)
        for (y in 0 until height) {
            val row = y * width
            var count = 0
            for (x in 0..horizontalReach) {
                if (source[row + x]) count++
            }
            for (x in 0 until width) {
                horizontal[row + x] = count > 0
                val add = x + radius + 1
                if (add < width && source[row + add]) count++
                val remove = x - radius
                if (remove >= 0 && source[row + remove]) count--
            }
        }

        val out = BooleanArray(width * height)
        val verticalReach = min(radius, height - 1)
        for (x in 0 until width) {
            var count = 0
            for (y in 0..verticalReach) {
                if (horizontal[y * width + x]) count++
            }
            for (y in 0 until height) {
                out[y * width + x] = count > 0
                val add = y + radius + 1
                if (add < height && horizontal[add * width + x]) count++
                val remove = y - radius
                if (remove >= 0 && horizontal[remove * width + x]) count--
            }
        }
        return out
    }

    private fun pointOf(index: Int, width: Int, height: Int): PointF2 = PointF2(
        (index % width) / (width - 1f),
        (index / width) / (height - 1f),
    )

    private fun distance(a: PointF2, b: PointF2): Float {
        val dx = a.x - b.x
        val dy = a.y - b.y
        return sqrt(dx * dx + dy * dy)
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
        val topRight: PointF2
        val bottomLeft: PointF2
        if (remaining[0].y <= remaining[1].y) {
            topRight = remaining[0]
            bottomLeft = remaining[1]
        } else {
            topRight = remaining[1]
            bottomLeft = remaining[0]
        }
        return Quad(
            topLeft = topLeft,
            topRight = topRight,
            bottomRight = bottomRight,
            bottomLeft = bottomLeft,
        )
    }
}
