package com.pawar47.scanly.domain.pdf

import kotlin.math.roundToInt

/** Paper the generated PDF is laid out on. */
enum class PdfPageSize { A4, Letter, FitToImage }

/** Trade-off between file size and print quality for generated PDFs. */
enum class PdfQuality { High, Balanced, Small }

/**
 * Pure geometry for the PDF writer.
 *
 * Kept free of Android types so page layout — the part most likely to be silently wrong —
 * is covered by fast JVM tests instead of only being visible in a generated file.
 *
 * Units are PDF points (1/72 inch), which is what `PdfDocument.PageInfo` expects.
 */
object PdfLayout {

    const val A4_WIDTH = 595
    const val A4_HEIGHT = 842
    const val LETTER_WIDTH = 612
    const val LETTER_HEIGHT = 792
    const val DEFAULT_MARGIN = 18

    /** Where the page image lands on the paper, in points. */
    data class Geometry(
        val pageWidth: Int,
        val pageHeight: Int,
        val left: Int,
        val top: Int,
        val width: Int,
        val height: Int,
    ) {
        val right: Int get() = left + width
        val bottom: Int get() = top + height
    }

    /**
     * How much detail a compression level keeps.
     *
     * `PdfDocument` embeds bitmaps, so file size is driven by the pixels handed to it: the
     * render dimension is the long edge the page is decoded at, and the JPEG quality is used
     * when the derivative itself still has to be written.
     */
    data class RenderProfile(val renderDimension: Int, val jpegQuality: Int)

    fun renderProfile(quality: PdfQuality): RenderProfile = when (quality) {
        PdfQuality.High -> RenderProfile(renderDimension = 2400, jpegQuality = 92)
        PdfQuality.Balanced -> RenderProfile(renderDimension = 1800, jpegQuality = 82)
        PdfQuality.Small -> RenderProfile(renderDimension = 1280, jpegQuality = 66)
    }

    /**
     * Lays one captured page onto the chosen paper.
     *
     * A4 and Letter pick the orientation that matches the capture, keep a uniform margin and
     * centre the image without ever distorting its aspect ratio. `FitToImage` drops the margin
     * and scales the capture so its long edge is A4 height, preserving the page's own shape.
     */
    fun geometry(
        sourceWidth: Int,
        sourceHeight: Int,
        size: PdfPageSize,
        margin: Int = DEFAULT_MARGIN,
    ): Geometry {
        val sourceW = sourceWidth.coerceAtLeast(1)
        val sourceH = sourceHeight.coerceAtLeast(1)
        val landscape = sourceW > sourceH

        val paperWidth: Int
        val paperHeight: Int
        when (size) {
            PdfPageSize.A4 -> {
                paperWidth = if (landscape) A4_HEIGHT else A4_WIDTH
                paperHeight = if (landscape) A4_WIDTH else A4_HEIGHT
            }
            PdfPageSize.Letter -> {
                paperWidth = if (landscape) LETTER_HEIGHT else LETTER_WIDTH
                paperHeight = if (landscape) LETTER_WIDTH else LETTER_HEIGHT
            }
            PdfPageSize.FitToImage -> {
                val scale = A4_HEIGHT.toDouble() / maxOf(sourceW, sourceH)
                val pageWidth = (sourceW * scale).roundToInt().coerceAtLeast(1)
                val pageHeight = (sourceH * scale).roundToInt().coerceAtLeast(1)
                return Geometry(pageWidth, pageHeight, left = 0, top = 0, width = pageWidth, height = pageHeight)
            }
        }

        val safeMargin = margin.coerceIn(0, minOf(paperWidth, paperHeight) / 4)
        val boxWidth = paperWidth - safeMargin * 2
        val boxHeight = paperHeight - safeMargin * 2
        val scale = minOf(boxWidth.toDouble() / sourceW, boxHeight.toDouble() / sourceH)
        val drawWidth = (sourceW * scale).roundToInt().coerceIn(1, boxWidth)
        val drawHeight = (sourceH * scale).roundToInt().coerceIn(1, boxHeight)
        return Geometry(
            pageWidth = paperWidth,
            pageHeight = paperHeight,
            left = (paperWidth - drawWidth) / 2,
            top = (paperHeight - drawHeight) / 2,
            width = drawWidth,
            height = drawHeight,
        )
    }
}
