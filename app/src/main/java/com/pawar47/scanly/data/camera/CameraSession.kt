package com.pawar47.scanly.data.camera

import android.content.Context
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * The camera behind the code reader: preview, still capture, torch, zoom and tap-to-focus.
 *
 * It carried the document scanner too until the own viewfinder was removed: a throttled analysis
 * stream, the classical detector, the bundled corner model, the frame-quality veto and the capture
 * gate all lived here. Scanning is Google's ML Kit scanner now, so none of them has a caller, and
 * what is left is the camera the code reader needs — a viewfinder and a shutter.
 */
class CameraSession(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val onCameraError: (String) -> Unit,
) {

    private val captureExecutor = Executors.newSingleThreadExecutor()
    private var provider: ProcessCameraProvider? = null
    private var imageCapture: ImageCapture? = null
    private var camera: Camera? = null
    private var previewView: PreviewView? = null
    private var lensFacing = CameraSelector.LENS_FACING_BACK

    fun attach(view: PreviewView) {
        previewView = view
        bind()
    }

    fun detach() {
        provider?.unbindAll()
        previewView = null
    }

    fun release() {
        detach()
        captureExecutor.shutdown()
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
        val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
        try {
            cameraProvider.unbindAll()
            camera = cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
            imageCapture = capture
        } catch (error: Exception) {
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
        val view = previewView ?: return false
        bindUseCases(cameraProvider, view)
        return true
    }

    fun setLinearZoom(zoom: Float) {
        camera?.cameraControl?.setLinearZoom(zoom.coerceIn(0f, 1f))
    }

    /** Focuses and meters where the user tapped the preview. */
    fun focusAt(x: Float, y: Float): Boolean {
        val view = previewView ?: return false
        val control = camera?.cameraControl ?: return false
        return runCatching {
            val point = view.meteringPointFactory.createPoint(x, y)
            val action = FocusMeteringAction.Builder(
                point,
                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE,
            )
                .setAutoCancelDuration(FOCUS_RESET_SECONDS, TimeUnit.SECONDS)
                .build()
            control.startFocusAndMetering(action)
            true
        }.getOrDefault(false)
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
        /** How long a tap-to-focus lock holds before continuous autofocus takes over again. */
        const val FOCUS_RESET_SECONDS = 4L
    }
}
