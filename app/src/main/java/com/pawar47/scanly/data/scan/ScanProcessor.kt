package com.pawar47.scanly.data.scan

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.pawar47.scanly.core.common.di.AppDispatchers
import com.pawar47.scanly.core.imaging.BitmapIo
import com.pawar47.scanly.core.imaging.Bitmaps
import com.pawar47.scanly.core.imaging.ImageOps
import com.pawar47.scanly.data.storage.DocumentStorage
import com.pawar47.scanly.domain.imaging.AnnotationStamp
import com.pawar47.scanly.domain.imaging.Enhancer
import com.pawar47.scanly.domain.imaging.MeshDewarp
import com.pawar47.scanly.domain.imaging.SignatureStamp
import com.pawar47.scanly.domain.model.DocumentPage
import com.pawar47.scanly.domain.model.FilterPreset
import com.pawar47.scanly.domain.model.PageEdits
import com.pawar47.scanly.domain.model.SignaturePlacement
import com.pawar47.scanly.domain.model.TextNote
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The page renderer: one original capture plus its [PageEdits] become pixels.
 *
 *     original -> perspective, curvature and straightening -> rotation -> enhancement ->
 *     signatures and marks -> derivative
 *
 * The original JPEG is never rewritten, so every edit is reproducible and reversible. The editor's
 * live preview, a save from the editor and every export all run through the same [applyEdits], which
 * is what keeps a preview identical to the saved page.
 *
 * It used to own the capture pipeline as well: the still's own page detection with the classical
 * detector and the bundled model, the spread split, the blank-page notice and the stage timings.
 * Scanning is Google's ML Kit scanner now, so a captured page arrives through `ImportManager` already
 * cropped and straightened, and what is left here is the rendering the editor, the viewer and the
 * exports need.
 */
class ScanProcessor(
    private val storage: DocumentStorage,
    /** Named dispatchers: pixel maths belongs on the image dispatcher, not on any caller's. */
    private val dispatchers: AppDispatchers = AppDispatchers.Default,
) {

    data class Rendered(val path: String?, val width: Int, val height: Int)

    private class Pixels(val data: IntArray, val width: Int, val height: Int)

    /** Small, fast render for the editor's live preview. */
    suspend fun renderPreview(
        page: DocumentPage,
        edits: PageEdits,
        maxDimension: Int = 900,
        signatureFiles: Map<Long, File> = emptyMap(),
    ): String? = withContext(dispatchers.image) {
        val original = File(page.originalPath)
        if (!original.exists()) return@withContext null

        val bitmap = BitmapIo.decodeFile(original, maxDimension) ?: return@withContext null
        val result = applyEdits(bitmap, edits, maxDimension, signatureFiles)

        // Clear first: the new preview shares the same name prefix.
        storage.clearOldPreviews(page.id)
        val target = storage.newPreviewFile(page.id)
        val out = Bitmaps.fromArgb(result.data, result.width, result.height)
        val saved = BitmapIo.saveJpeg(out, target, 82)
        out.recycle()
        if (!bitmap.isRecycled) bitmap.recycle()

        if (saved) target.absolutePath else null
    }

    /**
     * Rebuilds a page's derivative from its original at full working resolution.
     * Returns the new derivative path (null when the page is fully neutral) and its dimensions.
     */
    suspend fun reprocess(
        page: DocumentPage,
        edits: PageEdits,
        quality: Int = 88,
        maxDimension: Int = 2400,
        signatureFiles: Map<Long, File> = emptyMap(),
    ): Rendered? = withContext(dispatchers.image) {
        val original = File(page.originalPath)
        if (!original.exists()) return@withContext null

        val bitmap = BitmapIo.decodeFile(original, maxDimension) ?: return@withContext null
        val result = applyEdits(bitmap, edits, maxDimension, signatureFiles)

        val target = storage.processedFile(page.documentId, page.id)
        val newPath = if (edits.isNeutral) {
            if (target.exists()) target.delete()
            null
        } else {
            val out = Bitmaps.fromArgb(result.data, result.width, result.height)
            val saved = BitmapIo.saveJpeg(out, target, quality)
            out.recycle()
            if (saved) target.absolutePath else null
        }

        // Drop the capture-time derivative if it is a different file, so storage stays tidy.
        page.processedPath?.let { previous ->
            if (previous != newPath && previous != target.absolutePath) {
                storage.deleteFile(previous)
            }
        }

        if (!bitmap.isRecycled) bitmap.recycle()
        Rendered(path = newPath, width = result.width, height = result.height)
    }

    private fun applyEdits(
        bitmap: Bitmap,
        edits: PageEdits,
        maxDimension: Int,
        signatureFiles: Map<Long, File>,
    ): Pixels {
        var pixels = Bitmaps.toArgb(bitmap)
        var width = bitmap.width
        var height = bitmap.height

        // Curvature and straightening are part of the same geometric step, not passes after it: a
        // bow is not projective and a turn cannot be folded into the quad, so the perspective map,
        // the bow and the rotation are computed together and cost one resampling between them. With
        // all three neutral MeshDewarp delegates to the perspective transform and the pixels are
        // identical, so a page saved before these existed re-renders exactly as it did.
        if (!edits.crop.isFullFrame || edits.curl != 0f || edits.skew != 0f) {
            val (outWidth, outHeight) = Enhancer.targetSize(edits.crop, width, height, maxDimension)
            pixels = MeshDewarp.warp(
                source = pixels,
                srcWidth = width,
                srcHeight = height,
                quad = edits.crop,
                outWidth = outWidth,
                outHeight = outHeight,
                curl = edits.curl,
                skewDegrees = edits.skew,
            )
            width = outWidth
            height = outHeight
        }

        if (edits.rotationDegrees % 360 != 0) {
            val rotated = ImageOps.rotateArgb(pixels, width, height, edits.rotationDegrees)
            pixels = rotated.pixels
            width = rotated.width
            height = rotated.height
        }

        if (edits.filter != FilterPreset.Original || !edits.adjustments.isNeutral) {
            pixels = Enhancer.apply(pixels, width, height, edits.filter, edits.adjustments)
        }

        if (edits.signatures.isNotEmpty() && signatureFiles.isNotEmpty()) {
            pixels = stampSignatures(pixels, width, height, edits.signatures, signatureFiles)
        }

        if (edits.highlights.isNotEmpty()) {
            pixels = AnnotationStamp.applyHighlights(pixels, width, height, edits.highlights)
        }

        if (edits.ink.isNotEmpty()) {
            pixels = AnnotationStamp.applyInk(pixels, width, height, edits.ink)
        }

        if (edits.notes.isNotEmpty()) {
            pixels = stampNotes(pixels, width, height, edits.notes)
        }

        if (edits.redactions.isNotEmpty()) {
            pixels = AnnotationStamp.applyRedactions(pixels, width, height, edits.redactions)
        }

        return Pixels(pixels, width, height)
    }

    /**
     * Draws text notes with the platform's text rasteriser, sized relative to the page so a
     * note keeps its proportions whether the page is 1200 px or 2400 px wide.
     */
    private fun stampNotes(
        pixels: IntArray,
        width: Int,
        height: Int,
        notes: List<TextNote>,
    ): IntArray {
        if (width <= 0 || height <= 0) return pixels
        if (pixels.size < width * height) return pixels

        val source = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        val mutable = source.copy(Bitmap.Config.ARGB_8888, true) ?: return pixels
        val canvas = android.graphics.Canvas(mutable)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.BLACK
        }
        notes.forEach { note ->
            val clamped = note.clamped()
            paint.textSize = (clamped.size * height).coerceAtLeast(8f)
            canvas.drawText(clamped.text, clamped.left * width, clamped.top * height, paint)
        }
        val out = IntArray(width * height)
        mutable.getPixels(out, 0, width, 0, 0, width, height)
        mutable.recycle()
        source.recycle()
        return out
    }

    /**
     * Draws every placed signature onto the page. Each signature is decoded once, blended in
     * exact page pixels, and recycled immediately, so a long document does not hold bitmaps.
     */
    private fun stampSignatures(
        pixels: IntArray,
        width: Int,
        height: Int,
        placements: List<SignaturePlacement>,
        signatureFiles: Map<Long, File>,
    ): IntArray {
        var result = pixels
        placements.forEach { placement ->
            val file = signatureFiles[placement.signatureId] ?: return@forEach
            if (!file.exists()) return@forEach
            val bitmap = BitmapFactory.decodeFile(file.absolutePath) ?: return@forEach
            try {
                if (bitmap.width <= 0 || bitmap.height <= 0) return@forEach
                val source = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(source, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                result = SignatureStamp.apply(
                    page = result,
                    pageWidth = width,
                    pageHeight = height,
                    signature = source,
                    signatureWidth = bitmap.width,
                    signatureHeight = bitmap.height,
                    placement = placement,
                )
            } finally {
                bitmap.recycle()
            }
        }
        return result
    }
}
