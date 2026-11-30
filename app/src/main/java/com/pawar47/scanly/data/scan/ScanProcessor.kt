package com.pawar47.scanly.data.scan

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.pawar47.scanly.core.common.di.AppDispatchers
import com.pawar47.scanly.core.common.log.ScanlyLog
import com.pawar47.scanly.core.common.perf.CaptureProfiler
import com.pawar47.scanly.core.common.perf.MemoryReport
import com.pawar47.scanly.core.imaging.BitmapIo
import com.pawar47.scanly.core.imaging.Bitmaps
import com.pawar47.scanly.core.imaging.ImageOps
import com.pawar47.scanly.data.storage.DocumentStorage
import com.pawar47.scanly.domain.imaging.AnnotationStamp
import com.pawar47.scanly.domain.imaging.BlankPage
import com.pawar47.scanly.domain.imaging.BoundaryArbitration
import com.pawar47.scanly.domain.imaging.CornerRefiner
import com.pawar47.scanly.domain.imaging.DocumentCrop
import com.pawar47.scanly.domain.imaging.DocumentDetector
import com.pawar47.scanly.domain.imaging.Enhancer
import com.pawar47.scanly.domain.imaging.MeshDewarp
import com.pawar47.scanly.domain.imaging.PageBoundaryDetector
import com.pawar47.scanly.domain.imaging.PageSplitter
import com.pawar47.scanly.domain.imaging.SignatureStamp
import com.pawar47.scanly.domain.model.DocumentPage
import com.pawar47.scanly.domain.model.FilterPreset
import com.pawar47.scanly.domain.model.NewPage
import com.pawar47.scanly.domain.model.PageEdits
import com.pawar47.scanly.domain.model.Quad
import com.pawar47.scanly.domain.model.SignaturePlacement
import com.pawar47.scanly.domain.model.TextNote
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The single implementation of the capture pipeline:
 *
 *     original -> perspective correction -> rotation -> enhancement -> derivative
 *
 * The original JPEG is never rewritten, so every edit is reproducible and reversible. Preview
 * rendering, first-time capture processing and editor re-processing all run through the same
 * `applyEdits`, which is what keeps a preview identical to the saved result.
 */
class ScanProcessor(
    private val storage: DocumentStorage,
    /** Named dispatchers: pixel maths belongs on the image dispatcher, not on any caller's. */
    private val dispatchers: AppDispatchers = AppDispatchers.Default,
    /**
     * The optional trained detector. `null` is a supported configuration — the classical detector runs
     * alone — and a model that fails to load behaves exactly like `null`.
     */
    private val model: PageBoundaryDetector? = null,
) {

    data class Outcome(
        val page: NewPage,
        val thumbnailPath: String?,
        val pageThumbnailPath: String?,
        /** True when the finished page carries nothing; it is still kept and saved. */
        val blank: Boolean = false,
    )

    data class Rendered(val path: String?, val width: Int, val height: Int)

    private class Pixels(val data: IntArray, val width: Int, val height: Int)

    suspend fun processCapture(
        documentId: Long,
        originalFile: File,
        processedFile: File,
        preset: FilterPreset,
        quality: Int = 88,
        maxDimension: Int = 2400,
    ): Outcome? = withContext(dispatchers.image) {
        if (!originalFile.exists()) return@withContext null

        val bitmap = BitmapIo.decodeFile(originalFile, maxDimension) ?: return@withContext null
        if (bitmap.width < 8 || bitmap.height < 8) {
            bitmap.recycle()
            return@withContext null
        }

        // Every captured still is analysed on its own, from this file. Preview coordinates are
        // deliberately not reused here. They come from a throttled, downscaled analysis frame
        // whose geometry is not guaranteed to match the saved JPEG, so feeding them to
        // PerspectiveTransform is exactly how a capture gets cropped to the *previous* page's
        // outline, or rotated by a quarter turn. The preview quad is for drawing the overlay and
        // deciding when to capture; the crop comes from this image and nothing else.
        // Local, telemetry-free stage timing: it is logged only in debug builds and stored nowhere.
        // The marks are placed around the stages that can be slow, so a device run says which one was.
        val profiler = CaptureProfiler.start()

        val detectStart = profiler.mark()
        val detected = detectPageIn(originalFile)
        profiler.end("detect", detectStart)

        val crop = detected?.let { DocumentCrop.expand(it) } ?: Quad.FullFrame
        val edits = PageEdits(
            crop = crop,
            filter = preset,
        )

        val renderStart = profiler.mark()
        val result = applyEdits(bitmap, edits, maxDimension, emptyMap())
        profiler.end("render", renderStart)

        // Measured on the finished page, after cropping and enhancement, so the notice describes what
        // was saved rather than the raw capture. It is reported, never used to drop the page: a blank
        // sheet can be deliberate, and deleting a user's page is not a scanner's decision.
        val blank = BlankPage.isBlank(result.data, result.width, result.height)

        val processedPath = if (edits.isNeutral) {
            null
        } else {
            val out = Bitmaps.fromArgb(result.data, result.width, result.height)
            val saved = BitmapIo.saveJpeg(out, processedFile, quality)
            out.recycle()
            if (saved) processedFile.absolutePath else null
        }

        val thumbnailStart = profiler.mark()
        val thumbnailSource = File(processedPath ?: originalFile.absolutePath)
        val thumbnailPath = storage.writeThumbnail(documentId, thumbnailSource)
        val pageThumbnailPath = storage.writePageThumbnail(
            documentId = documentId,
            pageKey = originalFile.nameWithoutExtension,
            source = thumbnailSource,
        )
        profiler.end("thumbnails", thumbnailStart)

        if (!bitmap.isRecycled) bitmap.recycle()
        ScanlyLog.debug(
            "Capture",
            "${profiler.report()}, heap ${MemoryReport.usedMegabytes()} MB, " +
                "pss ${MemoryReport.totalPssMegabytes()} MB",
        )

        Outcome(
            pageThumbnailPath = pageThumbnailPath,
            thumbnailPath = thumbnailPath,
            blank = blank,
            page = NewPage(
                originalPath = originalFile.absolutePath,
                processedPath = processedPath,
                edits = edits,
                width = result.width,
                height = result.height,
            ),
        )
    }

    /**
     * Splits a finished page into the two pages it contains.
     *
     * The gutter is measured on the **processed** page — the rectified, enhanced image the user can
     * see — and then expressed as a crop of the original capture, so each half stays a parameter like
     * any other page: editable, undoable and re-rendered from the original. The gutter fraction is the
     * same fraction of the crop, because the warp maps the crop's own edges onto the page's edges.
     *
     * Returns an empty list when the page is not a spread, and the caller then keeps the single page:
     * cutting an ordinary page in two is worse than not splitting a spread.
     */
    suspend fun splitCapture(
        page: NewPage,
        quality: Int = 88,
        maxDimension: Int = 2400,
    ): List<NewPage> = withContext(dispatchers.image) {
        val original = File(page.originalPath)
        if (!original.exists()) return@withContext emptyList()

        val measured = BitmapIo.decodeFile(File(page.processedPath ?: page.originalPath), maxDimension)
            ?: return@withContext emptyList()
        val gutter = try {
            val pixels = IntArray(measured.width * measured.height)
            measured.getPixels(pixels, 0, measured.width, 0, 0, measured.width, measured.height)
            PageSplitter.split(pixels, measured.width, measured.height)
        } finally {
            measured.recycle()
        } ?: return@withContext emptyList()

        val bitmap = BitmapIo.decodeFile(original, maxDimension) ?: return@withContext emptyList()
        try {
            val halves = ArrayList<NewPage>(2)
            for (left in listOf(true, false)) {
                val edits = page.edits.copy(
                    crop = PageSplitter.half(page.edits.crop, gutter, left),
                )
                val result = applyEdits(bitmap, edits, maxDimension, emptyMap())
                val target = File(
                    original.parentFile,
                    "${original.nameWithoutExtension}-${if (left) "left" else "right"}.jpg",
                )
                val out = Bitmaps.fromArgb(result.data, result.width, result.height)
                val saved = BitmapIo.saveJpeg(out, target, quality)
                out.recycle()
                if (!saved) break
                halves.add(
                    NewPage(
                        originalPath = original.absolutePath,
                        processedPath = target.absolutePath,
                        edits = edits,
                        width = result.width,
                        height = result.height,
                    ),
                )
            }

            if (halves.size != 2) {
                // A half that could not be written leaves nothing behind for a page row that will
                // never exist, and the caller keeps the single page.
                halves.forEach { written -> written.processedPath?.let { File(it).delete() } }
                return@withContext emptyList()
            }

            // The full-page derivative is referenced by no page row now; the original is untouched and
            // still holds every pixel of both halves.
            page.processedPath?.let { path -> if (path != page.originalPath) File(path).delete() }
            halves
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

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

    /**
     * Finds the page in a captured still, with both detectors.
     *
     * Detection runs on its own decode rather than on the working bitmap: converting a 12 MP capture
     * to greyscale just to find the page would allocate tens of megabytes for an answer a 700-pixel
     * copy gives just as well.
     *
     * The classical detector runs first and always. The bundled model then gets the same plane, and
     * [BoundaryArbitration] chooses between the two — so the model can only ever *add* an answer where
     * the classical one is absent or weak, and a build with no model behaves exactly as before. The
     * chosen outline is refined onto the edges actually in the frame and validated, so neither engine
     * can hand the warp something that is not a page.
     */
    private suspend fun detectPageIn(file: File): Quad? {
        val small = BitmapIo.decodeFile(file, DETECT_DIMENSION) ?: return null
        try {
            if (small.width < 48 || small.height < 48) return null
            val pixels = IntArray(small.width * small.height)
            small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
            val gray = ImageOps.grayOf(pixels, small.width, small.height)

            // The refusals are collected so a still that finds no page names the gate that refused
            // it instead of leaving "no crop" to guesswork on the device it happened on.
            val notes = ArrayList<String>(3)
            val classical = DocumentDetector.detect(gray) { if (notes.size < 3) notes.add(it) }
            val classicalQuad = classical
                ?.takeIf { it.confidence >= DocumentDetector.CROP_CONFIDENCE }
                ?.quad

            // The model is optional in a stronger sense than "it may be null": a model that throws
            // must not cost this still the classical answer, so the two are asked separately and
            // only the arbitration combines them. Wrapping both in one `try` is how a broken
            // inference used to turn a perfectly good classical outline into "no page".
            val modelQuad = if (model == null) {
                null
            } else {
                try {
                    model.detect(gray)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Exception) {
                    ScanlyLog.warn("Detect", "the model failed on the still: ${error.message}")
                    null
                }
            }

            val chosen = BoundaryArbitration.choose(
                classical = classicalQuad,
                classicalConfidence = classical?.confidence ?: 0f,
                model = modelQuad,
            )
            if (chosen == null) {
                ScanlyLog.debug("Detect", "no page in the still: ${notes.joinToString("; ")}")
                return null
            }

            val refined = CornerRefiner.refine(gray, chosen)
            if (!DocumentCrop.isUsable(refined)) {
                ScanlyLog.debug("Detect", "the outline found is not a usable crop")
                return null
            }
            ScanlyLog.debug(
                "Detect",
                "page: classical ${classical?.confidence ?: 0f}, model ${modelQuad != null}, " +
                    "rejected ${notes.size}",
            )
            return refined
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            return null
        } finally {
            small.recycle()
        }
    }

    private companion object {
        /**
         * Long side used for detection. Large enough that a corner lands within a couple of pixels
         * of the full-resolution one, small enough to analyse in tens of milliseconds.
         */
        const val DETECT_DIMENSION = 704
    }
}
