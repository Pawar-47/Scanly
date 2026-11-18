package com.pawar47.scanly.domain.tools

import com.pawar47.scanly.domain.model.Document

/**
 * Groups documents that are copies of one another.
 *
 * Two documents count as duplicates when the SHA-256 of their first page image matches, not when
 * their names look alike: "Scan 3" and "Scan 3 copy" are compared by their bytes, so a rename
 * never hides a duplicate and two differently named scans of the same page are still found.
 *
 * Documents without a hash are never grouped, and trashed documents are ignored. Each group is
 * ordered oldest first, which is what makes "keep the first, trash the rest" deterministic.
 */
object DuplicateFinder {

    fun findDuplicates(
        documents: List<Document>,
        firstPageHashes: Map<Long, String>,
    ): List<List<Document>> {
        if (documents.size < 2) return emptyList()

        val byHash = linkedMapOf<String, MutableList<Document>>()
        documents.forEach { document ->
            if (document.trashed) return@forEach
            val hash = firstPageHashes[document.id]?.takeIf { it.isNotBlank() } ?: return@forEach
            byHash.getOrPut(hash) { mutableListOf() } += document
        }

        return byHash.values
            .filter { it.size > 1 }
            .map { group -> group.sortedBy { it.createdAt } }
            .sortedBy { it.first().createdAt }
    }
}
