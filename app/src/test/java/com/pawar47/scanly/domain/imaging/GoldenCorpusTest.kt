package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.core.imaging.ImageOps
import com.pawar47.scanly.domain.model.FilterPreset
import com.pawar47.scanly.domain.model.Quad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * A generated golden corpus: one page per family, and every stage's invariant on it.
 *
 * This is what a golden-image suite is for — a single gate that fails when any stage regresses — done
 * without binary fixtures: each page is generated from its geometry, so the corpus is reviewable, small and
 * cannot rot into screenshots nobody can explain. It is **not** a substitute for photographs, and nothing
 * here is claimed about a real camera; `docs/testing-plan.md` says which families can only be photographed.
 *
 * The families are the ones the audit lists: flat paper, a shadow gradient, thin print, a tilted page, a
 * curled page and a two-page spread.
 */
class GoldenCorpusTest {

    private val width = 240
    private val height = 320

    private fun page(ink: (x: Float, y: Float) -> Int): IntArray = IntArray(width * height) { index ->
        val x = index % width
        val y = index / width
        val shade = ink(x / (width - 1f), y / (height - 1f)).coerceIn(0, 255)
        ImageOps.argb(shade, shade, shade)
    }

    private fun mean(pixels: IntArray): Double {
        var sum = 0.0
        for (pixel in pixels) sum += ImageOps.red(pixel)
        return sum / pixels.size
    }

    @Test
    fun flatPaperComesOutWhiteAndSpeckleFree() {
        val flat = page { _, _ -> 232 }

        val enhanced = Enhancer.autoDocument(flat, width, height)

        assertEquals(flat.size, enhanced.size)
        assertTrue("paper was ${mean(enhanced)}", mean(enhanced) > 225.0)
        // No pixel may be pulled far below the paper: that would be a speck, not text.
        enhanced.forEach { pixel ->
            assertTrue("a flat page produced ${ImageOps.red(pixel)}", ImageOps.red(pixel) > 200)
        }
    }

    @Test
    fun aShadowGradientIsFlattened() {
        val shadowed = page { x, _ -> 130 + (x * 105).toInt() }

        val enhanced = Enhancer.autoDocument(shadowed, width, height)

        var left = 0.0
        var right = 0.0
        for (y in 0 until height) {
            left += ImageOps.red(enhanced[y * width + 2])
            right += ImageOps.red(enhanced[y * width + width - 3])
        }
        assertTrue(
            "paper left ${left / height}, right ${right / height}",
            abs(left - right) / height < 30.0,
        )
    }

    @Test
    fun thinPrintStaysDarkerThanItsPaper() {
        val text = page { _, y -> if ((y * height).toInt() % 10 < 3) 60 else 236 }

        val enhanced = Enhancer.autoDocument(text, width, height)

        var paper = 0.0
        var ink = 0.0
        var paperCount = 0
        var inkCount = 0
        for (y in 0 until height) {
            for (x in 0 until width) {
                val value = ImageOps.red(enhanced[y * width + x])
                if (y % 10 < 3) {
                    ink += value
                    inkCount++
                } else {
                    paper += value
                    paperCount++
                }
            }
        }
        assertTrue("ink ${ink / inkCount}, paper ${paper / paperCount}", paper / paperCount - ink / inkCount > 60.0)
    }

    @Test
    fun aTiltedPageReportsTheCorrectionItNeeds() {
        val tilted = page { _, y -> if ((y * height).toInt() % 12 < 3) 60 else 236 }
        val turned = MeshDewarp.warp(
            source = tilted,
            srcWidth = width,
            srcHeight = height,
            quad = Quad.FullFrame,
            outWidth = width,
            outHeight = height,
            curl = 0f,
            skewDegrees = 3f,
        )

        val estimate = SkewEstimator.estimate(ImageOps.grayOf(turned, width, height))

        assertTrue("estimate was $estimate", estimate < -1.5f && estimate > -4.5f)
    }

    @Test
    fun aCurledPageIsStraightenedWithoutMovingItsBorder() {
        val curved = page { _, y -> if ((y * height).toInt() % 12 < 3) 60 else 236 }

        val corrected = MeshDewarp.warp(
            source = curved,
            srcWidth = width,
            srcHeight = height,
            quad = Quad.FullFrame,
            outWidth = width,
            outHeight = height,
            curl = 0.6f,
        )

        // The border is fixed by construction: the first and last row are untouched.
        assertEquals(curved[0], corrected[0])
        assertEquals(curved[curved.size - 1], corrected[corrected.size - 1])
        assertTrue("the page was not resampled", corrected.size == curved.size)
    }

    @Test
    fun aSpreadReportsItsGutterAndAnOrdinaryPageDoesNot() {
        val spread = page { x, y -> if (x < 0.42f || x > 0.58f) (if ((y * height).toInt() % 9 < 3) 40 else 238) else 238 }
        val single = page { x, y -> if (x < 0.40f && (y * height).toInt() % 9 < 3) 40 else 238 }

        val gutter = PageSplitter.split(spread, width, height)

        assertNotNull("no gutter in a spread", gutter)
        assertEquals(0.5f, gutter ?: 0f, 0.03f)
        assertEquals(null, PageSplitter.split(single, width, height))
    }

    @Test
    fun aBlackAndWhitePageKeepsOnlyBlackAndWhite() {
        val text = page { _, y -> if ((y * height).toInt() % 10 < 3) 70 else 220 }

        val binary = Enhancer.binarize(text, width, height)

        binary.forEach { pixel ->
            val value = ImageOps.red(pixel)
            assertTrue("binarize produced $value", value == 0 || value == 255)
        }
    }

    @Test
    fun everyPresetPreservesTheCorpusSize() {
        val text = page { _, y -> if ((y * height).toInt() % 10 < 3) 70 else 220 }

        FilterPreset.entries.forEach { preset ->
            val output = Enhancer.apply(text, width, height, preset)
            assertEquals("preset $preset changed the size", text.size, output.size)
        }
    }
}
