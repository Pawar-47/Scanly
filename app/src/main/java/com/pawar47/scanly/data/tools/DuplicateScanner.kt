package com.pawar47.scanly.data.tools

import com.pawar47.scanly.data.repo.DocumentRepository
import com.pawar47.scanly.domain.model.Document
import com.pawar47.scanly.domain.tools.DuplicateFinder
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * Finds duplicate documents by hashing the bytes of their first page.
 *
 * The hash is of the untouched original capture, so re-processing a page (crop, filter) does not
 * change its identity, and a document whose pages were all replaced by edits is still matched.
 * Hashing runs off the main thread and reads each file once.
 */
class DuplicateScanner(
    private val documents: DocumentRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

    data class Result(
        val groups: List<List<Document>>,
        val scanned: Int,
        val unreadable: Int,
    )

    suspend fun scan(): Result = withContext(ioDispatcher) {
        val live = documents.observeDocuments().first().filter { !it.trashed }
        val hashes = mutableMapOf<Long, String>()
        var unreadable = 0

        live.forEach { document ->
            val firstPage = documents.pages(document.id).firstOrNull()
            val hash = firstPage?.let { page -> hashFile(page.originalPath) }
            if (hash == null) unreadable++ else hashes[document.id] = hash
        }

        Result(
            groups = DuplicateFinder.findDuplicates(live, hashes),
            scanned = live.size,
            unreadable = unreadable,
        )
    }

    private fun hashFile(path: String): String? = runCatching {
        val file = File(path)
        if (!file.exists() || file.length() == 0L) return null
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().joinToString(separator = "") { byte -> "%02x".format(byte) }
    }.getOrNull()
}
