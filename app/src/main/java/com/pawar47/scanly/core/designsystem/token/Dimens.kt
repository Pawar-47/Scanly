package com.pawar47.scanly.core.designsystem.token

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Spacing ramp. Everything in the app snaps to these values. */
@Immutable
data class ScanlySpacing(
    val xxs: Dp = 2.dp,
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 20.dp,
    val xxl: Dp = 24.dp,
    val xxxl: Dp = 32.dp,
    val huge: Dp = 40.dp,
    /** Horizontal page gutter, 20dp — the One UI-thumb-friendly figure. */
    val page: Dp = 20.dp,
    /** Gap between major page sections. */
    val section: Dp = 28.dp,
) {
    /** Comfortable minimum touch target for every interactive element. */
    val minTouchTarget: Dp = 48.dp
}

/** Corner radii. 26dp cards read softer than Material's default 12dp. */
@Immutable
data class ScanlyRadii(
    val xs: Dp = 8.dp,
    val sm: Dp = 12.dp,
    val md: Dp = 18.dp,
    val lg: Dp = 26.dp,
    val xl: Dp = 32.dp,
    val pill: Dp = 999.dp,
)

/** Motion durations in milliseconds and the shared easing curves. */
@Immutable
data class ScanlyMotion(
    val instant: Int = 90,
    val quick: Int = 120,
    val base: Int = 180,
    val modal: Int = 260,
    val page: Int = 280,
    /** Standard deceleration curve: fast out, gentle settle. */
    val standard: Easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f),
    /** Enters with a little more intent than the standard curve. */
    val emphasized: Easing = CubicBezierEasing(0.32f, 0.94f, 0.24f, 1f),
    /** Symmetric curve for reversible changes. */
    val balanced: Easing = CubicBezierEasing(0.42f, 0f, 0.58f, 1f),
    val linear: Easing = LinearEasing,
) {
    /**
     * The same motion with every duration at zero, for a device whose owner has switched animations
     * off (Developer options, an accessibility setting, or a battery saver). Compose does not apply
     * the system animation scale to an explicit `tween` duration, so the theme is where this app
     * decides to stop animating rather than the caller of every animation.
     */
    fun reduced(): ScanlyMotion = copy(
        instant = 0,
        quick = 0,
        base = 0,
        modal = 0,
        page = 0,
        standard = LinearEasing,
        emphasized = LinearEasing,
        balanced = LinearEasing,
    )
}

/** Elevation scale — restrained shadows, never more than four values. */
@Immutable
data class ScanlyElevation(
    val flat: Dp = 0.dp,
    val raised: Dp = 2.dp,
    val floating: Dp = 8.dp,
    val modal: Dp = 20.dp,
)

/** Icon sizes, matching the 22–26dp brief. */
@Immutable
data class ScanlyIconSizes(
    val small: Dp = 18.dp,
    val medium: Dp = 22.dp,
    val large: Dp = 26.dp,
    val hero: Dp = 32.dp,
)
