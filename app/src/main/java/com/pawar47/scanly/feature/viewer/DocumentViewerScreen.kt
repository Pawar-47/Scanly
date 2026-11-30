package com.pawar47.scanly.feature.viewer

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pawar47.scanly.R
import com.pawar47.scanly.core.designsystem.ScanlyTheme
import com.pawar47.scanly.core.designsystem.components.Glyph
import com.pawar47.scanly.core.designsystem.components.SAlertDialog
import com.pawar47.scanly.core.designsystem.components.SBadge
import com.pawar47.scanly.core.designsystem.components.SEmptyState
import com.pawar47.scanly.core.designsystem.components.SGhostButton
import com.pawar47.scanly.core.designsystem.components.SIconButton
import com.pawar47.scanly.core.designsystem.components.SInputDialog
import com.pawar47.scanly.core.designsystem.components.SListItem
import com.pawar47.scanly.core.designsystem.components.SLoadingRing
import com.pawar47.scanly.core.designsystem.components.SLoadingState
import com.pawar47.scanly.core.designsystem.components.SPill
import com.pawar47.scanly.core.designsystem.components.SPrimaryButton
import com.pawar47.scanly.core.designsystem.components.SSheet
import com.pawar47.scanly.core.designsystem.components.SText
import com.pawar47.scanly.core.designsystem.components.ScanlyIcon
import com.pawar47.scanly.core.ui.FileImage
import com.pawar47.scanly.di.AppContainer
import com.pawar47.scanly.domain.model.DocumentPage
import com.pawar47.scanly.domain.model.Formatting
import kotlinx.coroutines.launch

/**
 * Document viewer: one page at a time, pinch to zoom, page navigation and the document
 * actions that do not belong on the library screen.
 */
@Composable
fun DocumentViewerScreen(
    container: AppContainer,
    documentId: Long,
    initialPageId: Long? = null,
    onBack: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenEditor: (Long?) -> Unit,
    viewModel: ViewerViewModel = viewModel(
        key = "viewer-$documentId",
        factory = ViewerViewModel.factory(container, documentId),
    ),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = ScanlyTheme.colors
    val spacing = ScanlyTheme.spacing
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var showActions by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showAddTag by remember { mutableStateOf(false) }
    var confirmTrash by remember { mutableStateOf(false) }
    var deletePageId by remember { mutableStateOf<Long?>(null) }
    var selectedPageId by remember(initialPageId) { mutableStateOf(initialPageId) }

    val document = state.document

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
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
            Column(modifier = Modifier.weight(1f)) {
                SText(
                    text = document?.title ?: stringResource(R.string.state_loading),
                    style = ScanlyTheme.typography.bodyStrong,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (document != null) {
                    SText(
                        text = "${Formatting.pageCountLabel(document.pageCount)} · ${Formatting.fileSize(document.sizeBytes)}",
                        style = ScanlyTheme.typography.caption,
                        color = colors.inkTertiary,
                        maxLines = 1,
                    )
                }
            }
            SIconButton(
                glyph = Glyph.More,
                contentDescription = stringResource(R.string.cd_more),
                onClick = { showActions = true },
            )
        }

        val notice = state.notice
        if (notice != null) {
            val noticeText = when (notice) {
                ViewerNotice.PdfReady -> stringResource(
                    R.string.viewer_pdf_ready,
                    Formatting.fileSize(state.pdfBytes),
                )
                ViewerNotice.PdfFailed -> stringResource(R.string.viewer_pdf_failed)
                ViewerNotice.PdfCancelled -> stringResource(R.string.viewer_pdf_cancelled)
                ViewerNotice.DocxReady -> stringResource(R.string.viewer_word_ready)
                ViewerNotice.DocxFailed -> stringResource(R.string.viewer_word_failed)
                ViewerNotice.DocxCancelled -> stringResource(R.string.viewer_word_cancelled)
                ViewerNotice.OcrReady -> stringResource(R.string.viewer_ocr_ready)
                ViewerNotice.OcrEmpty -> stringResource(R.string.viewer_ocr_empty)
                ViewerNotice.OcrUnsupported -> stringResource(R.string.viewer_ocr_unsupported)
                ViewerNotice.Copied -> stringResource(R.string.viewer_copied)
            }
            val problem = notice == ViewerNotice.PdfFailed ||
                notice == ViewerNotice.DocxFailed ||
                notice == ViewerNotice.OcrEmpty ||
                notice == ViewerNotice.OcrUnsupported
            SText(
                text = noticeText,
                style = ScanlyTheme.typography.caption,
                color = if (problem) colors.danger else colors.accent,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.page, vertical = spacing.xxs)
                    .pointerInput(notice) { detectTapGestures { viewModel.clearNotice() } },
            )
            // A failure and a cancellation are both recoverable, and a retry is one tap: the export
            // runs again with the same settings the user already chose.
            if (notice == ViewerNotice.PdfFailed ||
                notice == ViewerNotice.DocxFailed ||
                notice == ViewerNotice.PdfCancelled ||
                notice == ViewerNotice.DocxCancelled
            ) {
                SText(
                    text = stringResource(R.string.action_retry),
                    style = ScanlyTheme.typography.caption,
                    color = colors.accent,
                    modifier = Modifier
                        .padding(horizontal = spacing.page)
                        .pointerInput(notice) { detectTapGestures { viewModel.retryExport() } },
                )
            }
        }

        when {
            state.loading -> SLoadingState()
            document == null -> SEmptyState(
                glyph = Glyph.Warning,
                title = stringResource(R.string.state_error_title),
                body = stringResource(R.string.documents_no_results_body),
                actionLabel = stringResource(R.string.nav_documents),
                onAction = onOpenLibrary,
            )
            state.pages.isEmpty() -> SEmptyState(
                glyph = Glyph.Page,
                title = stringResource(R.string.home_empty_title),
                body = stringResource(R.string.documents_empty_body),
                actionLabel = stringResource(R.string.nav_documents),
                onAction = onOpenLibrary,
            )
            else -> {
                val pagerState = rememberPagerState(pageCount = { state.pages.size })
                LaunchedEffect(initialPageId, state.pages) {
                    val targetIndex = initialPageId?.let { pageId ->
                        state.pages.indexOfFirst { it.id == pageId }
                    } ?: -1
                    if (targetIndex >= 0) pagerState.scrollToPage(targetIndex)
                    selectedPageId = state.pages.getOrNull(pagerState.currentPage)?.id
                }
                LaunchedEffect(pagerState.currentPage, state.pages) {
                    selectedPageId = state.pages.getOrNull(pagerState.currentPage)?.id
                }
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = spacing.md),
                ) { index ->
                    val page = state.pages[index]
                    ZoomablePage(
                        page = page,
                        onLongPress = { deletePageId = page.id },
                        onTapLine = { x, y -> viewModel.selectLine(page.id, x, y) },
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = spacing.lg, vertical = spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    SBadge(
                        text = stringResource(
                            R.string.viewer_page_of,
                            (pagerState.currentPage + 1).coerceAtMost(state.pages.size),
                            state.pages.size,
                        ),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (state.exportingPdf || state.exportingDocx || state.recognising) {
                            SLoadingRing(size = 18.dp, modifier = Modifier.padding(end = spacing.sm))
                        }
                        if (state.exportingPdf || state.exportingDocx) {
                            SIconButton(
                                glyph = Glyph.Close,
                                contentDescription = stringResource(R.string.viewer_cancel_export),
                                onClick = viewModel::cancelExport,
                            )
                            Spacer(Modifier.width(spacing.xs))
                        }
                        SIconButton(
                            glyph = Glyph.Pdf,
                            contentDescription = stringResource(R.string.viewer_export_pdf),
                            enabled = !state.exportingPdf && !state.exportingDocx,
                            onClick = viewModel::exportPdf,
                        )
                        Spacer(Modifier.width(spacing.xs))
                        SIconButton(
                            glyph = Glyph.Crop,
                            contentDescription = stringResource(R.string.editor_open),
                            onClick = { onOpenEditor(selectedPageId) },
                        )
                        Spacer(Modifier.width(spacing.xs))
                        SIconButton(
                            glyph = if (document.favourite) Glyph.StarFilled else Glyph.Star,
                            contentDescription = stringResource(
                                if (document.favourite) R.string.action_unfavourite else R.string.action_favourite,
                            ),
                            tint = if (document.favourite) colors.amber else colors.ink,
                            onClick = { viewModel.setFavourite(!document.favourite) },
                        )
                        Spacer(Modifier.width(spacing.xs))
                        SIconButton(
                            glyph = Glyph.Share,
                            contentDescription = stringResource(R.string.action_share),
                            onClick = { scope.launch { container.share.sharePages(document, state.pages) } },
                        )
                    }
                }
            }
        }
    }

    if (showActions && document != null) {
        SSheet(onDismiss = { showActions = false }) {
            SText(
                text = document.title,
                style = ScanlyTheme.typography.section,
                modifier = Modifier.padding(horizontal = ScanlyTheme.spacing.xl),
            )
            Spacer(Modifier.height(ScanlyTheme.spacing.sm))
            if (document.tags.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = ScanlyTheme.spacing.xl),
                    horizontalArrangement = Arrangement.spacedBy(ScanlyTheme.spacing.sm),
                ) {
                    document.tags.forEach { tag ->
                        SPill(
                            text = tag,
                            selected = true,
                            onClick = { viewModel.removeTag(tag) },
                        )
                    }
                }
                Spacer(Modifier.height(ScanlyTheme.spacing.xs))
                SText(
                    text = stringResource(R.string.viewer_tag_hint),
                    style = ScanlyTheme.typography.caption,
                    color = colors.inkTertiary,
                    modifier = Modifier.padding(horizontal = ScanlyTheme.spacing.xl),
                )
                Spacer(Modifier.height(ScanlyTheme.spacing.sm))
            }
            SListItem(
                title = stringResource(R.string.viewer_add_tag),
                glyph = Glyph.Plus,
                onClick = {
                    showActions = false
                    showAddTag = true
                },
            )
            SListItem(
                title = stringResource(R.string.editor_open),
                glyph = Glyph.Crop,
                onClick = {
                    showActions = false
                    onOpenEditor(selectedPageId)
                },
            )
            SListItem(
                title = stringResource(R.string.viewer_export_pdf),
                subtitle = when {
                    state.exportingPdf -> stringResource(R.string.viewer_exporting)
                    document.pdfPath != null -> stringResource(R.string.viewer_pdf_exists)
                    else -> null
                },
                glyph = Glyph.Pdf,
                enabled = state.pages.isNotEmpty() && !state.exportingPdf && !state.exportingDocx,
                onClick = {
                    showActions = false
                    viewModel.exportPdf()
                },
            )
            SListItem(
                title = stringResource(R.string.viewer_export_pdf_watermark),
                subtitle = stringResource(R.string.viewer_export_pdf_watermark_body),
                glyph = Glyph.Pdf,
                enabled = state.pages.isNotEmpty() && !state.exportingPdf && !state.exportingDocx,
                onClick = {
                    showActions = false
                    viewModel.exportPdfWithWatermark()
                },
            )
            SListItem(
                title = stringResource(R.string.viewer_export_word),
                subtitle = if (state.exportingDocx) stringResource(R.string.viewer_exporting_word) else null,
                glyph = Glyph.TextScan,
                enabled = state.pages.isNotEmpty() && !state.exportingPdf && !state.exportingDocx,
                onClick = {
                    showActions = false
                    viewModel.exportDocx()
                },
            )
            SListItem(
                title = stringResource(R.string.viewer_recognise_text),
                subtitle = if (state.recognising) {
                    stringResource(R.string.viewer_recognising)
                } else {
                    stringResource(R.string.viewer_recognise_text_body)
                },
                glyph = Glyph.TextScan,
                enabled = state.pages.isNotEmpty() && !state.recognising,
                onClick = {
                    showActions = false
                    viewModel.recogniseText()
                },
            )
            SListItem(
                title = stringResource(R.string.viewer_invoice),
                subtitle = stringResource(R.string.viewer_invoice_body),
                glyph = Glyph.Receipt,
                enabled = state.pages.isNotEmpty(),
                onClick = {
                    showActions = false
                    viewModel.showInvoiceFields()
                },
            )
            SListItem(
                title = stringResource(R.string.action_rename),
                glyph = Glyph.Rename,
                onClick = {
                    showActions = false
                    showRename = true
                },
            )
            SListItem(
                title = stringResource(R.string.action_share),
                glyph = Glyph.Share,
                onClick = {
                    showActions = false
                    scope.launch { container.share.sharePages(document, state.pages) }
                },
            )
            SListItem(
                title = stringResource(
                    if (document.favourite) R.string.action_unfavourite else R.string.action_favourite,
                ),
                glyph = if (document.favourite) Glyph.StarFilled else Glyph.Star,
                onClick = {
                    viewModel.setFavourite(!document.favourite)
                    showActions = false
                },
            )
            SListItem(
                title = stringResource(R.string.action_delete),
                glyph = Glyph.Trash,
                tint = colors.danger,
                onClick = {
                    showActions = false
                    confirmTrash = true
                },
            )
            Spacer(Modifier.height(ScanlyTheme.spacing.sm))
        }
    }

    if (showAddTag) {
        SInputDialog(
            title = stringResource(R.string.viewer_add_tag),
            confirmLabel = stringResource(R.string.action_save),
            placeholder = stringResource(R.string.viewer_tag_placeholder),
            onConfirm = { tag -> viewModel.addTag(tag) },
            onDismiss = { showAddTag = false },
        )
    }

    if (showRename && document != null) {
        SInputDialog(
            title = stringResource(R.string.action_rename),
            confirmLabel = stringResource(R.string.action_save),
            initialValue = document.title,
            onConfirm = { title -> viewModel.rename(title) },
            onDismiss = { showRename = false },
        )
    }

    if (confirmTrash) {
        SAlertDialog(
            title = stringResource(R.string.viewer_delete_document_title),
            message = stringResource(R.string.viewer_delete_document_body),
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
            onConfirm = {
                viewModel.moveToTrash {
                    confirmTrash = false
                    onOpenLibrary()
                }
            },
            onDismiss = { confirmTrash = false },
        )
    }

    val targetPageId = deletePageId
    if (targetPageId != null) {
        SAlertDialog(
            title = stringResource(R.string.viewer_delete_page_title),
            message = stringResource(R.string.viewer_delete_page_body),
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
            onConfirm = {
                viewModel.deletePage(targetPageId)
                deletePageId = null
            },
            onDismiss = { deletePageId = null },
        )
    }

    val invoice = state.invoice
    if (invoice != null) {
        SSheet(onDismiss = viewModel::clearInvoiceFields) {
            SText(
                text = stringResource(R.string.viewer_invoice_title),
                style = ScanlyTheme.typography.section,
                modifier = Modifier.padding(horizontal = spacing.xl),
            )
            Spacer(Modifier.height(spacing.sm))
            if (invoice.isEmpty) {
                SText(
                    text = stringResource(R.string.viewer_invoice_empty),
                    style = ScanlyTheme.typography.caption,
                    color = colors.inkSecondary,
                    modifier = Modifier.padding(horizontal = spacing.xl),
                )
            } else {
                InvoiceRow(stringResource(R.string.invoice_number), invoice.number)
                InvoiceRow(stringResource(R.string.invoice_date), invoice.date)
                InvoiceRow(
                    stringResource(R.string.invoice_total),
                    listOfNotNull(invoice.currency, invoice.total).joinToString(" "),
                )
            }
            Spacer(Modifier.height(spacing.lg))
        }
    }

    val lineText = state.lineText
    if (lineText.isNotEmpty()) {
        SSheet(onDismiss = viewModel::closeLine) {
            SText(
                text = stringResource(R.string.viewer_line_title),
                style = ScanlyTheme.typography.section,
                modifier = Modifier.padding(horizontal = spacing.xl),
            )
            Spacer(Modifier.height(spacing.sm))
            SText(
                text = lineText,
                style = ScanlyTheme.typography.body,
                color = colors.inkSecondary,
                modifier = Modifier.padding(horizontal = spacing.xl),
            )
            Spacer(Modifier.height(spacing.lg))
            SPrimaryButton(
                text = stringResource(R.string.ocr_copy),
                onClick = {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(
                        ClipData.newPlainText(
                            context.getString(R.string.viewer_line_title),
                            lineText,
                        ),
                    )
                    viewModel.notifyCopied()
                    viewModel.closeLine()
                },
            )
            Spacer(Modifier.height(spacing.md))
        }
    }

    val recognisedText = state.recognisedText
    if (recognisedText.isNotEmpty()) {
        SSheet(onDismiss = viewModel::closeText) {
            SText(
                text = stringResource(R.string.ocr_sheet_title),
                style = ScanlyTheme.typography.section,
                modifier = Modifier.padding(horizontal = spacing.xl),
            )
            Spacer(Modifier.height(spacing.sm))
            SText(
                text = recognisedText,
                style = ScanlyTheme.typography.body,
                color = colors.inkSecondary,
                modifier = Modifier
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = spacing.xl),
            )
            Spacer(Modifier.height(spacing.lg))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.xl),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SGhostButton(
                    text = stringResource(R.string.ocr_share),
                    onClick = viewModel::shareText,
                    tint = colors.inkSecondary,
                )
                Spacer(Modifier.width(spacing.sm))
                SPrimaryButton(
                    text = stringResource(R.string.ocr_copy),
                    onClick = {
                        val clipboard = context.getSystemService(ClipboardManager::class.java)
                        clipboard?.setPrimaryClip(
                            ClipData.newPlainText(
                                context.getString(R.string.ocr_sheet_title),
                                recognisedText,
                            ),
                        )
                        viewModel.notifyCopied()
                        viewModel.closeText()
                    },
                )
            }
            Spacer(Modifier.height(spacing.lg))
        }
    }
}

@Composable
private fun ZoomablePage(
    page: DocumentPage,
    onLongPress: () -> Unit,
    onTapLine: (Float, Float) -> Unit,
) {
    var scale by remember(page.id) { mutableFloatStateOf(1f) }
    var offset by remember(page.id) { mutableStateOf(Offset.Zero) }
    val shape = RoundedCornerShape(ScanlyTheme.radii.sm)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = ScanlyTheme.spacing.xs)
            .clip(shape)
            .pointerInput(page.id) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val next = (scale * zoom).coerceIn(1f, 6f)
                    scale = next
                    offset = if (next > 1.01f) offset + pan else Offset.Zero
                }
            }
            .pointerInput(page.id, scale) {
                detectTapGestures(
                    onLongPress = { onLongPress() },
                    onTap = { position ->
                        val viewWidth = size.width.toFloat()
                        val viewHeight = size.height.toFloat()
                        val aspect = if (page.height <= 0) 0f else page.width.toFloat() / page.height
                        if (viewWidth <= 0f || viewHeight <= 0f || aspect <= 0f) {
                            return@detectTapGestures
                        }
                        // The page is drawn with a zoom and a pan on top of the fitted rect, so the tap
                        // is undone through that transform first: `graphicsLayer` scales about the
                        // layer's centre and then translates, and the inverse is the same in reverse.
                        val centreX = viewWidth / 2f
                        val centreY = viewHeight / 2f
                        val zoom = scale.coerceAtLeast(1f)
                        val pointX = centreX + (position.x - offset.x - centreX) / zoom
                        val pointY = centreY + (position.y - offset.y - centreY) / zoom

                        val viewAspect = viewWidth / viewHeight
                        val imageWidth = if (aspect > viewAspect) viewWidth else viewHeight * aspect
                        val imageHeight = if (aspect > viewAspect) viewWidth / aspect else viewHeight
                        val left = (viewWidth - imageWidth) / 2f
                        val top = (viewHeight - imageHeight) / 2f
                        if (pointX < left || pointX > left + imageWidth) {
                            return@detectTapGestures
                        }
                        if (pointY < top || pointY > top + imageHeight) {
                            return@detectTapGestures
                        }
                        onTapLine(
                            ((pointX - left) / imageWidth).coerceIn(0f, 1f),
                            ((pointY - top) / imageHeight).coerceIn(0f, 1f),
                        )
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        FileImage(
            path = page.displayPath,
            // The page is a long-press target, so it is a control without a visible name: without
            // a description TalkBack announces it as an unlabelled image.
            contentDescription = stringResource(R.string.cd_document_page),
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
            maxDimension = 2048,
            contentScale = ContentScale.Fit,
            shape = shape,
        )
    }
}


@Composable
private fun InvoiceRow(label: String, value: String?) {
    if (value == null) return
    val colors = ScanlyTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = ScanlyTheme.spacing.xl,
                vertical = ScanlyTheme.spacing.xs,
            ),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        SText(
            text = label,
            style = ScanlyTheme.typography.caption,
            color = colors.inkSecondary,
        )
        SText(
            text = value,
            style = ScanlyTheme.typography.bodyStrong,
            color = colors.ink,
        )
    }
}
