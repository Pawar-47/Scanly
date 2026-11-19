package com.pawar47.scanly.data.export

import com.pawar47.scanly.core.imaging.BitmapIo
import com.pawar47.scanly.data.storage.DocumentStorage
import com.pawar47.scanly.domain.model.Document
import com.pawar47.scanly.domain.model.DocumentPage
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Writes documents out as image files, a ZIP or plain text, ready to share.
 *
 * Everything is staged in the app's export cache, never written into the document directory,
 * so an export cannot damage the pages it reads. JPEG export copies the page as it is; PNG export
 * re-encodes it losslessly, which is larger but keeps every pixel exactly as it was processed.
 */
class DocumentExporter(private val storage: DocumentStorage) {

    enum class Format { Jpeg, Png }

    private companion object {
        const val REDACTED_MARKER = "[redacted page]"
    }

    /** Page files for one document, named after it and numbered in reading order. */
    fun pageFiles(
        document: Document,
        pages: List<DocumentPage>,
        format: Format,
        maxDimension: Int = 2400,
    ): List<File> {
        if (pages.isEmpty()) return emptyList()
        val directory = File(storage.exportDir, "doc_${document.id}").apply { mkdirs() }
        val extension = if (format == Format.Png) "png" else "jpg"
        val base = safeName(document.title)
        val files = mutableListOf<File>()

        pages.forEachIndexed { index, page ->
            val source = File(page.displayPath)
            if (!source.exists()) return@forEachIndexed
            val target = File(directory, "${base}_page_${index + 1}.$extension")
            val written = when (format) {
                Format.Jpeg -> runCatching {
                    source.copyTo(target, overwrite = true)
                }.isSuccess
                Format.Png -> {
                    val bitmap = BitmapIo.decodeFile(source, maxDimension)
                    if (bitmap == null) {
                        false
                    } else {
                        try {
                            BitmapIo.savePng(bitmap, target)
                        } finally {
                            bitmap.recycle()
                        }
                    }
                }
            }
            if (written) files += target
        }
        return files
    }

    /** Packs the given files into one ZIP, or null when there is nothing to pack. */
    fun zip(files: List<File>, name: String): File? {
        if (files.isEmpty()) return null
        val target = File(storage.exportDir, "${safeName(name)}.zip")
        val written = runCatching {
            ZipOutputStream(target.outputStream().buffered()).use { zip ->
                val seen = mutableSetOf<String>()
                files.forEach { file ->
                    if (!file.exists()) return@forEach
                    var entryName = file.name
                    var suffix = 2
                    while (!seen.add(entryName)) {
                        entryName = "${file.nameWithoutExtension} ($suffix).${file.extension}"
                        suffix++
                    }
                    zip.putNextEntry(ZipEntry(entryName))
                    file.inputStream().use { input -> input.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }.isSuccess
        return if (written && target.length() > 0L) target else null
    }

    /** Writes recognised text to the export cache, or null when there is nothing to write. */
    fun textFile(name: String, text: String): File? {
        if (text.isBlank()) return null
        val target = File(storage.exportDir, "${safeName(name)}.txt")
        return if (runCatching { target.writeText(text) }.isSuccess) target else null
    }

    /**
     * Recognised text for export.
     *
     * A page carrying a redaction contributes a marker instead of its text. The pixels were
     * burned away on save, so exporting the words the OCR read before that would undo the
     * redaction in the one place nobody would think to check.
     */
    fun recognisedText(pages: List<DocumentPage>): String = pages.mapNotNull { page ->
        val text = page.ocrText?.trim()
        when {
            page.edits.redactions.isNotEmpty() -> REDACTED_MARKER
            text.isNullOrEmpty() -> null
            else -> text
        }
    }.joinToString("\n\n")

    private fun safeName(value: String): String = value
        .replace(Regex("[^A-Za-z0-9 _.-]"), "_")
        .trim()
        .ifEmpty { "Scanly" }
}
