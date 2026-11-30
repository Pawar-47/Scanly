package com.pawar47.scanly.feature.tools

import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pawar47.scanly.R
import com.pawar47.scanly.core.designsystem.ScanlyTheme
import com.pawar47.scanly.core.designsystem.components.Glyph
import com.pawar47.scanly.core.designsystem.components.SCard
import com.pawar47.scanly.core.designsystem.components.SGhostButton
import com.pawar47.scanly.core.designsystem.components.SHairline
import com.pawar47.scanly.core.designsystem.components.SInputDialog
import com.pawar47.scanly.core.designsystem.components.SListItem
import com.pawar47.scanly.core.designsystem.components.SLoadingRing
import com.pawar47.scanly.core.designsystem.components.SPrimaryButton
import com.pawar47.scanly.core.designsystem.components.SSheet
import com.pawar47.scanly.core.designsystem.components.SText
import com.pawar47.scanly.di.AppContainer

/**
 * Tools hub.
 *
 * Each row is a working pipeline, not a shortcut to a placeholder: importing files, one PDF from
 * many photos, page-level PDF work (merge, reorder, extract, rotate, split), reading codes from a
 * still image, and finding documents whose first page is byte-identical. Tools that are not built
 * yet are simply absent, and the screen says what happens to the data.
 */
@Composable
fun ToolsScreen(
    container: AppContainer,
    onScan: () -> Unit,
    onOpenDocument: (Long) -> Unit,
    viewModel: ToolsViewModel = viewModel(factory = ToolsViewModel.factory(container)),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = ScanlyTheme.colors
    val spacing = ScanlyTheme.spacing
    val context = LocalContext.current

    var showLiveScanner by remember { mutableStateOf(false) }
    var showSmartScan by remember { mutableStateOf(false) }
    var showPdfSpec by remember { mutableStateOf(false) }

    if (showLiveScanner) {
        BarcodeLiveScreen(
            reader = container.barcodeReader,
            onBack = { showLiveScanner = false },
        )
        return
    }

    if (showSmartScan) {
        SmartScanScreen(
            container = container,
            onBack = { showSmartScan = false },
            onImported = { documentId ->
                showSmartScan = false
                onOpenDocument(documentId)
            },
        )
        return
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris -> viewModel.importFiles(uris) }

    val barcodeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let(viewModel::readBarcode) }

    val batchPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris -> viewModel.imagesToPdf(uris) }

    val pdfPagesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris -> viewModel.openPdfPages(uris) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = spacing.page),
    ) {
        Spacer(Modifier.height(spacing.md))

        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SText(
                text = stringResource(R.string.tools_title),
                style = ScanlyTheme.typography.title,
                color = colors.ink,
                modifier = Modifier.weight(1f),
            )
            if (state.busy) SLoadingRing(size = 20.dp)
        }

        Spacer(Modifier.height(spacing.section))

        ToolsSectionTitle(stringResource(R.string.tools_capture_section))
        SCard(contentPadding = PaddingValues(vertical = spacing.sm), modifier = Modifier.fillMaxWidth()) {
            SListItem(
                title = stringResource(R.string.tools_scan_title),
                subtitle = stringResource(R.string.tools_scan_body),
                glyph = Glyph.Scan,
                onClick = onScan,
            )
            SHairline(modifier = Modifier.padding(horizontal = spacing.lg))
            SListItem(
                title = stringResource(R.string.tools_import_title),
                subtitle = stringResource(R.string.tools_import_body),
                glyph = Glyph.Import,
                enabled = !state.busy,
                onClick = { importLauncher.launch(arrayOf("image/*", "application/pdf")) },
            )
            SHairline(modifier = Modifier.padding(horizontal = spacing.lg))
            // The trained-model path, kept beside the app's own viewfinder rather than replacing it.
            SListItem(
                title = stringResource(R.string.tools_smart_scan_title),
                subtitle = stringResource(R.string.tools_smart_scan_body),
                glyph = Glyph.Camera,
                enabled = !state.busy,
                onClick = { showSmartScan = true },
            )
        }

        Spacer(Modifier.height(spacing.lg))

        ToolsSectionTitle(stringResource(R.string.tools_utilities_section))
        SCard(contentPadding = PaddingValues(vertical = spacing.sm), modifier = Modifier.fillMaxWidth()) {
            SListItem(
                title = stringResource(R.string.tools_barcode_live),
                subtitle = stringResource(R.string.tools_barcode_live_body),
                glyph = Glyph.Camera,
                enabled = !state.busy,
                onClick = { showLiveScanner = true },
            )
            SHairline(modifier = Modifier.padding(horizontal = spacing.lg))
            SListItem(
                title = stringResource(R.string.tools_barcode),
                subtitle = stringResource(R.string.tools_barcode_body),
                glyph = Glyph.Qr,
                enabled = !state.busy,
                onClick = { barcodeLauncher.launch(arrayOf("image/*")) },
            )
            SHairline(modifier = Modifier.padding(horizontal = spacing.lg))
            SListItem(
                title = stringResource(R.string.tools_batch_pdf),
                subtitle = stringResource(R.string.tools_batch_pdf_body),
                glyph = Glyph.Merge,
                enabled = !state.busy,
                onClick = { batchPdfLauncher.launch(arrayOf("image/*")) },
            )
            SHairline(modifier = Modifier.padding(horizontal = spacing.lg))
            SListItem(
                title = stringResource(R.string.tools_pdf_pages),
                subtitle = stringResource(R.string.tools_pdf_pages_body),
                glyph = Glyph.Layers,
                enabled = !state.busy,
                onClick = { pdfPagesLauncher.launch(arrayOf("application/pdf")) },
            )
            SHairline(modifier = Modifier.padding(horizontal = spacing.lg))
            SListItem(
                title = stringResource(R.string.tools_duplicates),
                subtitle = stringResource(R.string.tools_duplicates_body),
                glyph = Glyph.Duplicate,
                enabled = !state.busy,
                onClick = viewModel::findDuplicates,
            )
        }

        val notice = state.notice
        if (notice != null) {
            Spacer(Modifier.height(spacing.md))
            SText(
                text = noticeText(notice, state.scanned),
                style = ScanlyTheme.typography.caption,
                color = if (notice == ToolsNotice.ImportFailed || notice == ToolsNotice.PdfFailed ||
                    notice == ToolsNotice.NoCodes || notice == ToolsNotice.BarcodeUnreadable ||
                    notice == ToolsNotice.PdfPagesFailed ||
                    notice == ToolsNotice.PdfPagesUnreadable ||
                    notice == ToolsNotice.PdfPagesBadSelection
                ) {
                    colors.danger
                } else {
                    colors.accent
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.xs),
            )
        }

        Spacer(Modifier.height(spacing.lg))
        SText(
            text = stringResource(R.string.tools_privacy_note),
            style = ScanlyTheme.typography.caption,
            color = colors.inkTertiary,
            modifier = Modifier.padding(horizontal = spacing.xs),
        )

        Spacer(Modifier.height(120.dp))
    }

    if (state.codes.isNotEmpty()) {
        SSheet(onDismiss = viewModel::clearCodes) {
            SText(
                text = stringResource(R.string.tools_codes_title),
                style = ScanlyTheme.typography.section,
                modifier = Modifier.padding(horizontal = spacing.xl),
            )
            Spacer(Modifier.height(spacing.sm))
            state.codes.forEach { code ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.xl, vertical = spacing.sm),
                ) {
                    SText(
                        text = code.format,
                        style = ScanlyTheme.typography.overline,
                        color = colors.inkTertiary,
                    )
                    SText(
                        text = code.value,
                        style = ScanlyTheme.typography.body,
                        color = colors.ink,
                    )
                    Spacer(Modifier.height(spacing.xs))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        SGhostButton(
                            text = stringResource(R.string.action_copy),
                            tint = colors.inkSecondary,
                            onClick = {
                                val clipboard = context.getSystemService(ClipboardManager::class.java)
                                clipboard?.setPrimaryClip(
                                    ClipData.newPlainText(code.format, code.value),
                                )
                                viewModel.notifyCopied()
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(spacing.lg))
        }
    }

    if (state.groups.isNotEmpty()) {
        SSheet(onDismiss = viewModel::clearGroups) {
            SText(
                text = stringResource(R.string.tools_found_duplicates, state.groups.size),
                style = ScanlyTheme.typography.section,
                modifier = Modifier.padding(horizontal = spacing.xl),
            )
            Spacer(Modifier.height(spacing.sm))
            state.groups.forEach { group ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.xl, vertical = spacing.sm),
                ) {
                    SText(
                        text = group.first().title,
                        style = ScanlyTheme.typography.bodyStrong,
                        color = colors.ink,
                    )
                    SText(
                        text = stringResource(R.string.tools_duplicates_group, group.size),
                        style = ScanlyTheme.typography.caption,
                        color = colors.inkSecondary,
                    )
                    Spacer(Modifier.height(spacing.xs))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        SGhostButton(
                            text = stringResource(R.string.tools_open),
                            tint = colors.inkSecondary,
                            onClick = {
                                viewModel.clearGroups()
                                onOpenDocument(group.first().id)
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(spacing.md))
            SPrimaryButton(
                text = stringResource(R.string.tools_trash_extras),
                onClick = viewModel::trashExtras,
                modifier = Modifier.padding(horizontal = spacing.xl),
            )
            Spacer(Modifier.height(spacing.lg))
        }
    }

    val pdfSources = state.pdfSources
    if (pdfSources.isNotEmpty()) {
        SSheet(onDismiss = viewModel::clearPdfSources) {
            SText(
                text = stringResource(R.string.tools_pdf_pages),
                style = ScanlyTheme.typography.section,
                modifier = Modifier.padding(horizontal = spacing.xl),
            )
            Spacer(Modifier.height(spacing.sm))
            SText(
                text = if (pdfSources.size == 1) {
                    stringResource(
                        R.string.tools_pdf_single_source,
                        pdfSources.first().name,
                        pdfSources.first().pageCount,
                    )
                } else {
                    stringResource(
                        R.string.tools_pdf_multi_source,
                        pdfSources.size,
                        pdfSources.sumOf { it.pageCount },
                    )
                },
                style = ScanlyTheme.typography.caption,
                color = colors.inkSecondary,
                modifier = Modifier.padding(horizontal = spacing.xl),
            )

            if (pdfSources.size == 1) {
                Spacer(Modifier.height(spacing.md))
                SGhostButton(
                    text = stringResource(R.string.tools_pdf_pages_spec_label, state.pdfSpec),
                    onClick = { showPdfSpec = true },
                    modifier = Modifier.padding(horizontal = spacing.xl),
                    enabled = !state.busy,
                    tint = colors.accent,
                )
                SGhostButton(
                    text = stringResource(R.string.tools_pdf_split),
                    onClick = viewModel::splitPdfPages,
                    modifier = Modifier.padding(horizontal = spacing.xl),
                    enabled = !state.busy,
                    tint = colors.inkSecondary,
                )
            }

            Spacer(Modifier.height(spacing.sm))
            SGhostButton(
                text = stringResource(R.string.tools_pdf_rotation_label, state.pdfRotation),
                onClick = viewModel::cyclePdfRotation,
                modifier = Modifier.padding(horizontal = spacing.xl),
                enabled = !state.busy,
                tint = colors.inkSecondary,
            )

            Spacer(Modifier.height(spacing.md))
            SPrimaryButton(
                text = if (pdfSources.size == 1) {
                    stringResource(R.string.tools_pdf_write)
                } else {
                    stringResource(R.string.tools_pdf_merge)
                },
                onClick = viewModel::writePdfPages,
                modifier = Modifier.padding(horizontal = spacing.xl),
                enabled = !state.busy,
                loading = state.busy,
            )
            Spacer(Modifier.height(spacing.lg))
        }
    }

    if (showPdfSpec) {
        SInputDialog(
            title = stringResource(R.string.tools_pdf_pages_spec),
            confirmLabel = stringResource(R.string.action_done),
            initialValue = state.pdfSpec,
            placeholder = stringResource(R.string.tools_pdf_pages_hint),
            onConfirm = { value ->
                viewModel.setPdfSpec(value)
                showPdfSpec = false
            },
            onDismiss = { showPdfSpec = false },
        )
    }
}

@Composable
private fun ToolsSectionTitle(text: String) {
    SText(
        text = text,
        style = ScanlyTheme.typography.overline,
        color = ScanlyTheme.colors.inkTertiary,
        modifier = Modifier.padding(start = ScanlyTheme.spacing.xs, bottom = ScanlyTheme.spacing.sm),
    )
}

@Composable
private fun noticeText(notice: ToolsNotice, scanned: Int): String = when (notice) {
    ToolsNotice.DuplicatesFound -> stringResource(R.string.tools_duplicates_scanned, scanned)
    ToolsNotice.NoDuplicates -> stringResource(R.string.tools_no_duplicates, scanned)
    ToolsNotice.DuplicatesTrashed -> stringResource(R.string.tools_duplicates_trashed)
    ToolsNotice.Imported -> stringResource(R.string.tools_imported)
    ToolsNotice.ImportFailed -> stringResource(R.string.tools_import_failed)
    ToolsNotice.PdfShared -> stringResource(R.string.tools_pdf_shared)
    ToolsNotice.PdfFailed -> stringResource(R.string.tools_pdf_failed)
    ToolsNotice.CodesFound -> stringResource(R.string.tools_codes_title)
    ToolsNotice.NoCodes -> stringResource(R.string.tools_no_codes)
    ToolsNotice.BarcodeUnreadable -> stringResource(R.string.tools_barcode_unreadable)
    ToolsNotice.PdfPagesShared -> stringResource(R.string.tools_pdf_shared)
    ToolsNotice.PdfPagesSplit -> stringResource(R.string.tools_pdf_split_shared)
    ToolsNotice.PdfPagesFailed -> stringResource(R.string.tools_pdf_failed)
    ToolsNotice.PdfPagesUnreadable -> stringResource(R.string.tools_pdf_unreadable)
    ToolsNotice.PdfPagesBadSelection -> stringResource(R.string.tools_pdf_bad_selection)
    ToolsNotice.Copied -> stringResource(R.string.viewer_copied)
}
