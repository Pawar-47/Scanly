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

/** Warm paper stock, deep ink, a single teal accent. No gradients. */
val ScanlyLightColors = ScanlyColors(
    canvas = Color(0xFFF5F3EE),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFFFFFFF),
    surfaceSunken = Color(0xFFEDEAE3),
    hairline = Color(0xFFE2DED5),
    ink = Color(0xFF14161A),
    inkSecondary = Color(0xFF5F646C),
    inkTertiary = Color(0xFF8B9098),
    accent = Color(0xFF0E7A63),
    accentSoft = Color(0xFFDDEFE9),
    onAccent = Color(0xFFFFFFFF),
    amber = Color(0xFFB7842A),
    danger = Color(0xFFBE3A2B),
    dangerSoft = Color(0xFFFBE7E4),
    success = Color(0xFF1E7F4F),
    warning = Color(0xFF9A6508),
    scrim = Color(0xCC101114),
    isDark = false,
)

/** Night mode: near-black paper, the accent lifts to a mint so it still reads on ink. */
val ScanlyDarkColors = ScanlyColors(
    canvas = Color(0xFF0B0C0E),
    surface = Color(0xFF141619),
    surfaceElevated = Color(0xFF1B1E22),
    surfaceSunken = Color(0xFF101215),
    hairline = Color(0xFF2A2E34),
    ink = Color(0xFFF3F2EE),
    inkSecondary = Color(0xFFA8ADB5),
    inkTertiary = Color(0xFF757B84),
    accent = Color(0xFF3ED9AE),
    accentSoft = Color(0xFF12332C),
    onAccent = Color(0xFF05201A),
    amber = Color(0xFFE0B158),
    danger = Color(0xFFFF6B5B),
    dangerSoft = Color(0xFF3A1D1A),
    success = Color(0xFF48D18C),
    warning = Color(0xFFF0A93B),
    scrim = Color(0xE60A0B0D),
    isDark = true,
)
