package com.pawar47.scanly.data.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.pawar47.scanly.core.imaging.BitmapIo
import com.pawar47.scanly.data.storage.DocumentStorage
import com.pawar47.scanly.domain.model.NewPage
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Turns an existing PDF into page images, using the platform [PdfRenderer].
 *
 * Rendering to images (rather than keeping a second document format) means an imported PDF
 * immediately works with everything the app already does — viewing, cropping, enhancing,
 * re-export and sharing — with one code path.
 *
 * The selected file is copied into the cache first: `PdfRenderer` needs a seekable descriptor
 * and most content providers only hand out a stream. Nothing outside the app's own storage is
 * read after the copy, and the temporary file is always deleted.
 */
class PdfRasterizer(
    private val context: Context,
    private val storage: DocumentStorage,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

    private val text = PdfBoxText(context)

    sealed interface Outcome {
        /** Page images, the first page file, and the text already embedded in each page. */
        data class Rasterised(
            val pages: List<NewPage>,
            val firstPage: File?,
            val texts: List<String?> = emptyList(),
        ) : Outcome

        data object Failed : Outcome
    }

    suspend fun rasterise(
        uri: Uri,
        documentId: Long,
        maxDimension: Int = DEFAULT_MAX_DIMENSION,
        quality: Int = 88,
    ): Outcome = withContext(ioDispatcher) {
        val source = copyToCache(uri) ?: return@withContext Outcome.Failed
        try {
            // PdfRenderer throws for anything that is not a readable PDF; a bad file must come
            // back as a failed import, never as a crash.
            runCatching { render(source, documentId, maxDimension, quality) }
                .getOrDefault(Outcome.Failed)
        } finally {
            source.delete()
        }
    }

    private fun copyToCache(uri: Uri): File? = runCatching {
        val target = File(context.cacheDir, "import_${System.currentTimeMillis()}.pdf")
        val stream = context.contentResolver.openInputStream(uri) ?: return null
        stream.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
        if (target.length() <= 0L) {
            target.delete()
            return null
        }
        target
    }.getOrNull()

    private suspend fun render(
        source: File,
        documentId: Long,
        maxDimension: Int,
        quality: Int,
    ): Outcome {
        ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                if (renderer.pageCount <= 0) return Outcome.Failed

                val pages = mutableListOf<NewPage>()
                val texts = mutableListOf<String?>()
                var firstPage: File? = null

                for (index in 0 until renderer.pageCount) {
                    renderer.openPage(index).use { page ->
                        val scale = minOf(1f, maxDimension.toFloat() / maxOf(page.width, page.height))
                        val width = (page.width * scale).toInt().coerceAtLeast(1)
                        val height = (page.height * scale).toInt().coerceAtLeast(1)
                        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        try {
                            // PDF pages are transparent where nothing is drawn.
                            bitmap.eraseColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val files = storage.newPageFiles(documentId)
                            if (BitmapIo.saveJpeg(bitmap, files.original, quality)) {
                                pages += NewPage(
                                    originalPath = files.original.absolutePath,
                                    width = width,
                                    height = height,
                                )
                                // The embedded text is what makes an imported PDF searchable
                                // without running OCR over its rendering.
                                texts += text.pageText(source, index + 1)
                                if (firstPage == null) firstPage = files.original
                            }
                        } finally {
                            bitmap.recycle()
                        }
                    }
                }

                return if (pages.isEmpty()) {
                    Outcome.Failed
                } else {
                    Outcome.Rasterised(pages = pages, firstPage = firstPage, texts = texts)
                }
            }
        }
    }

    companion object {
        /** Matches the app's other decode ceilings so imported pages behave like captures. */
        const val DEFAULT_MAX_DIMENSION = 2200
    }
}
