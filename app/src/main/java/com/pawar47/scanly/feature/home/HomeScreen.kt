package com.pawar47.scanly.feature.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pawar47.scanly.R
import com.pawar47.scanly.core.designsystem.ScanlyTheme
import com.pawar47.scanly.core.designsystem.components.Glyph
import com.pawar47.scanly.core.designsystem.components.SCard
import com.pawar47.scanly.core.designsystem.components.SEmptyState
import com.pawar47.scanly.core.designsystem.components.SIconButton
import com.pawar47.scanly.core.designsystem.components.SLoadingRing
import com.pawar47.scanly.core.designsystem.components.SSectionHeader
import com.pawar47.scanly.core.designsystem.components.SText
import com.pawar47.scanly.core.designsystem.components.ScanlyIcon
import com.pawar47.scanly.di.AppContainer
import com.pawar47.scanly.domain.model.Formatting
import com.pawar47.scanly.feature.library.DocumentCard
import com.pawar47.scanly.feature.library.DocumentLayout
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(
    container: AppContainer,
    onScan: () -> Unit,
    onOpenDocument: (Long) -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: HomeViewModel = viewModel(factory = HomeViewModel.factory(container)),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = ScanlyTheme.colors
    val spacing = ScanlyTheme.spacing

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris -> viewModel.import(uris) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = spacing.page),
    ) {
        Spacer(Modifier.height(spacing.md))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                SText(
                    text = dateLabel(),
                    style = ScanlyTheme.typography.overline,
                    color = colors.inkTertiary,
                )
                Spacer(Modifier.height(2.dp))
                SText(
                    text = stringResource(greetingRes()),
                    style = ScanlyTheme.typography.title,
                    color = colors.ink,
                )
            }
            SIconButton(
                glyph = Glyph.Settings,
                contentDescription = stringResource(R.string.nav_settings),
                onClick = onOpenSettings,
            )
        }

        Spacer(Modifier.height(spacing.xxl))

        SCard(
            onClick = onScan,
            background = colors.accent,
            borderColor = null,
            elevation = 0.dp,
            contentPadding = PaddingValues(spacing.xl),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(colors.onAccent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    ScanlyIcon(glyph = Glyph.Scan, tint = colors.onAccent, size = 26.dp)
                }
                Spacer(Modifier.size(spacing.lg))
                Column(modifier = Modifier.weight(1f)) {
                    SText(
                        text = stringResource(R.string.home_scan_headline),
                        style = ScanlyTheme.typography.itemTitle,
                        color = colors.onAccent,
                    )
                    Spacer(Modifier.height(2.dp))
                    SText(
                        text = stringResource(R.string.home_scan_subtitle),
                        style = ScanlyTheme.typography.caption,
                        color = colors.onAccent.copy(alpha = 0.82f),
                    )
                }
                ScanlyIcon(
                    glyph = Glyph.ChevronRight,
                    tint = colors.onAccent.copy(alpha = 0.9f),
                    size = 20.dp,
                )
            }
        }

        Spacer(Modifier.height(spacing.md))

        SCard(
            onClick = { importLauncher.launch(arrayOf("image/*", "application/pdf")) },
            contentPadding = PaddingValues(spacing.lg),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(colors.accentSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    ScanlyIcon(glyph = Glyph.Import, tint = colors.accent, size = 21.dp)
                }
                Spacer(Modifier.size(spacing.md))
                Column(modifier = Modifier.weight(1f)) {
                    SText(
                        text = stringResource(R.string.home_import),
                        style = ScanlyTheme.typography.bodyStrong,
                        color = colors.ink,
                    )
                    SText(
                        text = stringResource(R.string.home_import_subtitle),
                        style = ScanlyTheme.typography.caption,
                        color = colors.inkSecondary,
                    )
                }
                if (state.importing) {
                    SLoadingRing(size = 18.dp)
                } else {
                    ScanlyIcon(glyph = Glyph.ChevronRight, tint = colors.inkTertiary, size = 18.dp)
                }
            }
        }

        val message = state.message
        if (message != null) {
            Spacer(Modifier.height(spacing.sm))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(ScanlyTheme.radii.sm))
                    .background(colors.dangerSoft)
                    .padding(spacing.md),
            ) {
                SText(
                    text = stringResource(R.string.home_import_failed, message),
                    style = ScanlyTheme.typography.caption,
                    color = colors.danger,
                )
            }
        }

        Spacer(Modifier.height(spacing.section))

        SSectionHeader(
            title = stringResource(R.string.home_recent),
            actionLabel = if (state.recent.isNotEmpty()) stringResource(R.string.home_see_all) else null,
            onAction = if (state.recent.isNotEmpty()) onOpenLibrary else null,
        )

        Spacer(Modifier.height(spacing.md))

        if (state.recent.isEmpty() && !state.loading) {
            SEmptyState(
                glyph = Glyph.Documents,
                title = stringResource(R.string.home_empty_title),
                body = stringResource(R.string.home_empty_body),
                actionLabel = stringResource(R.string.home_scan_headline),
                onAction = onScan,
                secondaryActionLabel = stringResource(R.string.home_import),
                onSecondaryAction = { importLauncher.launch(arrayOf("image/*", "application/pdf")) },
            )
        } else {
            state.recent.chunked(2).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.md),
                ) {
                    row.forEach { document ->
                        DocumentCard(
                            document = document,
                            onClick = { onOpenDocument(document.id) },
                            layout = DocumentLayout.Grid,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(spacing.md))
            }
        }

        if (state.totalDocuments > 0) {
            Spacer(Modifier.height(spacing.sm))
            SText(
                text = stringResource(
                    R.string.home_storage_used,
                    Formatting.fileSize(state.totalBytes),
                    state.totalDocuments,
                ),
                style = ScanlyTheme.typography.caption,
                color = colors.inkTertiary,
            )
        }

        Spacer(Modifier.height(104.dp))
    }
}

private fun greetingRes(): Int = when (LocalTime.now().hour) {
    in 5..11 -> R.string.home_greeting_morning
    in 12..17 -> R.string.home_greeting_afternoon
    else -> R.string.home_greeting_evening
}

private fun dateLabel(): String = LocalDate.now()
    .format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()))
