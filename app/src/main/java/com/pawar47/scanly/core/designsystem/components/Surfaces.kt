package com.pawar47.scanly.core.designsystem.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pawar47.scanly.core.designsystem.ScanlyTheme

/** 1dp separator in the hairline colour. */
@Composable
fun SHairline(modifier: Modifier = Modifier, color: Color = ScanlyTheme.colors.hairline) {
    Box(modifier.fillMaxWidth().height(1.dp).background(color))
}

/**
 * The app's card surface: soft radius, hairline border, restrained shadow in light mode.
 * Dark mode drops the shadow entirely and relies on the surface lift instead.
 */
@Composable
fun SCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    shape: Shape = RoundedCornerShape(ScanlyTheme.radii.md),
    background: Color = ScanlyTheme.colors.surface,
    borderColor: Color? = ScanlyTheme.colors.hairline,
    elevation: Dp = ScanlyTheme.elevation.raised,
    contentPadding: PaddingValues = PaddingValues(ScanlyTheme.spacing.lg),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = ScanlyTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && onClick != null) 0.985f else 1f,
        animationSpec = tween(durationMillis = 110, easing = ScanlyTheme.motion.standard),
        label = "cardPress",
    )

    Column(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(if (elevation > 0.dp && !colors.isDark) Modifier.shadow(elevation, shape) else Modifier)
            .clip(shape)
            .background(background)
            .then(if (borderColor != null) Modifier.border(1.dp, borderColor, shape) else Modifier)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .padding(contentPadding),
        content = content,
    )
}

/** Recessed surface for thumbnails, inputs and previews. */
@Composable
fun SWell(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(ScanlyTheme.radii.sm),
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(ScanlyTheme.colors.surfaceSunken),
        content = content,
    )
}

/** Filter chip used by library filters and tool categories. */
@Composable
fun SPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingGlyph: Glyph? = null,
) {
    val colors = ScanlyTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(ScanlyTheme.radii.pill)
    val background = if (selected) colors.accentSoft else colors.surface
    val contentColor = if (selected) colors.accent else colors.inkSecondary

    Row(
        modifier = modifier
            .clip(shape)
            .background(background)
            .border(1.dp, if (selected) Color.Transparent else colors.hairline, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = ScanlyTheme.spacing.md, vertical = ScanlyTheme.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingGlyph != null) {
            ScanlyIcon(glyph = leadingGlyph, tint = contentColor, size = 16.dp)
            Spacer(Modifier.width(ScanlyTheme.spacing.xs))
        }
        SText(text = text, style = ScanlyTheme.typography.caption, color = contentColor, maxLines = 1)
    }
}

/** Section title with an optional trailing action ("See all"). */
@Composable
fun SSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        SText(text = title, style = ScanlyTheme.typography.section, color = ScanlyTheme.colors.ink)
        if (actionLabel != null && onAction != null) {
            SGhostButton(text = actionLabel, onClick = onAction)
        }
    }
}

/** Empty state: soft accent disc, headline, one line of guidance, optional action. */
@Composable
fun SEmptyState(
    glyph: Glyph,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
) {
    val colors = ScanlyTheme.colors
    val spacing = ScanlyTheme.spacing
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = spacing.xxl, vertical = spacing.xxxl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .background(colors.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            ScanlyIcon(glyph = glyph, tint = colors.accent, size = 32.dp)
        }
        Spacer(Modifier.height(spacing.lg))
        SText(
            text = title,
            style = ScanlyTheme.typography.itemTitle,
            color = colors.ink,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(spacing.xs))
        SText(
            text = body,
            style = ScanlyTheme.typography.caption,
            color = colors.inkSecondary,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(spacing.xl))
            SPrimaryButton(text = actionLabel, onClick = onAction, modifier = Modifier.widthIn(min = 180.dp))
        }
        if (secondaryActionLabel != null && onSecondaryAction != null) {
            Spacer(Modifier.height(spacing.sm))
            SGhostButton(text = secondaryActionLabel, onClick = onSecondaryAction)
        }
    }
}

/** Error state that always offers a way forward. */
@Composable
fun SErrorState(
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    retryLabel: String = "Try again",
) {
    val colors = ScanlyTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(ScanlyTheme.spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(colors.dangerSoft),
            contentAlignment = Alignment.Center,
        ) {
            ScanlyIcon(glyph = Glyph.Warning, tint = colors.danger, size = 28.dp)
        }
        Spacer(Modifier.height(ScanlyTheme.spacing.md))
        SText(
            text = message,
            style = ScanlyTheme.typography.body,
            color = colors.inkSecondary,
            textAlign = TextAlign.Center,
        )
        if (onRetry != null) {
            Spacer(Modifier.height(ScanlyTheme.spacing.lg))
            SSecondaryButton(text = retryLabel, onClick = onRetry)
        }
    }
}

/** Centred loader for screens that are genuinely waiting on work. */
@Composable
fun SLoadingState(modifier: Modifier = Modifier, label: String? = null) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(ScanlyTheme.spacing.xxxl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SLoadingRing(size = 28.dp)
        if (label != null) {
            Spacer(Modifier.height(ScanlyTheme.spacing.md))
            SText(
                text = label,
                style = ScanlyTheme.typography.caption,
                color = ScanlyTheme.colors.inkSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}
