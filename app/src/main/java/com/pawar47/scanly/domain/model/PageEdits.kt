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
        )
    }

    companion object {
        const val MIN_SIZE = 0.04f
    }
}

/**
 * Everything needed to rebuild a page from its original capture.
 *
 * The pipeline is always: original -> crop/perspective -> rotation -> preset -> adjustments ->
 * signature placements. Because these are parameters rather than pixels, undo/redo, re-editing
 * and "compare with original" all work without ever touching the source file.
 */
data class PageEdits(
    val rotationDegrees: Int = 0,
    val crop: Quad = Quad.FullFrame,
    val cornerOrder: Boolean = true,
    val filter: FilterPreset = FilterPreset.Original,
    val adjustments: Adjustments = Adjustments(),
    val signatures: List<SignaturePlacement> = emptyList(),
) {
    val hasCrop: Boolean get() = !crop.isFullFrame

    val isNeutral: Boolean
        get() = rotationDegrees % 360 == 0 && !hasCrop && filter == FilterPreset.Original &&
            adjustments.isNeutral && signatures.isEmpty()

    fun rotatedBy(delta: Int): PageEdits = copy(rotationDegrees = ((rotationDegrees + delta) % 360 + 360) % 360)

    companion object {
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
            "filter=${edits.filter.name}",
            "crop=$cropValue",
            "adj=$adjustments",
            "sig=${encodeSignatures(edits.signatures)}",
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

        return PageEdits(
            rotationDegrees = rotation,
            crop = crop,
            filter = filter,
            adjustments = adjustments,
            signatures = values["sig"]?.let(::decodeSignatures) ?: emptyList(),
        )
    }

    private fun encodeSignatures(placements: List<SignaturePlacement>): String =
        placements.joinToString(";") { placement ->
            "${placement.signatureId}:${placement.left.round()},${placement.top.round()}," +
                "${placement.width.round()},${placement.height.round()}"
        }

    private fun decodeSignatures(value: String): List<SignaturePlacement> {
        if (value.isBlank()) return emptyList()
        return value.split(";").mapNotNull { entry ->
            val separator = entry.indexOf(':')
            if (separator <= 0) return@mapNotNull null
            val id = entry.substring(0, separator).toLongOrNull() ?: return@mapNotNull null
            if (id <= 0L) return@mapNotNull null
            val parts = entry.substring(separator + 1).split(",")
            if (parts.size != 4) return@mapNotNull null
            val left = parts[0].toFloatOrNull() ?: return@mapNotNull null
            val top = parts[1].toFloatOrNull() ?: return@mapNotNull null
            val width = parts[2].toFloatOrNull() ?: return@mapNotNull null
            val height = parts[3].toFloatOrNull() ?: return@mapNotNull null
            SignaturePlacement(id, left, top, width, height).clamped()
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
