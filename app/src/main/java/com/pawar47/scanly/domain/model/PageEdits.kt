package com.pawar47.scanly.domain.model

/** A point in normalised image space: 0,0 is the top-left corner, 1,1 the bottom-right. */
data class PointF2(val x: Float, val y: Float) {
    fun clamped(): PointF2 = PointF2(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
}

/**
 * The four corners of a document page, in normalised coordinates of the *original* capture.
 * Order is fixed: top-left, top-right, bottom-right, bottom-left, clockwise.
 */
data class Quad(
    val topLeft: PointF2 = PointF2(0f, 0f),
    val topRight: PointF2 = PointF2(1f, 0f),
    val bottomRight: PointF2 = PointF2(1f, 1f),
    val bottomLeft: PointF2 = PointF2(0f, 1f),
) {
    val points: List<PointF2> get() = listOf(topLeft, topRight, bottomRight, bottomLeft)

    fun withPoint(index: Int, point: PointF2): Quad = when (index) {
        0 -> copy(topLeft = point)
        1 -> copy(topRight = point)
        2 -> copy(bottomRight = point)
        3 -> copy(bottomLeft = point)
        else -> this
    }

    /**
     * One corner moved by [dx], [dy] and clamped to the frame.
     *
     * The editor's nudge pad uses this, a per cent per tap: clamping on every step is what stops a
     * corner being pushed off the page, where the crop would be rejected as unusable and the page
     * would silently fall back to the full frame. An index outside 0..3 returns the quad unchanged.
     */
    fun nudged(index: Int, dx: Float, dy: Float): Quad {
        val point = points.getOrNull(index) ?: return this
        return withPoint(
            index,
            PointF2(
                x = (point.x + dx).coerceIn(0f, 1f),
                y = (point.y + dy).coerceIn(0f, 1f),
            ),
        )
    }

    /** True when the quad is the untouched full frame. */
    val isFullFrame: Boolean
        get() = topLeft == PointF2(0f, 0f) &&
            topRight == PointF2(1f, 0f) &&
            bottomRight == PointF2(1f, 1f) &&
            bottomLeft == PointF2(0f, 1f)

    companion object {
        val FullFrame = Quad()
    }
}

/** Image enhancement presets. All are non-destructive parameter changes. */
enum class FilterPreset {
    Original,
    Auto,
    MagicColor,
    Grayscale,
    BlackAndWhite,
    ShadowFree,
    Brighten,
}

/** Fine manual adjustments layered on top of the preset. Normalised -1..1 deviating from 0. */
data class Adjustments(
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val sharpness: Float = 0f,
    val exposure: Float = 0f,
) {
    val isNeutral: Boolean
        get() = brightness == 0f && contrast == 0f && sharpness == 0f && exposure == 0f
}

/**
 * A saved signature placed on a page, in normalised coordinates of the processed page.
 *
 * Placement is a parameter like the crop and the rotation, so it is undoable, re-editable and
 * re-applied from the original on every save. It is a visual mark, not a cryptographic
 * signature, and nothing in the app presents it as one.
 */
data class SignaturePlacement(
    val signatureId: Long,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    /** Clockwise turn of the ink inside its box, in degrees, normalised to -180..180. */
    val rotationDegrees: Float = 0f,
) {
    /** Keeps the signature inside the page and above a legible minimum size. */
    fun clamped(): SignaturePlacement {
        val safeWidth = width.coerceIn(MIN_SIZE, 1f)
        val safeHeight = height.coerceIn(MIN_SIZE, 1f)
        return SignaturePlacement(
            signatureId = signatureId,
            left = left.coerceIn(0f, 1f - safeWidth),
            top = top.coerceIn(0f, 1f - safeHeight),
            width = safeWidth,
            height = safeHeight,
            rotationDegrees = normaliseAngle(rotationDegrees),
        )
    }

    companion object {
        const val MIN_SIZE = 0.04f

        /** Wraps any angle into -180..180 so a stored value is always comparable. */
        fun normaliseAngle(value: Float): Float {
            if (value.isNaN() || value.isInfinite()) return 0f
            val wrapped = ((value % 360f) + 360f) % 360f
            return if (wrapped > 180f) wrapped - 360f else wrapped
        }
    }
}

/**
 * A translucent highlight over part of a page, in normalised page coordinates.
 *
 * A parameter like the crop, so it is undoable and re-applied from the original on every save.
 */
data class Highlight(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
) {
    fun clamped(): Highlight {
        val safeWidth = width.coerceIn(MIN_SIZE, 1f)
        val safeHeight = height.coerceIn(MIN_SIZE, 1f)
        return Highlight(
            left = left.coerceIn(0f, 1f - safeWidth),
            top = top.coerceIn(0f, 1f - safeHeight),
            width = safeWidth,
            height = safeHeight,
        )
    }

    companion object {
        const val MIN_SIZE = 0.01f
    }
}

/** A pen stroke drawn on a page, as normalised points with a relative stroke width. */
data class InkStroke(
    val points: List<PointF2>,
    val width: Float = 0.004f,
) {
    fun clamped(): InkStroke = InkStroke(
        points = points.map { it.clamped() },
        width = width.coerceIn(0.001f, 0.05f),
    )
}

/** A short text note placed on a page, with its position and relative text size. */
data class TextNote(
    val text: String,
    val left: Float,
    val top: Float,
    val size: Float = 0.04f,
) {
    fun clamped(): TextNote = TextNote(
        text = text,
        left = left.coerceIn(0f, 1f),
        top = top.coerceIn(0f, 1f),
        size = size.coerceIn(MIN_SIZE, MAX_SIZE),
    )

    companion object {
        const val MIN_SIZE = 0.015f
        const val MAX_SIZE = 0.2f
    }
}

/** A region burned to solid black, so nothing underneath can be recovered from the page. */
data class Redaction(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
) {
    fun clamped(): Redaction {
        val safeWidth = width.coerceIn(MIN_SIZE, 1f)
        val safeHeight = height.coerceIn(MIN_SIZE, 1f)
        return Redaction(
            left = left.coerceIn(0f, 1f - safeWidth),
            top = top.coerceIn(0f, 1f - safeHeight),
            width = safeWidth,
            height = safeHeight,
        )
    }

    companion object {
        const val MIN_SIZE = 0.01f
    }
}

/**
 * Everything needed to rebuild a page from its original capture.
 *
 * The pipeline is always: original -> crop/perspective -> rotation -> preset -> adjustments ->
 * signatures -> highlights -> ink -> text notes -> redactions. Because these are parameters
 * rather than pixels, undo/redo, re-editing and "compare with original" all work without ever
 * touching the source.
 */
data class PageEdits(
    val rotationDegrees: Int = 0,
    val crop: Quad = Quad.FullFrame,
    val cornerOrder: Boolean = true,
    /**
     * Curvature correction along the page, -1..1, with 0 for a flat sheet.
     *
     * Positive means the middle of the page bows towards the camera — a receipt lying over the
     * edge of a desk, or the near half of a book. A single homography cannot express that because
     * it is not projective, so it is a parameter of its own rather than part of [crop], and
     * `MeshDewarp` applies the two together. Zero is exactly the old behaviour, pixel for pixel.
     */
    val curl: Float = 0f,
    /**
     * Straightening angle in degrees, -8..8, 0 for a page whose text is already level.
     *
     * Positive turns the page content **clockwise**, which is the direction `SkewEstimator`
     * reports, so a measured tilt is applied by adding it. Like [curl] it is geometry rather than
     * an effect, and both are applied in the same resampling as the perspective map.
     */
    val skew: Float = 0f,
    val filter: FilterPreset = FilterPreset.Original,
    val adjustments: Adjustments = Adjustments(),
    val signatures: List<SignaturePlacement> = emptyList(),
    val highlights: List<Highlight> = emptyList(),
    val ink: List<InkStroke> = emptyList(),
    val notes: List<TextNote> = emptyList(),
    val redactions: List<Redaction> = emptyList(),
) {
    val hasCrop: Boolean get() = !crop.isFullFrame

    val isNeutral: Boolean
        get() = rotationDegrees % 360 == 0 && !hasCrop && curl == 0f && skew == 0f &&
            filter == FilterPreset.Original &&
            adjustments.isNeutral && signatures.isEmpty() && highlights.isEmpty() &&
            ink.isEmpty() && notes.isEmpty() && redactions.isEmpty()

    fun rotatedBy(delta: Int): PageEdits =
        copy(rotationDegrees = ((rotationDegrees + delta) % 360 + 360) % 360)

    companion object {
        /** Bound on [skew], shared with the warp that applies it. */
        const val MAX_SKEW = 8f

        val None = PageEdits()
    }
}

/** OCR lifecycle for a page, surfaced in the document editor and library badges. */
enum class OcrStatus { None, Pending, Done, Failed }

/**
 * Serialises [PageEdits] into a compact, forward-compatible key/value string for Room.
 *
 * Written by hand rather than with a serialisation library so that:
 *  * the format is explicit and versionable,
 *  * decoding is tolerant — unknown keys are ignored and malformed values fall back to defaults,
 *  * the codec is covered by plain JVM tests.
 */
object PageEditsCodec {

    private const val VERSION = 1

    fun encode(edits: PageEdits): String {
        val crop = edits.crop
        val cropValue = listOf(
            crop.topLeft, crop.topRight, crop.bottomRight, crop.bottomLeft,
        ).joinToString(";") { "${it.x.round()},${it.y.round()}" }
        val adjustments = listOf(
            edits.adjustments.brightness.round(),
            edits.adjustments.contrast.round(),
            edits.adjustments.sharpness.round(),
            edits.adjustments.exposure.round(),
        ).joinToString(",")

        return listOf(
            "v=$VERSION",
            "rot=${edits.rotationDegrees}",
            "curl=${edits.curl.round()}",
            "skew=${edits.skew.round()}",
            "filter=${edits.filter.name}",
            "crop=$cropValue",
            "adj=$adjustments",
            "sig=${encodeSignatures(edits.signatures)}",
            "hl=${encodeHighlights(edits.highlights)}",
            "ink=${encodeInk(edits.ink)}",
            "note=${encodeNotes(edits.notes)}",
            "red=${encodeRedactions(edits.redactions)}",
        ).joinToString("|")
    }

    fun decode(spec: String?): PageEdits {
        if (spec.isNullOrBlank()) return PageEdits.None
        val values = spec.split("|").mapNotNull { entry ->
            val index = entry.indexOf('=')
            if (index <= 0) null else entry.substring(0, index) to entry.substring(index + 1)
        }.toMap()

        val rotation = values["rot"]?.toIntOrNull()?.let { ((it % 360) + 360) % 360 } ?: 0
        val filter = values["filter"]?.let { name ->
            FilterPreset.entries.firstOrNull { it.name == name }
        } ?: FilterPreset.Original
        val crop = values["crop"]?.let(::decodeQuad) ?: Quad.FullFrame
        val adjustments = values["adj"]?.let(::decodeAdjustments) ?: Adjustments()
        // Absent from every spec written before curvature existed, so a missing key means zero —
        // which is also why an old page re-renders exactly as it was saved.
        val curl = values["curl"]?.toFloatOrNull()?.coerceIn(-1f, 1f) ?: 0f
        val skew = values["skew"]?.toFloatOrNull()
            ?.coerceIn(-PageEdits.MAX_SKEW, PageEdits.MAX_SKEW) ?: 0f

        return PageEdits(
            rotationDegrees = rotation,
            crop = crop,
            curl = curl,
            skew = skew,
            filter = filter,
            adjustments = adjustments,
            signatures = values["sig"]?.let(::decodeSignatures) ?: emptyList(),
            highlights = values["hl"]?.let(::decodeHighlights) ?: emptyList(),
            ink = values["ink"]?.let(::decodeInk) ?: emptyList(),
            notes = values["note"]?.let(::decodeNotes) ?: emptyList(),
            redactions = values["red"]?.let(::decodeRedactions) ?: emptyList(),
        )
    }

    private fun encodeRedactions(redactions: List<Redaction>): String =
        redactions.joinToString(";") { redaction ->
            "${redaction.left.round()},${redaction.top.round()}," +
                "${redaction.width.round()},${redaction.height.round()}"
        }

    private fun decodeRedactions(value: String): List<Redaction> {
        if (value.isBlank()) return emptyList()
        return value.split(";").mapNotNull { entry ->
            val parts = entry.split(",")
            if (parts.size != 4) return@mapNotNull null
            val left = parts[0].toFloatOrNull() ?: return@mapNotNull null
            val top = parts[1].toFloatOrNull() ?: return@mapNotNull null
            val width = parts[2].toFloatOrNull() ?: return@mapNotNull null
            val height = parts[3].toFloatOrNull() ?: return@mapNotNull null
            Redaction(left, top, width, height).clamped()
        }
    }

    private fun encodeHighlights(highlights: List<Highlight>): String =
        highlights.joinToString(";") { highlight ->
            "${highlight.left.round()},${highlight.top.round()}," +
                "${highlight.width.round()},${highlight.height.round()}"
        }

    private fun decodeHighlights(value: String): List<Highlight> {
        if (value.isBlank()) return emptyList()
        return value.split(";").mapNotNull { entry ->
            val parts = entry.split(",")
            if (parts.size != 4) return@mapNotNull null
            val left = parts[0].toFloatOrNull() ?: return@mapNotNull null
            val top = parts[1].toFloatOrNull() ?: return@mapNotNull null
            val width = parts[2].toFloatOrNull() ?: return@mapNotNull null
            val height = parts[3].toFloatOrNull() ?: return@mapNotNull null
            Highlight(left, top, width, height).clamped()
        }
    }

    private fun encodeInk(strokes: List<InkStroke>): String =
        strokes.joinToString(";") { stroke ->
            stroke.points.joinToString(",") { point -> "${point.x.round()}:${point.y.round()}" }
        }

    private fun decodeInk(value: String): List<InkStroke> {
        if (value.isBlank()) return emptyList()
        return value.split(";").mapNotNull { entry ->
            val points = entry.split(",").mapNotNull { pair ->
                val xy = pair.split(":")
                if (xy.size != 2) return@mapNotNull null
                val x = xy[0].toFloatOrNull() ?: return@mapNotNull null
                val y = xy[1].toFloatOrNull() ?: return@mapNotNull null
                PointF2(x, y).clamped()
            }
            if (points.size < 2) return@mapNotNull null
            InkStroke(points).clamped()
        }
    }

    private fun encodeNotes(notes: List<TextNote>): String =
        notes.joinToString(";") { note ->
            "${encodeText(note.text)}:${note.left.round()},${note.top.round()}," +
                "${note.size.round()}"
        }

    private fun decodeNotes(value: String): List<TextNote> {
        if (value.isBlank()) return emptyList()
        return value.split(";").mapNotNull { entry ->
            val separator = entry.indexOf(':')
            if (separator <= 0) return@mapNotNull null
            val text = decodeText(entry.substring(0, separator))
            if (text.isBlank()) return@mapNotNull null
            val parts = entry.substring(separator + 1).split(",")
            if (parts.size != 3) return@mapNotNull null
            val left = parts[0].toFloatOrNull() ?: return@mapNotNull null
            val top = parts[1].toFloatOrNull() ?: return@mapNotNull null
            val size = parts[2].toFloatOrNull() ?: return@mapNotNull null
            TextNote(text, left, top, size).clamped()
        }
    }

    /** Percent-encodes the characters that the codec's separators would otherwise eat. */
    private fun encodeText(text: String): String {
        val builder = StringBuilder(text.length)
        text.forEach { char ->
            when (char) {
                '%', '|', ';', ':', ',' -> builder.append('%')
                    .append(char.code.toString(16).padStart(2, '0'))
                '\n' -> builder.append("%0a")
                '\r' -> Unit
                else -> builder.append(char)
            }
        }
        return builder.toString()
    }

    private fun decodeText(value: String): String {
        val builder = StringBuilder(value.length)
        var index = 0
        while (index < value.length) {
            val char = value[index]
            if (char == '%' && index + 2 < value.length) {
                val code = value.substring(index + 1, index + 3).toIntOrNull(16)
                if (code != null) {
                    builder.append(code.toChar())
                    index += 3
                    continue
                }
            }
            builder.append(char)
            index++
        }
        return builder.toString()
    }

    private fun encodeSignatures(placements: List<SignaturePlacement>): String =
        placements.joinToString(";") { placement ->
            "${placement.signatureId}:${placement.left.round()},${placement.top.round()}," +
                "${placement.width.round()},${placement.height.round()}," +
                placement.rotationDegrees.round()
        }

    private fun decodeSignatures(value: String): List<SignaturePlacement> {
        if (value.isBlank()) return emptyList()
        return value.split(";").mapNotNull { entry ->
            val separator = entry.indexOf(':')
            if (separator <= 0) return@mapNotNull null
            val id = entry.substring(0, separator).toLongOrNull() ?: return@mapNotNull null
            if (id <= 0L) return@mapNotNull null
            val parts = entry.substring(separator + 1).split(",")
            // Four parts is the format written before rotation existed; five includes it.
            if (parts.size != 4 && parts.size != 5) return@mapNotNull null
            val left = parts[0].toFloatOrNull() ?: return@mapNotNull null
            val top = parts[1].toFloatOrNull() ?: return@mapNotNull null
            val width = parts[2].toFloatOrNull() ?: return@mapNotNull null
            val height = parts[3].toFloatOrNull() ?: return@mapNotNull null
            val rotation = if (parts.size == 5) parts[4].toFloatOrNull() ?: 0f else 0f
            SignaturePlacement(id, left, top, width, height, rotation).clamped()
        }
    }

    private fun decodeQuad(value: String): Quad? {
        val parts = value.split(";")
        if (parts.size != 4) return null
        val points = parts.map { part ->
            val xy = part.split(",")
            if (xy.size != 2) return null
            val x = xy[0].toFloatOrNull() ?: return null
            val y = xy[1].toFloatOrNull() ?: return null
            PointF2(x, y).clamped()
        }
        return Quad(points[0], points[1], points[2], points[3])
    }

    private fun decodeAdjustments(value: String): Adjustments {
        val parts = value.split(",")
        if (parts.size != 4) return Adjustments()
        return Adjustments(
            brightness = parts[0].toFloatOrNull() ?: 0f,
            contrast = parts[1].toFloatOrNull() ?: 0f,
            sharpness = parts[2].toFloatOrNull() ?: 0f,
            exposure = parts[3].toFloatOrNull() ?: 0f,
        )
    }

    private fun Float.round(): String {
        val scaled = (this * 1000f).toInt()
        return (scaled / 1000f).toString()
    }
}

/** A page row joined with its document, used by the viewer and editor. */
data class DocumentPage(
    val id: Long,
    val documentId: Long,
    val position: Int,
    val originalPath: String,
    val processedPath: String?,
    val edits: PageEdits,
    val width: Int,
    val height: Int,
    val ocrText: String?,
    val ocrStatus: OcrStatus,
) {
    /** The best available bitmap to display for this page. */
    val displayPath: String get() = processedPath ?: originalPath
}

/** Describes a page that is about to be written to the database. */
data class NewPage(
    val originalPath: String,
    val processedPath: String? = null,
    val edits: PageEdits = PageEdits.None,
    val width: Int,
    val height: Int,
)
