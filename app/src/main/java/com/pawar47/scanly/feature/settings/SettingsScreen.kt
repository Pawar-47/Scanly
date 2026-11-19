package com.pawar47.scanly.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pawar47.scanly.BuildConfig
import com.pawar47.scanly.R
import com.pawar47.scanly.core.designsystem.ScanlyTheme
import com.pawar47.scanly.core.designsystem.components.Glyph
import com.pawar47.scanly.core.designsystem.components.SCard
import com.pawar47.scanly.core.designsystem.components.SHairline
import com.pawar47.scanly.core.designsystem.components.SIconButton
import com.pawar47.scanly.core.designsystem.components.SInputDialog
import com.pawar47.scanly.core.designsystem.components.SListItem
import com.pawar47.scanly.core.designsystem.components.SPill
import com.pawar47.scanly.core.designsystem.components.SSheet
import com.pawar47.scanly.core.designsystem.components.SText
import com.pawar47.scanly.core.designsystem.components.SToggleRow
import com.pawar47.scanly.data.prefs.ThemePreference
import com.pawar47.scanly.di.AppContainer
import com.pawar47.scanly.domain.model.FilterPreset
import com.pawar47.scanly.domain.model.Formatting
import com.pawar47.scanly.domain.pdf.PdfPageSize
import com.pawar47.scanly.domain.pdf.PdfQuality

@Composable
fun SettingsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(container)),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = ScanlyTheme.colors
    val spacing = ScanlyTheme.spacing
    var showLicences by remember { mutableStateOf(false) }
    var showSetPin by remember { mutableStateOf(false) }
    var showDisablePin by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.sm, vertical = spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SIconButton(
                glyph = Glyph.Back,
                contentDescription = stringResource(R.string.cd_back),
                onClick = onBack,
            )
            SText(
                text = stringResource(R.string.settings_title),
                style = ScanlyTheme.typography.title,
                color = colors.ink,
                modifier = Modifier.padding(start = spacing.xs),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.page),
        ) {
            SectionTitle(stringResource(R.string.settings_appearance))
            SCard(contentPadding = PaddingValues(spacing.lg), modifier = Modifier.fillMaxWidth()) {
                SText(
                    text = stringResource(R.string.settings_theme),
                    style = ScanlyTheme.typography.bodyStrong,
                    color = colors.ink,
                )
                Spacer(Modifier.height(spacing.sm))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                ) {
                    ThemePill(
                        label = stringResource(R.string.settings_theme_system),
                        selected = state.settings.theme == ThemePreference.System,
                        onClick = { viewModel.setTheme(ThemePreference.System) },
                    )
                    ThemePill(
                        label = stringResource(R.string.settings_theme_light),
                        selected = state.settings.theme == ThemePreference.Light,
                        onClick = { viewModel.setTheme(ThemePreference.Light) },
                    )
                    ThemePill(
                        label = stringResource(R.string.settings_theme_dark),
                        selected = state.settings.theme == ThemePreference.Dark,
                        onClick = { viewModel.setTheme(ThemePreference.Dark) },
                    )
                }
            }

            Spacer(Modifier.height(spacing.lg))

            SectionTitle(stringResource(R.string.settings_scan))
            SCard(contentPadding = PaddingValues(vertical = spacing.sm), modifier = Modifier.fillMaxWidth()) {
                SToggleRow(
                    title = stringResource(R.string.settings_auto_capture),
                    subtitle = stringResource(R.string.settings_auto_capture_body),
                    checked = state.settings.autoCapture,
                    onCheckedChange = viewModel::setAutoCapture,
                    glyph = Glyph.Scan,
                )
                SHairline(modifier = Modifier.padding(horizontal = spacing.lg))
                Column(modifier = Modifier.padding(horizontal = spacing.lg, vertical = spacing.md)) {
                    SText(
                        text = stringResource(R.string.settings_default_filter),
                        style = ScanlyTheme.typography.bodyStrong,
                        color = colors.ink,
                    )
                    Spacer(Modifier.height(spacing.sm))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    ) {
                        listOf(
                            FilterPreset.Auto to R.string.filter_auto,
                            FilterPreset.MagicColor to R.string.filter_magic,
                            FilterPreset.Grayscale to R.string.filter_gray,
                            FilterPreset.BlackAndWhite to R.string.filter_bw,
                            FilterPreset.ShadowFree to R.string.filter_shadow,
                            FilterPreset.Original to R.string.filter_original,
                        ).forEach { (preset, labelRes) ->
                            ThemePill(
                                label = stringResource(labelRes),
                                selected = state.settings.defaultFilter == preset,
                                onClick = { viewModel.setDefaultFilter(preset) },
                            )
                        }
                    }
                }
                SHairline(modifier = Modifier.padding(horizontal = spacing.lg))
                Column(modifier = Modifier.padding(horizontal = spacing.lg, vertical = spacing.md)) {
                    SText(
                        text = stringResource(R.string.settings_image_quality),
                        style = ScanlyTheme.typography.bodyStrong,
                        color = colors.ink,
                    )
                    Spacer(Modifier.height(spacing.sm))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    ) {
                        listOf(70, 80, 88, 95).forEach { quality ->
                            ThemePill(
                                label = quality.toString(),
                                selected = state.settings.jpegQuality == quality,
                                onClick = { viewModel.setJpegQuality(quality) },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(spacing.lg))

            SectionTitle(stringResource(R.string.settings_ocr))
            SCard(contentPadding = PaddingValues(vertical = spacing.sm), modifier = Modifier.fillMaxWidth()) {
                SToggleRow(
                    title = stringResource(R.string.settings_ocr_latin),
                    subtitle = stringResource(R.string.settings_ocr_latin_body),
                    checked = state.settings.ocrLatin,
                    onCheckedChange = viewModel::setOcrLatin,
                    glyph = Glyph.TextScan,
                )
                SHairline(modifier = Modifier.padding(horizontal = spacing.lg))
                SToggleRow(
                    title = stringResource(R.string.settings_ocr_devanagari),
                    checked = state.settings.ocrDevanagari,
                    onCheckedChange = viewModel::setOcrDevanagari,
                    glyph = Glyph.TextScan,
                )
                SHairline(modifier = Modifier.padding(horizontal = spacing.lg))
                SToggleRow(
                    title = stringResource(R.string.settings_ocr_chinese),
                    checked = state.settings.ocrChinese,
                    onCheckedChange = viewModel::setOcrChinese,
                    glyph = Glyph.TextScan,
                )
                SHairline(modifier = Modifier.padding(horizontal = spacing.lg))
                SToggleRow(
                    title = stringResource(R.string.settings_ocr_japanese),
                    checked = state.settings.ocrJapanese,
                    onCheckedChange = viewModel::setOcrJapanese,
                    glyph = Glyph.TextScan,
                )
                SHairline(modifier = Modifier.padding(horizontal = spacing.lg))
                SToggleRow(
                    title = stringResource(R.string.settings_ocr_arabic),
                    checked = state.settings.ocrArabic,
                    onCheckedChange = viewModel::setOcrArabic,
                    glyph = Glyph.TextScan,
                )
                SHairline(modifier = Modifier.padding(horizontal = spacing.lg))
                SToggleRow(
                    title = stringResource(R.string.settings_ocr_urdu),
                    checked = state.settings.ocrUrdu,
                    onCheckedChange = viewModel::setOcrUrdu,
                    glyph = Glyph.TextScan,
                )
                SHairline(modifier = Modifier.padding(horizontal = spacing.lg))
                SText(
                    text = stringResource(R.string.settings_ocr_unsupported_body),
                    style = ScanlyTheme.typography.caption,
                    color = colors.inkSecondary,
                    modifier = Modifier.padding(horizontal = spacing.lg, vertical = spacing.md),
                )
            }

            Spacer(Modifier.height(spacing.lg))

            SectionTitle(stringResource(R.string.settings_pdf))
            SCard(contentPadding = PaddingValues(vertical = spacing.sm), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(horizontal = spacing.lg, vertical = spacing.md)) {
                    SText(
                        text = stringResource(R.string.settings_pdf_page_size),
                        style = ScanlyTheme.typography.bodyStrong,
                        color = colors.ink,
                    )
                    Spacer(Modifier.height(spacing.sm))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    ) {
                        listOf(
                            PdfPageSize.A4 to R.string.pdf_size_a4,
                            PdfPageSize.Letter to R.string.pdf_size_letter,
                            PdfPageSize.FitToImage to R.string.pdf_size_fit,
                        ).forEach { (size, labelRes) ->
                            ThemePill(
                                label = stringResource(labelRes),
                                selected = state.settings.pdfPageSize == size,
                                onClick = { viewModel.setPdfPageSize(size) },
                            )
                        }
                    }
                }
                SHairline(modifier = Modifier.padding(horizontal = spacing.lg))
                Column(modifier = Modifier.padding(horizontal = spacing.lg, vertical = spacing.md)) {
                    SText(
                        text = stringResource(R.string.settings_pdf_quality),
                        style = ScanlyTheme.typography.bodyStrong,
                        color = colors.ink,
                    )
                    Spacer(Modifier.height(spacing.sm))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    ) {
                        listOf(
                            PdfQuality.High to R.string.pdf_quality_high,
                            PdfQuality.Balanced to R.string.pdf_quality_balanced,
                            PdfQuality.Small to R.string.pdf_quality_small,
                        ).forEach { (quality, labelRes) ->
                            ThemePill(
                                label = stringResource(labelRes),
                                selected = state.settings.pdfQuality == quality,
                                onClick = { viewModel.setPdfQuality(quality) },
                            )
                        }
                    }
                    Spacer(Modifier.height(spacing.xs))
                    SText(
                        text = stringResource(R.string.settings_pdf_quality_body),
                        style = ScanlyTheme.typography.caption,
                        color = colors.inkSecondary,
                    )
                }
            }

            Spacer(Modifier.height(spacing.lg))

            SectionTitle(stringResource(R.string.settings_privacy))
            SCard(contentPadding = PaddingValues(vertical = spacing.sm), modifier = Modifier.fillMaxWidth()) {
                SToggleRow(
                    title = stringResource(R.string.settings_app_lock),
                    subtitle = stringResource(R.string.settings_app_lock_body),
                    checked = state.settings.appLockEnabled,
                    glyph = Glyph.Lock,
                    onCheckedChange = { enabled ->
                        if (enabled) showSetPin = true else showDisablePin = true
                    },
                )
                SHairline(modifier = Modifier.padding(horizontal = spacing.lg))
                SText(
                    text = stringResource(R.string.settings_lock_note),
                    style = ScanlyTheme.typography.caption,
                    color = colors.inkSecondary,
                    modifier = Modifier.padding(horizontal = spacing.lg, vertical = spacing.md),
                )
            }

            Spacer(Modifier.height(spacing.lg))

            SectionTitle(stringResource(R.string.settings_storage))
            SCard(contentPadding = PaddingValues(vertical = spacing.sm), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(horizontal = spacing.lg, vertical = spacing.md)) {
                    SText(
                        text = stringResource(
                            R.string.settings_storage_used,
                            Formatting.fileSize(state.totalBytes),
                            state.documentCount,
                        ),
                        style = ScanlyTheme.typography.bodyStrong,
                        color = colors.ink,
                    )
                    Spacer(Modifier.height(2.dp))
                    SText(
                        text = stringResource(R.string.settings_privacy_note),
                        style = ScanlyTheme.typography.caption,
                        color = colors.inkSecondary,
                    )
                }
                SHairline(modifier = Modifier.padding(horizontal = spacing.lg))
                SListItem(
                    title = stringResource(R.string.settings_clear_cache),
                    glyph = Glyph.Trash,
                    onClick = viewModel::clearExportCache,
                )
                val message = state.message
                if (message != null) {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = spacing.lg, vertical = spacing.sm)
                            .clip(RoundedCornerShape(ScanlyTheme.radii.xs))
                            .background(colors.accentSoft)
                            .padding(spacing.md),
                    ) {
                        SText(
                            text = message,
                            style = ScanlyTheme.typography.caption,
                            color = colors.accent,
                        )
                    }
                }
            }

            Spacer(Modifier.height(spacing.lg))

            SectionTitle(stringResource(R.string.settings_about))
            SCard(contentPadding = PaddingValues(vertical = spacing.sm), modifier = Modifier.fillMaxWidth()) {
                SListItem(
                    title = stringResource(R.string.app_name),
                    subtitle = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                    glyph = Glyph.Info,
                    onClick = {},
                )
                SHairline(modifier = Modifier.padding(horizontal = spacing.lg))
                SListItem(
                    title = stringResource(R.string.settings_licences),
                    glyph = Glyph.Shield,
                    onClick = { showLicences = true },
                )
            }

            Spacer(Modifier.height(120.dp))
        }
    }

    if (showSetPin) {
        SInputDialog(
            title = stringResource(R.string.settings_set_pin),
            confirmLabel = stringResource(R.string.action_save),
            placeholder = stringResource(R.string.settings_pin_hint),
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            onConfirm = { pin ->
                viewModel.enableLock(pin)
                showSetPin = false
            },
            onDismiss = { showSetPin = false },
        )
    }

    if (showDisablePin) {
        SInputDialog(
            title = stringResource(R.string.settings_disable_pin),
            confirmLabel = stringResource(R.string.settings_lock_off),
            placeholder = stringResource(R.string.settings_pin_hint),
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            onConfirm = { pin ->
                viewModel.disableLock(pin)
                showDisablePin = false
            },
            onDismiss = { showDisablePin = false },
        )
    }

    if (showLicences) {
        SSheet(onDismiss = { showLicences = false }) {
            SText(
                text = stringResource(R.string.settings_licences),
                style = ScanlyTheme.typography.section,
                modifier = Modifier.padding(horizontal = spacing.xl),
            )
            Spacer(Modifier.height(spacing.xs))
            SText(
                text = stringResource(R.string.settings_licences_body),
                style = ScanlyTheme.typography.caption,
                color = colors.inkSecondary,
                modifier = Modifier.padding(horizontal = spacing.xl),
            )
            Spacer(Modifier.height(spacing.md))
            LicenceEntries.forEach { (name, licence) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.xl, vertical = spacing.xs),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    SText(
                        text = name,
                        style = ScanlyTheme.typography.body,
                        color = colors.ink,
                        modifier = Modifier.weight(1f),
                    )
                    SText(
                        text = licence,
                        style = ScanlyTheme.typography.caption,
                        color = colors.inkTertiary,
                    )
                }
            }
            Spacer(Modifier.height(spacing.lg))
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    SText(
        text = text,
        style = ScanlyTheme.typography.overline,
        color = ScanlyTheme.colors.inkTertiary,
        modifier = Modifier.padding(start = ScanlyTheme.spacing.xs, bottom = ScanlyTheme.spacing.sm),
    )
}

@Composable
private fun ThemePill(label: String, selected: Boolean, onClick: () -> Unit) {
    SPill(text = label, selected = selected, onClick = onClick)
}

/** Kept in sync with docs/OPEN_SOURCE_RESOURCES.md. */
private val LicenceEntries = listOf(
    "AndroidX / Jetpack Compose" to "Apache-2.0",
    "Kotlin coroutines" to "Apache-2.0",
    "CameraX" to "Apache-2.0",
    "Room" to "Apache-2.0",
    "DataStore" to "Apache-2.0",
    "WorkManager" to "Apache-2.0",
    "Biometric" to "Apache-2.0",
    "ML Kit text recognition" to "Google terms",
    "ML Kit barcode scanning" to "Google terms",
    "PDFBox-Android" to "Apache-2.0",
    "JUnit 4" to "EPL-1.0",
)
