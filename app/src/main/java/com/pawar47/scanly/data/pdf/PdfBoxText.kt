package com.pawar47.scanly.data.pdf

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Reads the text already embedded in a PDF with PdfBox-Android.
 *
 * The text is what the producer put in the file, so an imported invoice found in a search is
 * evidence of its own content rather than a guess from OCR. PdfBox needs its assets registered
 * once per process (`PDFBoxResourceLoader.init`), which is done here on first use instead of
 * asking every caller to remember. Extraction is one page at a time: a large document is not held
 * in memory as a whole string, and a page that fails only loses its own text.
 */
class PdfBoxText(
    private val context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

    @Volatile
    private var installed = false

    fun install() {
        if (installed) return
        PDFBoxResourceLoader.init(context.applicationContext)
        installed = true
    }

    /** Text of one page (one-based), or null when the page carries no extractable text. */
    suspend fun pageText(file: File, pageNumber: Int): String? = withContext(ioDispatcher) {
        if (!file.exists() || pageNumber < 1) return@withContext null
        install()
        runCatching {
            PDDocument.load(file).use { document ->
                if (pageNumber > document.numberOfPages) return@use null
                val stripper = PDFTextStripper().apply {
                    startPage = pageNumber
                    endPage = pageNumber
                }
                stripper.getText(document).trim().ifEmpty { null }
            }
        }.getOrNull()
    }
}
