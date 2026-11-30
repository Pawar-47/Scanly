package com.pawar47.scanly.data.storage

import android.content.Context
import com.pawar47.scanly.core.imaging.BitmapIo
import com.pawar47.scanly.domain.ocr.OcrLine
import com.pawar47.scanly.domain.ocr.OcrLineCodec
import java.io.File
import kotlin.random.Random

/** The pair of files that back one scanned page. */
data class PageFiles(val original: File, val processed: File)

/**
 * All document bytes live under `filesDir/documents/<documentId>/`, so a document is one
 * directory: easy to size, delete, duplicate and (later) encrypt.
 */
class DocumentStorage(context: Context) {

    private val appContext = context.applicationContext

    val root: File
        get() = File(appContext.filesDir, "documents").apply { mkdirs() }

    /** Shared export staging area, safe to hand to FileProvider. */
    val exportDir: File
        get() = File(appContext.cacheDir, "exports").apply { mkdirs() }

    fun documentDir(documentId: Long): File = File(root, documentId.toString()).apply { mkdirs() }

    fun newPageFiles(documentId: Long): PageFiles {
        val token = System.currentTimeMillis().toString(36) + Random.nextInt(1000, 9999).toString(36)
        val dir = documentDir(documentId)
        return PageFiles(
            original = File(dir, "page_${token}_original.jpg"),
            processed = File(dir, "page_${token}_processed.jpg"),
        )
    }

    fun newImageFile(documentId: Long, suffix: String = "jpg"): File {
        val token = System.currentTimeMillis().toString(36) + Random.nextInt(1000, 9999).toString(36)
        return File(documentDir(documentId), "asset_$token.$suffix")
    }

    fun thumbnailFile(documentId: Long): File = File(documentDir(documentId), "thumb.jpg")

    /** Saved signatures live outside any document, one transparent PNG each. */
    val signatureDir: File
        get() = File(appContext.filesDir, "signatures").apply { mkdirs() }

    fun signatureFile(): File =
        File(signatureDir, "signature_${System.currentTimeMillis()}.png")

    /** Deterministic derivative path per page, so re-saving never orphans old derivatives. */
    fun processedFile(documentId: Long, pageId: Long): File =
        File(documentDir(documentId), "page_${pageId}_processed.jpg")

    /** Scratch space for live editor previews; safe to purge at any time. */
    val previewDir: File
        get() = File(appContext.cacheDir, "previews").apply { mkdirs() }

    fun newPreviewFile(pageId: Long): File =
        File(previewDir, "preview_${pageId}_${System.currentTimeMillis()}.jpg")

    fun clearOldPreviews(pageId: Long) {
        previewDir.listFiles()?.forEach { file ->
            if (file.name.startsWith("preview_${pageId}_")) {
                file.delete()
            }
        }
    }

    fun exportFile(documentId: Long, baseName: String, extension: String): File {
        val safeName = baseName.replace(Regex("[^A-Za-z0-9 _.-]"), "_").trim().ifEmpty { "Scanly" }
        return File(documentDir(documentId), "$safeName.$extension")
    }

    fun sizeOnDisk(documentId: Long): Long = documentDir(documentId)
        .walkTopDown()
        .filter { it.isFile }
        .sumOf { it.length() }

    fun deleteDocument(documentId: Long) {
        documentDir(documentId).deleteRecursively()
    }

    /** Copies every file of [sourceId] into [targetId], preserving file names. */
    fun copyDocument(sourceId: Long, targetId: Long) {
        val source = documentDir(sourceId)
        val target = documentDir(targetId)
        source.listFiles()?.forEach { file ->
            if (file.isFile) {
                val destination = File(target, file.name)
                if (destination.exists()) destination.delete()
                file.copyTo(destination, overwrite = true)
            }
        }
    }

    /**
     * Writes a versioned 512px cover preview for the library grid.
     *
     * FileImage caches decoded bitmaps by path. Replacing a fixed `thumb.jpg` therefore left the
     * old cover visible after a new page was captured. A new path makes the updated cover observable
     * without weakening the shared bitmap cache.
     */
    fun writeThumbnail(documentId: Long, source: File): String? {
        val directory = documentDir(documentId)
        val destination = File(directory, "thumb_${System.nanoTime()}.jpg")
        val written = writeThumbnailTo(source, destination) ?: return null
        directory.listFiles()?.forEach { file ->
            if (file != destination && (file.name == "thumb.jpg" || file.name.startsWith("thumb_"))) {
                file.delete()
            }
        }
        return written
    }

    /**
     * Writes a page-specific preview for the live scanner strip.
     *
     * A document cover is intentionally shared and overwritten as new pages arrive; it must never
     * be used as the identity of an individual page image because image caches key by path.
     */
    fun writePageThumbnail(documentId: Long, pageKey: String, source: File): String? {
        val safeKey = pageKey.replace(Regex("[^A-Za-z0-9_-]"), "_")
            .ifBlank { System.nanoTime().toString() }
        val destination = File(documentDir(documentId), "page_${safeKey}_thumb.jpg")
        return writeThumbnailTo(source, destination)
    }

    private fun writeThumbnailTo(source: File, destination: File): String? {
        val bitmap = BitmapIo.decodeFile(source, maxDimension = 1024) ?: return null
        val thumb = BitmapIo.thumbnail(bitmap, maxDimension = 512)
        val ok = BitmapIo.saveJpeg(thumb, destination, quality = 82)
        if (thumb !== bitmap) thumb.recycle()
        bitmap.recycle()
        return if (ok) destination.absolutePath else null
    }

    fun deleteFile(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        return runCatching { File(path).delete() }.getOrDefault(false)
    }

    /**
     * The recognised line boxes of a page, kept in its own document directory.
     *
     * OCR output is stored separately from the image and from the page row: re-running recognition is a
     * file swap with no schema change, and deleting a document deletes its boxes with it.
     */
    fun ocrLinesFile(documentId: Long, pageId: Long): File =
        File(documentDir(documentId), "page_${pageId}_ocr.txt")

    fun writeOcrLines(documentId: Long, pageId: Long, lines: List<OcrLine>): String? {
        val file = ocrLinesFile(documentId, pageId)
        if (lines.isEmpty()) {
            file.delete()
            return null
        }
        return runCatching {
            file.writeText(OcrLineCodec.encode(lines))
            file.absolutePath
        }.getOrNull()
    }

    fun readOcrLines(documentId: Long, pageId: Long): List<OcrLine> {
        val file = ocrLinesFile(documentId, pageId)
        if (!file.exists()) return emptyList()
        return OcrLineCodec.decode(runCatching { file.readText() }.getOrNull())
    }
}
