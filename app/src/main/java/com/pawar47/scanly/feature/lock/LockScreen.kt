package com.pawar47.scanly.feature.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.pawar47.scanly.R
import com.pawar47.scanly.core.designsystem.ScanlyTheme
import com.pawar47.scanly.core.designsystem.components.Glyph
import com.pawar47.scanly.core.designsystem.components.SLoadingRing
import com.pawar47.scanly.core.designsystem.components.SText
import com.pawar47.scanly.core.designsystem.components.ScanlyIcon
import com.pawar47.scanly.data.security.BiometricUnlocker
import com.pawar47.scanly.data.security.LockStore
import com.pawar47.scanly.domain.security.PinPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The app lock.
 *
 * Verification runs off the main thread because PBKDF2 is deliberately slow. The PIN is never
 * echoed back into a text field: digits go into an in-memory buffer that is cleared on failure,
 * and the platform's own biometric or device-credential prompt is offered as an alternative.
 */
@Composable
fun LockScreen(
    store: LockStore,
    onUnlocked: () -> Unit,
) {
    val colors = ScanlyTheme.colors
    val spacing = ScanlyTheme.spacing
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var pin by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val activity = context as? FragmentActivity
    val unlocker = remember(activity) { activity?.let { BiometricUnlocker(it) } }
    val biometricAvailable = remember(unlocker) { unlocker?.isAvailable() == true }

    val submit: () -> Unit = {
        val candidate = pin
        if (!checking && candidate.length >= PinPolicy.MIN_LENGTH) {
            scope.launch {
                checking = true
                error = null
                val accepted = withContext(Dispatchers.Default) { store.verify(candidate) }
                checking = false
                if (accepted) {
                    onUnlocked()
                } else {
                    pin = ""
                    error = context.getString(R.string.lock_wrong_pin)
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = spacing.page),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(60.dp)
                .clip(CircleShape)
                .background(colors.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            ScanlyIcon(glyph = Glyph.Lock, tint = colors.accent, size = 26.dp)
        }
        Spacer(Modifier.height(spacing.lg))
        SText(
            text = stringResource(R.string.lock_title),
            style = ScanlyTheme.typography.section,
            color = colors.ink,
        )
        Spacer(Modifier.height(spacing.xs))
        SText(
            text = stringResource(R.string.lock_subtitle),
            style = ScanlyTheme.typography.caption,
            color = colors.inkSecondary,
        )

        Spacer(Modifier.height(spacing.xl))

        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(PinPolicy.MAX_LENGTH) { index ->
                val filled = index < pin.length
                Box(
                    modifier = Modifier
                        .size(11.dp)
                        .clip(CircleShape)
                        .background(if (filled) colors.ink else colors.hairline),
                )
            }
        }

        Spacer(Modifier.height(spacing.md))

        val message = error
        when {
            checking -> SLoadingRing(size = 22.dp, color = colors.accent)
            message != null -> SText(
                text = message,
                style = ScanlyTheme.typography.caption,
                color = colors.danger,
            )
            else -> Spacer(Modifier.height(18.dp))
        }

        Spacer(Modifier.height(spacing.lg))

        listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
        ).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
                row.forEach { digit ->
                    KeypadKey(
                        label = digit,
                        enabled = !checking && pin.length < PinPolicy.MAX_LENGTH,
                        onPress = { pin += digit },
                    )
                }
            }
            Spacer(Modifier.height(spacing.md))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
            KeypadGlyph(
                glyph = Glyph.Close,
                description = stringResource(R.string.lock_clear),
                enabled = !checking && pin.isNotEmpty(),
                onPress = { pin = "" },
            )
            KeypadKey(
                label = "0",
                enabled = !checking && pin.length < PinPolicy.MAX_LENGTH,
                onPress = { pin += "0" },
            )
            KeypadGlyph(
                glyph = Glyph.Check,
                description = stringResource(R.string.lock_confirm),
                enabled = !checking && pin.length >= PinPolicy.MIN_LENGTH,
                onPress = submit,
            )
        }

        if (biometricAvailable) {
            Spacer(Modifier.height(spacing.xl))
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            unlocker?.prompt(
                                title = context.getString(R.string.lock_title),
                                subtitle = context.getString(R.string.lock_biometric_body),
                                onSuccess = onUnlocked,
                                onFailure = { error = context.getString(R.string.lock_biometric_failed) },
                            )
                        },
                    )
                    .padding(horizontal = spacing.lg, vertical = spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ScanlyIcon(glyph = Glyph.Fingerprint, tint = colors.accent, size = 20.dp)
                Spacer(Modifier.size(spacing.sm))
                SText(
                    text = stringResource(R.string.lock_biometric),
                    style = ScanlyTheme.typography.caption,
                    color = colors.accent,
                )
            }
        }
    }
}

@Composable
private fun KeypadKey(label: String, enabled: Boolean, onPress: () -> Unit) {
    val colors = ScanlyTheme.colors
    Box(
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .background(colors.surface)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                onClick = onPress,
            ),
        contentAlignment = Alignment.Center,
    ) {
        SText(
            text = label,
            style = ScanlyTheme.typography.title,
            color = if (enabled) colors.ink else colors.inkTertiary,
        )
    }
}

@Composable
private fun KeypadGlyph(
    glyph: Glyph,
    description: String,
    enabled: Boolean,
    onPress: () -> Unit,
) {
    val colors = ScanlyTheme.colors
    Box(
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                onClick = onPress,
            ),
        contentAlignment = Alignment.Center,
    ) {
        ScanlyIcon(
            glyph = glyph,
            contentDescription = description,
            tint = if (enabled) colors.inkSecondary else colors.inkTertiary,
            size = 24.dp,
        )
    }
}
