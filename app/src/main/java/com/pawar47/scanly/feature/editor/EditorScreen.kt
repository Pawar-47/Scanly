package com.pawar47.scanly.feature.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pawar47.scanly.R
import com.pawar47.scanly.core.designsystem.ScanlyTheme
import com.pawar47.scanly.core.designsystem.components.Glyph
import com.pawar47.scanly.core.designsystem.components.SAlertDialog
import com.pawar47.scanly.core.designsystem.components.SEmptyState
import com.pawar47.scanly.core.designsystem.components.SGhostButton
import com.pawar47.scanly.core.designsystem.components.SIconButton
import com.pawar47.scanly.core.designsystem.components.SInputDialog
import com.pawar47.scanly.core.designsystem.components.SLoadingRing
import com.pawar47.scanly.core.designsystem.components.SLoadingState
import com.pawar47.scanly.core.designsystem.components.SListItem
import com.pawar47.scanly.core.designsystem.components.SPill
import com.pawar47.scanly.core.designsystem.components.SPrimaryButton
import com.pawar47.scanly.core.designsystem.components.SSheet
import com.pawar47.scanly.core.designsystem.components.SText
import com.pawar47.scanly.core.ui.FileImage
import com.pawar47.scanly.core.ui.rememberFileBitmap
import com.pawar47.scanly.di.AppContainer
import com.pawar47.scanly.domain.model.FilterPreset
import com.pawar47.scanly.domain.model.Highlight
import com.pawar47.scanly.domain.model.InkStroke
import com.pawar47.scanly.domain.model.PageEdits
import com.pawar47.scanly.domain.model.PointF2
import com.pawar47.scanly.domain.model.Quad
import com.pawar47.scanly.domain.model.Redaction
import com.pawar47.scanly.domain.model.SignaturePlacement
import com.pawar47.scanly.domain.model.TextNote
import com.pawar47.scanly.feature.signature.SignaturePadScreen
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class EditorMode { Crop, Enhance, Sign, Annotate }

/** What a drag on the annotate surface produces. */
private enum class AnnotationTool { Highlight, Pen, Text, Redact }

/**
 * The document editor.
 *
 * Crop works on the untouched original with four draggable corner handles; Enhance shows a
 * live preview rendered through the same pipeline that saves the page. Nothing is written back
 * until Save, and leaving with unsaved work asks first.
 */
@Composable
fun EditorScreen(
    container: AppContainer,
    documentId: Long,
    initialPageId: Long? = null,
    onBack: () -> Unit,
    viewModel: EditorViewModel = viewModel(
        key = "editor-$documentId-$initialPageId",
        factory = EditorViewModel.factory(container, documentId, initialPageId),
    ),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = ScanlyTheme.colors
    val spacing = ScanlyTheme.spacing
    val scope = rememberCoroutineScope()

    var mode by remember { mutableStateOf(EditorMode.Crop) }
    var comparing by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var showPageActions by remember { mutableStateOf(false) }
    var confirmDeletePage by remember { mutableStateOf(false) }
    var showSignatures by remember { mutableStateOf(false) }
    var showPad by remember { mutableStateOf(false) }
    var annotationTool by remember { mutableStateOf(AnnotationTool.Highlight) }
    var showTextNote by remember { mutableStateOf(false) }

    if (showPad) {
        SignaturePadScreen(
            signatures = container.signatures,
            onSaved = { signatureId ->
                showPad = false
                mode = EditorMode.Sign
                viewModel.addSignature(signatureId)
                viewModel.refreshSignatures()
            },
            onBack = { showPad = false },
        )
        return
    }

    val requestBack: () -> Unit = {
        if (state.dirty) confirmDiscard = true else onBack()
    }
    BackHandler(onBack = requestBack)

    val page = state.currentPage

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
                onClick = requestBack,
            )
            Column(modifier = Modifier.weight(1f)) {
                SText(
                    text = stringResource(R.string.editor_title),
                    style = ScanlyTheme.typography.bodyStrong,
                    color = colors.ink,
                    maxLines = 1,
                )
                if (state.pages.isNotEmpty()) {
                    SText(
                        text = stringResource(
                            R.string.editor_page_of,
                            state.currentIndex + 1,
                            state.pages.size,
                        ),
                        style = ScanlyTheme.typography.caption,
                        color = colors.inkTertiary,
                    )
                }
            }
            SIconButton(
                glyph = Glyph.Undo,
                contentDescription = stringResource(R.string.editor_undo),
                enabled = state.canUndo,
                onClick = viewModel::undo,
            )
            SIconButton(
                glyph = Glyph.Redo,
                contentDescription = stringResource(R.string.editor_redo),
                enabled = state.canRedo,
                onClick = viewModel::redo,
            )
            Spacer(Modifier.width(spacing.xs))
            SPrimaryButton(
                text = stringResource(R.string.editor_save),
                onClick = { scope.launch { viewModel.saveAll() } },
                enabled = !state.saving,
                loading = state.saving,
            )
        }

        if (state.pages.size > 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = spacing.page, vertical = spacing.xs),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                itemsIndexed(state.pages, key = { _, item -> item.id }) { index, item ->
                    val selected = index == state.currentIndex
                    Box(
                        modifier = Modifier
                            .size(width = 44.dp, height = 58.dp)
                            .clip(RoundedCornerShape(ScanlyTheme.radii.xs))
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) colors.accent else colors.hairline,
                                shape = RoundedCornerShape(ScanlyTheme.radii.xs),
                            ),
                    ) {
                        FileImage(
                            path = item.displayPath,
                            contentDescription = stringResource(R.string.cd_document_thumbnail),
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(item.id) {
                                    detectTapGestures(
                                        onTap = { viewModel.selectPage(index) },
                                        onLongPress = {
                                            viewModel.selectPage(index)
                                            showPageActions = true
                                        },
                                    )
                                },
                            maxDimension = 200,
                            shape = RoundedCornerShape(ScanlyTheme.radii.xs),
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = spacing.md, vertical = spacing.xs)
                .clip(RoundedCornerShape(ScanlyTheme.radii.sm))
                .background(colors.surfaceSunken),
        ) {
            when {
                state.loading -> SLoadingState()
                page == null -> SEmptyState(
                    glyph = Glyph.Warning,
                    title = stringResource(R.string.state_error_title),
                    body = stringResource(R.string.documents_empty_body),
                )
                mode == EditorMode.Crop -> CropCanvas(
                    imagePath = page.originalPath,
                    quad = state.draft.crop,
                    onDrag = viewModel::onCropDrag,
                    onCommit = viewModel::onCropCommit,
                    modifier = Modifier.fillMaxSize(),
                )
                mode == EditorMode.Annotate -> AnnotateSurface(
                    previewPath = state.previewPath,
                    highlights = state.draft.highlights,
                    ink = state.draft.ink,
                    notes = state.draft.notes,
                    redactions = state.draft.redactions,
                    tool = annotationTool,
                    onHighlight = viewModel::addHighlight,
                    onInk = viewModel::addInkStroke,
                    onRedaction = viewModel::addRedaction,
                    onRedactionDrag = viewModel::onRedactionDrag,
                    onRedactionResize = viewModel::onRedactionResize,
                    onRedactionCommit = viewModel::onRedactionCommit,
                    modifier = Modifier.fillMaxSize(),
                )
                mode == EditorMode.Sign -> SignatureSurface(
                    previewPath = state.previewPath,
                    placement = state.placedSignature,
                    onDrag = viewModel::onSignatureDrag,
                    onResize = viewModel::onSignatureResize,
                    onCommit = viewModel::onSignatureCommit,
                    modifier = Modifier.fillMaxSize(),
                )
                comparing -> FileImage(
                    path = page.originalPath,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    maxDimension = 1400,
                    contentScale = ContentScale.Fit,
                )
                else -> FileImage(
                    path = state.previewPath,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    maxDimension = 1400,
                    contentScale = ContentScale.Fit,
                )
            }

            if (state.previewing) {
                SLoadingRing(
                    size = 20.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(spacing.sm),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = spacing.page, vertical = spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            SPill(
                text = stringResource(R.string.editor_crop),
                selected = mode == EditorMode.Crop,
                onClick = { mode = EditorMode.Crop },
            )
            SPill(
                text = stringResource(R.string.editor_enhance),
                selected = mode == EditorMode.Enhance,
                onClick = { mode = EditorMode.Enhance },
            )
            SPill(
                text = stringResource(R.string.editor_annotate),
                selected = mode == EditorMode.Annotate,
                onClick = { mode = EditorMode.Annotate },
            )
            SPill(
                text = stringResource(R.string.editor_sign),
                selected = mode == EditorMode.Sign,
                onClick = { mode = EditorMode.Sign },
            )
            SIconButton(
                glyph = Glyph.Rotate,
                contentDescription = stringResource(R.string.editor_rotate),
                onClick = viewModel::rotateClockwise,
            )
            SIconButton(
                glyph = Glyph.Refresh,
                contentDescription = stringResource(R.string.editor_reset),
                onClick = viewModel::resetEdits,
            )
        }

        if (mode == EditorMode.Annotate) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = spacing.page, vertical = spacing.sm),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SPill(
                    text = stringResource(R.string.annotate_highlight),
                    selected = annotationTool == AnnotationTool.Highlight,
                    onClick = { annotationTool = AnnotationTool.Highlight },
                )
                SPill(
                    text = stringResource(R.string.annotate_pen),
                    selected = annotationTool == AnnotationTool.Pen,
                    onClick = { annotationTool = AnnotationTool.Pen },
                )
                SPill(
                    text = stringResource(R.string.annotate_text),
                    selected = annotationTool == AnnotationTool.Text,
                    onClick = { annotationTool = AnnotationTool.Text },
                )
                SPill(
                    text = stringResource(R.string.annotate_redact),
                    selected = annotationTool == AnnotationTool.Redact,
                    onClick = { annotationTool = AnnotationTool.Redact },
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.page),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
                if (annotationTool == AnnotationTool.Text) {
                    SGhostButton(
                        text = stringResource(R.string.annotate_add_note),
                        onClick = { showTextNote = true },
                        tint = colors.accent,
                    )
                }
                Spacer(Modifier.weight(1f))
                SGhostButton(
                    text = stringResource(R.string.annotate_remove),
                    onClick = viewModel::removeLastAnnotation,
                    tint = colors.inkSecondary,
                )
            }
            SText(
                text = stringResource(R.string.annotate_hint),
                style = ScanlyTheme.typography.caption,
                color = colors.inkSecondary,
                modifier = Modifier.padding(horizontal = spacing.page, vertical = spacing.xs),
            )
            Spacer(Modifier.height(spacing.sm))
        } else if (mode == EditorMode.Sign) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.page, vertical = spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
                SGhostButton(
                    text = stringResource(R.string.signature_add),
                    onClick = { showSignatures = true },
                    tint = colors.accent,
                )
                SGhostButton(
                    text = stringResource(R.string.signature_remove),
                    onClick = viewModel::removeSignature,
                    tint = colors.inkSecondary,
                )
                SIconButton(
                    glyph = Glyph.Rotate,
                    contentDescription = stringResource(R.string.signature_rotate),
                    enabled = state.placedSignature != null,
                    onClick = { viewModel.rotateSignature(15f) },
                )
                Spacer(Modifier.weight(1f))
            }
            SText(
                text = stringResource(R.string.signature_place_hint),
                style = ScanlyTheme.typography.caption,
                color = colors.inkSecondary,
                modifier = Modifier.padding(horizontal = spacing.page),
            )
            Spacer(Modifier.height(spacing.md))
        } else if (mode == EditorMode.Crop) {
            SText(
                text = stringResource(R.string.editor_crop_hint),
                style = ScanlyTheme.typography.caption,
                color = colors.inkSecondary,
                modifier = Modifier.padding(horizontal = spacing.page),
            )
            Spacer(Modifier.height(spacing.sm))
            // Gestures have a button alternative: a corner is chosen by name and nudged a per cent
            // at a time, which is the only way to adjust the crop with TalkBack or a keyboard.
            CornerNudge(
                quad = state.draft.crop,
                onNudge = { moved ->
                    viewModel.onCropDrag(moved)
                    viewModel.onCropCommit()
                },
                modifier = Modifier.padding(horizontal = spacing.page),
            )
            Spacer(Modifier.height(spacing.md))
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = spacing.page),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                items(FilterPreset.entries.size) { index ->
                    val preset = FilterPreset.entries[index]
                    SPill(
                        text = filterLabel(preset),
                        selected = state.draft.filter == preset,
                        onClick = { viewModel.setFilter(preset) },
                    )
                }
            }
            Spacer(Modifier.height(spacing.sm))
            Column(modifier = Modifier.padding(horizontal = spacing.page)) {
                LevelSlider(
                    label = stringResource(R.string.editor_brightness),
                    value = state.draft.adjustments.brightness,
                    onChange = viewModel::setBrightness,
                )
                LevelSlider(
                    label = stringResource(R.string.editor_contrast),
                    value = state.draft.adjustments.contrast,
                    onChange = viewModel::setContrast,
                )
                LevelSlider(
                    label = stringResource(R.string.editor_curve),
                    value = state.draft.curl,
                    onChange = viewModel::setCurl,
                    valueLabel = { (it * 100f).roundToInt().toString() },
                )
                LevelSlider(
                    label = stringResource(R.string.editor_straighten),
                    value = (state.draft.skew / PageEdits.MAX_SKEW).coerceIn(-1f, 1f),
                    onChange = { viewModel.setSkew(it * PageEdits.MAX_SKEW) },
                    valueLabel = { (it * PageEdits.MAX_SKEW).roundToInt().toString() },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SGhostButton(
                        text = stringResource(R.string.editor_straighten_auto),
                        onClick = viewModel::autoStraighten,
                        tint = colors.accent,
                    )
                }
                SText(
                    text = stringResource(R.string.editor_straighten_hint),
                    style = ScanlyTheme.typography.caption,
                    color = colors.inkTertiary,
                )
                SText(
                    text = stringResource(R.string.editor_curve_hint),
                    style = ScanlyTheme.typography.caption,
                    color = colors.inkTertiary,
                )
            }
            CompareButton(
                pressed = comparing,
                onPressChange = { comparing = it },
                modifier = Modifier.padding(horizontal = spacing.page, vertical = spacing.xs),
            )
        }

        val message = state.message
        if (message != null) {
            SText(
                text = stringResource(
                    when (message) {
                        EditorMessage.Saved -> R.string.editor_saved
                        EditorMessage.SaveFailed -> R.string.editor_save_failed
                        EditorMessage.NothingToSave -> R.string.editor_nothing_to_save
                    },
                ),
                style = ScanlyTheme.typography.caption,
                color = if (message == EditorMessage.SaveFailed) colors.danger else colors.accent,
                modifier = Modifier
                    .padding(horizontal = spacing.page)
                    .pointerInput(message) { detectTapGestures { viewModel.clearMessage() } },
            )
        }

        Spacer(Modifier.navigationBarsPadding().height(spacing.sm))
    }

    if (showTextNote) {
        SInputDialog(
            title = stringResource(R.string.annotate_add_note),
            confirmLabel = stringResource(R.string.action_save),
            placeholder = stringResource(R.string.annotate_note_hint),
            onConfirm = { text -> viewModel.addTextNote(text) },
            onDismiss = { showTextNote = false },
        )
    }

    if (showSignatures) {
        SSheet(onDismiss = { showSignatures = false }) {
            SText(
                text = stringResource(R.string.signature_saved_title),
                style = ScanlyTheme.typography.section,
                modifier = Modifier.padding(horizontal = spacing.xl),
            )
            Spacer(Modifier.height(spacing.sm))
            if (state.signatures.isEmpty()) {
                SText(
                    text = stringResource(R.string.signature_saved_empty),
                    style = ScanlyTheme.typography.caption,
                    color = colors.inkSecondary,
                    modifier = Modifier.padding(horizontal = spacing.xl, vertical = spacing.sm),
                )
            }
            state.signatures.forEach { signature ->
                SListItem(
                    title = signature.name,
                    glyph = Glyph.Signature,
                    onClick = {
                        showSignatures = false
                        viewModel.addSignature(signature.id)
                    },
                )
            }
            SListItem(
                title = stringResource(R.string.signature_new),
                glyph = Glyph.Pen,
                onClick = {
                    showSignatures = false
                    showPad = true
                },
            )
            SText(
                text = stringResource(R.string.signature_disclaimer),
                style = ScanlyTheme.typography.caption,
                color = colors.inkTertiary,
                modifier = Modifier.padding(horizontal = spacing.xl, vertical = spacing.sm),
            )
            Spacer(Modifier.height(spacing.md))
        }
    }

    if (showPageActions) {
        SSheet(onDismiss = { showPageActions = false }) {
            SText(
                text = stringResource(R.string.editor_page_actions),
                style = ScanlyTheme.typography.section,
                modifier = Modifier.padding(horizontal = spacing.xl),
            )
            Spacer(Modifier.height(spacing.sm))
            SListItem(
                title = stringResource(R.string.editor_move_left),
                glyph = Glyph.ChevronLeft,
                enabled = state.currentIndex > 0,
                onClick = {
                    showPageActions = false
                    viewModel.movePage(-1)
                },
            )
            SListItem(
                title = stringResource(R.string.editor_move_right),
                glyph = Glyph.ChevronRight,
                enabled = state.currentIndex < state.pages.lastIndex,
                onClick = {
                    showPageActions = false
                    viewModel.movePage(1)
                },
            )
            SListItem(
                title = stringResource(R.string.editor_duplicate_page),
                glyph = Glyph.Duplicate,
                onClick = {
                    showPageActions = false
                    viewModel.duplicateCurrentPage()
                },
            )
            SListItem(
                title = stringResource(R.string.editor_delete_page),
                glyph = Glyph.Trash,
                tint = colors.danger,
                enabled = state.pages.size > 1,
                onClick = {
                    showPageActions = false
                    confirmDeletePage = true
                },
            )
            Spacer(Modifier.height(spacing.md))
        }
    }

    if (confirmDeletePage) {
        SAlertDialog(
            title = stringResource(R.string.viewer_delete_page_title),
            message = stringResource(R.string.viewer_delete_page_body),
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
            onConfirm = {
                viewModel.deleteCurrentPage()
                confirmDeletePage = false
            },
            onDismiss = { confirmDeletePage = false },
        )
    }

    if (confirmDiscard) {
        SAlertDialog(
            title = stringResource(R.string.editor_unsaved_title),
            message = stringResource(R.string.editor_unsaved_body),
            confirmLabel = stringResource(R.string.editor_discard),
            dismissLabel = stringResource(R.string.editor_keep_editing),
            destructive = true,
            onConfirm = {
                confirmDiscard = false
                onBack()
            },
            onDismiss = { confirmDiscard = false },
        )
    }
}

@Composable
private fun filterLabel(preset: FilterPreset): String = stringResource(
    when (preset) {
        FilterPreset.Original -> R.string.filter_original
        FilterPreset.Auto -> R.string.filter_auto
        FilterPreset.MagicColor -> R.string.filter_magic
        FilterPreset.Grayscale -> R.string.filter_gray
        FilterPreset.BlackAndWhite -> R.string.filter_bw
        FilterPreset.ShadowFree -> R.string.filter_shadow
        FilterPreset.Brighten -> R.string.filter_bright
    },
)

/**
 * Crop surface: the original page fitted into the box with four draggable corners.
 * Handles are hit-tested in screen space, so they stay comfortable at any zoom.
 */
@Composable
private fun CropCanvas(
    imagePath: String?,
    quad: Quad,
    onDrag: (Quad) -> Unit,
    onCommit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bitmap = rememberFileBitmap(imagePath, 1400)
    val aspect = bitmap?.let { it.width.toFloat() / it.height.toFloat() } ?: 0.707f
    val colors = ScanlyTheme.colors
    var activeHandle by remember { mutableStateOf(-1) }

    // The gesture reads these instead of the composition's values: keying pointerInput on `quad`
    // restarted the detector on every drag frame, so a corner only moved one nudge per touch.
    val latestQuad by rememberUpdatedState(quad)
    val latestAspect by rememberUpdatedState(aspect)

    Box(modifier = modifier) {
        FileImage(
            path = imagePath,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            maxDimension = 1400,
            contentScale = ContentScale.Fit,
        )
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    val handleRadius = 44.dp.toPx()
                    detectDragGestures(
                        onDragStart = { position ->
                            activeHandle = nearestHandle(
                                quad = latestQuad,
                                position = position,
                                rect = fitRect(size.toSize(), latestAspect),
                                threshold = handleRadius,
                            )
                        },
                        onDragEnd = {
                            activeHandle = -1
                            onCommit()
                        },
                        onDragCancel = {
                            activeHandle = -1
                            onCommit()
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val handle = activeHandle
                            if (handle >= 0) {
                                val rect = fitRect(size.toSize(), latestAspect)
                                val current = latestQuad.points[handle]
                                val next = PointF2(
                                    current.x + dragAmount.x / rect.width,
                                    current.y + dragAmount.y / rect.height,
                                ).clamped()
                                onDrag(latestQuad.withPoint(handle, next))
                            }
                        },
                    )
                },
        ) {
            val rect = fitRect(size, aspect)
            val points = quad.points.map { point ->
                Offset(rect.left + point.x * rect.width, rect.top + point.y * rect.height)
            }
            val quadPath = Path().apply {
                moveTo(points[0].x, points[0].y)
                lineTo(points[1].x, points[1].y)
                lineTo(points[2].x, points[2].y)
                lineTo(points[3].x, points[3].y)
                close()
            }
            val outside = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(Offset.Zero, size))
                addPath(quadPath)
            }
            drawPath(outside, Color.Black.copy(alpha = 0.34f))
            drawPath(
                path = quadPath,
                color = colors.accent,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
            )
            points.forEachIndexed { index, point ->
                val radius = if (index == activeHandle) 13.dp.toPx() else 10.dp.toPx()
                drawCircle(color = Color.White, radius = radius, center = point)
                drawCircle(
                    color = colors.accent,
                    radius = radius,
                    center = point,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }
    }
}

private fun fitRect(size: Size, aspect: Float): Rect {
    if (size.width <= 0f || size.height <= 0f || aspect <= 0f) return Rect.Zero
    val viewAspect = size.width / size.height
    return if (aspect > viewAspect) {
        val height = size.width / aspect
        val top = (size.height - height) / 2f
        Rect(0f, top, size.width, top + height)
    } else {
        val width = size.height * aspect
        val left = (size.width - width) / 2f
        Rect(left, 0f, left + width, size.height)
    }
}

private fun nearestHandle(quad: Quad, position: Offset, rect: Rect, threshold: Float): Int {
    var best = -1
    var bestDistance = threshold
    quad.points.forEachIndexed { index, point ->
        val x = rect.left + point.x * rect.width
        val y = rect.top + point.y * rect.height
        val distance = hypot(position.x - x, position.y - y)
        if (distance <= bestDistance) {
            bestDistance = distance
            best = index
        }
    }
    return best
}

/** How far one nudge moves a corner: one per cent of the page. */
private const val CORNER_NUDGE_STEP = 0.01f

/** [this] corner moved by [dx], [dy] and clamped to the page, as a new quad. */
private fun Quad.nudged(index: Int, dx: Float, dy: Float): Quad {
    val moved = points.mapIndexed { position, point ->
        if (position != index) {
            point
        } else {
            PointF2(
                x = (point.x + dx).coerceIn(0f, 1f),
                y = (point.y + dy).coerceIn(0f, 1f),
            )
        }
    }
    return Quad(moved[0], moved[1], moved[2], moved[3])
}

/**
 * Button alternative to dragging a corner handle.
 *
 * A corner is picked by name, then nudged a per cent of the page per tap: each tap applies and
 * commits at once, which is one undo step, exactly like one short drag. It exists because a drag is
 * the only way to set a crop otherwise, and a drag excludes a TalkBack user, a keyboard user and a
 * hand that cannot hold a phone steady.
 */
@Composable
private fun CornerNudge(
    quad: Quad,
    onNudge: (Quad) -> Unit,
    modifier: Modifier = Modifier,
) {
    val labels = listOf(
        R.string.editor_corner_tl,
        R.string.editor_corner_tr,
        R.string.editor_corner_br,
        R.string.editor_corner_bl,
    )
    var selected by remember { mutableStateOf(0) }
    val corners = listOf(
        stringResource(R.string.editor_corner_tl_full),
        stringResource(R.string.editor_corner_tr_full),
        stringResource(R.string.editor_corner_br_full),
        stringResource(R.string.editor_corner_bl_full),
    )
    val spacing = ScanlyTheme.spacing

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
            labels.forEachIndexed { index, label ->
                SPill(
                    text = stringResource(label),
                    selected = selected == index,
                    onClick = { selected = index },
                )
            }
            Spacer(Modifier.weight(1f))
            val current = corners[selected]
            NudgeButton(
                glyph = Glyph.ChevronLeft,
                description = "${stringResource(R.string.editor_corner_nudge_left)} $current",
            ) { onNudge(quad.nudged(selected, -CORNER_NUDGE_STEP, 0f)) }
            NudgeButton(
                glyph = Glyph.ChevronUp,
                description = "${stringResource(R.string.editor_corner_nudge_up)} $current",
            ) { onNudge(quad.nudged(selected, 0f, -CORNER_NUDGE_STEP)) }
            NudgeButton(
                glyph = Glyph.ChevronDown,
                description = "${stringResource(R.string.editor_corner_nudge_down)} $current",
            ) { onNudge(quad.nudged(selected, 0f, CORNER_NUDGE_STEP)) }
            NudgeButton(
                glyph = Glyph.ChevronRight,
                description = "${stringResource(R.string.editor_corner_nudge_right)} $current",
            ) { onNudge(quad.nudged(selected, CORNER_NUDGE_STEP, 0f)) }
        }
        SText(
            text = stringResource(R.string.editor_corner_nudge_hint, corners[selected]),
            style = ScanlyTheme.typography.caption,
            color = ScanlyTheme.colors.inkTertiary,
        )
    }
}

/** One direction of the nudge pad: a 48 dp icon button with the corner in its label. */
@Composable
private fun NudgeButton(glyph: Glyph, description: String, onClick: () -> Unit) {
    SIconButton(
        glyph = glyph,
        contentDescription = description,
        onClick = onClick,
    )
}

/** Custom slider: -1..1 adjustment, drawn and dragged without a Material component. */
@Composable
private fun LevelSlider(
    label: String,
    value: Float,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    // The percentage reading suits the -1..1 adjustment sliders; curvature overrides it, because
    // "-40 % brightness" is meaningful and "-40 % curvature" is not.
    valueLabel: (Float) -> String = { ((1f + it) * 50f).toInt().toString() },
) {
    val colors = ScanlyTheme.colors
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SText(text = label, style = ScanlyTheme.typography.caption, color = colors.inkSecondary)
            Spacer(Modifier.weight(1f))
            SText(
                text = valueLabel(value),
                style = ScanlyTheme.typography.numeric,
                color = colors.inkTertiary,
            )
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        onChange(fractionOf(change.position.x, size.width))
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures { position ->
                        onChange(fractionOf(position.x, size.width))
                    }
                },
        ) {
            val centreY = size.height / 2f
            val trackStroke = 6.dp.toPx()
            drawLine(
                color = colors.surfaceSunken,
                start = Offset(trackStroke, centreY),
                end = Offset(size.width - trackStroke, centreY),
                strokeWidth = trackStroke,
                cap = StrokeCap.Round,
            )
            val usable = (size.width - trackStroke * 2f).coerceAtLeast(1f)
            val thumbX = trackStroke + usable * ((value.coerceIn(-1f, 1f) + 1f) / 2f)
            drawLine(
                color = colors.accent,
                start = Offset(trackStroke, centreY),
                end = Offset(thumbX, centreY),
                strokeWidth = trackStroke,
                cap = StrokeCap.Round,
            )
            drawCircle(color = colors.accent, radius = 11.dp.toPx(), center = Offset(thumbX, centreY))
            drawCircle(color = Color.White, radius = 4.5.dp.toPx(), center = Offset(thumbX, centreY))
        }
    }
}

private fun fractionOf(position: Float, width: Int): Float {
    if (width <= 0) return 0f
    val normalised = (position / width.toFloat()).coerceIn(0f, 1f)
    return normalised * 2f - 1f
}

@Composable
private fun CompareButton(
    pressed: Boolean,
    onPressChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ScanlyTheme.colors
    val shape = RoundedCornerShape(ScanlyTheme.radii.pill)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (pressed) colors.accentSoft else colors.surface)
            .border(1.dp, colors.hairline, shape)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        onPressChange(true)
                        tryAwaitRelease()
                        onPressChange(false)
                    },
                )
            }
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        SText(
            text = stringResource(R.string.editor_compare),
            style = ScanlyTheme.typography.caption,
            color = colors.inkSecondary,
        )
    }
}


/**
 * Signing surface.
 *
 * The preview already carries every placed signature (the pipeline stamps them), so this only
 * draws the outline and the corner handle of the last placement: dragging the outline moves it,
 * dragging the handle resizes it.
 */
@Composable
private fun SignatureSurface(
    previewPath: String?,
    placement: SignaturePlacement?,
    onDrag: (Float, Float) -> Unit,
    onResize: (Float, Float) -> Unit,
    onCommit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ScanlyTheme.colors
    val density = LocalDensity.current
    val bitmap = rememberFileBitmap(previewPath, 1400)
    val aspect = bitmap?.let { it.width.toFloat() / it.height.toFloat() } ?: 0.707f
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    val latestBoxSize by rememberUpdatedState(boxSize)
    val latestAspect by rememberUpdatedState(aspect)

    Box(modifier = modifier.onSizeChanged { boxSize = it }) {
        FileImage(
            path = previewPath,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            maxDimension = 1400,
            contentScale = ContentScale.Fit,
        )

        val active = placement
        if (active != null && boxSize.width > 0 && boxSize.height > 0) {
            val fit = fitRect(Size(boxSize.width.toFloat(), boxSize.height.toFloat()), aspect)
            if (fit.width > 0f && fit.height > 0f) {
                val left = fit.left + active.left * fit.width
                val top = fit.top + active.top * fit.height
                val width = active.width * fit.width
                val height = active.height * fit.height
                val handleRadius = with(density) { 22.dp.toPx() }

                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        color = colors.accent,
                        topLeft = Offset(left, top),
                        size = Size(width, height),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                    drawCircle(
                        color = colors.accent,
                        radius = 11.dp.toPx(),
                        center = Offset(left + width, top + height),
                    )
                }

                Box(
                    modifier = Modifier
                        .offset { IntOffset(left.roundToInt(), top.roundToInt()) }
                        .size(
                            with(density) { width.toDp() },
                            with(density) { height.toDp() },
                        )
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragEnd = onCommit,
                                onDragCancel = onCommit,
                                onDrag = { change, amount ->
                                    change.consume()
                                    val rect = fitRect(
                                        Size(
                                            latestBoxSize.width.toFloat(),
                                            latestBoxSize.height.toFloat(),
                                        ),
                                        latestAspect,
                                    )
                                    if (rect.width > 0f && rect.height > 0f) {
                                        onDrag(amount.x / rect.width, amount.y / rect.height)
                                    }
                                },
                            )
                        },
                )

                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (left + width - handleRadius).roundToInt(),
                                (top + height - handleRadius).roundToInt(),
                            )
                        }
                        .size(with(density) { (handleRadius * 2f).toDp() })
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragEnd = onCommit,
                                onDragCancel = onCommit,
                                onDrag = { change, amount ->
                                    change.consume()
                                    val rect = fitRect(
                                        Size(
                                            latestBoxSize.width.toFloat(),
                                            latestBoxSize.height.toFloat(),
                                        ),
                                        latestAspect,
                                    )
                                    if (rect.width > 0f && rect.height > 0f) {
                                        onResize(amount.x / rect.width, amount.y / rect.height)
                                    }
                                },
                            )
                        },
                )
            }
        }
    }
}


/**
 * Annotate surface: the live preview with the page's highlights, ink and note markers on top.
 *
 * Highlights and ink are parameters of the page, so they are drawn from the draft rather than
 * painted into the image; the preview updates when the page is re-rendered. A drag draws a new
 * highlight rectangle or collects a pen stroke, and a text tool leaves the drags to the button.
 */
@Composable
private fun AnnotateSurface(
    previewPath: String?,
    highlights: List<Highlight>,
    ink: List<InkStroke>,
    notes: List<TextNote>,
    redactions: List<Redaction>,
    tool: AnnotationTool,
    onHighlight: (Highlight) -> Unit,
    onInk: (List<PointF2>) -> Unit,
    onRedaction: (Redaction) -> Unit,
    onRedactionDrag: (Float, Float) -> Unit,
    onRedactionResize: (Float, Float) -> Unit,
    onRedactionCommit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = ScanlyTheme.colors.accent
    val density = LocalDensity.current
    val bitmap = rememberFileBitmap(previewPath, 1400)
    val aspect = bitmap?.let { it.width.toFloat() / it.height.toFloat() } ?: 0.707f
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var dragCurrent by remember { mutableStateOf<Offset?>(null) }
    var strokePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }

    val fit = remember(boxSize, aspect) {
        if (boxSize.width > 0 && boxSize.height > 0) {
            fitRect(Size(boxSize.width.toFloat(), boxSize.height.toFloat()), aspect)
        } else {
            Rect.Zero
        }
    }
    // Read inside the gesture so moving the region does not restart the drag detector.
    val latestFit by rememberUpdatedState(fit)

    Box(modifier = modifier.onSizeChanged { boxSize = it }) {
        FileImage(
            path = previewPath,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            maxDimension = 1400,
            contentScale = ContentScale.Fit,
        )

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(tool, aspect, boxSize) {
                    if (tool == AnnotationTool.Text) return@pointerInput
                    if (boxSize.width <= 0 || boxSize.height <= 0) return@pointerInput
                    val fit = fitRect(
                        Size(boxSize.width.toFloat(), boxSize.height.toFloat()),
                        aspect,
                    )
                    if (fit.width <= 0f || fit.height <= 0f) return@pointerInput
                    detectDragGestures(
                        onDragStart = { position ->
                            dragStart = position
                            dragCurrent = position
                            strokePoints = listOf(position)
                        },
                        onDragEnd = {
                            val start = dragStart
                            val end = dragCurrent
                            dragStart = null
                            dragCurrent = null
                            if (start != null && end != null) {
                                when (tool) {
                                    AnnotationTool.Highlight -> onHighlight(rectBetween(start, end, fit))
                                    AnnotationTool.Redact -> onRedaction(redactionBetween(start, end, fit))
                                    AnnotationTool.Pen -> onInk(strokePoints.map { toNormalised(it, fit) })
                                    AnnotationTool.Text -> Unit
                                }
                            }
                            strokePoints = emptyList()
                        },
                        onDragCancel = {
                            dragStart = null
                            dragCurrent = null
                            strokePoints = emptyList()
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            dragCurrent = change.position
                            if (tool == AnnotationTool.Pen) {
                                strokePoints = strokePoints + change.position
                            }
                        },
                    )
                },
        ) {
            val fit = fitRect(size, aspect)
            if (fit.width <= 0f || fit.height <= 0f) return@Canvas

            redactions.forEach { redaction ->
                drawRect(
                    color = Color.Black,
                    topLeft = Offset(
                        fit.left + redaction.left * fit.width,
                        fit.top + redaction.top * fit.height,
                    ),
                    size = Size(redaction.width * fit.width, redaction.height * fit.height),
                )
            }
            highlights.forEach { highlight ->
                drawRect(
                    color = accent.copy(alpha = 0.28f),
                    topLeft = Offset(
                        fit.left + highlight.left * fit.width,
                        fit.top + highlight.top * fit.height,
                    ),
                    size = Size(highlight.width * fit.width, highlight.height * fit.height),
                )
            }
            ink.forEach { stroke ->
                if (stroke.points.size < 2) return@forEach
                val path = Path().apply {
                    moveTo(
                        fit.left + stroke.points.first().x * fit.width,
                        fit.top + stroke.points.first().y * fit.height,
                    )
                    stroke.points.drop(1).forEach { point ->
                        lineTo(fit.left + point.x * fit.width, fit.top + point.y * fit.height)
                    }
                }
                drawPath(
                    path = path,
                    color = accent,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                )
            }
            notes.forEach { note ->
                drawCircle(
                    color = accent,
                    radius = 6.dp.toPx(),
                    center = Offset(
                        fit.left + note.left * fit.width,
                        fit.top + note.top * fit.height,
                    ),
                )
            }

            val start = dragStart
            val current = dragCurrent
            if (start != null && current != null &&
                (tool == AnnotationTool.Highlight || tool == AnnotationTool.Redact)
            ) {
                drawRect(
                    color = if (tool == AnnotationTool.Redact) {
                        Color.Black
                    } else {
                        accent.copy(alpha = 0.55f)
                    },
                    topLeft = Offset(minOf(start.x, current.x), minOf(start.y, current.y)),
                    size = Size(
                        kotlin.math.abs(current.x - start.x),
                        kotlin.math.abs(current.y - start.y),
                    ),
                    style = if (tool == AnnotationTool.Redact) {
                        androidx.compose.ui.graphics.drawscope.Fill
                    } else {
                        Stroke(width = 2.dp.toPx())
                    },
                )
            }
            if (tool == AnnotationTool.Pen && strokePoints.size > 1) {
                val path = Path().apply {
                    moveTo(strokePoints.first().x, strokePoints.first().y)
                    strokePoints.drop(1).forEach { point -> lineTo(point.x, point.y) }
                }
                drawPath(
                    path = path,
                    color = accent,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }

        // The newest redaction stays adjustable: drag its body to move it, its corner to resize.
        // Without this a redaction could be drawn but never corrected.
        val redaction = redactions.lastOrNull()
        if (tool == AnnotationTool.Redact && redaction != null &&
            fit.width > 0f && fit.height > 0f
        ) {
            val rectLeft = fit.left + redaction.left * fit.width
            val rectTop = fit.top + redaction.top * fit.height
            val rectWidth = redaction.width * fit.width
            val rectHeight = redaction.height * fit.height
            val handleRadius = with(density) { 20.dp.toPx() }

            Box(
                modifier = Modifier
                    .offset { IntOffset(rectLeft.roundToInt(), rectTop.roundToInt()) }
                    .size(
                        with(density) { rectWidth.toDp() },
                        with(density) { rectHeight.toDp() },
                    )
                    .border(2.dp, Color.White, RoundedCornerShape(ScanlyTheme.radii.xs))
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragEnd = onRedactionCommit,
                            onDragCancel = onRedactionCommit,
                            onDrag = { change, amount ->
                                change.consume()
                                if (latestFit.width > 0f && latestFit.height > 0f) {
                                    onRedactionDrag(
                                        amount.x / latestFit.width,
                                        amount.y / latestFit.height,
                                    )
                                }
                            },
                        )
                    },
            )

            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (rectLeft + rectWidth - handleRadius).roundToInt(),
                            (rectTop + rectHeight - handleRadius).roundToInt(),
                        )
                    }
                    .size(with(density) { (handleRadius * 2f).toDp() })
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragEnd = onRedactionCommit,
                            onDragCancel = onRedactionCommit,
                            onDrag = { change, amount ->
                                change.consume()
                                if (latestFit.width > 0f && latestFit.height > 0f) {
                                    onRedactionResize(
                                        amount.x / latestFit.width,
                                        amount.y / latestFit.height,
                                    )
                                }
                            },
                        )
                    },
            )
        }
    }
}

private fun toNormalised(position: Offset, fit: Rect): PointF2 = PointF2(
    ((position.x - fit.left) / fit.width).coerceIn(0f, 1f),
    ((position.y - fit.top) / fit.height).coerceIn(0f, 1f),
)

private fun rectBetween(start: Offset, end: Offset, fit: Rect): Highlight {
    val first = toNormalised(start, fit)
    val second = toNormalised(end, fit)
    val left = minOf(first.x, second.x)
    val top = minOf(first.y, second.y)
    return Highlight(
        left = left,
        top = top,
        width = maxOf(first.x, second.x) - left,
        height = maxOf(first.y, second.y) - top,
    )
}

private fun redactionBetween(start: Offset, end: Offset, fit: Rect): Redaction {
    val first = toNormalised(start, fit)
    val second = toNormalised(end, fit)
    val left = minOf(first.x, second.x)
    val top = minOf(first.y, second.y)
    return Redaction(
        left = left,
        top = top,
        width = maxOf(first.x, second.x) - left,
        height = maxOf(first.y, second.y) - top,
    )
}
