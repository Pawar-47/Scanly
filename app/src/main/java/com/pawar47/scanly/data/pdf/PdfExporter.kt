package com.pawar47.scanly.data.pdf

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import com.pawar47.scanly.core.imaging.BitmapIo
import com.pawar47.scanly.data.storage.DocumentStorage
import com.pawar47.scanly.domain.model.Document
import com.pawar47.scanly.domain.model.DocumentPage
import com.pawar47.scanly.domain.pdf.PdfLayout
import com.pawar47.scanly.domain.pdf.PdfPageSize
import com.pawar47.scanly.domain.pdf.PdfQuality
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Writes a document's pages into a real PDF with the platform [PdfDocument] engine.
 *
 * Deliberately dependency-free: the app only needs image pages here, which the platform does
 * perfectly, and it keeps the offline-first promise. Writing happens to a scratch file first
 * and is moved into place only once every page has been embedded, so an interrupted export
 * never leaves a truncated PDF where the user expects a readable one.
 *
 * Compression is honest about what it does: pages are downsampled to the level's render
 * dimension before embedding, which is what reduces the file size. Text is not recompressed
 * and nothing is dropped silently.
 */
class PdfExporter(
    private val storage: DocumentStorage,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

    data class Result(val file: File, val pageCount: Int, val sizeBytes: Long)

    suspend fun export(
        document: Document,
        pages: List<DocumentPage>,
        pageSize: PdfPageSize = PdfPageSize.A4,
        quality: PdfQuality = PdfQuality.Balanced,
        /** Text drawn across every page when the user asked for a watermark; null for a clean PDF. */
        watermark: String? = null,
    ): Result? = withContext(ioDispatcher) {
        if (pages.isEmpty()) return@withContext null

        val profile = PdfLayout.renderProfile(quality)
        val pdf = PdfDocument()
        val target = storage.exportFile(document.id, document.title, "pdf")
        val scratch = File(target.parentFile, "tmp_${target.name}")
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        try {
            pages.forEachIndexed { index, page ->
                // Cancellation is checked between pages, which is the only place a page loop can stop
                // without leaving a half-written PDF: the scratch file is removed in `finally` below.
                currentCoroutineContext().ensureActive()
                val bitmap = BitmapIo.decodeFile(File(page.displayPath), profile.renderDimension)
                    ?: throw IllegalStateException("Page ${index + 1} could not be decoded")
                try {
                    val geometry = PdfLayout.geometry(bitmap.width, bitmap.height, pageSize)
                    val info = PdfDocument.PageInfo
                        .Builder(geometry.pageWidth, geometry.pageHeight, index + 1)
                        .create()
                    val pdfPage = pdf.startPage(info)
                    pdfPage.canvas.drawColor(Color.WHITE)
                    pdfPage.canvas.drawBitmap(
                        bitmap,
                        null,
                        Rect(geometry.left, geometry.top, geometry.right, geometry.bottom),
                        paint,
                    )
                    val mark = watermark?.trim()
                    if (!mark.isNullOrEmpty()) {
                        // Drawn after the page and only when the user asked for it: light grey and
                        // rotated, so it cannot be mistaken for the document's own content, and it is
                        // painted, never written into any text layer.
                        pdfPage.canvas.save()
                        pdfPage.canvas.rotate(-WATERMARK_ANGLE, geometry.pageWidth / 2f, geometry.pageHeight / 2f)
                        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = Color.argb(WATERMARK_ALPHA, WATERMARK_INK, WATERMARK_INK, WATERMARK_INK)
                            textSize = geometry.pageWidth / WATERMARK_DIVISOR
                            textAlign = Paint.Align.CENTER
                        }
                        pdfPage.canvas.drawText(
                            mark,
                            geometry.pageWidth / 2f,
                            geometry.pageHeight / 2f,
                            textPaint,
                        )
                        pdfPage.canvas.restore()
                    }
                    pdf.finishPage(pdfPage)
                } finally {
                    bitmap.recycle()
                }
            }

            FileOutputStream(scratch).use { output -> pdf.writeTo(output) }
            if (target.exists()) target.delete()
            if (!scratch.renameTo(target)) {
                scratch.copyTo(target, overwrite = true)
            }
            Result(file = target, pageCount = pages.size, sizeBytes = target.length())
        } catch (cancelled: CancellationException) {
            // Cancellation must not be reported as a failure: the caller shows "cancelled", and a retry
            // is offered there.
            throw cancelled
        } catch (error: Exception) {
            null
        } finally {
            pdf.close()
            storage.deleteFile(scratch.absolutePath)
        }
    }

    private companion object {
        /** Watermark ink: grey enough to read, faint enough to leave the page legible. */
        const val WATERMARK_INK = 120
        const val WATERMARK_ALPHA = 48
        const val WATERMARK_ANGLE = -32f
        const val WATERMARK_DIVISOR = 18f
    }
}
