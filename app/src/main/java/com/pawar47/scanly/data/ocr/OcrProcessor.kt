package com.pawar47.scanly.data.ocr

import com.pawar47.scanly.core.imaging.BitmapIo
import com.pawar47.scanly.data.repo.DocumentRepository
import com.pawar47.scanly.data.storage.DocumentStorage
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
    /**
     * Where the line boxes are stored. Text goes on the page row because search reads it there; the
     * boxes go beside the page, so re-running recognition needs no schema change.
     */
    private val storage: DocumentStorage,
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

    fun supports(language: OcrLanguage): Boolean = engine.supports(language)

    suspend fun recognisePage(
        pageId: Long,
        language: OcrLanguage,
        maxDimension: Int = 2400,
    ): Summary? = withContext(ioDispatcher) {
        val page = documents.page(pageId) ?: return@withContext null
        if (!engine.supports(language)) {
            return@withContext Summary(language, recognisedPages = 0, emptyPages = 1, text = "")
        }

        val bitmap = BitmapIo.decodeFile(File(page.displayPath), maxDimension)
        if (bitmap == null) {
            documents.setPageOcr(pageId, null, OcrStatus.Failed)
        } else {
            // One inference, with the text taken from the lines when the engine reports boxes: the page
            // is never recognised twice just to get both.
            val lines = runCatching { engine.recogniseLines(bitmap, language) }
                .getOrDefault(emptyList())
            val raw = if (lines.isNotEmpty()) {
                lines.joinToString("\n") { line -> line.text }
            } else {
                runCatching { engine.recognise(bitmap, language) }.getOrNull()
            }
            bitmap.recycle()

            val cleaned = raw?.let(OcrText::clean)?.takeIf { it.isNotBlank() }
            documents.setPageOcr(
                pageId,
                cleaned,
                if (cleaned == null) OcrStatus.Failed else OcrStatus.Done,
            )
            // The boxes are kept beside the page, separately from the image and from the page row, so
            // re-running recognition is a file swap and the searchable export can place each line where
            // it was read.
            storage.writeOcrLines(page.documentId, pageId, lines)
        }

        val storedText = documents.page(pageId)?.ocrText?.takeIf { it.isNotBlank() }
        val hasAnyText = documents.pages(page.documentId).any { !it.ocrText.isNullOrBlank() }
        documents.markOcrIndexed(page.documentId, hasAnyText)
        Summary(
            language = language,
            recognisedPages = if (storedText == null) 0 else 1,
            emptyPages = if (storedText == null) 1 else 0,
            text = storedText.orEmpty(),
        )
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
            val lines = runCatching { engine.recogniseLines(bitmap, language) }
                .getOrDefault(emptyList())
            val raw = if (lines.isNotEmpty()) {
                lines.joinToString("\n") { line -> line.text }
            } else {
                runCatching { engine.recognise(bitmap, language) }.getOrNull()
            }
            bitmap.recycle()
            val cleaned = raw?.let(OcrText::clean)
            if (cleaned.isNullOrBlank()) {
                empty++
                documents.setPageOcr(page.id, null, OcrStatus.Failed)
            } else {
                recognised++
                texts += cleaned
                documents.setPageOcr(page.id, cleaned, OcrStatus.Done)
                storage.writeOcrLines(page.documentId, page.id, lines)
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
