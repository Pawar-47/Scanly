package com.pawar47.scanly.core.share

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.pawar47.scanly.data.storage.DocumentStorage
import com.pawar47.scanly.domain.model.Document
import com.pawar47.scanly.domain.model.DocumentPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Hands documents to the system share sheet through FileProvider.
 *
 * Pages are staged in the app's cache so nothing the user owns is modified, and read
 * permission is granted per-URI to the receiving app only.
 */
class ShareManager(
    private val context: Context,
    private val storage: DocumentStorage,
) {

    suspend fun sharePages(document: Document, pages: List<DocumentPage>): Boolean =
        withContext(Dispatchers.IO) {
            val uris = ArrayList<android.net.Uri>()
            pages.forEachIndexed { index, page ->
                val source = File(page.displayPath)
                if (!source.exists()) return@forEachIndexed
                val target = File(storage.exportDir, "${document.id}_page_${index + 1}.jpg")
                if (runCatching { source.copyTo(target, overwrite = true) }.isSuccess) {
                    uris += FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        target,
                    )
                }
            }
            if (uris.isEmpty()) return@withContext false

            val intent = if (uris.size == 1) {
                Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.first())
            } else {
                Intent(Intent.ACTION_SEND_MULTIPLE)
                    .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            }
            intent.type = "image/jpeg"
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val chooser = Intent.createChooser(intent, document.title)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            true
        }

    /**
     * Shares one finished file — a generated PDF — from app-private storage.
     *
     * The file already lives under `documents/`, which the app's FileProvider exposes, so no
     * copy is staged and the bytes the user sees are the bytes that were written.
     */
    suspend fun shareFile(file: File, mimeType: String, title: String): Boolean =
        withContext(Dispatchers.IO) {
            if (!file.exists()) return@withContext false
            val uri = runCatching {
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file,
                )
            }.getOrNull() ?: return@withContext false

            val intent = Intent(Intent.ACTION_SEND)
                .putExtra(Intent.EXTRA_STREAM, uri)
                .setType(mimeType)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val chooser = Intent.createChooser(intent, title)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            true
        }

    /** Shares several finished files (exported PDFs) in one system sheet. */
    suspend fun shareFiles(files: List<File>, mimeType: String, title: String): Boolean =
        withContext(Dispatchers.IO) {
            val uris = files
                .filter { it.exists() }
                .mapNotNull { file ->
                    runCatching {
                        FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            file,
                        )
                    }.getOrNull()
                }
            if (uris.isEmpty()) return@withContext false

            val intent = if (uris.size == 1) {
                Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.first())
            } else {
                Intent(Intent.ACTION_SEND_MULTIPLE)
                    .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            }
            intent.type = mimeType
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val chooser = Intent.createChooser(intent, title)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            true
        }

    /** Shares recognised document text as plain text. */
    suspend fun shareText(text: String, title: String): Boolean = withContext(Dispatchers.IO) {
        if (text.isBlank()) return@withContext false
        val intent = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, title)
            .putExtra(Intent.EXTRA_TEXT, text)
        val chooser = Intent.createChooser(intent, title)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
        true
    }

    /** Removes staged export files. */
    suspend fun clearCache(): Long = withContext(Dispatchers.IO) {
        var freed = 0L
        storage.exportDir.listFiles()?.forEach { file ->
            freed += file.length()
            file.delete()
        }
        freed
    }
}
