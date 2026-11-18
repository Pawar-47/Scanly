package com.pawar47.scanly.core.designsystem.token

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp

/**
 * Scanly's type scale.
 *
 * Uses the platform system family on purpose: a custom font file is a licensing and APK-size
 * cost for little gain on Android, where the system face already renders every script we
 * ship (including Urdu and Arabic). Identity comes from scale, weight and tracking instead.
 */
@Immutable
data class ScanlyTypography(
    /** Big number or single-word hero, 34sp. */
    val display: TextStyle,
    /** Screen title, 28sp. */
    val title: TextStyle,
    /** Section heading, 20sp. */
    val section: TextStyle,
    /** Card title / list row title, 17sp. */
    val itemTitle: TextStyle,
    /** Body copy, 15sp. */
    val body: TextStyle,
    /** Body copy with emphasis. */
    val bodyStrong: TextStyle,
    /** Supporting copy, 13sp. */
    val caption: TextStyle,
    /** Uppercase micro label, 11sp. */
    val overline: TextStyle,
    /** Button label, 15sp. */
    val label: TextStyle,
    /** Tabular figures for sizes, counts and dates. */
    val numeric: TextStyle,
)

private val tightLineHeight = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None,
)

val ScanlyDefaultTypography = ScanlyTypography(
    display = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.8).sp,
        lineHeightStyle = tightLineHeight,
    ),
    title = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp,
        lineHeightStyle = tightLineHeight,
    ),
    section = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp,
        lineHeightStyle = tightLineHeight,
    ),
    itemTitle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 17.sp,
        lineHeight = 23.sp,
        letterSpacing = (-0.1).sp,
        lineHeightStyle = tightLineHeight,
    ),
    body = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp,
        lineHeightStyle = tightLineHeight,
    ),
    bodyStrong = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp,
        lineHeightStyle = tightLineHeight,
    ),
    caption = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp,
        lineHeightStyle = tightLineHeight,
    ),
    overline = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 1.1.sp,
        lineHeightStyle = tightLineHeight,
    ),
    label = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
        lineHeightStyle = tightLineHeight,
    ),
    numeric = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.sp,
        lineHeightStyle = tightLineHeight,
    ),
)
