package com.pawar47.scanly.data.db

import com.pawar47.scanly.domain.model.Document
import com.pawar47.scanly.domain.model.DocumentPage
import com.pawar47.scanly.domain.model.DocumentSource
import com.pawar47.scanly.domain.model.Folder
import com.pawar47.scanly.domain.model.OcrStatus
import com.pawar47.scanly.domain.model.PageEdits
import com.pawar47.scanly.domain.model.PageEditsCodec
import com.pawar47.scanly.domain.model.Signature

fun DocumentEntity.toDomain(): Document = Document(
    id = id,
    title = title,
    createdAt = createdAt,
    updatedAt = updatedAt,
    folderId = folderId,
    pageCount = pageCount,
    sizeBytes = sizeBytes,
    favourite = favourite,
    trashed = trashed,
    source = DocumentSource.entries.firstOrNull { it.name == source } ?: DocumentSource.Scanned,
    thumbnailPath = thumbnailPath,
    pdfPath = pdfPath,
    ocrIndexed = ocrIndexed,
    tags = tags.split(',').map { it.trim() }.filter { it.isNotEmpty() },
)

fun PageEntity.toDomain(): DocumentPage = DocumentPage(
    id = id,
    documentId = documentId,
    position = position,
    originalPath = originalPath,
    processedPath = processedPath,
    edits = PageEditsCodec.decode(editSpec),
    width = width,
    height = height,
    ocrText = ocrText,
    ocrStatus = OcrStatus.entries.firstOrNull { it.name == ocrStatus } ?: OcrStatus.None,
)

fun FolderWithCount.toDomain(): Folder = Folder(
    id = id,
    name = name,
    createdAt = createdAt,
    documentCount = documentCount,
)

fun SignatureEntity.toDomain(): Signature = Signature(
    id = id,
    name = name,
    imagePath = imagePath,
    createdAt = createdAt,
)

fun Document.tagsCsv(): String = tags.joinToString(",")

/** Convenience used when a page is written for the first time. */
fun newPageEntity(
    documentId: Long,
    position: Int,
    originalPath: String,
    processedPath: String?,
    edits: PageEdits,
    width: Int,
    height: Int,
): PageEntity = PageEntity(
    documentId = documentId,
    position = position,
    originalPath = originalPath,
    processedPath = processedPath,
    editSpec = PageEditsCodec.encode(edits),
    width = width,
    height = height,
    ocrText = null,
    ocrStatus = OcrStatus.None.name,
    ocrUpdatedAt = null,
)
