package com.pawar47.scanly.data.scan

import com.pawar47.scanly.core.imaging.BitmapIo
import com.pawar47.scanly.core.imaging.Bitmaps
import com.pawar47.scanly.data.storage.DocumentStorage
import com.pawar47.scanly.domain.imaging.Enhancer
import com.pawar47.scanly.domain.imaging.PerspectiveTransform
import com.pawar47.scanly.domain.model.FilterPreset
import com.pawar47.scanly.domain.model.NewPage
import com.pawar47.scanly.domain.model.PageEdits
import com.pawar47.scanly.domain.model.Quad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Turns a raw camera capture into a finished page.
 *
 * Pipeline: decode -> perspective correct -> enhance -> write derivative. The captured JPEG
 * is never overwritten, so every later edit re-runs from the untouched original.
 */
class ScanProcessor(private val storage: DocumentStorage) {

    data class Outcome(val page: NewPage, val thumbnailPath: String?)

    suspend fun processCapture(
        documentId: Long,
        originalFile: File,
        processedFile: File,
        quad: Quad?,
        preset: FilterPreset,
        quality: Int = 88,
        maxDimension: Int = 2400,
    ): Outcome? = withContext(Dispatchers.Default) {
        if (!originalFile.exists()) return@withContext null

        val bitmap = BitmapIo.decodeFile(originalFile, maxDimension) ?: return@withContext null
        val srcWidth = bitmap.width
        val srcHeight = bitmap.height
        if (srcWidth < 8 || srcHeight < 8) {
            bitmap.recycle()
            return@withContext null
        }

        var pixels = Bitmaps.toArgb(bitmap)
        var width = srcWidth
        var height = srcHeight
        val crop = quad ?: Quad.FullFrame

        if (!crop.isFullFrame) {
            val (outWidth, outHeight) = Enhancer.targetSize(crop, srcWidth, srcHeight, maxDimension)
            pixels = PerspectiveTransform.warp(pixels, srcWidth, srcHeight, crop, outWidth, outHeight)
            width = outWidth
            height = outHeight
        }

        val enhanced = Enhancer.apply(pixels, width, height, preset)
        val neutral = crop.isFullFrame && preset == FilterPreset.Original
        val processedPath = if (neutral) {
            null
        } else {
            val processedBitmap = Bitmaps.fromArgb(enhanced, width, height)
            val saved = BitmapIo.saveJpeg(processedBitmap, processedFile, quality)
            processedBitmap.recycle()
            if (saved) processedFile.absolutePath else null
        }

        val thumbnailSource = File(processedPath ?: originalFile.absolutePath)
        val thumbnailPath = storage.writeThumbnail(documentId, thumbnailSource)

        val edits = PageEdits(
            crop = if (crop.isFullFrame) Quad.FullFrame else crop,
            filter = preset,
        )

        val page = NewPage(
            originalPath = originalFile.absolutePath,
            processedPath = processedPath,
            edits = edits,
            width = width,
            height = height,
        )

        if (!bitmap.isRecycled) bitmap.recycle()
        Outcome(page = page, thumbnailPath = thumbnailPath)
    }
}
