package com.pawar47.scanly.core.designsystem.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pawar47.scanly.core.designsystem.ScanlyTheme

/**
 * One UI-style bottom sheet: rounded top corners, a grab handle, the scrim colour from the
 * design system and a slide-up entrance. Replaces Material's sheet so nothing about the
 * interaction or the visuals comes from another design language.
 */
@Composable
fun SSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = ScanlyTheme.colors
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        var visible by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { visible = true }

        Box(modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.scrim)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically(
                    animationSpec = tween(ScanlyTheme.motion.modal, easing = ScanlyTheme.motion.emphasized),
                    initialOffsetY = { it },
                ) + fadeIn(animationSpec = tween(ScanlyTheme.motion.quick)),
                exit = fadeOut(animationSpec = tween(ScanlyTheme.motion.instant)),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = ScanlyTheme.radii.xl, topEnd = ScanlyTheme.radii.xl))
                        .background(colors.surfaceElevated)
                        .navigationBarsPadding()
                        .padding(top = ScanlyTheme.spacing.sm, bottom = ScanlyTheme.spacing.md),
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(38.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(colors.hairline),
                    )
                    Spacer(Modifier.height(ScanlyTheme.spacing.md))
                    content()
                }
            }
        }
    }
}

/** Confirmation dialog. Destructive actions never proceed without passing through here. */
@Composable
fun SAlertDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissLabel: String = "Cancel",
    destructive: Boolean = false,
) {
    val colors = ScanlyTheme.colors
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = true),
    ) {
        var visible by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { visible = true }
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(animationSpec = tween(ScanlyTheme.motion.quick)) +
                scaleIn(
                    animationSpec = tween(ScanlyTheme.motion.base, easing = ScanlyTheme.motion.emphasized),
                    initialScale = 0.94f,
                ),
            exit = fadeOut(animationSpec = tween(ScanlyTheme.motion.instant)),
        ) {
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(ScanlyTheme.radii.lg))
                    .background(colors.surfaceElevated)
                    .padding(ScanlyTheme.spacing.xxl),
            ) {
                SText(text = title, style = ScanlyTheme.typography.section, color = colors.ink)
                Spacer(Modifier.height(ScanlyTheme.spacing.sm))
                SText(text = message, style = ScanlyTheme.typography.body, color = colors.inkSecondary)
                Spacer(Modifier.height(ScanlyTheme.spacing.xl))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SGhostButton(text = dismissLabel, onClick = onDismiss, tint = colors.inkSecondary)
                    Spacer(Modifier.width(ScanlyTheme.spacing.xs))
                    SPrimaryButton(
                        text = confirmLabel,
                        onClick = {
                            onDismiss()
                            onConfirm()
                        },
                        tone = if (destructive) SButtonTone.Danger else SButtonTone.Accent,
                    )
                }
            }
        }
    }
}

/** Full-width action row used by sheets: glyph, title, optional subtitle and trailing slot. */
@Composable
fun SListItem(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    glyph: Glyph? = null,
    subtitle: String? = null,
    tint: Color = ScanlyTheme.colors.ink,
    trailing: @Composable (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    val colors = ScanlyTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = ScanlyTheme.spacing.xl, vertical = ScanlyTheme.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (glyph != null) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(ScanlyTheme.radii.sm))
                    .background(colors.surfaceSunken),
                contentAlignment = Alignment.Center,
            ) {
                ScanlyIcon(glyph = glyph, tint = if (enabled) tint else colors.inkTertiary, size = 19.dp)
            }
            Spacer(Modifier.width(ScanlyTheme.spacing.md))
        }
        Column(modifier = Modifier.weight(1f)) {
            SText(
                text = title,
                style = ScanlyTheme.typography.bodyStrong,
                color = if (enabled) colors.ink else colors.inkTertiary,
            )
            if (subtitle != null) {
                SText(
                    text = subtitle,
                    style = ScanlyTheme.typography.caption,
                    color = colors.inkSecondary,
                )
            }
        }
        if (trailing != null) trailing()
    }
}

/** Toggle row used throughout Settings. */
@Composable
fun SToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    glyph: Glyph? = null,
    enabled: Boolean = true,
) {
    val colors = ScanlyTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                onClick = { onCheckedChange(!checked) },
            )
            .padding(horizontal = ScanlyTheme.spacing.xl, vertical = ScanlyTheme.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (glyph != null) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(ScanlyTheme.radii.sm))
                    .background(colors.surfaceSunken),
                contentAlignment = Alignment.Center,
            ) {
                ScanlyIcon(glyph = glyph, tint = colors.inkSecondary, size = 19.dp)
            }
            Spacer(Modifier.width(ScanlyTheme.spacing.md))
        }
        Column(modifier = Modifier.weight(1f)) {
            SText(text = title, style = ScanlyTheme.typography.bodyStrong, color = colors.ink)
            if (subtitle != null) {
                SText(text = subtitle, style = ScanlyTheme.typography.caption, color = colors.inkSecondary)
            }
        }
        SScanlySwitch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

/** Custom switch: 46x28 track, 22dp thumb, accent when on. No Material component involved. */
@Composable
fun SScanlySwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = ScanlyTheme.colors
    val trackColor = when {
        !enabled -> colors.surfaceSunken
        checked -> colors.accent
        else -> colors.surfaceSunken
    }
    val thumbColor = when {
        !enabled -> colors.inkTertiary
        checked -> colors.onAccent
        else -> colors.inkSecondary
    }
    val offset by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (checked) 18.dp else 0.dp,
        animationSpec = tween(ScanlyTheme.motion.base, easing = ScanlyTheme.motion.standard),
        label = "switchThumb",
    )

    Box(
        modifier = modifier
            .size(width = 46.dp, height = 28.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                onClick = { onCheckedChange(!checked) },
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .padding(start = 3.dp)
                .offset(x = offset)
                .size(22.dp)
                .clip(CircleShape)
                .background(thumbColor),
        )
    }
}


/** Single-line text prompt: rename, new folder, searchable names. */
@Composable
fun SInputDialog(
    title: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    initialValue: String = "",
    placeholder: String = "",
    dismissLabel: String = "Cancel",
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    var value by remember { mutableStateOf(initialValue) }
    val colors = ScanlyTheme.colors
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = true),
    ) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(ScanlyTheme.radii.lg))
                .background(colors.surfaceElevated)
                .padding(ScanlyTheme.spacing.xxl),
        ) {
            SText(text = title, style = ScanlyTheme.typography.section, color = colors.ink)
            Spacer(Modifier.height(ScanlyTheme.spacing.md))
            BasicTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                textStyle = ScanlyTheme.typography.body.copy(color = colors.ink),
                cursorBrush = SolidColor(colors.accent),
                visualTransformation = visualTransformation,
                keyboardOptions = keyboardOptions,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(ScanlyTheme.radii.sm))
                    .background(colors.surfaceSunken)
                    .padding(ScanlyTheme.spacing.md),
                decorationBox = { inner ->
                    Box {
                        if (value.isEmpty() && placeholder.isNotEmpty()) {
                            SText(
                                text = placeholder,
                                style = ScanlyTheme.typography.body,
                                color = colors.inkTertiary,
                            )
                        }
                        inner()
                    }
                },
            )
            Spacer(Modifier.height(ScanlyTheme.spacing.xl))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SGhostButton(text = dismissLabel, onClick = onDismiss, tint = colors.inkSecondary)
                Spacer(Modifier.width(ScanlyTheme.spacing.xs))
                SPrimaryButton(
                    text = confirmLabel,
                    onClick = {
                        val trimmed = value.trim()
                        if (trimmed.isNotEmpty()) {
                            onConfirm(trimmed)
                            onDismiss()
                        }
                    },
                    enabled = value.isNotBlank(),
                )
            }
        }
    }
}
