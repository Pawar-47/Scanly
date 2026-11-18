package com.pawar47.scanly.core.designsystem.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pawar47.scanly.core.designsystem.ScanlyTheme
import kotlin.math.cos
import kotlin.math.sin

/**
 * The complete Scanly icon language.
 *
 * Every glyph is drawn here with the same 24dp grid, 1.7dp stroke, rounded caps and joins,
 * so the set is visually consistent across the app without importing an external icon pack.
 */
enum class Glyph {
    Home, Documents, Tools, Sparkle, Settings, Scan, Camera, Import, Search, Close, Back,
    ChevronRight, ChevronDown, ChevronUp, ChevronLeft, Plus, Check, More, Trash, Rename,
    Move, Duplicate, Share, Star, StarFilled, Crop, Rotate, Contrast, TextScan, Pdf,
    Signature, Lock, Unlock, Eye, Grid, ListView, Undo, Redo, Flash, FlashOff, FlipCamera,
    Folder, FolderPlus, Sort, Drag, Qr, Card, Receipt, Passport, Whiteboard, Merge, Split,
    Compress, Redact, Pen, Highlight, Info, Download, Upload, Cloud, Layers, ZoomIn, ZoomOut,
    Bell, Calendar, Refresh, Shield, Fingerprint, Language, Storage, Warning, CheckCircle,
    Page, Filter, ArrowRight, ImageText, Print,
}

@Composable
fun ScanlyIcon(
    glyph: Glyph,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    size: Dp = ScanlyTheme.iconSizes.medium,
    tint: Color = ScanlyTheme.colors.ink,
    strokeWidth: Dp = 1.7.dp,
) {
    val geometry = remember(glyph) { geometryFor(glyph) }
    val path = remember(geometry) { Path().apply(geometry.build) }
    val described = contentDescription
    val semanticsModifier = if (described != null) {
        Modifier.semantics { this.contentDescription = described }
    } else {
        Modifier.clearAndSetSemantics { }
    }

    Canvas(modifier = modifier.then(semanticsModifier).size(size)) {
        val iconScale = this.size.minDimension / 24f
        withTransform({ scale(iconScale, iconScale, pivot = Offset.Zero) }) {
            val resolvedStroke = strokeWidth.toPx() / iconScale
            if (geometry.fill) {
                drawPath(path = path, color = tint)
            } else {
                drawPath(
                    path = path,
                    color = tint,
                    style = Stroke(width = resolvedStroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
            geometry.dots.forEach { dot ->
                drawCircle(color = tint, radius = dot.r, center = Offset(dot.x, dot.y))
            }
        }
    }
}

private data class Dot(val x: Float, val y: Float, val r: Float = 1.5f)

private class GlyphGeometry(
    val build: Path.() -> Unit,
    val fill: Boolean = false,
    val dots: List<Dot> = emptyList(),
)

// ---------------------------------------------------------------------------------------------
// Path helpers. All coordinates are expressed on the 24 x 24 icon grid.
// ---------------------------------------------------------------------------------------------

private fun Path.l(x1: Float, y1: Float, x2: Float, y2: Float) {
    moveTo(x1, y1)
    lineTo(x2, y2)
}

private fun Path.poly(vararg points: Float) {
    if (points.size < 4) return
    moveTo(points[0], points[1])
    var i = 2
    while (i + 1 < points.size) {
        lineTo(points[i], points[i + 1])
        i += 2
    }
}

private fun Path.closedPoly(vararg points: Float) {
    poly(*points)
    close()
}

private fun Path.box(l: Float, t: Float, r: Float, b: Float, radius: Float = 0f) {
    if (radius <= 0f) {
        closedPoly(l, t, r, t, r, b, l, b)
    } else {
        addRoundRect(RoundRect(Rect(l, t, r, b), CornerRadius(radius, radius)))
    }
}

private fun Path.circle(cx: Float, cy: Float, r: Float) {
    addOval(Rect(cx - r, cy - r, cx + r, cy + r))
}

private fun Path.arc(cx: Float, cy: Float, r: Float, start: Float, sweep: Float) {
    addArc(Rect(cx - r, cy - r, cx + r, cy + r), start, sweep)
}

private val starPoints = floatArrayOf(
    12f, 3.2f, 14.6f, 9.1f, 20.8f, 9.6f, 16.1f, 13.7f,
    17.5f, 19.8f, 12f, 16.5f, 6.5f, 19.8f, 7.9f, 13.7f,
    3.2f, 9.6f, 9.4f, 9.1f,
)

private fun Path.folderOutline() {
    moveTo(3f, 7.2f)
    cubicTo(3f, 6.1f, 3.8f, 5.4f, 4.9f, 5.4f)
    lineTo(9.2f, 5.4f)
    lineTo(11.4f, 8f)
    lineTo(19.1f, 8f)
    cubicTo(20.2f, 8f, 21f, 8.8f, 21f, 9.9f)
    lineTo(21f, 17.6f)
    cubicTo(21f, 18.7f, 20.2f, 19.4f, 19.1f, 19.4f)
    lineTo(4.9f, 19.4f)
    cubicTo(3.8f, 19.4f, 3f, 18.7f, 3f, 17.6f)
    close()
}

private fun Path.pageOutline() {
    poly(5.5f, 2.8f, 14.4f, 2.8f, 18.5f, 6.9f, 18.5f, 21.2f, 5.5f, 21.2f)
    close()
    poly(14.4f, 2.8f, 14.4f, 6.9f, 18.5f, 6.9f)
}

private fun Path.folderGlyph(y: Float) {
    moveTo(3.2f, y + 2.2f)
    cubicTo(3.2f, y + 1.4f, 3.8f, y + 0.9f, 4.7f, y + 0.9f)
    lineTo(9f, y + 0.9f)
    lineTo(11f, y + 3.2f)
    lineTo(19f, y + 3.2f)
    cubicTo(20f, y + 3.2f, 20.7f, y + 3.9f, 20.7f, y + 4.8f)
    lineTo(20.7f, y + 11.6f)
}

// ---------------------------------------------------------------------------------------------

private fun geometryFor(glyph: Glyph): GlyphGeometry = when (glyph) {
    Glyph.Home -> GlyphGeometry({
        poly(3f, 11f, 12f, 3.4f, 21f, 11f)
        l(5.7f, 9.7f, 5.7f, 20.2f)
        l(18.3f, 20.2f, 18.3f, 9.7f)
        l(9.8f, 20.2f, 9.8f, 14.6f)
        l(14.2f, 14.6f, 14.2f, 20.2f)
    })

    Glyph.Documents -> GlyphGeometry({
        box(3.6f, 7.2f, 16.4f, 20.8f, 2.6f)
        poly(7.8f, 7.2f, 7.8f, 4.2f, 9.8f, 3.2f, 18.6f, 3.2f, 20.4f, 5f, 20.4f, 16.6f, 18.4f, 17.6f)
        l(6.8f, 12.4f, 13.2f, 12.4f)
        l(6.8f, 16f, 11f, 16f)
    })

    Glyph.Tools -> GlyphGeometry(
        {
            l(3f, 7.4f, 21f, 7.4f)
            l(3f, 16.6f, 21f, 16.6f)
            circle(9f, 7.4f, 2.2f)
            circle(15f, 16.6f, 2.2f)
        },
    )

    Glyph.Sparkle -> GlyphGeometry(
        {
            closedPoly(12f, 2.6f, 13.7f, 8.6f, 19.8f, 10.3f, 13.7f, 12f, 12f, 18f, 10.3f, 12f, 4.2f, 10.3f, 10.3f, 8.6f)
            closedPoly(18.6f, 15.4f, 19.5f, 17.6f, 21.7f, 18.5f, 19.5f, 19.4f, 18.6f, 21.6f, 17.7f, 19.4f, 15.5f, 18.5f, 17.7f, 17.6f)
        },
    )

    Glyph.Settings -> {
        GlyphGeometry(
            build = {
                circle(12f, 12f, 3.3f)
                for (i in 0 until 8) {
                    val a = Math.toRadians((i * 45).toDouble())
                    val c = cos(a).toFloat()
                    val s = sin(a).toFloat()
                    l(12f + c * 6.4f, 12f + s * 6.4f, 12f + c * 8.9f, 12f + s * 8.9f)
                }
            },
        )
    }

    Glyph.Scan -> GlyphGeometry({
        l(4f, 8.6f, 4f, 6.1f)
        l(4f, 6.1f, 6.5f, 6.1f)
        l(17.5f, 6.1f, 20f, 6.1f)
        l(20f, 6.1f, 20f, 8.6f)
        l(20f, 15.4f, 20f, 17.9f)
        l(20f, 17.9f, 17.5f, 17.9f)
        l(6.5f, 17.9f, 4f, 17.9f)
        l(4f, 17.9f, 4f, 15.4f)
        l(7.4f, 12f, 16.6f, 12f)
    })

    Glyph.Camera -> GlyphGeometry({
        box(2.5f, 7f, 21.5f, 20.2f, 3.4f)
        circle(12f, 13.5f, 3.6f)
        poly(8.6f, 7f, 9.8f, 4.2f, 14.2f, 4.2f, 15.4f, 7f)
    })

    Glyph.Import -> GlyphGeometry({
        l(12f, 3.4f, 12f, 14.4f)
        poly(8f, 10.4f, 12f, 14.6f, 16f, 10.4f)
        poly(4f, 16.6f, 4f, 18.6f, 6.1f, 20.7f, 17.9f, 20.7f, 20f, 18.6f, 20f, 16.6f)
    })

    Glyph.Search -> GlyphGeometry({
        circle(10.5f, 10.5f, 6.3f)
        l(15.2f, 15.2f, 20.6f, 20.6f)
    })

    Glyph.Close -> GlyphGeometry({
        l(6.2f, 6.2f, 17.8f, 17.8f)
        l(17.8f, 6.2f, 6.2f, 17.8f)
    })

    Glyph.Back -> GlyphGeometry({
        l(20f, 12f, 4.6f, 12f)
        poly(11f, 5.6f, 4.6f, 12f, 11f, 18.4f)
    })

    Glyph.ChevronRight -> GlyphGeometry({ poly(9.6f, 5f, 16.6f, 12f, 9.6f, 19f) })
    Glyph.ChevronDown -> GlyphGeometry({ poly(5f, 9.6f, 12f, 16.6f, 19f, 9.6f) })
    Glyph.ChevronUp -> GlyphGeometry({ poly(5f, 14.4f, 12f, 7.4f, 19f, 14.4f) })
    Glyph.ChevronLeft -> GlyphGeometry({ poly(14.4f, 5f, 7.4f, 12f, 14.4f, 19f) })

    Glyph.Plus -> GlyphGeometry({
        l(12f, 4.6f, 12f, 19.4f)
        l(4.6f, 12f, 19.4f, 12f)
    })

    Glyph.Check -> GlyphGeometry({ poly(4.8f, 12.8f, 9.6f, 17.6f, 19.4f, 6.4f) })

    Glyph.More -> GlyphGeometry(
        build = {},
        dots = listOf(Dot(6f, 12f), Dot(12f, 12f), Dot(18f, 12f)),
    )

    Glyph.Trash -> GlyphGeometry({
        box(6.2f, 7.2f, 17.8f, 20.4f, 2.8f)
        l(3.6f, 7.2f, 20.4f, 7.2f)
        poly(9.2f, 7.2f, 9.2f, 4.4f, 14.8f, 4.4f, 14.8f, 7.2f)
        l(10.4f, 11f, 10.4f, 16.8f)
        l(13.6f, 11f, 13.6f, 16.8f)
    })

    Glyph.Rename, Glyph.Pen -> GlyphGeometry({
        poly(3.6f, 20.4f, 5.1f, 15.3f, 15.6f, 4.8f, 19.2f, 8.4f, 8.7f, 18.9f)
        close()
        l(5.1f, 15.3f, 8.7f, 18.9f)
    })

    Glyph.Move -> GlyphGeometry({
        l(4f, 8f, 20f, 8f)
        poly(16.4f, 4.4f, 20f, 8f, 16.4f, 11.6f)
        l(20f, 16f, 4f, 16f)
        poly(7.6f, 12.4f, 4f, 16f, 7.6f, 19.6f)
    })

    Glyph.Duplicate -> GlyphGeometry({
        box(3.4f, 7.6f, 15.6f, 20.6f, 2.4f)
        box(8.4f, 3.4f, 20.6f, 16.4f, 2.4f)
    })

    Glyph.Share -> GlyphGeometry(
        build = {
            l(7.6f, 11.1f, 15.9f, 7.2f)
            l(7.6f, 12.9f, 15.9f, 16.8f)
        },
        dots = listOf(Dot(6f, 12f, 1.9f), Dot(17.6f, 6.2f, 1.9f), Dot(17.6f, 17.8f, 1.9f)),
    )

    Glyph.Star -> GlyphGeometry({ closedPoly(*starPoints) })
    Glyph.StarFilled -> GlyphGeometry({ closedPoly(*starPoints) }, fill = true)

    Glyph.Crop -> GlyphGeometry({
        l(7f, 2.6f, 7f, 17f)
        l(7f, 17f, 21.4f, 17f)
        l(2.6f, 7f, 17f, 7f)
        l(17f, 7f, 17f, 21.4f)
    })

    Glyph.Rotate -> GlyphGeometry({
        arc(12f, 12.4f, 7.4f, 35f, 265f)
        poly(16.3f, 3.4f, 19.9f, 6.6f, 15.4f, 8.8f)
    })

    Glyph.Contrast -> GlyphGeometry({
        circle(12f, 12f, 8.6f)
        closedPoly(12f, 3.4f, 12f, 20.6f, 17.1f, 18.7f, 19.9f, 12f, 17.1f, 5.3f)
    })

    Glyph.TextScan -> GlyphGeometry({
        l(4f, 8.2f, 4f, 5.6f)
        l(4f, 5.6f, 6.6f, 5.6f)
        l(17.4f, 5.6f, 20f, 5.6f)
        l(20f, 5.6f, 20f, 8.2f)
        l(20f, 15.8f, 20f, 18.4f)
        l(20f, 18.4f, 17.4f, 18.4f)
        l(6.6f, 18.4f, 4f, 18.4f)
        l(4f, 18.4f, 4f, 15.8f)
        l(7.6f, 10.2f, 16.4f, 10.2f)
        l(7.6f, 13.8f, 13.6f, 13.8f)
    })

    Glyph.Pdf, Glyph.Page -> GlyphGeometry({
        pageOutline()
        l(8.2f, 12f, 15.8f, 12f)
        l(8.2f, 15.6f, 15.8f, 15.6f)
        l(8.2f, 18.6f, 12.6f, 18.6f)
    })

    Glyph.Signature -> GlyphGeometry({
        moveTo(3.6f, 16.2f)
        cubicTo(6.2f, 9.4f, 8.2f, 18.8f, 10.6f, 12.6f)
        cubicTo(12.6f, 7.6f, 14.2f, 17.2f, 17f, 11.4f)
        cubicTo(18.4f, 8.6f, 20.4f, 10.2f, 20.4f, 13.6f)
        l(3.6f, 20.2f, 20.4f, 20.2f)
    })

    Glyph.Lock -> GlyphGeometry({
        box(5f, 10.4f, 19f, 20.6f, 3f)
        arc(12f, 9.4f, 3.7f, 180f, 180f)
    })

    Glyph.Unlock -> GlyphGeometry({
        box(5f, 10.4f, 19f, 20.6f, 3f)
        arc(12f, 9.4f, 3.7f, 180f, 110f)
    })

    Glyph.Eye -> GlyphGeometry({
        moveTo(2.8f, 12f)
        cubicTo(5.6f, 7.2f, 18.4f, 7.2f, 21.2f, 12f)
        cubicTo(18.4f, 16.8f, 5.6f, 16.8f, 2.8f, 12f)
        close()
        circle(12f, 12f, 3.1f)
    })

    Glyph.Grid -> GlyphGeometry({
        box(3.6f, 3.6f, 10.4f, 10.4f, 2.2f)
        box(13.6f, 3.6f, 20.4f, 10.4f, 2.2f)
        box(3.6f, 13.6f, 10.4f, 20.4f, 2.2f)
        box(13.6f, 13.6f, 20.4f, 20.4f, 2.2f)
    })

    Glyph.ListView -> GlyphGeometry(
        build = {
            l(8f, 6.4f, 20.4f, 6.4f)
            l(8f, 12f, 20.4f, 12f)
            l(8f, 17.6f, 20.4f, 17.6f)
        },
        dots = listOf(Dot(4.6f, 6.4f, 1.4f), Dot(4.6f, 12f, 1.4f), Dot(4.6f, 17.6f, 1.4f)),
    )

    Glyph.Undo -> GlyphGeometry({
        arc(12f, 13.4f, 6.6f, 200f, 145f)
        poly(4.2f, 12.8f, 4.2f, 7.4f, 9.4f, 9.2f)
    })

    Glyph.Redo -> GlyphGeometry({
        arc(12f, 13.4f, 6.6f, 195f, -145f)
        poly(19.8f, 12.8f, 19.8f, 7.4f, 14.6f, 9.2f)
    })

    Glyph.Flash -> GlyphGeometry({
        closedPoly(13.2f, 2.4f, 5f, 13.8f, 11f, 13.8f, 10.6f, 21.6f, 19f, 10.2f, 13f, 10.2f)
    })

    Glyph.FlashOff -> GlyphGeometry({
        closedPoly(13.2f, 2.4f, 5f, 13.8f, 11f, 13.8f, 10.6f, 21.6f, 19f, 10.2f, 13f, 10.2f)
        l(3.4f, 3.4f, 20.6f, 20.6f)
    })

    Glyph.FlipCamera -> GlyphGeometry({
        box(2.5f, 7.4f, 21.5f, 20.4f, 3.4f)
        circle(12f, 13.9f, 3.4f)
        poly(9f, 7.4f, 10.2f, 4.6f, 13.8f, 4.6f, 15f, 7.4f)
        poly(6.4f, 11.6f, 4.6f, 13.4f, 6.4f, 15.2f)
    })

    Glyph.Folder -> GlyphGeometry({ folderOutline() })

    Glyph.FolderPlus -> GlyphGeometry({
        folderGlyph(4f)
        l(12f, 10.6f, 12f, 16.6f)
        l(9f, 13.6f, 15f, 13.6f)
    })

    Glyph.Sort -> GlyphGeometry({
        l(3.4f, 6.8f, 20.6f, 6.8f)
        l(3.4f, 12f, 13.4f, 12f)
        l(3.4f, 17.2f, 8.6f, 17.2f)
    })

    Glyph.Drag -> GlyphGeometry(
        build = {},
        dots = listOf(
            Dot(9f, 6f, 1.4f), Dot(9f, 12f, 1.4f), Dot(9f, 18f, 1.4f),
            Dot(15f, 6f, 1.4f), Dot(15f, 12f, 1.4f), Dot(15f, 18f, 1.4f),
        ),
    )

    Glyph.Qr -> GlyphGeometry(
        build = {
            box(3.4f, 3.4f, 9.6f, 9.6f, 2f)
            box(14.4f, 3.4f, 20.6f, 9.6f, 2f)
            box(3.4f, 14.4f, 9.6f, 20.6f, 2f)
        },
        dots = listOf(Dot(13.4f, 13.4f, 1.3f), Dot(17.4f, 13.4f, 1.3f), Dot(13.4f, 17.4f, 1.3f), Dot(18.4f, 18.4f, 1.7f)),
    )

    Glyph.Card -> GlyphGeometry({
        box(2.6f, 5.2f, 21.4f, 19.2f, 3f)
        circle(8.2f, 12.2f, 2.6f)
        l(13f, 10.2f, 19.4f, 10.2f)
        l(13f, 14.2f, 17.6f, 14.2f)
    })

    Glyph.Receipt -> GlyphGeometry({
        poly(5.2f, 2.8f, 18.8f, 2.8f, 18.8f, 21.2f, 16.5f, 19.3f, 14.2f, 21.2f, 11.9f, 19.3f, 9.6f, 21.2f, 7.3f, 19.3f, 5.2f, 21.2f)
        close()
        l(8.4f, 8.4f, 15.6f, 8.4f)
        l(8.4f, 12f, 15.6f, 12f)
    })

    Glyph.Passport -> GlyphGeometry({
        box(4.6f, 2.8f, 19.4f, 21.2f, 2.6f)
        circle(12f, 9.6f, 3.3f)
        l(8f, 16f, 16f, 16f)
        l(8f, 18.8f, 16f, 18.8f)
    })

    Glyph.Whiteboard -> GlyphGeometry({
        box(2.8f, 3.4f, 21.2f, 16.2f, 2.6f)
        l(8f, 16.2f, 6.4f, 20.8f)
        l(16f, 16.2f, 17.6f, 20.8f)
        l(7f, 7.6f, 17f, 7.6f)
        l(7f, 11.2f, 13.4f, 11.2f)
    })

    Glyph.Merge -> GlyphGeometry({
        l(3.4f, 5.4f, 10f, 12f)
        l(3.4f, 18.6f, 10f, 12f)
        l(10f, 12f, 20.4f, 12f)
        poly(16.8f, 8.4f, 20.4f, 12f, 16.8f, 15.6f)
    })

    Glyph.Split -> GlyphGeometry({
        l(3.4f, 12f, 13f, 12f)
        l(13f, 12f, 20.4f, 5.4f)
        l(13f, 12f, 20.4f, 18.6f)
        poly(17f, 4f, 20.4f, 5.4f, 18.6f, 8.6f)
        poly(17f, 20f, 20.4f, 18.6f, 18.6f, 15.4f)
    })

    Glyph.Compress -> GlyphGeometry({
        box(2.8f, 8f, 21.2f, 16f, 2.6f)
        l(12f, 2.6f, 12f, 6.2f)
        poly(9.6f, 4.2f, 12f, 6.4f, 14.4f, 4.2f)
        l(12f, 21.4f, 12f, 17.8f)
        poly(9.6f, 19.8f, 12f, 17.6f, 14.4f, 19.8f)
    })

    Glyph.Redact -> GlyphGeometry({
        box(3.4f, 4.6f, 20.6f, 19.4f, 2.6f)
        l(6.8f, 8.6f, 17.2f, 8.6f)
        box(6.4f, 11f, 17.6f, 13.6f, 0.8f)
        l(6.8f, 16.4f, 12.4f, 16.4f)
    })

    Glyph.Highlight -> GlyphGeometry({
        poly(4f, 15.4f, 8f, 12.4f, 15.6f, 4f, 19.6f, 8f, 12f, 15.6f)
        close()
        l(4f, 20.6f, 20f, 20.6f)
    })

    Glyph.Info -> GlyphGeometry(
        build = {
            circle(12f, 12f, 8.6f)
            l(12f, 11f, 12f, 16.8f)
        },
        dots = listOf(Dot(12f, 7.8f, 1.5f)),
    )

    Glyph.Download -> GlyphGeometry({
        l(12f, 3.4f, 12f, 14.8f)
        poly(8f, 10.8f, 12f, 15f, 16f, 10.8f)
        l(4.2f, 19.4f, 19.8f, 19.4f)
    })

    Glyph.Upload -> GlyphGeometry({
        l(12f, 20.6f, 12f, 9.2f)
        poly(8f, 13.2f, 12f, 9f, 16f, 13.2f)
        l(4.2f, 4.6f, 19.8f, 4.6f)
    })

    Glyph.Cloud -> GlyphGeometry({
        moveTo(7.2f, 18f)
        cubicTo(3.8f, 18f, 3.6f, 12.8f, 7.4f, 12.6f)
        cubicTo(7.2f, 7.4f, 14.6f, 6.4f, 16f, 11.4f)
        cubicTo(20f, 11.2f, 21.2f, 17.6f, 17f, 18f)
        close()
    })

    Glyph.Layers -> GlyphGeometry({
        closedPoly(12f, 3f, 21f, 7.6f, 12f, 12.2f, 3f, 7.6f)
        poly(3.4f, 12.2f, 12f, 16.6f, 20.6f, 12.2f)
        poly(3.4f, 16.4f, 12f, 20.8f, 20.6f, 16.4f)
    })

    Glyph.ZoomIn -> GlyphGeometry({
        circle(10.6f, 10.6f, 6.4f)
        l(15.4f, 15.4f, 20.6f, 20.6f)
        l(7.6f, 10.6f, 13.6f, 10.6f)
        l(10.6f, 7.6f, 10.6f, 13.6f)
    })

    Glyph.ZoomOut -> GlyphGeometry({
        circle(10.6f, 10.6f, 6.4f)
        l(15.4f, 15.4f, 20.6f, 20.6f)
        l(7.6f, 10.6f, 13.6f, 10.6f)
    })

    Glyph.Bell -> GlyphGeometry({
        moveTo(6.4f, 17.2f)
        cubicTo(7.6f, 17.2f, 7.4f, 15.6f, 7.4f, 12.8f)
        cubicTo(7.4f, 7.8f, 9.2f, 5.2f, 12f, 5.2f)
        cubicTo(14.8f, 5.2f, 16.6f, 7.8f, 16.6f, 12.8f)
        cubicTo(16.6f, 15.6f, 16.4f, 17.2f, 17.6f, 17.2f)
        close()
        l(4.6f, 17.2f, 19.4f, 17.2f)
        arc(12f, 18.6f, 2f, 0f, 180f)
    })

    Glyph.Calendar -> GlyphGeometry({
        box(3.4f, 5.6f, 20.6f, 20.6f, 2.8f)
        l(3.4f, 10.4f, 20.6f, 10.4f)
        l(8f, 3.2f, 8f, 7.8f)
        l(16f, 3.2f, 16f, 7.8f)
    })

    Glyph.Refresh -> GlyphGeometry({
        arc(12f, 12f, 7.2f, 300f, 290f)
        poly(16.6f, 3.2f, 19.8f, 6.6f, 15.2f, 8.4f)
    })

    Glyph.Shield -> GlyphGeometry({
        poly(12f, 2.8f, 20f, 5.8f, 20f, 12f, 12f, 21.2f, 4f, 12f, 4f, 5.8f)
        close()
        poly(8.2f, 11.8f, 11f, 14.6f, 16f, 9.4f)
    })

    Glyph.Fingerprint -> GlyphGeometry(
        build = {
            arc(12f, 13.2f, 7f, 190f, 160f)
            arc(12f, 13.2f, 4.4f, 190f, 160f)
            l(7.4f, 18.4f, 7f, 20.6f)
            l(16.6f, 18.4f, 17f, 20.6f)
        },
        dots = listOf(Dot(12f, 13.2f, 1.3f)),
    )

    Glyph.Language -> GlyphGeometry({
        circle(12f, 12f, 8.6f)
        arc(12f, 12f, 8.6f, 0f, 360f)
        moveTo(3.4f, 12f)
        cubicTo(6.2f, 8.4f, 17.8f, 8.4f, 20.6f, 12f)
        cubicTo(17.8f, 15.6f, 6.2f, 15.6f, 3.4f, 12f)
        l(12f, 3.4f, 12f, 20.6f)
    })

    Glyph.Storage -> GlyphGeometry({
        arc(12f, 6.2f, 8.4f, 0f, 360f)
        arc(12f, 12f, 8.4f, 0f, 360f)
        arc(12f, 17.8f, 8.4f, 0f, 360f)
        l(3.6f, 6.2f, 3.6f, 17.8f)
        l(20.4f, 6.2f, 20.4f, 17.8f)
    })

    Glyph.Warning -> GlyphGeometry(
        build = {
            poly(12f, 3.2f, 21.4f, 20.4f, 2.6f, 20.4f)
            close()
            l(12f, 9.4f, 12f, 14.6f)
        },
        dots = listOf(Dot(12f, 17.4f, 1.2f)),
    )

    Glyph.CheckCircle -> GlyphGeometry({
        circle(12f, 12f, 8.6f)
        poly(7.6f, 12.2f, 10.8f, 15.4f, 16.6f, 9f)
    })

    Glyph.Filter -> GlyphGeometry({
        closedPoly(3.4f, 5.4f, 20.6f, 5.4f, 13.6f, 13.2f, 13.6f, 20.2f, 10.4f, 18f, 10.4f, 13.2f)
    })

    Glyph.ArrowRight -> GlyphGeometry({
        l(3.6f, 12f, 19.6f, 12f)
        poly(13.8f, 6.2f, 19.6f, 12f, 13.8f, 17.8f)
    })

    Glyph.ImageText -> GlyphGeometry({
        box(3f, 3.6f, 21f, 16.6f, 2.4f)
        circle(8.4f, 8.8f, 1.8f)
        poly(4.6f, 15.4f, 9.6f, 10.4f, 13.4f, 14.2f, 16.2f, 11.4f, 19.4f, 14.6f)
        l(4f, 20.4f, 20f, 20.4f)
    })

    Glyph.Print -> GlyphGeometry({
        box(6.6f, 3.4f, 17.4f, 8.2f, 1.4f)
        box(3.4f, 8.2f, 20.6f, 15.4f, 2.4f)
        box(6.6f, 13.4f, 17.4f, 20.6f, 1.4f)
    })
}
