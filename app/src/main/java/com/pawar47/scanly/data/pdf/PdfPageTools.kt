package com.pawar47.scanly.data.pdf

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.pawar47.scanly.data.storage.DocumentStorage
import com.pawar47.scanly.domain.pdf.PdfPageSelection
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Page-level operations on PDF files that already exist: merge several, or keep, reorder and
 * rotate the pages of one.
 *
 * Both paths copy pages with `PDDocument.importPage`, so there is exactly one copy routine and a
 * merged file is written the same way an extracted one is. That is also why the import case is not
 * a second engine: PdfBox's `PDFMergerUtility` would add a second code path for no gain.
 *
 * The picked files are copied into the app's cache first, because a content provider hands out a
 * stream and PdfBox needs random access to the whole file. Copies are deleted as soon as the
 * operation ends — [discard] — and the written PDF is never inside that cache, so cleaning up can
 * never remove the result.
 *
 * Honest limits: this moves whole pages. It does not edit a page's content, does not fill forms and
 * does not redact — redaction of a PDF that still carries its text is not built, and a black
 * rectangle is never presented as one.
 */
class PdfPageTools(
    private val context: Context,
    private val storage: DocumentStorage,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

    /** A picked PDF, copied into app-private cache, with the page count read from the file. */
    data class Source(val name: String, val file: File, val pageCount: Int)

    sealed interface Outcome {
        data class Written(val file: File, val pageCount: Int, val sizeBytes: Long) : Outcome

        /** The file could not be read as a PDF. */
        data object Unreadable : Outcome

        /** Reading worked but writing did not. */
        data object Failed : Outcome
    }

    /** Copies each picked file into the cache and reads its page count. Unreadable ones are dropped. */
    suspend fun inspect(uris: List<Uri>): List<Source> = withContext(ioDispatcher) {
        PDFBoxResourceLoader.init(context.applicationContext)
        val sources = mutableListOf<Source>()
        for (uri in uris) {
            val file = copyToCache(uri) ?: continue
            val pages = pageCount(file)
            if (pages == null || pages <= 0) {
                file.delete()
                continue
            }
            sources += Source(name = displayName(uri, file), file = file, pageCount = pages)
        }
        sources
    }

    /**
     * Writes [selection] — 0-based, in output order — from [source] into [target], adding
     * [rotationDegrees] to every page. An index the file does not have is skipped rather than
     * failing the whole write; a selection with nothing valid in it fails.
     */
    suspend fun writeSelection(
        source: Source,
        selection: List<Int>,
        rotationDegrees: Int,
        target: File,
    ): Outcome = withContext(ioDispatcher) {
        if (selection.isEmpty()) return@withContext Outcome.Failed
        PDFBoxResourceLoader.init(context.applicationContext)
        val rotation = PdfPageSelection.rotation(rotationDegrees)
        val written = save(target) { output ->
            runCatching {
                PDDocument.load(source.file).use { input ->
                    copyInto(input, output, selection, rotation)
                }
            }.getOrDefault(0)
        }
        outcome(target, written)
    }

    /** Concatenates [sources] in the order given, rotating every page by [rotationDegrees]. */
    suspend fun merge(
        sources: List<Source>,
        rotationDegrees: Int,
        target: File,
    ): Outcome = withContext(ioDispatcher) {
        if (sources.isEmpty()) return@withContext Outcome.Failed
        PDFBoxResourceLoader.init(context.applicationContext)
        val rotation = PdfPageSelection.rotation(rotationDegrees)
        val written = save(target) { output ->
            var copied = 0
            for (source in sources) {
                runCatching {
                    PDDocument.load(source.file).use { input ->
                        val all = (0 until input.numberOfPages).toList()
                        copied += copyInto(input, output, all, rotation)
                    }
                }
            }
            copied
        }
        outcome(target, written)
    }

    /** Where a tool result is written: the shared export cache, never a document directory. */
    fun exportTarget(baseName: String, extension: String = "pdf"): File {
        val directory = File(storage.exportDir, "pdf_tools").apply { mkdirs() }
        val safeName = baseName
            .replace(Regex("[^A-Za-z0-9 _.-]"), "_")
            .trim()
            .ifEmpty { "Scanly" }
        return File(directory, "$safeName.$extension")
    }

    /** Deletes the cache copies [inspect] made. The written PDF is elsewhere and is left alone. */
    fun discard(sources: List<Source>) {
        sources.forEach { source -> runCatching { source.file.delete() } }
    }

    private fun save(target: File, fill: (PDDocument) -> Int): Int {
        val output = PDDocument()
        try {
            return runCatching {
                val copied = fill(output)
                if (copied <= 0) return@runCatching 0
                output.save(target)
                if (target.length() > 0L) copied else 0
            }.getOrDefault(0)
        } finally {
            runCatching { output.close() }
        }
    }

    private fun copyInto(
        input: PDDocument,
        output: PDDocument,
        indices: List<Int>,
        rotation: Int,
    ): Int {
        var copied = 0
        for (index in indices) {
            if (index < 0 || index >= input.numberOfPages) continue
            val imported = output.importPage(input.getPage(index))
            if (rotation != 0) {
                imported.rotation = ((imported.rotation + rotation) % 360 + 360) % 360
            }
            copied++
        }
        return copied
    }

    private fun outcome(target: File, pages: Int): Outcome = if (pages > 0) {
        Outcome.Written(file = target, pageCount = pages, sizeBytes = target.length())
    } else {
        Outcome.Failed
    }

    private fun pageCount(file: File): Int? = runCatching {
        PDDocument.load(file).use { it.numberOfPages }
    }.getOrNull()

    private fun copyToCache(uri: Uri): File? = runCatching {
        val target = File(context.cacheDir, "pdfsrc_${System.nanoTime()}.pdf")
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

    /** The file's display name without its extension, falling back to the cache file's own name. */
    private fun displayName(uri: Uri, fallback: File): String {
        val queried = runCatching {
            context.contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        }.getOrNull()
        val cleaned = queried
            ?.trim()
            ?.substringBeforeLast('.')
            ?.trim()
            ?.replace(Regex("[^A-Za-z0-9 _.-]"), "_")
        return cleaned?.takeIf { it.isNotEmpty() } ?: fallback.nameWithoutExtension
    }
}
