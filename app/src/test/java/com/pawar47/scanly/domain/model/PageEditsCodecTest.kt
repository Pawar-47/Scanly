package com.pawar47.scanly.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageEditsCodecTest {

    @Test
    fun `round trips a full edit set`() {
        val edits = PageEdits(
            rotationDegrees = 90,
            crop = Quad(
                topLeft = PointF2(0.12f, 0.08f),
                topRight = PointF2(0.91f, 0.11f),
                bottomRight = PointF2(0.88f, 0.94f),
                bottomLeft = PointF2(0.09f, 0.9f),
            ),
            filter = FilterPreset.ShadowFree,
            adjustments = Adjustments(brightness = 0.2f, contrast = -0.1f, sharpness = 0.35f, exposure = 0.15f),
        )

        val decoded = PageEditsCodec.decode(PageEditsCodec.encode(edits))

        assertEquals(90, decoded.rotationDegrees)
        assertEquals(FilterPreset.ShadowFree, decoded.filter)
        assertEquals(edits.crop.topLeft.x, decoded.crop.topLeft.x, 0.002f)
        assertEquals(edits.crop.bottomRight.y, decoded.crop.bottomRight.y, 0.002f)
        assertEquals(0.2f, decoded.adjustments.brightness, 0.002f)
        assertEquals(-0.1f, decoded.adjustments.contrast, 0.002f)
        assertEquals(0.35f, decoded.adjustments.sharpness, 0.002f)
        assertEquals(0.15f, decoded.adjustments.exposure, 0.002f)
    }

    @Test
    fun `empty or malformed specs fall back to neutral edits`() {
        assertTrue(PageEditsCodec.decode(null).isNeutral)
        assertTrue(PageEditsCodec.decode("").isNeutral)
        assertTrue(PageEditsCodec.decode("garbage").isNeutral)
        assertTrue(PageEditsCodec.decode("rot=abc|filter=Nope|crop=1;2|adj=x").isNeutral)
    }

    @Test
    fun `unknown keys are ignored so older builds can read newer specs`() {
        val decoded = PageEditsCodec.decode("v=99|rot=180|futureThing=7|filter=Grayscale")
        assertEquals(180, decoded.rotationDegrees)
        assertEquals(FilterPreset.Grayscale, decoded.filter)
    }

    @Test
    fun `rotation is normalised into zero to three fifty nine`() {
        val edits = PageEdits(rotationDegrees = -90)
        assertEquals(270, edits.rotatedBy(0).rotationDegrees)
        assertEquals(0, edits.rotatedBy(90).rotationDegrees)
    }

    @Test
    fun `crop values outside the frame are clamped`() {
        val decoded = PageEditsCodec.decode("crop=-0.5,-0.2;1.4,0.0;1.2,1.9;0.0,1.1")
        decoded.crop.points.forEach { point ->
            assertTrue(point.x in 0f..1f)
            assertTrue(point.y in 0f..1f)
        }
    }

    @Test
    fun `neutral detection distinguishes untouched pages`() {
        assertTrue(PageEdits.None.isNeutral)
        assertFalse(PageEdits(filter = FilterPreset.Grayscale).isNeutral)
        assertFalse(PageEdits(rotationDegrees = 90).isNeutral)
        assertFalse(
            PageEdits(crop = Quad(topLeft = PointF2(0.1f, 0.1f))).isNeutral,
        )
    }

    @Test
    fun `curvature round trips and is not neutral`() {
        val edits = PageEdits(curl = 0.4f, filter = FilterPreset.Auto)

        val decoded = PageEditsCodec.decode(PageEditsCodec.encode(edits))

        assertEquals(0.4f, decoded.curl, 0.002f)
        assertFalse(PageEdits(curl = 0.4f).isNeutral)
        assertEquals(0f, decoded.copy(curl = 0f).curl, 0.0001f)
    }

    @Test
    fun `a spec written before curvature existed reads as a flat page`() {
        val decoded = PageEditsCodec.decode("v=1|rot=0|filter=Auto|crop=0,0;1,0;1,1;0,1")

        assertEquals(0f, decoded.curl, 0.0001f)
        assertEquals(0f, decoded.skew, 0.0001f)
        assertEquals(FilterPreset.Auto, decoded.filter)
    }

    @Test
    fun `straightening round trips and is not neutral`() {
        val edits = PageEdits(skew = -2.5f, filter = FilterPreset.Auto)

        val decoded = PageEditsCodec.decode(PageEditsCodec.encode(edits))

        assertEquals(-2.5f, decoded.skew, 0.002f)
        assertFalse(PageEdits(skew = 2.5f).isNeutral)
    }

    @Test
    fun `a stored angle beyond the limit is clamped`() {
        val decoded = PageEditsCodec.decode("skew=400")

        assertEquals(PageEdits.MAX_SKEW, decoded.skew, 0.0001f)
    }
}
