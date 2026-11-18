package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.core.imaging.GrayImage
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
    fun `area fraction is measured with the shoelace formula`() {
        val full = com.pawar47.scanly.domain.model.Quad.FullFrame
        assertTrue(DocumentDetector.areaFraction(full) in 0.99f..1.01f)

        val half = com.pawar47.scanly.domain.model.Quad(
            topLeft = com.pawar47.scanly.domain.model.PointF2(0f, 0f),
            topRight = com.pawar47.scanly.domain.model.PointF2(0.5f, 0f),
            bottomRight = com.pawar47.scanly.domain.model.PointF2(0.5f, 1f),
            bottomLeft = com.pawar47.scanly.domain.model.PointF2(0f, 1f),
        )
        assertTrue(DocumentDetector.areaFraction(half) in 0.49f..0.51f)
    }
}
