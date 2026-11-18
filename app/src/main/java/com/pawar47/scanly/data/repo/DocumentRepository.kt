package com.pawar47.scanly.data.repo

import com.pawar47.scanly.data.db.DocumentDao
import com.pawar47.scanly.data.db.DocumentEntity
import com.pawar47.scanly.data.db.PageDao
import com.pawar47.scanly.data.db.PageEntity
import com.pawar47.scanly.data.db.toDomain
import com.pawar47.scanly.data.storage.DocumentStorage
import com.pawar47.scanly.domain.model.Document
import com.pawar47.scanly.domain.model.DocumentPage
import com.pawar47.scanly.domain.model.DocumentSource
import com.pawar47.scanly.domain.model.NewPage
import com.pawar47.scanly.domain.model.OcrStatus
import com.pawar47.scanly.domain.model.PageEdits
import com.pawar47.scanly.domain.model.PageEditsCodec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File

/**
 * Single source of truth for document metadata and page rows.
 *
 * Screens never touch Room or the filesystem directly: everything goes through here so that
 * counters, thumbnails and on-disk bytes stay consistent with the rows that describe them.
 */
class DocumentRepository(
    private val documentDao: DocumentDao,
    private val pageDao: PageDao,
    private val storage: DocumentStorage,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    private companion object {
        const val MAX_TAG_LENGTH = 32
        const val MAX_TAGS = 24
    }

    fun observeDocuments(): Flow<List<Document>> =
        documentDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    fun observeDocument(id: Long): Flow<Document?> =
        documentDao.observeById(id).map { it?.toDomain() }

    fun observePages(documentId: Long): Flow<List<DocumentPage>> =
        pageDao.observeForDocument(documentId).map { rows -> rows.map { it.toDomain() } }

    suspend fun document(id: Long): Document? = documentDao.byId(id)?.toDomain()

    suspend fun pages(documentId: Long): List<DocumentPage> =
        pageDao.forDocument(documentId).map { it.toDomain() }

    suspend fun page(pageId: Long): DocumentPage? = pageDao.byId(pageId)?.toDomain()

    suspend fun suggestedTitle(prefix: String): String {
        val existing = documentDao.allTitles().toSet()
        val stamp = com.pawar47.scanly.domain.model.Formatting.dateStamp(clock())
        val base = "$prefix $stamp"
        if (!existing.contains(base)) return base
        var index = 2
        while (existing.contains("$base ($index)")) index++
        return "$base ($index)"
    }

    suspend fun createDocument(title: String, source: DocumentSource): Long {
        val now = clock()
        return documentDao.insert(
            DocumentEntity(
                title = title,
                createdAt = now,
                updatedAt = now,
                folderId = null,
                pageCount = 0,
                sizeBytes = 0,
                favourite = false,
                trashed = false,
                source = source.name,
                thumbnailPath = null,
                pdfPath = null,
                ocrIndexed = false,
                tags = "",
            ),
        )
    }

    suspend fun appendPages(documentId: Long, pages: List<NewPage>): List<Long> {
        if (pages.isEmpty()) return emptyList()
        val existing = pageDao.countForDocument(documentId)
        val rows = pages.mapIndexed { index, page ->
            PageEntity(
                documentId = documentId,
                position = existing + index,
                originalPath = page.originalPath,
                processedPath = page.processedPath,
                editSpec = PageEditsCodec.encode(page.edits),
                width = page.width,
                height = page.height,
                ocrText = null,
                ocrStatus = OcrStatus.None.name,
                ocrUpdatedAt = null,
            )
        }
        val ids = pageDao.insertAll(rows)
        refreshStats(documentId)
        return ids
    }

    suspend fun setThumbnail(documentId: Long, path: String?) {
        refreshStats(documentId, thumbnailPath = path)
    }

    suspend fun refreshStats(documentId: Long, thumbnailPath: String? = null) {
        val current = documentDao.byId(documentId) ?: return
        val count = pageDao.countForDocument(documentId)
        val size = storage.sizeOnDisk(documentId)
        documentDao.updateCounters(
            id = documentId,
            pageCount = count,
            sizeBytes = size,
            thumbnailPath = thumbnailPath ?: current.thumbnailPath,
            updatedAt = clock(),
        )
    }

    suspend fun rename(id: Long, title: String) {
        val trimmed = title.trim().ifEmpty { return }
        documentDao.rename(id, trimmed, clock())
    }

    /** Replaces a document's tags. Tags are trimmed, de-duplicated and capped. */
    suspend fun setTags(id: Long, tags: List<String>) {
        val cleaned = tags
            .map { it.trim().take(MAX_TAG_LENGTH) }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .take(MAX_TAGS)
        documentDao.setTags(id, cleaned.joinToString(","), clock())
    }

    suspend fun setFavourite(id: Long, favourite: Boolean) =
        documentDao.setFavourite(id, favourite, clock())

    suspend fun setTrashed(id: Long, trashed: Boolean) =
        documentDao.setTrashed(id, trashed, clock())

    suspend fun move(ids: List<Long>, folderId: Long?) {
        if (ids.isEmpty()) return
        documentDao.setFolder(ids, folderId, clock())
    }

    suspend fun setPdfPath(id: Long, path: String?) = documentDao.setPdfPath(id, path)

    suspend fun markOcrIndexed(id: Long, indexed: Boolean) = documentDao.setOcrIndexed(id, indexed)

    /** Removes the row and every file that belongs to the document. */
    suspend fun deleteForever(documentId: Long) {
        documentDao.deleteById(documentId)
        storage.deleteDocument(documentId)
    }

    suspend fun duplicate(documentId: Long): Long? {
        val original = documentDao.byId(documentId) ?: return null
        val sourcePages = pageDao.forDocument(documentId)
        val now = clock()
        val title = nextCopyTitle(original.title)
        val newId = documentDao.insert(
            original.copy(
                id = 0,
                title = title,
                createdAt = now,
                updatedAt = now,
                pageCount = 0,
                sizeBytes = 0,
                thumbnailPath = null,
                pdfPath = null,
            ),
        )

        val rows = sourcePages.map { page ->
            val files = storage.newPageFiles(newId)
            copyInto(page.originalPath, files.original)
            val processed = page.processedPath?.let { path ->
                copyInto(path, files.processed)
                files.processed.absolutePath
            }
            page.copy(
                id = 0,
                documentId = newId,
                originalPath = files.original.absolutePath,
                processedPath = processed,
            )
        }
        pageDao.insertAll(rows)

        original.thumbnailPath?.let { thumb ->
            val destination = storage.thumbnailFile(newId)
            File(thumb).takeIf { it.exists() }?.copyTo(destination, overwrite = true)
        }
        refreshStats(newId, thumbnailPath = storage.thumbnailFile(newId).absolutePath)
        return newId
    }

    suspend fun deletePage(pageId: Long) {
        val page = pageDao.byId(pageId) ?: return
        storage.deleteFile(page.originalPath)
        storage.deleteFile(page.processedPath)
        pageDao.deleteById(pageId)
        renumber(page.documentId)
        refreshStats(page.documentId)
    }

    suspend fun reorderPages(documentId: Long, orderedIds: List<Long>) {
        if (orderedIds.isEmpty()) return
        orderedIds.forEachIndexed { index, pageId -> pageDao.setPosition(pageId, index) }
        refreshStats(documentId)
    }

    /** Moves one page to another index, keeping the rest in order. */
    suspend fun movePage(documentId: Long, fromIndex: Int, toIndex: Int) {
        val pages = pageDao.forDocument(documentId)
        if (fromIndex == toIndex) return
        if (fromIndex !in pages.indices || toIndex !in pages.indices) return
        val ordered = pages.map { it.id }.toMutableList()
        val moved = ordered.removeAt(fromIndex)
        ordered.add(toIndex, moved)
        reorderPages(documentId, ordered)
    }

    /** Copies one page — files and edit parameters — to the end of its document. */
    suspend fun duplicatePage(pageId: Long): Long? {
        val page = pageDao.byId(pageId) ?: return null
        val files = storage.newPageFiles(page.documentId)
        copyInto(page.originalPath, files.original)
        val processed = page.processedPath?.let { path ->
            if (copyInto(path, files.processed)) files.processed.absolutePath else null
        }
        val inserted = pageDao.insertAll(
            listOf(
                page.copy(
                    id = 0,
                    position = pageDao.countForDocument(page.documentId),
                    originalPath = files.original.absolutePath,
                    processedPath = processed,
                ),
            ),
        ).firstOrNull() ?: return null
        refreshStats(page.documentId)
        return inserted
    }

    suspend fun updatePageEdits(pageId: Long, edits: PageEdits, processedPath: String?) {
        pageDao.setEdits(pageId, PageEditsCodec.encode(edits), processedPath)
        pageDao.byId(pageId)?.let { refreshStats(it.documentId) }
    }

    suspend fun setPageOcr(pageId: Long, text: String?, status: OcrStatus) {
        pageDao.setOcr(pageId, text, status.name, clock())
    }

    suspend fun searchDocumentIds(query: String): Set<Long> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptySet()
        return pageDao.documentIdsMatching(trimmed).toSet()
    }

    suspend fun storageTotals(): Pair<Int, Long> =
        documentDao.liveCount() to documentDao.totalBytes()

    private suspend fun renumber(documentId: Long) {
        pageDao.forDocument(documentId).forEachIndexed { index, page ->
            if (page.position != index) pageDao.setPosition(page.id, index)
        }
    }

    private fun copyInto(sourcePath: String, destination: File): Boolean {
        val source = File(sourcePath)
        if (!source.exists()) return false
        destination.parentFile?.mkdirs()
        return runCatching { source.copyTo(destination, overwrite = true) }.isSuccess
    }

    private suspend fun nextCopyTitle(title: String): String {
        val existing = documentDao.allTitles().toSet()
        val base = "$title copy"
        if (!existing.contains(base)) return base
        var index = 2
        while (existing.contains("$base $index")) index++
        return "$base $index"
    }
}
