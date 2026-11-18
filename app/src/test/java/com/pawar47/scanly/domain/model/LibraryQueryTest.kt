package com.pawar47.scanly.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryQueryTest {

    private fun document(
        id: Long,
        title: String,
        updatedAt: Long = 0L,
        sizeBytes: Long = 0L,
        favourite: Boolean = false,
        trashed: Boolean = false,
        source: DocumentSource = DocumentSource.Scanned,
        pdfPath: String? = null,
        tags: List<String> = emptyList(),
    ) = Document(
        id = id,
        title = title,
        createdAt = 0L,
        updatedAt = updatedAt,
        folderId = null,
        pageCount = 1,
        sizeBytes = sizeBytes,
        favourite = favourite,
        trashed = trashed,
        source = source,
        thumbnailPath = null,
        pdfPath = pdfPath,
        ocrIndexed = false,
        tags = tags,
    )

    @Test
    fun `newest first puts the most recently updated document on top`() {
        val documents = listOf(
            document(1, "Old", updatedAt = 100),
            document(2, "New", updatedAt = 900),
            document(3, "Middle", updatedAt = 500),
        )
        assertEquals(listOf(2L, 3L, 1L), LibraryQuery.applySort(documents, DocumentSort.DateNewest).map { it.id })
        assertEquals(listOf(1L, 3L, 2L), LibraryQuery.applySort(documents, DocumentSort.DateOldest).map { it.id })
    }

    @Test
    fun `name sorting ignores case`() {
        val documents = listOf(
            document(1, "banana"),
            document(2, "Apple"),
            document(3, "cherry"),
        )
        assertEquals(
            listOf("Apple", "banana", "cherry"),
            LibraryQuery.applySort(documents, DocumentSort.NameAZ).map { it.title },
        )
        assertEquals(
            listOf("cherry", "banana", "Apple"),
            LibraryQuery.applySort(documents, DocumentSort.NameZA).map { it.title },
        )
    }

    @Test
    fun `size sorting orders by bytes`() {
        val documents = listOf(
            document(1, "Small", sizeBytes = 10),
            document(2, "Large", sizeBytes = 5_000),
            document(3, "Medium", sizeBytes = 700),
        )
        assertEquals(
            listOf(2L, 3L, 1L),
            LibraryQuery.applySort(documents, DocumentSort.SizeLarge).map { it.id },
        )
        assertEquals(
            listOf(1L, 3L, 2L),
            LibraryQuery.applySort(documents, DocumentSort.SizeSmall).map { it.id },
        )
    }

    @Test
    fun `the default filter hides trashed documents`() {
        val documents = listOf(
            document(1, "Keep"),
            document(2, "Deleted", trashed = true),
        )
        val visible = LibraryQuery.applyFilter(documents, DocumentFilter.All)
        assertEquals(listOf(1L), visible.map { it.id })
    }

    @Test
    fun `trash filter shows only trashed documents`() {
        val documents = listOf(
            document(1, "Keep"),
            document(2, "Deleted", trashed = true),
        )
        assertEquals(
            listOf(2L),
            LibraryQuery.applyFilter(documents, DocumentFilter.Trash).map { it.id },
        )
    }

    @Test
    fun `favouries and source filters narrow the library`() {
        val documents = listOf(
            document(1, "Starred", favourite = true),
            document(2, "Plain"),
            document(3, "Imported", source = DocumentSource.Imported),
            document(4, "Pdf ready", pdfPath = "/tmp/a.pdf"),
        )
        assertEquals(
            listOf(1L),
            LibraryQuery.applyFilter(documents, DocumentFilter.Favourites).map { it.id },
        )
        assertEquals(
            listOf(3L),
            LibraryQuery.applyFilter(documents, DocumentFilter.Imported).map { it.id },
        )
        assertEquals(
            listOf(4L),
            LibraryQuery.applyFilter(documents, DocumentFilter.PdfReady).map { it.id },
        )
    }

    @Test
    fun `search matches titles, tags and recognised text ids`() {
        val documents = listOf(
            document(1, "Electricity bill"),
            document(2, "Passport", tags = listOf("travel")),
            document(3, "Invoice"),
        )

        assertEquals(
            listOf(1L),
            LibraryQuery.applyFilter(documents, DocumentFilter.All, query = "electric").map { it.id },
        )
        assertEquals(
            listOf(2L),
            LibraryQuery.applyFilter(documents, DocumentFilter.All, query = "TRAVEL").map { it.id },
        )
        assertEquals(
            listOf(3L),
            LibraryQuery.applyFilter(
                documents = documents,
                filter = DocumentFilter.All,
                textMatchIds = setOf(3L),
                query = "due date",
            ).map { it.id },
        )
        assertTrue(
            LibraryQuery.applyFilter(documents, DocumentFilter.All, query = "nothing here").isEmpty(),
        )
    }

    @Test
    fun `suggested titles stay unique`() {
        val timestamp = 1_700_000_000_000L
        val base = "Scan ${Formatting.dateStamp(timestamp)}"

        assertEquals(base, LibraryQuery.suggestedTitle("Scan", emptySet(), timestamp))
        assertEquals("$base (2)", LibraryQuery.suggestedTitle("Scan", setOf(base), timestamp))
        assertEquals("$base (3)", LibraryQuery.suggestedTitle("Scan", setOf(base, "$base (2)"), timestamp))
    }

    @Test
    fun `file sizes format with sensible units`() {
        assertEquals("512 B", Formatting.fileSize(512))
        assertEquals("1 KB", Formatting.fileSize(1024))
        assertEquals("1.5 MB", Formatting.fileSize(1_572_864))
    }

    @Test
    fun `page count labels pluralise`() {
        assertEquals("1 page", Formatting.pageCountLabel(1))
        assertEquals("4 pages", Formatting.pageCountLabel(4))
    }
}
