package com.pawar47.scanly.domain.model

import java.util.Locale

/** Where a document came from. Drives library filters and export defaults. */
enum class DocumentSource { Scanned, Imported }

/**
 * A document in the library. Metadata only — pixels live on disk and are referenced by
 * [thumbnailPath] / page rows.
 */
data class Document(
    val id: Long,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val folderId: Long?,
    val pageCount: Int,
    val sizeBytes: Long,
    val favourite: Boolean,
    val trashed: Boolean,
    val source: DocumentSource,
    val thumbnailPath: String?,
    val pdfPath: String?,
    val ocrIndexed: Boolean,
    val tags: List<String>,
)

data class Folder(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val documentCount: Int = 0,
)

/** Ordering options offered by the library sort sheet. */
enum class DocumentSort {
    DateNewest,
    DateOldest,
    NameAZ,
    NameZA,
    SizeLarge,
    SizeSmall,
}

/** Filter options offered by the library filter sheet. */
enum class DocumentFilter {
    All,
    Favourites,
    Scanned,
    Imported,
    PdfReady,
    Trash,
}

/**
 * Pure library query logic.
 *
 * Kept out of the ViewModel and the database so it can be covered by fast JVM tests: sorting,
 * filtering and text matching are the parts most likely to regress silently.
 */
object LibraryQuery {

    fun applySort(documents: List<Document>, sort: DocumentSort): List<Document> = when (sort) {
        DocumentSort.DateNewest -> documents.sortedByDescending { it.updatedAt }
        DocumentSort.DateOldest -> documents.sortedBy { it.updatedAt }
        DocumentSort.NameAZ -> documents.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
        DocumentSort.NameZA -> documents.sortedWith(
            compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.title },
        )
        DocumentSort.SizeLarge -> documents.sortedByDescending { it.sizeBytes }
        DocumentSort.SizeSmall -> documents.sortedBy { it.sizeBytes }
    }

    fun applyFilter(
        documents: List<Document>,
        filter: DocumentFilter,
        textMatchIds: Set<Long> = emptySet(),
        query: String = "",
    ): List<Document> {
        val trimmed = query.trim()
        val base = documents.filter { document ->
            when (filter) {
                DocumentFilter.Trash -> document.trashed
                else -> !document.trashed
            }
        }.filter { document ->
            when (filter) {
                DocumentFilter.Favourites -> document.favourite
                DocumentFilter.Scanned -> document.source == DocumentSource.Scanned
                DocumentFilter.Imported -> document.source == DocumentSource.Imported
                DocumentFilter.PdfReady -> !document.pdfPath.isNullOrBlank()
                else -> true
            }
        }

        if (trimmed.isEmpty()) return base

        return base.filter { document ->
            matchesText(document, trimmed) || textMatchIds.contains(document.id)
        }
    }

    fun matchesText(document: Document, query: String): Boolean {
        val needle = query.trim()
        if (needle.isEmpty()) return true
        if (document.title.contains(needle, ignoreCase = true)) return true
        return document.tags.any { it.contains(needle, ignoreCase = true) }
    }

    /** Suggests a unique, human document name such as "Scan 2026-05-04 14.22". */
    fun suggestedTitle(prefix: String, existing: Set<String>, timestamp: Long): String {
        val base = "$prefix ${Formatting.dateStamp(timestamp)}"
        if (!existing.contains(base)) return base
        var index = 2
        while (existing.contains("$base ($index)")) index++
        return "$base ($index)"
    }
}

/** Formatting helpers shared by the library, viewer and settings screens. */
object Formatting {

    fun fileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 KB"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return when {
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
            else -> "$bytes B"
        }
    }

    fun dateStamp(timestamp: Long): String {
        val dateTime = java.time.Instant.ofEpochMilli(timestamp)
            .atZone(java.time.ZoneId.systemDefault())
            .toLocalDateTime()
        val date = dateTime.toLocalDate().toString()
        val time = String.format(
            Locale.US,
            "%02d.%02d",
            dateTime.hour,
            dateTime.minute,
        )
        return "$date $time"
    }

    fun pageCountLabel(pages: Int): String = if (pages == 1) "1 page" else "$pages pages"
}
