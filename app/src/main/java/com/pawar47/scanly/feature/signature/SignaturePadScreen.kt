package com.pawar47.scanly.feature.signature

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.pawar47.scanly.R
import com.pawar47.scanly.core.designsystem.ScanlyTheme
import com.pawar47.scanly.core.designsystem.components.Glyph
import com.pawar47.scanly.core.designsystem.components.SGhostButton
import com.pawar47.scanly.core.designsystem.components.SIconButton
import com.pawar47.scanly.core.designsystem.components.SLoadingRing
import com.pawar47.scanly.core.designsystem.components.SPrimaryButton
import com.pawar47.scanly.core.designsystem.components.SText
import com.pawar47.scanly.data.repo.SignatureRepository
import com.pawar47.scanly.domain.imaging.InkBounds
import com.pawar47.scanly.domain.model.PointF2
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** One continuous pen-down-to-up stroke, in pad pixels. */
private data class PadStroke(val points: List<PointF2>, val width: Float)

/**
 * Draws a signature with a finger or a stylus and saves it as a transparent PNG.
 *
 * The drawing surface is one `Canvas` that fills the whole card and owns the pointer input
 * directly. The previous layout shared the card with weighted spacers and put the gesture handler
 * on the weighted remainder, so only about a third of the card — the strip below the hint text —
 * responded to a finger, and the strokes saved through it were offset from what the user saw.
 * The pointer loop below takes every event from the moment the finger goes down, so there is no
 * touch-slop delay and a single tap leaves a dot.
 *
 * Ink is cropped to its own bounds before saving ([InkBounds]), so a placed signature carries no
 * empty margin. The screen states plainly that a drawn signature is a visual mark, not a
 * cryptographic signature.
 */
@Composable
fun SignaturePadScreen(
    signatures: SignatureRepository,
    onSaved: (Long) -> Unit,
    onBack: () -> Unit,
) {
    val colors = ScanlyTheme.colors
    val spacing = ScanlyTheme.spacing
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val strokeWidth = with(density) { 3.5.dp.toPx() }

    var strokes by remember { mutableStateOf<List<PadStroke>>(emptyList()) }
    var undone by remember { mutableStateOf<List<PadStroke>>(emptyList()) }
    var padSize by remember { mutableStateOf(IntSize.Zero) }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    BackHandler(onBack = onBack)

    val save: () -> Unit = {
        if (!saving && strokes.isNotEmpty()) {
            val box = InkBounds.of(
                strokes = strokes.map { it.points },
                padding = strokeWidth * 1.5f,
                maxWidth = padSize.width.toFloat(),
                maxHeight = padSize.height.toFloat(),
            )
            if (box == null) {
                failed = true
            } else {
                scope.launch {
                    saving = true
                    failed = false
                    val bitmap = renderStrokes(strokes, box)
                    val saved = withContext(Dispatchers.IO) { signatures.save(bitmap, "Signature") }
                    bitmap.recycle()
                    saving = false
                    if (saved == null) failed = true else onSaved(saved.id)
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
            .padding(horizontal = spacing.page),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SIconButton(
                glyph = Glyph.Back,
                contentDescription = stringResource(R.string.cd_back),
                onClick = onBack,
            )
            Column(modifier = Modifier.weight(1f)) {
                SText(
                    text = stringResource(R.string.signature_title),
                    style = ScanlyTheme.typography.bodyStrong,
                    color = colors.ink,
                )
                SText(
                    text = stringResource(R.string.signature_pad_hint),
                    style = ScanlyTheme.typography.caption,
                    color = colors.inkTertiary,
                )
            }
            if (saving) {
                SLoadingRing(size = 20.dp)
            } else {
                SPrimaryButton(
                    text = stringResource(R.string.action_save),
                    onClick = save,
                    enabled = strokes.isNotEmpty(),
                )
            }
        }

        Spacer(Modifier.height(spacing.md))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(ScanlyTheme.radii.md))
                .background(colors.surface)
                .border(1.dp, colors.hairline, RoundedCornerShape(ScanlyTheme.radii.md))
                .onSizeChanged { padSize = it },
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var points = listOf(PointF2(down.position.x, down.position.y))
                            strokes = strokes + PadStroke(points, strokeWidth)
                            undone = emptyList()
                            down.consume()
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                points = points + PointF2(change.position.x, change.position.y)
                                strokes = strokes.dropLast(1) + PadStroke(points, strokeWidth)
                                change.consume()
                            }
                        }
                    },
            ) {
                strokes.forEach { stroke ->
                    if (stroke.points.size < 2) {
                        val point = stroke.points.firstOrNull() ?: return@forEach
                        drawCircle(
                            color = colors.ink,
                            radius = stroke.width / 2f,
                            center = Offset(point.x, point.y),
                        )
                        return@forEach
                    }
                    val path = Path().apply {
                        moveTo(stroke.points.first().x, stroke.points.first().y)
                        stroke.points.drop(1).forEach { point -> lineTo(point.x, point.y) }
                    }
                    drawPath(
                        path = path,
                        color = colors.ink,
                        style = Stroke(
                            width = stroke.width,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }
            }

            if (strokes.isEmpty()) {
                SText(
                    text = stringResource(R.string.signature_pad_empty),
                    style = ScanlyTheme.typography.caption,
                    color = colors.inkTertiary,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SIconButton(
                glyph = Glyph.Undo,
                contentDescription = stringResource(R.string.editor_undo),
                enabled = strokes.isNotEmpty() && !saving,
                onClick = {
                    if (strokes.isNotEmpty()) {
                        undone = undone + strokes.last()
                        strokes = strokes.dropLast(1)
                    }
                },
            )
            SIconButton(
                glyph = Glyph.Redo,
                contentDescription = stringResource(R.string.editor_redo),
                enabled = undone.isNotEmpty() && !saving,
                onClick = {
                    if (undone.isNotEmpty()) {
                        strokes = strokes + undone.last()
                        undone = undone.dropLast(1)
                    }
                },
            )
            Spacer(Modifier.weight(1f))
            SGhostButton(
                text = stringResource(R.string.signature_clear),
                onClick = {
                    strokes = emptyList()
                    undone = emptyList()
                },
                tint = colors.inkSecondary,
            )
        }

        if (failed) {
            SText(
                text = stringResource(R.string.signature_save_failed),
                style = ScanlyTheme.typography.caption,
                color = colors.danger,
            )
        }

        SText(
            text = stringResource(R.string.signature_disclaimer),
            style = ScanlyTheme.typography.caption,
            color = colors.inkTertiary,
            modifier = Modifier
                .navigationBarsPadding()
                .padding(bottom = spacing.lg),
        )
    }
}

/**
 * Renders the strokes into a transparent bitmap of exactly the ink's bounds, so the saved image
 * is the signature and its small padding rather than a rectangle of empty space.
 */
private fun renderStrokes(strokes: List<PadStroke>, box: InkBounds.Box): Bitmap {
    val width = box.width.roundToInt().coerceAtLeast(1)
    val height = box.height.roundToInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.BLACK
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    strokes.forEach { stroke ->
        paint.strokeWidth = stroke.width
        if (stroke.points.size < 2) {
            val point = stroke.points.firstOrNull() ?: return@forEach
            paint.style = Paint.Style.FILL
            canvas.drawCircle(
                point.x - box.left,
                point.y - box.top,
                stroke.width / 2f,
                paint,
            )
            return@forEach
        }
        paint.style = Paint.Style.STROKE
        val path = android.graphics.Path().apply {
            moveTo(stroke.points.first().x - box.left, stroke.points.first().y - box.top)
            stroke.points.drop(1).forEach { point ->
                lineTo(point.x - box.left, point.y - box.top)
            }
        }
        canvas.drawPath(path, paint)
    }
    return bitmap
}
