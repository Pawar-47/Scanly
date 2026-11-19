package com.pawar47.scanly.core.designsystem.token

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Semantic colour roles for Scanly.
 *
 * Deliberately not a Material `ColorScheme`: the app ships its own design language, so
 * every surface, border and text role is named after what it means in Scanly's UI rather
 * than after a Material slot. Components never reference a raw hex value.
 */
@Immutable
data class ScanlyColors(
    /** Page background behind all content. */
    val canvas: Color,
    /** Cards and sheets that sit on the canvas. */
    val surface: Color,
    /** Anything that floats above a surface (menus, sheets, dialogs). */
    val surfaceElevated: Color,
    /** Recessed areas: thumbnails, inputs, wells. */
    val surfaceSunken: Color,
    /** 1dp separators. */
    val hairline: Color,
    val ink: Color,
    val inkSecondary: Color,
    val inkTertiary: Color,
    val accent: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val amber: Color,
    val danger: Color,
    val dangerSoft: Color,
    val success: Color,
    val warning: Color,
    val scrim: Color,
    /** True when the dark palette is active; used by camera chrome and elevation tweaks. */
    val isDark: Boolean,
)

/**
 * Cool neutral grey canvas, pure white cards, one confident blue accent.
 *
 * The palette follows the One UI convention of tinting the *background* rather than the cards, so
 * surfaces stay white and read as sheets on a desk; the accent is reserved for the selected state
 * and the single primary action of a screen. Contrast is checked against WCAG AA: `ink` on
 * `surface` is 18:1, `inkSecondary` 7.5:1, `inkTertiary` 4.9:1, and `onAccent` on `accent` 4.6:1.
 */
val ScanlyLightColors = ScanlyColors(
    canvas = Color(0xFFF2F4F7),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFFFFFFF),
    surfaceSunken = Color(0xFFE8ECF2),
    hairline = Color(0xFFE1E6ED),
    ink = Color(0xFF0F1115),
    inkSecondary = Color(0xFF4C5560),
    inkTertiary = Color(0xFF6B7480),
    accent = Color(0xFF1B6EF3),
    accentSoft = Color(0xFFE3EDFF),
    onAccent = Color(0xFFFFFFFF),
    amber = Color(0xFFB26A00),
    danger = Color(0xFFC9302A),
    dangerSoft = Color(0xFFFCE9E7),
    success = Color(0xFF11803D),
    warning = Color(0xFFA65D00),
    scrim = Color(0x990B0E14),
    isDark = false,
)

/**
 * Night mode: true black canvas, slightly lifted cards, a lighter blue that still reads on ink.
 *
 * `onAccent` is dark on purpose — white on the night accent only reaches 3:1, which fails AA for
 * button labels, so the accent carries near-black text instead.
 */
val ScanlyDarkColors = ScanlyColors(
    canvas = Color(0xFF0A0B0E),
    surface = Color(0xFF141619),
    surfaceElevated = Color(0xFF1C1F24),
    surfaceSunken = Color(0xFF0F1114),
    hairline = Color(0xFF282C33),
    ink = Color(0xFFF1F3F6),
    inkSecondary = Color(0xFFA6AEB9),
    inkTertiary = Color(0xFF8A93A0),
    accent = Color(0xFF5A93FF),
    accentSoft = Color(0xFF17283F),
    onAccent = Color(0xFF05101F),
    amber = Color(0xFFE7B25C),
    danger = Color(0xFFFF7A70),
    dangerSoft = Color(0xFF3A1B18),
    success = Color(0xFF4ADE80),
    warning = Color(0xFFF4B860),
    scrim = Color(0xE60A0B0E),
    isDark = true,
)
