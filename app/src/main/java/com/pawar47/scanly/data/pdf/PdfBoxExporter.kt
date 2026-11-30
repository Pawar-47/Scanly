package com.pawar47.scanly.data.pdf

import android.content.Context
import com.pawar47.scanly.core.imaging.BitmapIo
import com.pawar47.scanly.data.storage.DocumentStorage
import com.pawar47.scanly.domain.model.Document
import com.pawar47.scanly.domain.model.DocumentPage
import com.pawar47.scanly.domain.pdf.PdfLayout
import com.pawar47.scanly.domain.pdf.PdfPageSize
import com.pawar47.scanly.domain.pdf.PdfQuality
import com.pawar47.scanly.domain.pdf.PdfTextLayer
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.pawar47.scanly.data.pdf.ScriptText
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Calendar

/**
 * Writes a PDF with an invisible, selectable text layer.
 *
 * `PdfDocument` cannot draw text at all, so this uses PdfBox — the same engine the app already
 * reads with — and writes each page's OCR text with [RenderingMode.NEITHER]: nothing is painted,
 * yet a reader can select and search the words.
 *
 * Honest limits, stated rather than hidden: the built-in Helvetica font only encodes Latin-1, so
 * a page whose recognised text is not Latin (Urdu, Devanagari, CJK) keeps its image **without**
 * a layer instead of writing mojibake; and each line is placed on its own row down the page, so
 * the words are searchable but not laid over the pixels they came from.
 */
class PdfBoxExporter(
    private val context: Context,
    private val storage: DocumentStorage,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

    data class Result(
        val file: File,
        val pageCount: Int,
        val sizeBytes: Long,
        val layeredPages: Int,
    )

    suspend fun exportWithTextLayer(
        document: Document,
        pages: List<DocumentPage>,
        pageSize: PdfPageSize = PdfPageSize.A4,
        quality: PdfQuality = PdfQuality.Balanced,
    ): Result? = withContext(ioDispatcher) {
        if (pages.isEmpty()) return@withContext null

        val profile = PdfLayout.renderProfile(quality)
        val target = storage.exportFile(document.id, "${document.title} text", "pdf")
        val scratch = File(target.parentFile, "tmp_${target.name}")

        PDFBoxResourceLoader.init(context.applicationContext)
        val pdf = PDDocument()
        // The bundled Noto Naskh Arabic (OFL) covers the presentation forms of Arabic and Urdu, which
        // Helvetica cannot encode at all. It is loaded from the APK, so this stays offline; a build or a
        // device where it will not load keeps the Latin-only layer instead of writing mojibake.
        val scriptFont = runCatching {
            context.assets.open(SCRIPT_FONT).use { input -> PDType0Font.load(pdf, input) }
        }.getOrNull()
        var layered = 0

        try {
            pages.forEach { page ->
                val source = File(page.displayPath)
                if (!source.exists()) return@forEach
                val bitmap = BitmapIo.decodeFile(source, profile.renderDimension) ?: return@forEach
                val geometry = PdfLayout.geometry(bitmap.width, bitmap.height, pageSize)
                bitmap.recycle()

                val pdPage = PDPage(
                    PDRectangle(
                        geometry.pageWidth.toFloat(),
                        geometry.pageHeight.toFloat(),
                    ),
                )
                pdf.addPage(pdPage)

                // PdfBox-Android has no ImageIO: JPEGFactory reads the JPEG itself, and
                // LosslessFactory covers a page that is not one.
                val image = runCatching {
                    FileInputStream(source).use { input ->
                        JPEGFactory.createFromStream(pdf, input)
                    }
                }.getOrNull() ?: run {
                    val fallback = BitmapIo.decodeFile(source, profile.renderDimension)
                        ?: return@forEach
                    try {
                        LosslessFactory.createFromImage(pdf, fallback)
                    } finally {
                        fallback.recycle()
                    }
                }
                PDPageContentStream(pdf, pdPage).use { stream ->
                    stream.drawImage(
                        image,
                        0f,
                        0f,
                        pdPage.mediaBox.width,
                        pdPage.mediaBox.height,
                    )
                }

                // A redacted page keeps its image but never its words: writing the recognised
                // text back into the layer would hand the reader exactly what the redaction
                // removed, which is the failure mode that makes fake redaction dangerous.
                val redacted = page.edits.redactions.isNotEmpty()
                val boxes = if (redacted) {
                    emptyList()
                } else {
                    storage.readOcrLines(page.documentId, page.id)
                        // A line is kept when it can be written: with the script font every line can
                        // be shaped, and without it only Latin-1 can be encoded at all.
                        .filter { box -> PdfTextLayer.lines(box.text, scriptFont == null).isNotEmpty() }
                }
                if (boxes.isNotEmpty()) {
                    // Text is drawn where the recogniser read it, so a reader's selection lands on
                    // the words instead of on a row of its own.
                    val pageHeight = pdPage.mediaBox.height
                    val pageWidth = pdPage.mediaBox.width
                    PDPageContentStream(pdf, pdPage, PDPageContentStream.AppendMode.APPEND, true, true)
                        .use { stream ->
                            stream.setRenderingMode(RenderingMode.NEITHER)
                            boxes.forEach { box ->
                                val font = fontFor(box.text, scriptFont) ?: return@forEach
                                val writable = writableText(box.text) ?: return@forEach
                                val size = ((box.bottom - box.top) * pageHeight * SIZE_RATIO)
                                    .coerceIn(MIN_FONT_SIZE, MAX_FONT_SIZE)
                                stream.setFont(font, size)
                                stream.beginText()
                                stream.newLineAtOffset(
                                    (box.left * pageWidth).coerceIn(0f, pageWidth),
                                    ((1f - box.bottom) * pageHeight).coerceIn(0f, pageHeight),
                                )
                                stream.showText(writable)
                                stream.endText()
                            }
                        }
                    layered++
                } else {
                    val lines = if (redacted) {
                        emptyList()
                    } else {
                        PdfTextLayer.lines(page.ocrText, latinOnly = scriptFont == null)
                    }
                    if (lines.isNotEmpty()) {
                        val pageHeight = pdPage.mediaBox.height
                        val lineHeight = (pageHeight / (lines.size + 2f)).coerceIn(6f, 18f)
                        PDPageContentStream(pdf, pdPage, PDPageContentStream.AppendMode.APPEND, true, true)
                            .use { stream ->
                                stream.setRenderingMode(RenderingMode.NEITHER)
                                lines.forEachIndexed { index, line ->
                                    val font = fontFor(line, scriptFont) ?: return@forEachIndexed
                                    val writable = writableText(line) ?: return@forEachIndexed
                                    stream.setFont(font, lineHeight)
                                    stream.beginText()
                                    stream.newLineAtOffset(
                                        lineHeight,
                                        pageHeight - (index + 2) * lineHeight,
                                    )
                                    stream.showText(writable)
                                    stream.endText()
                                }
                            }
                        layered++
                    }
                }
            }

            if (pdf.numberOfPages == 0) return@withContext null

            // Metadata belongs in a PDF that carries a text layer: this is a real PDF, not an image
            // bundle. The page count is inherent, the creation date is this export, and the tags become
            // keywords, so a reader's file list shows something a person chose.
            pdf.documentInformation.apply {
                title = document.title
                author = AUTHOR
                creator = AUTHOR
                subject = document.tags.joinToString(", ")
                keywords = document.tags.joinToString(", ")
                val now = Calendar.getInstance()
                creationDate = now
                modificationDate = now
            }

            pdf.save(scratch)
            if (target.exists()) target.delete()
            if (!scratch.renameTo(target)) {
                scratch.copyTo(target, overwrite = true)
            }
            Result(
                file = target,
                pageCount = pdf.numberOfPages,
                sizeBytes = target.length(),
                layeredPages = layered,
            )
        } catch (error: Exception) {
            null
        } finally {
            runCatching { pdf.close() }
            if (scratch.exists()) scratch.delete()
        }
    }

    /** Helvetica for a Latin line, the bundled script font for anything else; null when neither. */
    private fun fontFor(text: String, scriptFont: PDFont?): PDFont? =
        if (PdfTextLayer.isLatin(text)) PDType1Font.HELVETICA else scriptFont

    /**
     * The text a content stream can draw: a Latin line as it is, any other line shaped into its
     * presentation forms, and null when the platform shaper refuses it.
     */
    private fun writableText(text: String): String? =
        if (ScriptText.needsShaping(text)) ScriptText.shape(text) else text

    private companion object {
        /** Written into every exported PDF's author and creator fields. */
        const val AUTHOR = "Scanly"

        /** Font size as a share of the line's own box height, so it fits the words it came from. */
        const val SIZE_RATIO = 0.9f

        const val MIN_FONT_SIZE = 4f
        const val MAX_FONT_SIZE = 24f

        /** The bundled font for scripts the built-in Latin font cannot encode. */
        const val SCRIPT_FONT = "fonts/NotoNaskhArabic.ttf"
    }
}

