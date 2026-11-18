package com.pawar47.scanly.data.repo

import com.pawar47.scanly.data.db.DocumentDao
import com.pawar47.scanly.data.db.FolderDao
import com.pawar47.scanly.data.db.FolderEntity
import com.pawar47.scanly.data.db.toDomain
import com.pawar47.scanly.domain.model.Folder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class FolderRepository(
    private val folderDao: FolderDao,
    private val documentDao: DocumentDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    fun observeFolders(): Flow<List<Folder>> =
        folderDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    suspend fun create(name: String): Long? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        return folderDao.insert(FolderEntity(name = trimmed, createdAt = clock()))
    }

    suspend fun rename(id: Long, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        folderDao.rename(id, trimmed)
    }

    /** Deleting a folder keeps its documents: they move back to the uncategorised library. */
    suspend fun delete(id: Long) {
        documentDao.clearFolder(id, clock())
        folderDao.deleteById(id)
    }
}
