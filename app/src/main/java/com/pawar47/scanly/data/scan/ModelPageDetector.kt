package com.pawar47.scanly.data.scan

import android.content.Context
import com.pawar47.scanly.core.common.di.AppDispatchers
import com.pawar47.scanly.core.common.log.ScanlyLog
import com.pawar47.scanly.core.imaging.GrayImage
import com.pawar47.scanly.domain.imaging.DocumentCrop
import com.pawar47.scanly.domain.imaging.PageBoundaryDetector
import com.pawar47.scanly.domain.model.PointF2
import com.pawar47.scanly.domain.model.Quad
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The bundled DocAligner corner model, run through TensorFlow Lite.
 *
 * DocAligner (Apache-2.0, DocsaidLab) regresses four document corners as heatmaps. The FP16 TFLite
 * export bundled here is 2.3 MB and takes a 256×256 RGB image, so it runs on the same ~380 px
 * analysis plane the classical detector already uses. Its own documentation is explicit about its
 * weakness — at this input size corners land **5 to 10 px** from the truth once scaled back — which is
 * why the pipeline refines every corner against real edge evidence afterwards, and why
 * [com.pawar47.scanly.domain.imaging.BoundaryArbitration] keeps the classical answer when it is
 * confident and the two disagree.
 *
 * Three rules make this safe to ship:
 *
 *  1. **The model is optional.** A missing asset, a corrupted file, a device where the interpreter
 *     cannot load and an inference that throws all produce `null`, and `null` means "the classical
 *     detector decides". The app works with the model deleted; that path is what the unit tests cover.
 *  2. **Nothing here is fabricated.** The corners are the model's own heatmap peaks (refined by a
 *     local soft-argmax centroid), and an output that is not a usable quad is rejected rather than
 *     returned.
 *  3. **The interpreter is serialised.** A single `Interpreter` reuses its input and output buffers,
 *     so concurrent calls would corrupt each other; [runLock] makes one inference at a time and the
 *     buffers are allocated once.
 */
class ModelPageDetector(
    private val context: Context,
    private val dispatchers: AppDispatchers = AppDispatchers.Default,
) : PageBoundaryDetector {

    override val id: String = "docaligner-lcnet100-fp16"

    private val loadLock = Mutex()
    private val runLock = Mutex()

    private var interpreter: Interpreter? = null
    private var loadFailed = false

    /** Allocated once: 256×256×3 floats of input, reused for every frame. */
    private val input by lazy { ByteBuffer.allocateDirect(INPUT * INPUT * CHANNELS * FLOAT_BYTES).order(ByteOrder.nativeOrder()) }
    private val output by lazy { Array(1) { Array(HEATMAP) { Array(HEATMAP) { FloatArray(CORNERS) } } } }
    private val pixels by lazy { FloatArray(INPUT * INPUT * CHANNELS) }

    override suspend fun detect(gray: GrayImage): Quad? {
        if (gray.width < 16 || gray.height < 16) return null
        val model = interpreter() ?: return null
        return withContext(dispatchers.inference) {
            runLock.withLock {
                runCatching {
                    writeInput(gray)
                    model.run(input, output)
                    decode(output[0])
                }.onFailure {
                    // A frame that fails inference is a frame with no model answer: the classical path
                    // continues, which is what keeps a bad batch or a driver fault from breaking scanning.
                    ScanlyLog.warn(TAG, "Inference failed: ${it.message}")
                }.getOrNull()
            }
        }
    }

    /** Frees the interpreter. Called when the container is torn down, not per frame. */
    fun close() {
        interpreter?.close()
        interpreter = null
    }

    private suspend fun interpreter(): Interpreter? = loadLock.withLock {
        interpreter?.let { return@withLock it }
        if (loadFailed) return@withLock null

        val loaded = withContext(dispatchers.inference) {
            runCatching {
                val bytes = context.assets.open(ASSET).use { it.readBytes() }
                val buffer = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
                buffer.put(bytes)
                buffer.rewind()
                Interpreter(buffer, Interpreter.Options().setNumThreads(THREADS))
            }.onFailure {
                ScanlyLog.warn(TAG, "Model unavailable, using the classical detector: ${it.message}")
            }.getOrNull()
        }

        if (loaded == null) {
            loadFailed = true
            return@withLock null
        }

        // The tensor contract is checked once, at load time, against the file that actually shipped.
        // A model whose shape is not what the decoder expects is rejected here rather than producing
        // plausible-looking nonsense per frame.
        val shape = loaded.getOutputTensor(0).shape()
        val expected = intArrayOf(1, HEATMAP, HEATMAP, CORNERS)
        if (!shape.contentEquals(expected)) {
            ScanlyLog.warn(TAG, "Model output is ${shape.toList()}, expected ${expected.toList()}")
            loaded.close()
            loadFailed = true
            return@withLock null
        }

        interpreter = loaded
        loaded
    }

    /**
     * Stretches the analysis plane into the model's square input. The model was trained on stretched
     * images and returns normalised corners, so stretching here and reading normalised coordinates
     * back out is what makes the aspect ratio cancel.
     */
    private fun writeInput(gray: GrayImage) {
        var index = 0
        for (y in 0 until INPUT) {
            val sourceY = (y * gray.height / INPUT).coerceIn(0, gray.height - 1)
            for (x in 0 until INPUT) {
                val sourceX = (x * gray.width / INPUT).coerceIn(0, gray.width - 1)
                val value = (gray.grayAt(sourceX, sourceY) and 0xFF) / 255f
                pixels[index] = value
                pixels[index + 1] = value
                pixels[index + 2] = value
                index += 3
            }
        }
        input.rewind()
        input.asFloatBuffer().put(pixels)
        input.rewind()
    }

    /**
     * Decodes four heatmaps into corners: per-channel argmax, then a soft-argmax centroid over a small
     * window. The centroid matters — the peaks are shallow (0.02–0.17 in this export), so the argmax is
     * only good to a cell or two and averaging the neighbourhood is what keeps a corner off a
     * half-pixel boundary.
     */
    private fun decode(heat: Array<Array<FloatArray>>): Quad? {
        val corners = arrayOfNulls<PointF2>(CORNERS)
        for (channel in 0 until CORNERS) {
            var bestX = 0
            var bestY = 0
            var best = -Float.MAX_VALUE
            for (y in 0 until HEATMAP) {
                for (x in 0 until HEATMAP) {
                    val value = heat[y][x][channel]
                    if (value > best) {
                        best = value
                        bestX = x
                        bestY = y
                    }
                }
            }
            if (best <= 0f) return null

            var weight = 0.0
            var sumX = 0.0
            var sumY = 0.0
            for (dy in -REFINE_RADIUS..REFINE_RADIUS) {
                val y = bestY + dy
                if (y !in 0 until HEATMAP) continue
                for (dx in -REFINE_RADIUS..REFINE_RADIUS) {
                    val x = bestX + dx
                    if (x !in 0 until HEATMAP) continue
                    val value = heat[y][x][channel].toDouble().coerceAtLeast(0.0)
                    weight += value
                    sumX += value * x
                    sumY += value * y
                }
            }

            val centreX = if (weight > 0.0) sumX / weight else bestX.toDouble()
            val centreY = if (weight > 0.0) sumY / weight else bestY.toDouble()
            corners[channel] = PointF2(
                (centreX / (HEATMAP - 1)).toFloat().coerceIn(0f, 1f),
                (centreY / (HEATMAP - 1)).toFloat().coerceIn(0f, 1f),
            )
        }

        val quad = Quad(
            topLeft = corners[0] ?: return null,
            topRight = corners[1] ?: return null,
            bottomRight = corners[2] ?: return null,
            bottomLeft = corners[3] ?: return null,
        )
        return if (DocumentCrop.isUsable(quad)) quad else null
    }

    private companion object {
        const val TAG = "ModelDetector"
        const val ASSET = "models/docaligner_lcnet100.tflite"

        const val INPUT = 256
        const val HEATMAP = 128
        const val CHANNELS = 3
        const val CORNERS = 4
        const val FLOAT_BYTES = 4
        const val THREADS = 2

        /** Half-width of the soft-argmax window, as the model's own decoder uses. */
        const val REFINE_RADIUS = 2
    }
}
