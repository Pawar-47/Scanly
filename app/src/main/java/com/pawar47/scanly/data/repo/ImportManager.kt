package com.pawar47.scanly.data.repo

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.pawar47.scanly.core.imaging.BitmapIo
import com.pawar47.scanly.data.ocr.OcrProcessor
import com.pawar47.scanly.data.pdf.PdfRasterizer
import com.pawar47.scanly.data.prefs.AppSettings
import com.pawar47.scanly.data.prefs.SettingsRepository
import com.pawar47.scanly.data.storage.DocumentStorage
import com.pawar47.scanly.domain.model.DocumentSource
import com.pawar47.scanly.domain.model.NewPage
import com.pawar47.scanly.domain.model.OcrStatus
import com.pawar47.scanly.domain.ocr.OcrLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Brings images and PDFs from the system picker (or a share intent) into the library.
 *
 * Several selected images become one multi-page document, which is what users expect when
 * they pick a batch of photos of the same paperwork. Each PDF becomes its own document, because
 * two PDFs are almost never pages of one another.
 */
class ImportManager(
    private val context: Context,
    private val documents: DocumentRepository,
    private val storage: DocumentStorage,
    private val settings: SettingsRepository,
    private val pdfs: PdfRasterizer,
    private val ocr: OcrProcessor,
) {

    sealed interface Outcome {
        data class Imported(val documentId: Long, val pageCount: Int) : Outcome
        data class Failed(val reason: String) : Outcome
    }

    /**
     * Imports a picker result that may mix images and PDFs.
     *
     * Images are grouped into one document; every PDF gets its own. Returns the first document
     * that was created so the caller can open something useful.
     */
    suspend fun importSelection(uris: List<Uri>, titlePrefix: String = "Imported"): Outcome =
        withContext(Dispatchers.IO) {
            if (uris.isEmpty()) return@withContext Outcome.Failed("No files were selected.")

            val imageUris = mutableListOf<Uri>()
            val pdfUris = mutableListOf<Uri>()
            uris.forEach { uri -> if (isPdf(uri)) pdfUris += uri else imageUris += uri }

            var firstDocument: Long? = null
            var totalPages = 0
            var failure: String? = null

            if (imageUris.isNotEmpty()) {
                when (val outcome = importImages(imageUris, titlePrefix)) {
                    is Outcome.Imported -> {
                        if (firstDocument == null) firstDocument = outcome.documentId
                        totalPages += outcome.pageCount
                    }
                    is Outcome.Failed -> failure = outcome.reason
                }
            }

            pdfUris.forEach { uri ->
                when (val outcome = importPdf(uri, titlePrefix)) {
                    is Outcome.Imported -> {
                        if (firstDocument == null) firstDocument = outcome.documentId
                        totalPages += outcome.pageCount
                    }
                    is Outcome.Failed -> failure = outcome.reason
                }
            }

            val created = firstDocument
                ?: return@withContext Outcome.Failed(failure ?: "No readable files were found.")
            Outcome.Imported(documentId = created, pageCount = totalPages)
        }

    /** Rasterises a PDF into pages and stores it as one document. */
    suspend fun importPdf(uri: Uri, titlePrefix: String = "Imported"): Outcome =
        withContext(Dispatchers.IO) {
            val preferences = settings.settings.first()
            val quality = preferences.jpegQuality
            val documentId = documents.createDocument(
                title = documents.suggestedTitle(titlePrefix),
                source = DocumentSource.Imported,
            )

            when (val rasterised = pdfs.rasterise(uri, documentId, quality = quality)) {
                is PdfRasterizer.Outcome.Rasterised -> {
                    val ids = documents.appendPages(documentId, rasterised.pages)
                    ids.forEachIndexed { index, pageId ->
                        val pageText = rasterised.texts.getOrNull(index)?.takeIf { it.isNotBlank() }
                            ?: return@forEachIndexed
                        documents.setPageOcr(pageId, pageText, OcrStatus.Done)
                    }
                    autoIndexMissingPages(ids, preferences)
                    val hasText = documents.pages(documentId).any { !it.ocrText.isNullOrBlank() }
                    documents.markOcrIndexed(documentId, hasText)
                    rasterised.firstPage?.let { file ->
                        documents.setThumbnail(documentId, storage.writeThumbnail(documentId, file))
                    }
                    Outcome.Imported(documentId = documentId, pageCount = rasterised.pages.size)
                }
                PdfRasterizer.Outcome.Failed -> {
                    documents.deleteForever(documentId)
                    Outcome.Failed("That PDF could not be opened.")
                }
            }
        }

    private suspend fun autoIndexMissingPages(pageIds: List<Long>, preferences: AppSettings) {
        if (!preferences.ocrAutoIndex) return
        val language = when {
            preferences.ocrLatin -> OcrLanguage.Latin
            preferences.ocrDevanagari -> OcrLanguage.Devanagari
            preferences.ocrChinese -> OcrLanguage.Chinese
            preferences.ocrJapanese -> OcrLanguage.Japanese
            preferences.ocrArabic -> OcrLanguage.Arabic
            preferences.ocrUrdu -> OcrLanguage.Urdu
            else -> null
        } ?: return
        if (!ocr.supports(language)) return

        pageIds.forEach { pageId ->
            val page = documents.page(pageId) ?: return@forEach
            if (page.ocrText.isNullOrBlank()) {
                runCatching { ocr.recognisePage(pageId, language) }
            }
        }
    }

    private fun isPdf(uri: Uri): Boolean {
        val type = runCatching { context.contentResolver.getType(uri) }
            .getOrNull()
            ?.substringBefore(';')
            ?.trim()
            ?.lowercase()
        if (type == "application/pdf" || type == "application/x-pdf" || type == "application/vnd.adobe.pdf") {
            return true
        }
        if (type?.startsWith("image/") == true) return false

        // Some document providers report PDFs as application/octet-stream. Prefer the provider's
        // display name before falling back to the URI, rather than misrouting a PDF into the image decoder.
        val displayName = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
        val name = displayName ?: uri.lastPathSegment ?: uri.toString()
        return name.substringBefore('?').endsWith(".pdf", ignoreCase = true)
    }

    suspend fun importImages(uris: List<Uri>, titlePrefix: String = "Imported"): Outcome =
        withContext(Dispatchers.IO) {
            if (uris.isEmpty()) return@withContext Outcome.Failed("No files were selected.")

            val preferences = settings.settings.first()
            val quality = preferences.jpegQuality
            val documentId = documents.createDocument(
                title = documents.suggestedTitle(titlePrefix),
                source = DocumentSource.Imported,
            )

            val newPages = mutableListOf<NewPage>()
            var firstPage: File? = null
            var lastError: String? = null

            uris.forEach { uri ->
                val bitmap = BitmapIo.decodeUri(context, uri, BitmapIo.DEFAULT_MAX_DIMENSION)
                if (bitmap == null) {
                    lastError = "One file could not be read."
                    return@forEach
                }
                val files = storage.newPageFiles(documentId)
                val saved = BitmapIo.saveJpeg(bitmap, files.original, quality)
                if (saved) {
                    newPages += NewPage(
                        originalPath = files.original.absolutePath,
                        width = bitmap.width,
                        height = bitmap.height,
                    )
                    if (firstPage == null) firstPage = files.original
                } else {
                    lastError = "A page could not be written to storage."
                }
                bitmap.recycle()
            }

            if (newPages.isEmpty()) {
                documents.deleteForever(documentId)
                return@withContext Outcome.Failed(lastError ?: "No readable images were found.")
            }

            val pageIds = documents.appendPages(documentId, newPages)
            autoIndexMissingPages(pageIds, preferences)
            firstPage?.let { file ->
                documents.setThumbnail(documentId, storage.writeThumbnail(documentId, file))
            }
            Outcome.Imported(documentId = documentId, pageCount = newPages.size)
        }
}
