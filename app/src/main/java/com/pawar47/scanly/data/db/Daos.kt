package com.pawar47.scanly.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {

    @Query("SELECT * FROM documents ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents ORDER BY updatedAt DESC")
    suspend fun all(): List<DocumentEntity>

    @Query("SELECT * FROM documents WHERE id = :id")
    suspend fun byId(id: Long): DocumentEntity?

    @Query("SELECT * FROM documents WHERE id = :id")
    fun observeById(id: Long): Flow<DocumentEntity?>

    @Insert
    suspend fun insert(entity: DocumentEntity): Long

    @Update
    suspend fun update(entity: DocumentEntity)

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT title FROM documents")
    suspend fun allTitles(): List<String>

    @Query("UPDATE documents SET favourite = :favourite, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setFavourite(id: Long, favourite: Boolean, updatedAt: Long)

    @Query("UPDATE documents SET trashed = :trashed, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setTrashed(id: Long, trashed: Boolean, updatedAt: Long)

    @Query("UPDATE documents SET title = :title, updatedAt = :updatedAt WHERE id = :id")
    suspend fun rename(id: Long, title: String, updatedAt: Long)

    @Query("UPDATE documents SET tags = :tags, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setTags(id: Long, tags: String, updatedAt: Long)

    @Query("UPDATE documents SET folderId = :folderId, updatedAt = :updatedAt WHERE id IN (:ids)")
    suspend fun setFolder(ids: List<Long>, folderId: Long?, updatedAt: Long)

    @Query("UPDATE documents SET folderId = NULL, updatedAt = :updatedAt WHERE folderId = :folderId")
    suspend fun clearFolder(folderId: Long, updatedAt: Long)

    @Query(
        "UPDATE documents SET pageCount = :pageCount, sizeBytes = :sizeBytes, " +
            "thumbnailPath = :thumbnailPath, updatedAt = :updatedAt WHERE id = :id",
    )
    suspend fun updateCounters(
        id: Long,
        pageCount: Int,
        sizeBytes: Long,
        thumbnailPath: String?,
        updatedAt: Long,
    )

    @Query("UPDATE documents SET pdfPath = :path WHERE id = :id")
    suspend fun setPdfPath(id: Long, path: String?)

    @Query("UPDATE documents SET ocrIndexed = :indexed WHERE id = :id")
    suspend fun setOcrIndexed(id: Long, indexed: Boolean)

    @Query("SELECT COUNT(*) FROM documents WHERE trashed = 0")
    suspend fun liveCount(): Int

    @Query("SELECT COALESCE(SUM(sizeBytes), 0) FROM documents WHERE trashed = 0")
    suspend fun totalBytes(): Long
}

@Dao
interface PageDao {

    @Query("SELECT * FROM pages WHERE documentId = :documentId ORDER BY position ASC")
    fun observeForDocument(documentId: Long): Flow<List<PageEntity>>

    @Query("SELECT * FROM pages WHERE documentId = :documentId ORDER BY position ASC")
    suspend fun forDocument(documentId: Long): List<PageEntity>

    @Query("SELECT * FROM pages WHERE id = :id")
    suspend fun byId(id: Long): PageEntity?

    @Insert
    suspend fun insert(page: PageEntity): Long

    @Insert
    suspend fun insertAll(pages: List<PageEntity>): List<Long>

    @Update
    suspend fun update(page: PageEntity)

    @Query("UPDATE pages SET position = :position WHERE id = :id")
    suspend fun setPosition(id: Long, position: Int)

    @Query("UPDATE pages SET editSpec = :editSpec, processedPath = :processedPath WHERE id = :id")
    suspend fun setEdits(id: Long, editSpec: String, processedPath: String?)

    @Query("DELETE FROM pages WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM pages WHERE documentId = :documentId")
    suspend fun deleteForDocument(documentId: Long)

    @Query("SELECT COUNT(*) FROM pages WHERE documentId = :documentId")
    suspend fun countForDocument(documentId: Long): Int

    @Query("UPDATE pages SET ocrText = :text, ocrStatus = :status, ocrUpdatedAt = :updatedAt WHERE id = :id")
    suspend fun setOcr(id: Long, text: String?, status: String, updatedAt: Long)

    /** Full-text style search over recognised text. Used by the library search field. */
    @Query("SELECT DISTINCT documentId FROM pages WHERE ocrText LIKE '%' || :query || '%'")
    suspend fun documentIdsMatching(query: String): List<Long>

    @Query("SELECT * FROM pages WHERE ocrText LIKE '%' || :query || '%'")
    suspend fun pagesMatching(query: String): List<PageEntity>
}

@Dao
interface FolderDao {

    @Query(
        "SELECT folders.id AS id, folders.name AS name, folders.createdAt AS createdAt, " +
            "(SELECT COUNT(*) FROM documents d WHERE d.folderId = folders.id AND d.trashed = 0) " +
            "AS documentCount FROM folders ORDER BY folders.name COLLATE NOCASE ASC",
    )
    fun observeAll(): Flow<List<FolderWithCount>>

    @Insert
    suspend fun insert(folder: FolderEntity): Long

    @Query("UPDATE folders SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM folders")
    suspend fun count(): Int
}

@Dao
interface SignatureDao {

    @Query("SELECT * FROM signatures ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SignatureEntity>>

    @Insert
    suspend fun insert(signature: SignatureEntity): Long

    @Query("DELETE FROM signatures WHERE id = :id")
    suspend fun deleteById(id: Long)
}
