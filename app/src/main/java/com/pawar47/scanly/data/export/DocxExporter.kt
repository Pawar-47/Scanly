package com.pawar47.scanly.data.export

import com.pawar47.scanly.data.storage.DocumentStorage
import com.pawar47.scanly.domain.model.Document
import com.pawar47.scanly.domain.model.DocumentPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Builds a small, standards-compliant DOCX package from recognised page text.
 *
 * Text is written as editable Word paragraphs, not embedded page screenshots. Page boundaries
 * are preserved with Word page-break elements. Complex table/layout reconstruction is a separate
 * OCR-layout feature and is deliberately not claimed here.
 */
class DocxExporter(
    private val storage: DocumentStorage,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    data class Result(
        val file: File,
        val pageCount: Int,
        val sizeBytes: Long,
    )

    suspend fun export(document: Document, pages: List<DocumentPage>): Result? =
        withContext(ioDispatcher) {
            if (pages.isEmpty() || pages.none { !it.ocrText.isNullOrBlank() }) return@withContext null

            val target = storage.exportFile(document.id, "${document.title} editable", "docx")
            val temporary = File(target.parentFile, ".${target.name}.tmp")
            try {
                ZipOutputStream(BufferedOutputStream(FileOutputStream(temporary))).use { zip ->
                    // Cancellation is checked between package parts; the temporary file is removed in
                    // `finally` either way, so a cancelled export leaves nothing behind.
                    currentCoroutineContext().ensureActive()
                    zip.writeText("[Content_Types].xml", DocxXml.contentTypes())
                    currentCoroutineContext().ensureActive()
                    zip.writeText("_rels/.rels", DocxXml.rootRelationships())
                    currentCoroutineContext().ensureActive()
                    zip.writeText("word/document.xml", DocxXml.documentXml(document.title, pages.map { it.ocrText.orEmpty() }))
                    currentCoroutineContext().ensureActive()
                    zip.writeText("docProps/core.xml", DocxXml.coreProperties(document.title))
                }
                if (target.exists()) target.delete()
                if (!temporary.renameTo(target)) {
                    temporary.copyTo(target, overwrite = true)
                    temporary.delete()
                }
                Result(file = target, pageCount = pages.size, sizeBytes = target.length())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            } finally {
                temporary.delete()
            }
        }

    private fun ZipOutputStream.writeText(path: String, text: String) {
        putNextEntry(ZipEntry(path))
        write(text.toByteArray(Charsets.UTF_8))
        closeEntry()
    }
}

/** Pure OpenXML generation, kept separate so escaping and page boundaries can be unit-tested. */
internal object DocxXml {
    fun documentXml(title: String, pageTexts: List<String>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>""")
        append("""<w:p><w:r><w:rPr><w:b/><w:sz w:val="32"/></w:rPr><w:t xml:space="preserve">${escape(title)}</w:t></w:r></w:p>""")
        pageTexts.forEachIndexed { index, text ->
            if (index > 0) append("""<w:p><w:r><w:br w:type="page"/></w:r></w:p>""")
            text.lineSequence().forEach { line ->
                if (line.isNotBlank()) {
                    append("""<w:p><w:r><w:t xml:space="preserve">${escape(line)}</w:t></w:r></w:p>""")
                }
            }
        }
        append("""<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440" w:header="720" w:footer="720" w:gutter="0"/></w:sectPr>""")
        append("""</w:body></w:document>""")
    }

    fun contentTypes(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
<Default Extension="xml" ContentType="application/xml"/>
<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
<Override PartName="/docProps/core.xml" ContentType="application/vnd.openxmlformats-package.core-properties+xml"/>
</Types>"""

    fun rootRelationships(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties" Target="docProps/core.xml"/>
</Relationships>"""

    fun coreProperties(title: String): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties" xmlns:dc="http://purl.org/dc/elements/1.1/">
<dc:title>${escape(title)}</dc:title><dc:creator>Scanly</dc:creator>
</cp:coreProperties>"""

    private fun escape(value: String): String = buildString {
        value.forEach { char ->
            when (char) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                else -> if (char.code == 39) append("&apos;") else if (char.code == 9 || char.code == 10 || char.code == 13 || char.code >= 0x20) append(char)
            }
        }
    }
}
