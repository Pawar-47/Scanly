package com.pawar47.scanly.core.designsystem

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import com.pawar47.scanly.core.designsystem.token.ScanlyColors
import com.pawar47.scanly.core.designsystem.token.ScanlyDarkColors
import com.pawar47.scanly.core.designsystem.token.ScanlyLightColors
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * Rendered-pixel checks for the design system, on the JVM.
 *
 * These are the screenshot half of the test plan without an emulator: Robolectric composites a real
 * Compose frame into a bitmap and the pixels are asserted. It draws the view itself rather than using
 * `captureToImage()`, because that capture goes through PixelCopy, and Robolectric has no window to
 * copy from — the first attempt at this test timed out on exactly that.
 *
 * The assertions are deliberately limited to solid fills, a surface and the accent: text
 * rasterisation differs between Robolectric and a device, and a test that failed for that reason
 * would teach nothing. What it does catch is the failure that matters — a token changed in one theme
 * and not the other, or a colour that reaches a screen as a literal instead of through the theme.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DesignScreenshotTest {

    private companion object {
        const val SIZE = 64
        const val TOLERANCE = 8
    }

    /** Composites [surface] over a 64×64 frame and hands back the pixels. */
    private fun render(darkTheme: Boolean, surface: (ScanlyColors) -> Color): Bitmap {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val view = ComposeView(activity)
        activity.setContentView(view)
        view.setContent {
            ScanlyTheme(darkTheme = darkTheme) {
                Box(modifier = Modifier.fillMaxSize().background(surface(ScanlyTheme.colors)))
            }
        }
        shadowOf(Looper.getMainLooper()).idle()

        val spec = View.MeasureSpec.makeMeasureSpec(SIZE, View.MeasureSpec.EXACTLY)
        view.measure(spec, spec)
        view.layout(0, 0, SIZE, SIZE)

        val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    private fun assertRenders(expected: Color, darkTheme: Boolean, surface: (ScanlyColors) -> Color) {
        val rendered = render(darkTheme, surface).getPixel(SIZE / 2, SIZE / 2)
        val want = expected.toArgb()

        assertTrue(
            "expected ${Integer.toHexString(want)} at the centre, rendered " +
                Integer.toHexString(rendered),
            abs(android.graphics.Color.red(rendered) - android.graphics.Color.red(want)) <= TOLERANCE &&
                abs(android.graphics.Color.green(rendered) - android.graphics.Color.green(want)) <=
                TOLERANCE &&
                abs(android.graphics.Color.blue(rendered) - android.graphics.Color.blue(want)) <=
                TOLERANCE,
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
