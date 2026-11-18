package com.pawar47.scanly.domain.tools

import com.pawar47.scanly.domain.model.Document
import com.pawar47.scanly.domain.model.DocumentSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DuplicateFinderTest {

    private fun document(
        id: Long,
        title: String,
        createdAt: Long = id,
        trashed: Boolean = false,
    ) = Document(
        id = id,
        title = title,
        createdAt = createdAt,
        updatedAt = createdAt,
        folderId = null,
        pageCount = 1,
        sizeBytes = 1024,
        favourite = false,
        trashed = trashed,
        source = DocumentSource.Scanned,
        thumbnailPath = null,
        pdfPath = null,
        ocrIndexed = false,
        tags = emptyList(),
    )

    @Test
    fun `matching first page bytes make one group`() {
        val documents = listOf(
            document(1, "Scan 3"),
            document(2, "Scan 3 copy"),
            document(3, "Unrelated"),
        )
        val groups = DuplicateFinder.findDuplicates(
            documents,
            mapOf(1L to "aaa", 2L to "aaa", 3L to "bbb"),
        )
        assertEquals(1, groups.size)
        assertEquals(listOf(1L, 2L), groups.first().map { it.id })
    }

    @Test
    fun `a group keeps the oldest document first`() {
        val documents = listOf(
            document(1, "Later", createdAt = 20),
            document(2, "Earlier", createdAt = 10),
        )
        val groups = DuplicateFinder.findDuplicates(documents, mapOf(1L to "same", 2L to "same"))
        assertEquals(listOf(2L, 1L), groups.first().map { it.id })
    }

    @Test
    fun `documents without a hash are never grouped`() {
        val documents = listOf(document(1, "A"), document(2, "B"))
        assertTrue(DuplicateFinder.findDuplicates(documents, mapOf(1L to "", 2L to "   ")).isEmpty())
        assertTrue(DuplicateFinder.findDuplicates(documents, emptyMap()).isEmpty())
    }

    @Test
    fun `trashed documents are ignored`() {
        val documents = listOf(
            document(1, "A"),
            document(2, "A trashed", trashed = true),
        )
        assertTrue(
            DuplicateFinder.findDuplicates(documents, mapOf(1L to "same", 2L to "same")).isEmpty(),
        )
    }

    @Test
    fun `a single document is never a duplicate`() {
        assertTrue(
            DuplicateFinder.findDuplicates(listOf(document(1, "Only")), mapOf(1L to "hash")).isEmpty(),
        )
    }

    @Test
    fun `every group is reported, not just the first`() {
        val documents = (1L..4L).map { id -> document(id, "Doc $id") }
        val groups = DuplicateFinder.findDuplicates(
            documents,
            mapOf(1L to "a", 2L to "a", 3L to "b", 4L to "b"),
        )
        assertEquals(2, groups.size)
        assertEquals(listOf(listOf(1L, 2L), listOf(3L, 4L)), groups.map { group -> group.map { it.id } })
    }
}
