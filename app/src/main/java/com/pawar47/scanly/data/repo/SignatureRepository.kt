package com.pawar47.scanly.data.repo

import android.graphics.Bitmap
import com.pawar47.scanly.core.imaging.BitmapIo
import com.pawar47.scanly.data.db.SignatureDao
import com.pawar47.scanly.data.db.SignatureEntity
import com.pawar47.scanly.data.db.toDomain
import com.pawar47.scanly.data.storage.DocumentStorage
import com.pawar47.scanly.domain.model.Signature
import com.pawar47.scanly.domain.model.SignaturePlacement
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.File

/**
 * Saved signatures: their rows and their transparent PNGs.
 *
 * A signature is an image, not a certificate. The app stores it so it can be placed on a page as
 * a visual mark, and says so wherever the feature is offered.
 */
class SignatureRepository(
    private val signatureDao: SignatureDao,
    private val storage: DocumentStorage,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    fun observe(): Flow<List<Signature>> = signatureDao.observeAll()
        .map { rows -> rows.map { it.toDomain() } }

    suspend fun signatures(): List<Signature> = signatureDao.observeAll().first()
        .map { it.toDomain() }

    /** Saves a drawn signature as a transparent PNG and returns its row. */
    suspend fun save(bitmap: Bitmap, name: String): Signature? {
        val file = storage.signatureFile()
        if (!BitmapIo.savePng(bitmap, file)) return null
        val createdAt = clock()
        val trimmed = name.trim().ifEmpty { "Signature" }
        val id = signatureDao.insert(
            SignatureEntity(name = trimmed, imagePath = file.absolutePath, createdAt = createdAt),
        )
        return Signature(id = id, name = trimmed, imagePath = file.absolutePath, createdAt = createdAt)
    }

    suspend fun delete(signature: Signature) {
        signatureDao.deleteById(signature.id)
        runCatching { File(signature.imagePath).delete() }
    }

    /** Resolves the image file of every signature a page places. */
    suspend fun filesFor(placements: List<SignaturePlacement>): Map<Long, File> {
        if (placements.isEmpty()) return emptyMap()
        val byId = signatures().associateBy { it.id }
        return placements.mapNotNull { placement ->
            val signature = byId[placement.signatureId] ?: return@mapNotNull null
            placement.signatureId to File(signature.imagePath)
        }.toMap()
    }
}
