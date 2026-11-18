package com.pawar47.scanly.core.designsystem

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.pawar47.scanly.core.designsystem.token.ScanlyColors
import com.pawar47.scanly.core.designsystem.token.ScanlyDarkColors
import com.pawar47.scanly.core.designsystem.token.ScanlyDefaultTypography
import com.pawar47.scanly.core.designsystem.token.ScanlyElevation
import com.pawar47.scanly.core.designsystem.token.ScanlyIconSizes
import com.pawar47.scanly.core.designsystem.token.ScanlyLightColors
import com.pawar47.scanly.core.designsystem.token.ScanlyMotion
import com.pawar47.scanly.core.designsystem.token.ScanlyRadii
import com.pawar47.scanly.core.designsystem.token.ScanlySpacing
import com.pawar47.scanly.core.designsystem.token.ScanlyTypography

val LocalScanlyColors = staticCompositionLocalOf<ScanlyColors> { ScanlyLightColors }
val LocalScanlyTypography = staticCompositionLocalOf { ScanlyDefaultTypography }
val LocalScanlySpacing = staticCompositionLocalOf { ScanlySpacing() }
val LocalScanlyRadii = staticCompositionLocalOf { ScanlyRadii() }
val LocalScanlyMotion = staticCompositionLocalOf { ScanlyMotion() }
val LocalScanlyElevation = staticCompositionLocalOf { ScanlyElevation() }
val LocalScanlyIconSizes = staticCompositionLocalOf { ScanlyIconSizes() }

/**
 * Single access point for design tokens.
 *
 * Usage: `ScanlyTheme.colors.accent`, `ScanlyTheme.spacing.lg`, `ScanlyTheme.typography.title`.
 * No component in the app reaches for a literal colour, radius or duration.
 */
object ScanlyTheme {
    val colors: ScanlyColors
        @Composable @ReadOnlyComposable get() = LocalScanlyColors.current

    val typography: ScanlyTypography
        @Composable @ReadOnlyComposable get() = LocalScanlyTypography.current

    val spacing: ScanlySpacing
        @Composable @ReadOnlyComposable get() = LocalScanlySpacing.current

    val radii: ScanlyRadii
        @Composable @ReadOnlyComposable get() = LocalScanlyRadii.current

    val motion: ScanlyMotion
        @Composable @ReadOnlyComposable get() = LocalScanlyMotion.current

    val elevation: ScanlyElevation
        @Composable @ReadOnlyComposable get() = LocalScanlyElevation.current

    val iconSizes: ScanlyIconSizes
        @Composable @ReadOnlyComposable get() = LocalScanlyIconSizes.current
}

/**
 * Root theme. Not Material: components consume Scanly tokens directly, which is what keeps
 * the visual language original instead of a re-coloured Material 3 shell.
 */
@Composable
fun ScanlyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) ScanlyDarkColors else ScanlyLightColors
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context.findActivity() ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(activity.window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(
        LocalScanlyColors provides colors,
        LocalScanlyTypography provides ScanlyDefaultTypography,
        LocalScanlySpacing provides ScanlySpacing(),
        LocalScanlyRadii provides ScanlyRadii(),
        LocalScanlyMotion provides ScanlyMotion(),
        LocalScanlyElevation provides ScanlyElevation(),
        LocalScanlyIconSizes provides ScanlyIconSizes(),
        content = content,
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
