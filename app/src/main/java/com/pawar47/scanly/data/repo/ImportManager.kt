package com.pawar47.scanly.data.repo

import android.content.Context
import android.net.Uri
import com.pawar47.scanly.core.imaging.BitmapIo
import com.pawar47.scanly.data.prefs.SettingsRepository
import com.pawar47.scanly.data.storage.DocumentStorage
import com.pawar47.scanly.domain.model.DocumentSource
import com.pawar47.scanly.domain.model.NewPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Brings images from the system picker (or a share intent) into the library.
 *
 * Several selected images become one multi-page document, which is what users expect when
 * they pick a batch of photos of the same paperwork.
 */
class ImportManager(
    private val context: Context,
    private val documents: DocumentRepository,
    private val storage: DocumentStorage,
    private val settings: SettingsRepository,
) {

    sealed interface Outcome {
        data class Imported(val documentId: Long, val pageCount: Int) : Outcome
        data class Failed(val reason: String) : Outcome
    }

    suspend fun importImages(uris: List<Uri>, titlePrefix: String = "Imported"): Outcome =
        withContext(Dispatchers.IO) {
            if (uris.isEmpty()) return@withContext Outcome.Failed("No files were selected.")

            val quality = settings.settings.first().jpegQuality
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

            documents.appendPages(documentId, newPages)
            firstPage?.let { file ->
                documents.setThumbnail(documentId, storage.writeThumbnail(documentId, file))
            }
            Outcome.Imported(documentId = documentId, pageCount = newPages.size)
        }
}
