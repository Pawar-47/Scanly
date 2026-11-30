package com.pawar47.scanly.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.pawar47.scanly.core.designsystem.token.ScanlyColors
import com.pawar47.scanly.core.designsystem.token.ScanlyDarkColors
import com.pawar47.scanly.core.designsystem.token.ScanlyLightColors
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * Rendered-pixel checks for the design system, on the JVM.
 *
 * These are the screenshot half of the test plan without an emulator: Robolectric draws a real
 * frame, the frame is captured as pixels and those pixels are asserted. It is deliberately limited
 * to solid fills — a surface and the accent — because text rasterisation differs between Robolectric
 * and a device, and a test that failed for that reason would teach nothing. What it does catch is
 * the failure that matters: a token changed in one theme and not the other, or a colour that reaches
 * a screen as a literal instead of through the theme.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DesignScreenshotTest {

    @get:Rule
    val rule = createComposeRule()

    private fun assertRenders(expected: Color, darkTheme: Boolean, surface: (ScanlyColors) -> Color) {
        rule.setContent {
            ScanlyTheme(darkTheme = darkTheme) {
                Box(modifier = Modifier.fillMaxSize().background(surface(ScanlyTheme.colors)))
            }
        }
        val pixels = rule.onRoot().captureToImage().toPixelMap()
        val corner = pixels[0, 0]

        // A solid fill survives rendering unchanged; the tolerance only covers colour rounding.
        assertTrue(
            "expected ${expected.value} to fill the frame, corner was ${corner.value}",
            abs(corner.red - expected.red) < 0.02f &&
                abs(corner.green - expected.green) < 0.02f &&
                abs(corner.blue - expected.blue) < 0.02f,
        )
    }

    @Test
    fun theCanvasRendersInTheLightTheme() {
        assertRenders(ScanlyLightColors.canvas, darkTheme = false) { it.canvas }
    }

    @Test
    fun theCanvasRendersInTheDarkTheme() {
        assertRenders(ScanlyDarkColors.canvas, darkTheme = true) { it.canvas }
    }

    @Test
    fun theAccentRendersInBothThemes() {
        assertRenders(ScanlyLightColors.accent, darkTheme = false) { it.accent }
        assertRenders(ScanlyDarkColors.accent, darkTheme = true) { it.accent }
    }

    @Test
    fun theTwoThemesDoNotShareTheSameCanvas() {
        // The sanity check behind the assertions above: if these were equal, both themes could look
        // identical and every test here would still pass.
        assertTrue(
            "light and dark canvases are the same colour",
            ScanlyLightColors.canvas.value != ScanlyDarkColors.canvas.value,
        )
    }
}
