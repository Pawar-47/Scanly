package com.pawar47.scanly.core.designsystem.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pawar47.scanly.core.designsystem.ScanlyTheme

enum class SButtonTone { Accent, Danger }

@Composable
private fun pressScale(interaction: MutableInteractionSource, enabled: Boolean): Float {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.965f else 1f,
        animationSpec = tween(durationMillis = 110, easing = ScanlyTheme.motion.standard),
        label = "buttonPress",
    )
    return scale
}

/**
 * Filled primary action. 52dp tall, 18dp radius, 48dp minimum hit area, and a scale-down press
 * response instead of a ripple — the iOS-grade press feel without Material indication.
 */
@Composable
fun SPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    leadingGlyph: Glyph? = null,
    tone: SButtonTone = SButtonTone.Accent,
) {
    val colors = ScanlyTheme.colors
    val spacing = ScanlyTheme.spacing
    val interaction = remember { MutableInteractionSource() }
    val scale = pressScale(interaction, enabled && !loading)
    val shape = RoundedCornerShape(ScanlyTheme.radii.md)
    val background = when {
        !enabled -> colors.surfaceSunken
        tone == SButtonTone.Danger -> colors.danger
        else -> colors.accent
    }
    val contentColor = when {
        !enabled -> colors.inkTertiary
        tone == SButtonTone.Danger -> Color.White
        else -> colors.onAccent
    }
    val active = enabled && !loading

    Row(
        modifier = modifier
            .heightIn(min = 52.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(background)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = active,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = spacing.xl, vertical = spacing.md),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            SLoadingRing(size = 18.dp, color = contentColor)
            Spacer(Modifier.width(spacing.sm))
        } else if (leadingGlyph != null) {
            ScanlyIcon(glyph = leadingGlyph, tint = contentColor, size = ScanlyTheme.iconSizes.medium)
            Spacer(Modifier.width(spacing.sm))
        }
        SText(
            text = text,
            style = ScanlyTheme.typography.label,
            color = contentColor,
            maxLines = 1,
        )
    }
}

/** Outlined secondary action on a card surface. */
@Composable
fun SSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingGlyph: Glyph? = null,
) {
    val colors = ScanlyTheme.colors
    val spacing = ScanlyTheme.spacing
    val interaction = remember { MutableInteractionSource() }
    val scale = pressScale(interaction, enabled)
    val shape = RoundedCornerShape(ScanlyTheme.radii.md)
    val contentColor = if (enabled) colors.ink else colors.inkTertiary

    Row(
        modifier = modifier
            .heightIn(min = 52.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(if (enabled) colors.surface else colors.surfaceSunken)
            .border(1.dp, colors.hairline, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = spacing.xl, vertical = spacing.md),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingGlyph != null) {
            ScanlyIcon(glyph = leadingGlyph, tint = contentColor, size = ScanlyTheme.iconSizes.medium)
            Spacer(Modifier.width(spacing.sm))
        }
        SText(text = text, style = ScanlyTheme.typography.label, color = contentColor, maxLines = 1)
    }
}

/** Low-emphasis text action. */
@Composable
fun SGhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = ScanlyTheme.colors.accent,
) {
    val colors = ScanlyTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val resolved = if (enabled) tint.copy(alpha = if (pressed) 0.6f else 1f) else colors.inkTertiary

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(ScanlyTheme.radii.sm))
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = ScanlyTheme.spacing.md, vertical = ScanlyTheme.spacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        SText(text = text, style = ScanlyTheme.typography.label, color = resolved, maxLines = 1)
    }
}

/** Square icon action with a 48dp touch target and optional soft background. */
@Composable
fun SIconButton(
    glyph: Glyph,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = ScanlyTheme.colors.ink,
    background: Color? = null,
    surfaceSize: Dp = 44.dp,
    glyphSize: Dp = ScanlyTheme.iconSizes.medium,
    selected: Boolean = false,
) {
    val colors = ScanlyTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val scale = pressScale(interaction, enabled)
    val resolvedTint = when {
        !enabled -> colors.inkTertiary
        selected -> colors.accent
        else -> tint
    }
    val resolvedBackground = when {
        background != null -> background
        selected -> colors.accentSoft
        else -> Color.Transparent
    }

    Box(
        modifier = modifier
            .size(surfaceSize)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(resolvedBackground)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        ScanlyIcon(glyph = glyph, contentDescription = contentDescription, tint = resolvedTint, size = glyphSize)
    }
}

/** Indeterminate progress ring used by buttons, cards and full-screen loaders. */
@Composable
fun SLoadingRing(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    color: Color = ScanlyTheme.colors.accent,
    strokeWidth: Dp = 2.dp,
) {
    val transition = rememberInfiniteTransition(label = "loading")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "angle",
    )
    Canvas(modifier = modifier.size(size)) {
        val stroke = strokeWidth.toPx()
        val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
        drawArc(
            color = color,
            startAngle = angle,
            sweepAngle = 265f,
            useCenter = false,
            topLeft = Offset(stroke / 2f, stroke / 2f),
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
}

/** Small status pill: page count, "PDF ready", "OCR". */
@Composable
fun SBadge(
    text: String,
    modifier: Modifier = Modifier,
    background: Color = ScanlyTheme.colors.surfaceSunken,
    contentColor: Color = ScanlyTheme.colors.inkSecondary,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(ScanlyTheme.radii.pill))
            .background(background)
            .padding(horizontal = ScanlyTheme.spacing.sm, vertical = 3.dp),
    ) {
        SText(text = text, style = ScanlyTheme.typography.overline, color = contentColor, maxLines = 1)
    }
}
