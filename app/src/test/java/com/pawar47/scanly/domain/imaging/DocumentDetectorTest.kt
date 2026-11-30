package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.core.imaging.GrayImage
import com.pawar47.scanly.domain.model.PointF2
import com.pawar47.scanly.domain.model.Quad
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentDetectorTest {

    private fun pageOnDesk(
        width: Int = 240,
        height: Int = 320,
        left: Int = 30,
        top: Int = 40,
        right: Int = 210,
        bottom: Int = 280,
        background: Int = 40,
        page: Int = 230,
    ): GrayImage {
        val data = ByteArray(width * height) { background.toByte() }
        for (y in top until bottom) {
            for (x in left until right) {
                data[y * width + x] = page.toByte()
            }
        }
        return GrayImage(width, height, data)
    }

    /** Fills a convex polygon, so a tilted page can be drawn as something other than a rectangle. */
    private fun filledPolygon(
        width: Int,
        height: Int,
        polygon: List<Pair<Int, Int>>,
        background: Int = 40,
        page: Int = 235,
    ): GrayImage {
        val data = ByteArray(width * height) { background.toByte() }
        for (y in 0 until height) {
            for (x in 0 until width) {
                if (inside(x + 0.5f, y + 0.5f, polygon)) data[y * width + x] = page.toByte()
            }
        }
        return GrayImage(width, height, data)
    }

    private fun inside(x: Float, y: Float, polygon: List<Pair<Int, Int>>): Boolean {
        var result = false
        var previous = polygon.lastIndex
        for (current in polygon.indices) {
            val currentX = polygon[current].first.toFloat()
            val currentY = polygon[current].second.toFloat()
            val previousX = polygon[previous].first.toFloat()
            val previousY = polygon[previous].second.toFloat()
            if ((currentY > y) != (previousY > y) &&
                x < (previousX - currentX) * (y - currentY) / (previousY - currentY) + currentX
            ) {
                result = !result
            }
            previous = current
        }
        return result
    }

    /** Draws thin bright strokes on a mid-grey frame: scratches, not documents. */
    private fun withStrokes(
        width: Int,
        height: Int,
        segments: List<Pair<Pair<Int, Int>, Pair<Int, Int>>>,
    ): GrayImage {
        val data = ByteArray(width * height) { 90.toByte() }
        segments.forEach { (from, to) ->
            val steps = maxOf(
                kotlin.math.abs(to.first - from.first),
                kotlin.math.abs(to.second - from.second),
            )
            if (steps == 0) return@forEach
            for (step in 0..steps) {
                val x = from.first + (to.first - from.first) * step / steps
                val y = from.second + (to.second - from.second) * step / steps
                if (x in 0 until width && y in 0 until height) {
                    data[y * width + x] = 235.toByte()
                }
            }
        }
        return GrayImage(width, height, data)
    }

    @Test
    fun `detects a page photographed against a dark background`() {
        val detection = DocumentDetector.detect(pageOnDesk())

        assertNotNull(detection)
        val result = requireNotNull(detection)
        val area = DocumentDetector.areaFraction(result.quad)
        assertTrue("expected a page-sized quad, area was $area", area in 0.35f..0.95f)
        assertTrue("expected usable confidence, was ${result.confidence}", result.confidence > 0.3f)
    }

    @Test
    fun `detected corners land near the page corners`() {
        val detection = requireNotNull(DocumentDetector.detect(pageOnDesk()))

        assertTrue("topLeft.x=${detection.quad.topLeft.x}", detection.quad.topLeft.x in 0.05f..0.25f)
        assertTrue("topLeft.y=${detection.quad.topLeft.y}", detection.quad.topLeft.y in 0.05f..0.25f)
        assertTrue("bottomRight.x=${detection.quad.bottomRight.x}", detection.quad.bottomRight.x in 0.75f..0.95f)
        assertTrue("bottomRight.y=${detection.quad.bottomRight.y}", detection.quad.bottomRight.y in 0.75f..0.95f)
    }

    @Test
    fun `a blank frame produces no detection instead of a guess`() {
        val blank = GrayImage(200, 200, ByteArray(200 * 200) { 128.toByte() })
        assertNull(DocumentDetector.detect(blank))
    }

    @Test
    fun `frames too small to analyse are rejected`() {
        val tiny = GrayImage(10, 10, ByteArray(100) { 200.toByte() })
        assertNull(DocumentDetector.detect(tiny))
    }

    @Test
    fun `a single boundary across the frame is not a page`() {
        // Half dark, half light: one long edge, no closed outline. The old detector called this
        // a document and auto-captured the room.
        val width = 200
        val height = 260
        val data = ByteArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                data[y * width + x] = if (x < width / 2) 30.toByte() else 220.toByte()
            }
        }
        assertNull(DocumentDetector.detect(GrayImage(width, height, data)))
    }

    @Test
    fun `short scratches are not a page`() {
        val scratches = withStrokes(
            width = 240,
            height = 320,
            segments = listOf(
                (60 to 60) to (90 to 75),
                (100 to 120) to (130 to 110),
                (70 to 180) to (100 to 170),
            ),
        )
        assertNull(DocumentDetector.detect(scratches))
    }

    @Test
    fun `a page running off the frame is not auto cropped`() {
        // Its corners are outside what the camera can see, so cropping it would cut the page.
        assertNull(
            DocumentDetector.detect(
                pageOnDesk(left = 0, top = 40, right = 200, bottom = 280),
            ),
        )
    }

    @Test
    fun `a tilted page is still found`() {
        val tilted = filledPolygon(
            width = 240,
            height = 320,
            polygon = listOf(50 to 70, 190 to 55, 200 to 250, 40 to 265),
        )

        val detection = DocumentDetector.detect(tilted)

        assertNotNull("a four-cornered page should survive perspective", detection)
        val result = requireNotNull(detection)
        val area = DocumentDetector.areaFraction(result.quad)
        assertTrue("area was $area", area in 0.20f..0.60f)
        assertTrue("confidence was ${result.confidence}", result.confidence > DocumentDetector.DISPLAY_CONFIDENCE)
    }

    @Test
    fun `auto capture is stricter than overlay and crop uses visible detection`() {
        assertTrue(
            DocumentDetector.AUTO_CAPTURE_CONFIDENCE > DocumentDetector.DISPLAY_CONFIDENCE,
        )
        assertTrue(
            DocumentDetector.CROP_CONFIDENCE == DocumentDetector.DISPLAY_CONFIDENCE,
        )
    }

    @Test
    fun `area fraction is measured with the shoelace formula`() {
        val full = Quad.FullFrame
        assertTrue(DocumentDetector.areaFraction(full) in 0.99f..1.01f)

        val half = Quad(
            topLeft = PointF2(0f, 0f),
            topRight = PointF2(0.5f, 0f),
            bottomRight = PointF2(0.5f, 1f),
            bottomLeft = PointF2(0f, 1f),
        )
        assertTrue(DocumentDetector.areaFraction(half) in 0.49f..0.51f)
    }
}
