package com.pawar47.scanly.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "documents",
    indices = [Index("updatedAt"), Index("trashed"), Index("folderId")],
)
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val folderId: Long?,
    val pageCount: Int,
    val sizeBytes: Long,
    val favourite: Boolean,
    val trashed: Boolean,
    /** [com.pawar47.scanly.domain.model.DocumentSource] name. */
    val source: String,
    val thumbnailPath: String?,
    val pdfPath: String?,
    val ocrIndexed: Boolean,
    /** Comma-separated tags; documents rarely carry more than a handful. */
    val tags: String,
)

@Entity(
    tableName = "pages",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("documentId"), Index("documentId", "position")],
)
data class PageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: Long,
    val position: Int,
    val originalPath: String,
    val processedPath: String?,
    /** Encoded [com.pawar47.scanly.domain.model.PageEdits]. */
    val editSpec: String,
    val width: Int,
    val height: Int,
    val ocrText: String?,
    /** [com.pawar47.scanly.domain.model.OcrStatus] name. */
    val ocrStatus: String,
    val ocrUpdatedAt: Long?,
)

@Entity(tableName = "folders", indices = [Index("name")])
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
)

@Entity(tableName = "signatures")
data class SignatureEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val imagePath: String,
    val createdAt: Long,
)

/** Folder row joined with its live (non-trashed) document count. */
data class FolderWithCount(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val documentCount: Int,
)
