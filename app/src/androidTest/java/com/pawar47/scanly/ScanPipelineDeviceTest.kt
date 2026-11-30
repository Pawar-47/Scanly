package com.pawar47.scanly

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.pawar47.scanly.core.common.di.AppDispatchers
import com.pawar47.scanly.core.imaging.BitmapIo
import com.pawar47.scanly.core.imaging.ImageOps
import com.pawar47.scanly.data.scan.ModelPageDetector
import com.pawar47.scanly.data.scan.ScanProcessor
import com.pawar47.scanly.data.storage.DocumentStorage
import com.pawar47.scanly.domain.imaging.DocumentCrop
import com.pawar47.scanly.domain.model.FilterPreset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The capture pipeline, run on a real Android runtime.
 *
 * This is what the JVM tests cannot do: allocate and recycle `Bitmap`s on the platform, encode and
 * decode a real JPEG, run the bundled TensorFlow Lite interpreter against its native library, run the
 * enhancement on a device-resolution page, and write a page and its thumbnail through the same
 * storage the app uses. It runs on the CI emulator, so a regression in any of those shows up before a
 * device does.
 *
 * What it deliberately does **not** claim: anything about a camera. No frames are captured here, so
 * auto-capture, focus, glare and low-light behaviour stay device questions — see
 * `docs/testing-plan.md`.
 */
@RunWith(AndroidJUnit4::class)
class ScanPipelineDeviceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    /** A photographed page: white sheet, dark text rules, on the app's own canvas. */
    private fun syntheticPage(width: Int = 1200, height: Int = 1600): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(24, 24, 26))

        val left = width * 0.08f
        val top = height * 0.06f
        val right = width * 0.92f
        val bottom = height * 0.94f
        canvas.drawRect(left, top, right, bottom, Paint().apply { color = Color.WHITE })

        val ink = Paint().apply { color = Color.rgb(18, 18, 20) }
        var y = top + 90f
        while (y < bottom - 80f) {
            canvas.drawRect(left + 60f, y, right - 60f - (y % 240f), y + 12f, ink)
            y += 46f
        }
        canvas.drawText(
            "INVOICE",
            left + 70f,
            top + 300f,
            Paint().apply {
                color = Color.BLACK
                textSize = 96f
                isAntiAlias = true
            },
        )
        return bitmap
    }

    @Test
    fun theBundledModelLoadsAndNeverAnswersWithAnImpossiblePage() = runBlocking {
        context.assets.open("models/docaligner_lcnet100.tflite").use { stream ->
            assertTrue("the model asset must be bundled", stream.readBytes().isNotEmpty())
        }

        val detector = ModelPageDetector(context)
        try {
            val bitmap = syntheticPage()
            val width = bitmap.width
            val height = bitmap.height
            val pixels = IntArray(width * height)
            bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
            bitmap.recycle()

            val quad = detector.detect(ImageOps.grayOf(pixels, width, height))

            // Both answers are acceptable: a declined frame is honest, and an accepted one has to be
            // a page. What must never happen is a fabricated or degenerate quadrilateral.
            if (quad != null) {
                assertTrue("model returned an unusable quad: $quad", DocumentCrop.isUsable(quad))
            }
        } finally {
            detector.close()
        }
    }

    @Test
    fun aCaptureBecomesAPageAndAThumbnail() = runBlocking {
        val storage = DocumentStorage(context)
        val processor = ScanProcessor(storage, AppDispatchers.Default, ModelPageDetector(context))

        // A document id outside the database: this test exercises storage and pixels, not Room.
        val documentId = 990_001L
        val files = storage.newPageFiles(documentId)
        files.original.parentFile?.mkdirs()

        val page = syntheticPage()
        assertTrue("the test page could not be written", BitmapIo.saveJpeg(page, files.original, 92))
        page.recycle()

        val outcome = processor.processCapture(
            documentId = documentId,
            originalFile = files.original,
            processedFile = files.processed,
            preset = FilterPreset.Auto,
        )

        assertNotNull("the pipeline produced no page", outcome)
        val page1 = requireNotNull(outcome)
        assertTrue("the page is ${page1.page.width}x${page1.page.height}", page1.page.width > 64)
        assertTrue("the page has no height", page1.page.height > 64)
        assertTrue("the original capture was not kept", File(page1.page.originalPath).length() > 0)
        assertTrue(
            "the page was not cropped or enhanced at all",
            page1.page.processedPath != null || page1.page.edits.hasCrop,
        )
        assertNotNull("no thumbnail was produced", page1.thumbnailPath)
        assertTrue(File(requireNotNull(page1.thumbnailPath)).length() > 0)
    }

    @Test
    fun thePipelineSurvivesAPageWithNoDetectableBoundary() = runBlocking {
        val storage = DocumentStorage(context)
        val processor = ScanProcessor(storage, AppDispatchers.Default, null)

        // Blank paper: no edges for either detector, so the crop must fall back to the full frame
        // instead of failing the capture.
        val blank = Bitmap.createBitmap(400, 560, Bitmap.Config.ARGB_8888)
        Canvas(blank).drawColor(Color.WHITE)
        val files = storage.newPageFiles(990_002L)
        files.original.parentFile?.mkdirs()
        assertTrue(BitmapIo.saveJpeg(blank, files.original, 92))
        blank.recycle()

        val outcome = processor.processCapture(
            documentId = 990_002L,
            originalFile = files.original,
            processedFile = files.processed,
            preset = FilterPreset.Grayscale,
        )

        assertNotNull("a blank page must still produce a page", outcome)
        val result = requireNotNull(outcome)
        assertTrue("a blank page lost its size", result.page.width >= 64 && result.page.height >= 64)
    }
}
