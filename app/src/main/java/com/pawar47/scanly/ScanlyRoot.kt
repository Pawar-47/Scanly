package com.pawar47.scanly

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pawar47.scanly.core.designsystem.ScanlyTheme
import com.pawar47.scanly.core.designsystem.components.Glyph
import com.pawar47.scanly.core.designsystem.components.ScanlyIcon
import com.pawar47.scanly.core.designsystem.components.SText
import com.pawar47.scanly.core.navigation.Dest
import com.pawar47.scanly.core.navigation.rememberNavigator
import com.pawar47.scanly.data.prefs.AppSettings
import com.pawar47.scanly.data.repo.ImportManager
import com.pawar47.scanly.di.AppContainer
import com.pawar47.scanly.feature.home.HomeScreen
import com.pawar47.scanly.feature.editor.EditorScreen
import com.pawar47.scanly.feature.library.LibraryScreen
import com.pawar47.scanly.feature.lock.LockScreen
import com.pawar47.scanly.feature.settings.SettingsScreen
import com.pawar47.scanly.feature.tools.SmartScanScreen
import com.pawar47.scanly.feature.tools.ToolsScreen
import com.pawar47.scanly.feature.viewer.DocumentViewerScreen
import kotlinx.coroutines.launch

/**
 * Application shell: theme, back handling, destination host and the persistent bottom bar.
 *
 * Two launcher shortcuts can start the app: `startWithScan` opens Google's scanner and
 * `startWithImport` opens the system file picker. Both are one-shot requests, remembered so that a
 * rotation does not repeat them.
 */
@Composable
fun ScanlyRoot(
    container: AppContainer,
    sharedImage: Uri? = null,
    onSharedImageConsumed: () -> Unit = {},
    startWithScan: Boolean = false,
    startWithImport: Boolean = false,
) {
    val navigator = rememberNavigator()
    val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
    val darkTheme = settings.resolveDark(isSystemInDarkTheme())

    ScanlyTheme(darkTheme = darkTheme) {
        // The lock is checked before anything else is composed: no screen, no document title
        // and no thumbnail is drawn until the owner has unlocked the app.
        var unlocked by remember { mutableStateOf(false) }
        val hasPin = remember(settings.appLockEnabled) { container.lockStore.hasPin() }
        val lockRequired = settings.appLockEnabled && hasPin
        if (lockRequired && !unlocked) {
            LockScreen(
                store = container.lockStore,
                onUnlocked = { unlocked = true },
            )
            return@ScanlyTheme
        }

        BackHandler(enabled = navigator.canGoBack) { navigator.pop() }

        // The shell owns the picker so the Import shortcut does not need a screen behind it: the
        // same contract the Tools row uses, so both entry points accept images and PDFs alike.
        val importScope = rememberCoroutineScope()
        val importLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenMultipleDocuments(),
        ) { uris ->
            if (uris.isEmpty()) return@rememberLauncherForActivityResult
            importScope.launch {
                val outcome = container.imports.importSelection(uris, titlePrefix = "Imported")
                if (outcome is ImportManager.Outcome.Imported) {
                    navigator.switchTo(Dest.Library)
                }
            }
        }

        var scanShortcutHandled by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(startWithScan) {
            if (startWithScan && !scanShortcutHandled) {
                scanShortcutHandled = true
                navigator.push(Dest.SmartScan)
            }
        }

        var importShortcutHandled by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(startWithImport) {
            if (startWithImport && !importShortcutHandled) {
                importShortcutHandled = true
                importLauncher.launch(arrayOf("image/*", "application/pdf"))
            }
        }

        LaunchedEffect(sharedImage) {
            val uri = sharedImage ?: return@LaunchedEffect
            val outcome = container.imports.importSelection(listOf(uri), titlePrefix = "Shared")
            if (outcome is ImportManager.Outcome.Imported) {
                navigator.switchTo(Dest.Library)
            }
            onSharedImageConsumed()
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ScanlyTheme.colors.canvas),
        ) {
            // Read the motion token here: transitionSpec is not a composable scope. The durations
            // come from the theme, so a device with animations switched off gets an instant swap
            // rather than a fade it asked not to see.
            val motion = ScanlyTheme.motion
            AnimatedContent(
                targetState = navigator.current,
                transitionSpec = {
                    (
                        fadeIn(tween(motion.base, easing = motion.standard)) +
                            scaleIn(
                                animationSpec = tween(motion.base, easing = motion.standard),
                                initialScale = 0.985f,
                            )
                        ) togetherWith fadeOut(tween(motion.instant))
                },
                label = "destination",
            ) { dest ->
                when (dest) {
                    Dest.Home -> CenteredPane {
                        HomeScreen(
                            container = container,
                            onScan = { navigator.push(Dest.SmartScan) },
                            onOpenDocument = { id -> navigator.push(Dest.Viewer(id)) },
                            onOpenLibrary = { navigator.switchTo(Dest.Library) },
                            onOpenSettings = { navigator.push(Dest.Settings) },
                        )
                    }

                    // The library owns its own two-pane layout, so it is never wrapped here.
                    Dest.Library -> LibraryScreen(
                        container = container,
                        onOpenDocument = { id -> navigator.push(Dest.Viewer(id)) },
                        onScan = { navigator.push(Dest.SmartScan) },
                    )

                    Dest.Tools -> CenteredPane {
                        ToolsScreen(
                            container = container,
                            onScan = { navigator.push(Dest.SmartScan) },
                            onOpenDocument = { id -> navigator.push(Dest.Viewer(id)) },
                        )
                    }

                    Dest.Settings -> CenteredPane {
                        SettingsScreen(
                            container = container,
                            onBack = { navigator.pop() },
                        )
                    }

                    // The scan action: Google's scanner opens by itself, with no screen in between.
                    Dest.SmartScan -> SmartScanScreen(
                        container = container,
                        onBack = { navigator.pop() },
                        onImported = { id -> navigator.replaceCurrent(Dest.Viewer(id)) },
                    )

                    is Dest.Viewer -> DocumentViewerScreen(
                        container = container,
                        documentId = dest.documentId,
                        initialPageId = dest.pageId,
                        onBack = { navigator.pop() },
                        onOpenLibrary = { navigator.switchTo(Dest.Library) },
                        onOpenEditor = { pageId -> navigator.push(Dest.Editor(dest.documentId, pageId)) },
                    )

                    is Dest.Editor -> CenteredPane {
                        EditorScreen(
                            container = container,
                            documentId = dest.documentId,
                            initialPageId = dest.pageId,
                            onBack = { navigator.pop() },
                        )
                    }
                }
            }

            if (navigator.current.showsTabBar()) {
                ScanlyBottomBar(
                    current = navigator.current,
                    onSelect = { target -> navigator.switchTo(target) },
                    onScan = { navigator.push(Dest.SmartScan) },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
}

private fun Dest.showsTabBar(): Boolean =
    this is Dest.Home || this is Dest.Library || this is Dest.Tools || this is Dest.Settings

/** The widest a single-column screen is allowed to grow: a tablet holds it at a readable measure. */
private val SINGLE_COLUMN_MAX_WIDTH = 720.dp

/**
 * Centres a single-column screen on an expanded window.
 *
 * A phone never reaches the cap, so nothing changes there. On a tablet the alternative is a 200 dp
 * slider and a line of text across 1200 dp, which is neither readable nor reachable; the library is
 * left out because it uses the whole width for its two panes.
 */
@Composable
private fun CenteredPane(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = SINGLE_COLUMN_MAX_WIDTH),
        ) {
            content()
        }
    }
}

/**
 * Floating bottom bar: four destinations plus the raised scan action in the thumb zone.
 */
@Composable
private fun ScanlyBottomBar(
    current: Dest,
    onSelect: (Dest) -> Unit,
    onScan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ScanlyTheme.colors
    val shape = RoundedCornerShape(ScanlyTheme.radii.xl)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = ScanlyTheme.spacing.lg, vertical = ScanlyTheme.spacing.sm)
            .shadow(
                elevation = ScanlyTheme.elevation.floating,
                shape = shape,
                ambientColor = colors.ink.copy(alpha = 0.18f),
                spotColor = colors.ink.copy(alpha = 0.22f),
            )
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.hairline, shape)
            .padding(horizontal = ScanlyTheme.spacing.sm, vertical = ScanlyTheme.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        BarItem(
            glyph = Glyph.Home,
            label = stringResource(R.string.nav_home),
            selected = current is Dest.Home,
            onClick = { onSelect(Dest.Home) },
        )
        BarItem(
            glyph = Glyph.Documents,
            label = stringResource(R.string.nav_documents),
            selected = current is Dest.Library,
            onClick = { onSelect(Dest.Library) },
        )
        ScanAction(onClick = onScan)
        BarItem(
            glyph = Glyph.Tools,
            label = stringResource(R.string.nav_tools),
            selected = current is Dest.Tools,
            onClick = { onSelect(Dest.Tools) },
        )
        BarItem(
            glyph = Glyph.Settings,
            label = stringResource(R.string.nav_settings),
            selected = current is Dest.Settings,
            onClick = { onSelect(Dest.Settings) },
        )
    }
}

@Composable
private fun BarItem(
    glyph: Glyph,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = ScanlyTheme.colors
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(ScanlyTheme.radii.sm))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(horizontal = ScanlyTheme.spacing.md, vertical = ScanlyTheme.spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ScanlyIcon(
            glyph = glyph,
            contentDescription = label,
            tint = if (selected) colors.accent else colors.inkSecondary,
            size = ScanlyTheme.iconSizes.medium,
        )
        Spacer(Modifier.height(2.dp))
        SText(
            text = label,
            style = ScanlyTheme.typography.overline,
            color = if (selected) colors.accent else colors.inkTertiary,
            maxLines = 1,
        )
    }
}

@Composable
private fun ScanAction(onClick: () -> Unit) {
    val colors = ScanlyTheme.colors
    // The scan hands the user to another app's screen, so the tap needs its own confirmation: a
    // light haptic here is the only feedback this app can give before Google's scanner appears.
    val haptics = LocalHapticFeedback.current
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(colors.accent)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        ScanlyIcon(
            glyph = Glyph.Scan,
            contentDescription = stringResource(R.string.cd_scan),
            tint = colors.onAccent,
            size = 26.dp,
            strokeWidth = 1.9.dp,
        )
    }
}
