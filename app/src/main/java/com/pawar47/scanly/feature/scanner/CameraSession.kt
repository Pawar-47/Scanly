package com.pawar47.scanly.feature.scanner

import android.content.Context
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.pawar47.scanly.core.imaging.GrayImage
import com.pawar47.scanly.core.imaging.ImageOps
import com.pawar47.scanly.domain.imaging.BoundaryArbitration
import com.pawar47.scanly.domain.imaging.DocumentDetector
import com.pawar47.scanly.domain.imaging.PageBoundaryDetector
import com.pawar47.scanly.domain.scanner.FrameQuality
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.max

/**
 * CameraX session for scanning: preview, still capture and a throttled analysis stream that
 * feeds the document detector.
 *
 * Analysis runs on its own single thread at a deliberately small resolution and is throttled,
 * so preview frame rate is unaffected even on lower-end hardware.
 *
 * Two engines look at the frame, exactly as they do at the still: the classical detector answers
 * inside the analyser, and [model] is asked afterwards, off that thread, only when the classical
 * answer is missing or weak. That is what lets the outline appear on a page that fills the frame —
 * the one shape the classical geometry must refuse, because without a model a frame-spanning
 * rectangle is indistinguishable from a wall.
 */
class CameraSession(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val onDetection: (DocumentDetector.Detection?, Float, FrameQuality) -> Unit,
    private val onCameraError: (String) -> Unit,
    /**
     * The optional trained corner model. `null` is a supported configuration and keeps the preview
     * on the classical detector alone; a model that fails to load or throws answers `null` per
     * frame and changes nothing.
     */
    private val model: PageBoundaryDetector? = null,
) {

    private val analysisExecutor = Executors.newSingleThreadExecutor()
    private val captureExecutor = Executors.newSingleThreadExecutor()
    private var provider: ProcessCameraProvider? = null
    private var imageCapture: ImageCapture? = null
    private var camera: Camera? = null
    private var previewView: PreviewView? = null
    private var lensFacing = CameraSelector.LENS_FACING_BACK
    private var lastAnalysisAt = 0L
    private var bound = false

    /** What the camera has been told about low-light boost; a freshly bound camera starts at false. */
    private var lowLightBoost = false

    /**
     * The vendor extension the session is bound with, or null for the plain camera.
     *
     * Extensions are bound at the session level, so enabling one means rebinding the use cases; that is
     * why this lives here and why the work runs on [extensionScope] rather than inside a frame.
     */
    private var extensionMode: Int? = null
    private var extensionsManager: ExtensionsManager? = null

    /** Resolves the extension manager, which is asynchronous; a rebind needs a scope to wait on. */
    private val extensionScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** The model's inference runs off the analysis thread, one at a time; see [askModel]. */
    private val modelScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** True while an inference is running, so a slow model cannot queue up work per frame. */
    @Volatile private var modelInFlight = false

    /** Cleared while a capture is in flight; see [setAnalysisEnabled]. */
    @Volatile private var analysisEnabled = true

    fun attach(view: PreviewView) {
        previewView = view
        bind()
    }

    fun detach() {
        bound = false
        provider?.unbindAll()
        previewView = null
    }

    fun release() {
        detach()
        extensionScope.cancel()
        modelScope.cancel()
        analysisExecutor.shutdown()
        captureExecutor.shutdown()
    }

    /**
     * Stops feeding the detector, or resumes it on the very next frame.
     *
     * Capture pauses analysis so that no frame taken before the shutter can be delivered after it:
     * a detection published late is what made the previous page's outline appear over the new one
     * and let a stale confidence decide the next capture. Resuming clears the frame throttle, so
     * detection restarts immediately instead of up to a fifth of a second later.
     */
    fun setAnalysisEnabled(enabled: Boolean) {
        analysisEnabled = enabled
        if (enabled) lastAnalysisAt = 0L
    }

    private fun bind() {
        val view = previewView ?: return
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            val cameraProvider = runCatching { future.get() }.getOrNull()
            if (cameraProvider == null) {
                onCameraError("Camera is unavailable on this device.")
                return@addListener
            }
            provider = cameraProvider
            bindUseCases(cameraProvider, view)
        }, ContextCompat.getMainExecutor(context))
    }

    private fun bindUseCases(cameraProvider: ProcessCameraProvider, view: PreviewView) {
        val rotation = view.display?.rotation ?: android.view.Surface.ROTATION_0
        val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
        val capture = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setTargetRotation(rotation)
            .build()
        val analysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setTargetRotation(rotation)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
            .build()
        analysis.setAnalyzer(
            analysisExecutor,
            ImageAnalysis.Analyzer { proxy -> analyze(proxy) },
        )

        val base = CameraSelector.Builder().requireLensFacing(lensFacing).build()
        // An extension is enabled by binding with the extension-enabled selector. It is resolved with
        // the manager that was checked when night mode was asked for, and a selector that cannot be
        // built falls back to the plain one rather than leaving the scanner without a camera.
        val selector = extensionMode
            ?.let { mode ->
                runCatching {
                    extensionsManager?.getExtensionEnabledCameraSelector(base, mode)
                }.getOrNull()
            }
            ?: base
        try {
            cameraProvider.unbindAll()
            camera = cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, capture, analysis)
            imageCapture = capture
            bound = true
            // A new session starts with the boost off, whatever the previous one was told.
            lowLightBoost = false
        } catch (error: Exception) {
            // A vendor extension that refuses to bind must not leave the scanner without a camera: drop
            // back to the plain session and keep going.
            if (extensionMode != null) {
                extensionMode = null
                bindUseCases(cameraProvider, view)
                return
            }
            onCameraError(error.message ?: "The camera could not be started.")
        }
    }

    fun toggleTorch(enable: Boolean): Boolean {
        val current = camera ?: return false
        if (current.cameraInfo.hasFlashUnit().not()) return false
        current.cameraControl.enableTorch(enable)
        return true
    }

    fun hasFlash(): Boolean = camera?.cameraInfo?.hasFlashUnit() == true

    fun switchCamera(): Boolean {
        val target = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
            CameraSelector.LENS_FACING_FRONT
        } else {
            CameraSelector.LENS_FACING_BACK
        }
        val cameraProvider = provider ?: return false
        val available = runCatching {
            cameraProvider.hasCamera(CameraSelector.Builder().requireLensFacing(target).build())
        }.getOrDefault(false)
        if (!available) return false
        lensFacing = target
        // An extension is bound per camera, and the other lens may not have it: start plain and let the
        // screen ask again for the lens it now shows.
        extensionMode = null
        val view = previewView ?: return false
        bindUseCases(cameraProvider, view)
        return true
    }

    fun setLinearZoom(zoom: Float) {
        camera?.cameraControl?.setLinearZoom(zoom.coerceIn(0f, 1f))
    }

    /**
     * Turns low-light boost on or off where the device supports it.
     *
     * Low-light boost brightens the *preview and analysis stream*, not the still: it is what makes
     * the page visible — and therefore detectable — in a dim room, while night mode (a camera
     * extension) is what makes one still look good. CameraX exposes it from 1.5.0 on devices running
     * Android 15+, quietly ignoring it elsewhere, so the support flag is checked rather than assumed
     * and `false` means "nothing to do", not "failed".
     *
     * It is mutually exclusive with the torch and follows "last setting wins", so switching the
     * torch on turns this off; the caller re-asks when the frame goes dark again.
     */
    fun setLowLightBoost(enabled: Boolean): Boolean {
        val current = camera ?: return false
        val supported = runCatching { current.cameraInfo.isLowLightBoostSupported }.getOrDefault(false)
        if (!supported) return false
        if (lowLightBoost == enabled) return true
        lowLightBoost = enabled
        return runCatching {
            current.cameraControl.enableLowLightBoostAsync(enabled)
            true
        }.getOrDefault(false)
    }

    /** Turns the camera's night extension on or off. */
    fun setNightMode(enabled: Boolean) {
        setExtension(enabled, ExtensionMode.NIGHT, NIGHT_UNAVAILABLE)
    }

    /** Turns the camera's HDR extension on or off; the screen keeps the two modes exclusive. */
    fun setHdrMode(enabled: Boolean) {
        setExtension(enabled, ExtensionMode.HDR, HDR_UNAVAILABLE)
    }

    /**
     * Resolves the extension manager once, asynchronously.
     *
     * `ExtensionsManager.getInstance` does not exist before CameraX 1.6 — only `getInstanceAsync`, which
     * returns a `ListenableFuture`. It is awaited on the main executor, because the manager must be created
     * on the thread that owns the camera provider, and a refusal is `null` rather than a throw.
     */
    private suspend fun managerFor(provider: ProcessCameraProvider): ExtensionsManager? {
        extensionsManager?.let { return it }
        val future = runCatching {
            ExtensionsManager.getInstanceAsync(context, provider)
        }.getOrNull() ?: return null
        val manager = suspendCancellableCoroutine<ExtensionsManager?> { continuation ->
            future.addListener(
                {
                    if (continuation.isActive) {
                        continuation.resume(runCatching { future.get() }.getOrNull())
                    }
                },
                ContextCompat.getMainExecutor(context),
            )
        }
        extensionsManager = manager
        return manager
    }

    /**
     * Binds or unbinds a vendor extension at session level.
     *
     * Extensions are the *still* path: one combines a burst of frames into a cleaner image, which is the
     * one thing low-light boost cannot do because it must keep a live stream going. Night and HDR share
     * this mechanism and differ only in which `ExtensionMode` is bound.
     *
     * The catch that decides the design: with an extension bound, `ImageAnalysis` may not be bindable at
     * all (`isImageAnalysisSupported`), and that stream is what feeds detection, auto-capture and
     * coaching. Enabling a mode by silently turning the scanner blind would be worse than not enabling it,
     * so it is refused with a reason and the session is left exactly as it was.
     *
     * Nothing here is assumed about the device: the manager is resolved once, availability is checked per
     * mode, and a vendor extension that fails to bind falls back to the plain session.
     */
    private fun setExtension(enabled: Boolean, mode: Int, unavailable: String) {
        extensionScope.launch {
            val cameraProvider = provider ?: return@launch
            val view = previewView ?: return@launch

            if (!enabled) {
                if (extensionMode == null) return@launch
                extensionMode = null
                bindUseCases(cameraProvider, view)
                return@launch
            }
            if (extensionMode == mode) return@launch

            val manager = managerFor(cameraProvider)
            if (manager == null) {
                onCameraError(unavailable)
                return@launch
            }

            val base = CameraSelector.Builder().requireLensFacing(lensFacing).build()
            val available = runCatching {
                manager.isExtensionAvailable(base, mode)
            }.getOrDefault(false)
            val analysisSupported = runCatching {
                manager.isImageAnalysisSupported(base, mode)
            }.getOrDefault(false)
            if (!available || !analysisSupported) {
                onCameraError(unavailable)
                return@launch
            }

            extensionMode = mode
            bindUseCases(cameraProvider, view)
        }
    }

    /**
     * Focuses and meters where the user tapped the preview.
     *
     * A page photographed from above is often sharp at the frame's centre and soft at its far
     * corner, so the tap has to meter at the point that was touched rather than at the middle.
     * [FocusMeteringAction.FLAG_AF] and [FocusMeteringAction.FLAG_AE] together because focusing
     * without metering the same spot just moves the softness: the exposure stays wrong.
     *
     * The point is in [PreviewView] pixels, which is what the tap gesture reports because the
     * preview fills the same box. Returns false when the camera is not ready, in which case the
     * caller should not show any feedback.
     */
    fun focusAt(x: Float, y: Float): Boolean {
        val view = previewView ?: return false
        val control = camera?.cameraControl ?: return false
        return runCatching {
            val point = view.meteringPointFactory.createPoint(x, y)
            val action = FocusMeteringAction.Builder(
                point,
                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE,
            )
                // Hand control back to continuous autofocus after a moment: leaving a one-shot
                // lock on a page the user then moves is how the next capture comes out soft.
                .setAutoCancelDuration(FOCUS_RESET_SECONDS, TimeUnit.SECONDS)
                .build()
            control.startFocusAndMetering(action)
            true
        }.getOrDefault(false)
    }

    private fun analyze(proxy: ImageProxy) {
        try {
            // Paused for the duration of a capture: nothing analysed before the shutter may be
            // published after it.
            if (!analysisEnabled) return

            val now = System.currentTimeMillis()
            // Analyse roughly four frames per second: enough for a live overlay, cheap enough
            // to leave the preview smooth.
            if (now - lastAnalysisAt < ANALYSIS_INTERVAL_MS) return
            lastAnalysisAt = now

            // `planes` instead of `image`: the same Y plane without the experimental accessor.
            val plane = proxy.planes.firstOrNull() ?: return
            val buffer = plane.buffer
            val width = proxy.width
            val height = proxy.height
            if (width < 32 || height < 32) return

            val step = max(1, max(width, height) / 380)
            val outWidth = width / step
            val outHeight = height / step
            if (outWidth < 16 || outHeight < 16) return

            val data = ByteArray(outWidth * outHeight)
            val rowStride = plane.rowStride
            val pixelStride = plane.pixelStride
            var index = 0
            for (y in 0 until outHeight) {
                val rowStart = y * step * rowStride
                for (x in 0 until outWidth) {
                    val offset = rowStart + x * step * pixelStride
                    data[index++] = if (offset < buffer.limit()) buffer.get(offset) else 0
                }
            }

            val upright = ImageOps.rotated(
                GrayImage(outWidth, outHeight, data),
                proxy.imageInfo.rotationDegrees,
            )
            val detection = DocumentDetector.detect(upright)
            val aspect = upright.width.toFloat() / upright.height.toFloat()
            // Measured on the same upright plane the detector saw, so "a page was found", "it is
            // sharp" and "it is lit" all describe one frame rather than three different ones.
            // One pass over a ~380 px plane, on the analysis thread, four frames a second.
            val quality = FrameQuality.of(upright)
            // The flag can flip while this frame is being analysed: drop the result rather than
            // publish a detection that belongs to the capture just taken.
            if (!analysisEnabled) return
            onDetection(detection, aspect, quality)
            askModel(upright, detection, aspect, quality)
        } catch (error: Exception) {
            // A frame that fails to read is dropped. Reporting `null` from here would restart the
            // capture gate's stability window on a decoder hiccup and hold the shutter back; a
            // page that has genuinely left produces continuous null detections instead.
        } finally {
            proxy.close()
        }
    }

    /**
     * Asks the trained model about the frame the classical detector has just answered for.
     *
     * It cannot run inside the analyser: inference is a suspend call and the frame has to be handed
     * back immediately, or the analysis queue stalls behind it. So the classical answer is published
     * first, this coroutine keeps the plane alive, and the model's answer is published only when it
     * actually changes the outline.
     *
     * The published confidence is [DocumentDetector.DISPLAY_CONFIDENCE]: enough to draw the outline
     * and for the still to crop from it, deliberately **not** enough to fire the shutter, which stays
     * the classical detector's call. A model with an opinion about every frame must not be able to
     * take a picture on its own.
     */
    private fun askModel(
        plane: GrayImage,
        detection: DocumentDetector.Detection?,
        aspect: Float,
        quality: FrameQuality,
    ) {
        val detector = model ?: return
        if (detection != null && detection.confidence >= DocumentDetector.AUTO_CAPTURE_CONFIDENCE) return
        if (modelInFlight) return
        modelInFlight = true
        modelScope.launch {
            try {
                val answer = try {
                    detector.detect(plane)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Exception) {
                    null
                }
                if (answer == null) return@launch

                val chosen = BoundaryArbitration.choose(
                    classical = detection?.quad,
                    classicalConfidence = detection?.confidence ?: 0f,
                    model = answer,
                ) ?: return@launch
                if (chosen == detection?.quad) return@launch
                // A capture in flight has cleared the overlay on purpose, and nothing about the
                // page it just took may be drawn over the next one.
                if (!analysisEnabled) return@launch
                onDetection(
                    DocumentDetector.Detection(chosen, DocumentDetector.DISPLAY_CONFIDENCE),
                    aspect,
                    quality,
                )
            } finally {
                modelInFlight = false
            }
        }
    }

    suspend fun capture(target: File, flashMode: Int): Boolean {
        val capture = imageCapture ?: return false
        capture.flashMode = flashMode
        target.parentFile?.mkdirs()
        val options = ImageCapture.OutputFileOptions.Builder(target).build()
        return suspendCancellableCoroutine { continuation ->
            capture.takePicture(
                options,
                captureExecutor,
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                        if (continuation.isActive) continuation.resume(true)
                    }

                    override fun onError(exception: ImageCaptureException) {
                        if (continuation.isActive) continuation.resume(false)
                    }
                },
            )
        }
    }

    private companion object {
        /** Minimum gap between analysed frames: roughly four per second. */
        const val ANALYSIS_INTERVAL_MS = 220L

        /** How long a tap-to-focus lock holds before continuous autofocus takes over again. */
        const val FOCUS_RESET_SECONDS = 4L

        /** Shown when the camera has no night extension, or it cannot keep detection running. */
        const val NIGHT_UNAVAILABLE = "Night mode is not available on this camera."

        /** Shown when the camera has no HDR extension, or it cannot keep detection running. */
        const val HDR_UNAVAILABLE = "HDR is not available on this camera."
    }
}
