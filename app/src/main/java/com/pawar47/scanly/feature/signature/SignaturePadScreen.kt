package com.pawar47.scanly.feature.signature

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Draws a signature with a finger and saves it as a transparent PNG.
 *
 * The strokes are kept as points and rendered to a bitmap of exactly the pad's size, so what is
 * saved is what was drawn. Nothing is typed and nothing leaves the device. The screen says
 * plainly that a drawn signature is a visual mark, not a cryptographic signature.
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

    var strokes by remember { mutableStateOf<List<List<Offset>>>(emptyList()) }
    var padSize by remember { mutableStateOf(IntSize.Zero) }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    BackHandler(onBack = onBack)

    val save: () -> Unit = {
        if (!saving && strokes.isNotEmpty() && padSize.width > 0 && padSize.height > 0) {
            scope.launch {
                saving = true
                failed = false
                val bitmap = renderStrokes(strokes, padSize)
                val signature = withContext(Dispatchers.IO) {
                    val saved = signatures.save(bitmap, "Signature")
                    saved
                }
                bitmap.recycle()
                saving = false
                if (signature == null) failed = true else onSaved(signature.id)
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

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(ScanlyTheme.radii.md))
                .background(colors.surface)
                .border(1.dp, colors.hairline, RoundedCornerShape(ScanlyTheme.radii.md))
                .onSizeChanged { padSize = it },
        ) {
            if (strokes.isEmpty()) {
                Spacer(Modifier.weight(1f))
                SText(
                    text = stringResource(R.string.signature_pad_empty),
                    style = ScanlyTheme.typography.caption,
                    color = colors.inkTertiary,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                Spacer(Modifier.weight(1f))
            }
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(padSize) {
                        detectDragGestures(
                            onDragStart = { position ->
                                strokes = strokes + listOf(listOf(position))
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val last = strokes.lastOrNull() ?: return@detectDragGestures
                                strokes = strokes.dropLast(1) + listOf(last + change.position)
                            },
                        )
                    },
            ) {
                strokes.forEach { stroke ->
                    if (stroke.size < 2) return@forEach
                    val path = Path().apply {
                        moveTo(stroke.first().x, stroke.first().y)
                        stroke.drop(1).forEach { point -> lineTo(point.x, point.y) }
                    }
                    drawPath(
                        path = path,
                        color = colors.ink,
                        style = Stroke(
                            width = 3.5.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SGhostButton(
                text = stringResource(R.string.signature_clear),
                onClick = { strokes = emptyList() },
                tint = colors.inkSecondary,
            )
            Spacer(Modifier.weight(1f))
            if (failed) {
                SText(
                    text = stringResource(R.string.signature_save_failed),
                    style = ScanlyTheme.typography.caption,
                    color = colors.danger,
                )
            }
        }

        SText(
            text = stringResource(R.string.signature_disclaimer),
            style = ScanlyTheme.typography.caption,
            color = colors.inkTertiary,
            modifier = Modifier.padding(bottom = spacing.lg),
        )
    }
}

/**
 * Renders the strokes into a transparent bitmap of exactly the pad's size, so the saved image
 * matches what the user saw, with no scaling guesswork.
 */
private fun renderStrokes(strokes: List<List<Offset>>, size: IntSize): Bitmap {
    val bitmap = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = 9f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    strokes.forEach { stroke ->
        if (stroke.size < 2) return@forEach
        val path = android.graphics.Path().apply {
            moveTo(stroke.first().x, stroke.first().y)
            stroke.drop(1).forEach { point -> lineTo(point.x, point.y) }
        }
        canvas.drawPath(path, paint)
    }
    return bitmap
}
