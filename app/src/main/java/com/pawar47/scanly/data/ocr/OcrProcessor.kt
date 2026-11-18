package com.pawar47.scanly.data.ocr

import com.pawar47.scanly.core.imaging.BitmapIo
import com.pawar47.scanly.data.repo.DocumentRepository
import com.pawar47.scanly.domain.model.OcrStatus
import com.pawar47.scanly.domain.ocr.OcrLanguage
import com.pawar47.scanly.domain.ocr.OcrText
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Runs text recognition over a whole document and stores the result per page.
 *
 * Recognised text is written to the page row, which is what makes the library's existing search
 * work on document contents. Pages that fail are marked `Failed` rather than left `Pending`, so
 * the UI can tell "not read yet" apart from "nothing readable here".
 */
class OcrProcessor(
    private val engine: TextOcrEngine,
    private val documents: DocumentRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

    data class Summary(
        val language: OcrLanguage,
        val recognisedPages: Int,
        val emptyPages: Int,
        val text: String,
    ) {
        val hasText: Boolean get() = recognisedPages > 0
    }

    suspend fun recogniseDocument(
        documentId: Long,
        language: OcrLanguage,
        maxDimension: Int = 2400,
    ): Summary = withContext(ioDispatcher) {
        val pages = documents.pages(documentId)
        if (pages.isEmpty() || !engine.supports(language)) {
            return@withContext Summary(language, recognisedPages = 0, emptyPages = pages.size, text = "")
        }

        val texts = mutableListOf<String>()
        var recognised = 0
        var empty = 0

        pages.forEach { page ->
            val bitmap = BitmapIo.decodeFile(File(page.displayPath), maxDimension)
            if (bitmap == null) {
                empty++
                documents.setPageOcr(page.id, null, OcrStatus.Failed)
                return@forEach
            }
            val raw = try {
                engine.recognise(bitmap, language)
            } finally {
                bitmap.recycle()
            }
            val cleaned = raw?.let(OcrText::clean)
            if (cleaned.isNullOrBlank()) {
                empty++
                documents.setPageOcr(page.id, null, OcrStatus.Failed)
            } else {
                recognised++
                texts += cleaned
                documents.setPageOcr(page.id, cleaned, OcrStatus.Done)
            }
        }

        documents.markOcrIndexed(documentId, recognised > 0)
        Summary(
            language = language,
            recognisedPages = recognised,
            emptyPages = empty,
            text = OcrText.join(texts),
        )
    }
}
