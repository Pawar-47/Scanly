package com.pawar47.scanly.feature.scanner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pawar47.scanly.data.prefs.SettingsRepository
import com.pawar47.scanly.data.repo.DocumentRepository
import com.pawar47.scanly.data.scan.ScanProcessor
import com.pawar47.scanly.data.storage.DocumentStorage
import com.pawar47.scanly.di.AppContainer
import com.pawar47.scanly.domain.imaging.DocumentDetector
import com.pawar47.scanly.domain.model.DocumentSource
import com.pawar47.scanly.domain.model.Quad
import com.pawar47.scanly.domain.scanner.CaptureMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class ScannedPage(val pageId: Long, val thumbnailPath: String?)

data class ScannerUiState(
    val documentId: Long? = null,
    val pages: List<ScannedPage> = emptyList(),
    val detection: DocumentDetector.Detection? = null,
    val frameAspect: Float = 0.75f,
    val autoCapture: Boolean = true,
    val flashOn: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val flashAt: Long = 0L,
    val mode: CaptureMode = CaptureMode.Document,
)

/**
 * Drives one scanning session.
 *
 * Pages are written to the library as they are captured, so backing out of the camera never
 * loses work; "discard" is an explicit, confirmed action instead of the default one.
 */
class ScannerViewModel(
    private val documents: DocumentRepository,
    private val storage: DocumentStorage,
    private val processor: ScanProcessor,
    private val settings: SettingsRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ScannerUiState())
    val state = _state.asStateFlow()

    private val _autoCaptureRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val autoCaptureRequests = _autoCaptureRequests.asSharedFlow()

    private var lastQuad: Quad? = null
    private var stableSince = 0L
    private var lastAutoCaptureAt = 0L
    private var lastCapturedQuad: Quad? = null
    private var captureInFlight = false

    init {
        viewModelScope.launch {
            val current = settings.settings.first()
            _state.update { it.copy(autoCapture = current.autoCapture) }
        }
    }

    fun onFrame(detection: DocumentDetector.Detection?, aspect: Float) {
        _state.update { it.copy(detection = detection, frameAspect = aspect) }

        val current = _state.value
        val quad = detection?.quad
        if (
            !current.autoCapture || current.busy || quad == null ||
            detection.confidence < DocumentDetector.AUTO_CAPTURE_CONFIDENCE
        ) {
            stableSince = 0L
            lastQuad = null
            return
        }

        val now = System.currentTimeMillis()
        val previous = lastQuad
        if (previous != null && maxCornerDelta(previous, quad) < STABILITY_TOLERANCE) {
            if (stableSince == 0L) stableSince = now
            val stableFor = now - stableSince
            val sameSceneAsLastCapture = lastCapturedQuad?.let {
                maxCornerDelta(it, quad) < SAME_DOCUMENT_TOLERANCE
            } ?: false
            if (stableFor >= STABLE_WINDOW_MS &&
                now - lastAutoCaptureAt >= AUTO_CAPTURE_COOLDOWN_MS &&
                !sameSceneAsLastCapture
            ) {
                lastAutoCaptureAt = now
                stableSince = 0L
                _autoCaptureRequests.tryEmit(Unit)
            }
        } else {
            stableSince = now
            lastQuad = quad
        }
    }

    fun setAutoCapture(enabled: Boolean) {
        if (_state.value.autoCapture == enabled) return
        _state.update { it.copy(autoCapture = enabled) }
        viewModelScope.launch { settings.setAutoCapture(enabled) }
    }

    fun setFlash(on: Boolean) = _state.update { it.copy(flashOn = on) }

    /** Switches what is being scanned; the guide, the starting preset and the title follow it. */
    fun setMode(mode: CaptureMode) {
        if (_state.value.mode == mode) return
        _state.update { it.copy(mode = mode) }
    }

    fun onFlashFeedback() = _state.update { it.copy(flashAt = System.currentTimeMillis()) }

    fun onCameraError(message: String) = _state.update { it.copy(error = message) }

    fun clearError() = _state.update { it.copy(error = null) }

    /** Processes a freshly captured JPEG into the open session. */
    suspend fun saveCapture(tempFile: File): Boolean {
        if (captureInFlight) return false
        captureInFlight = true
        _state.update { it.copy(busy = true, error = null) }

        val detection = _state.value.detection
        // Only a confident quad is used to crop the capture; a weak guess would cut pixels off
        // a document that the user can still see in full and crop by hand.
        val captureQuad = detection
            ?.takeIf { it.confidence >= DocumentDetector.CROP_CONFIDENCE }
            ?.quad
        val mode = _state.value.mode
        val outcome = withContext(Dispatchers.IO) {
            runCatching {
                val documentId = _state.value.documentId ?: createSessionDocument()
                val files = storage.newPageFiles(documentId)
                tempFile.copyTo(files.original, overwrite = true)
                tempFile.delete()

                val current = settings.settings.first()
                val preset = if (mode == CaptureMode.Document) {
                    current.defaultFilter
                } else {
                    mode.defaultPreset
                }
                val processed = processor.processCapture(
                    documentId = documentId,
                    originalFile = files.original,
                    processedFile = files.processed,
                    quad = captureQuad,
                    preset = preset,
                    quality = current.jpegQuality,
                )
                if (processed == null) {
                    files.original.delete()
                    return@runCatching null
                }

                val ids = documents.appendPages(documentId, listOf(processed.page))
                documents.setThumbnail(documentId, processed.thumbnailPath)
                ScannedPage(pageId = ids.firstOrNull() ?: 0L, thumbnailPath = processed.thumbnailPath)
            }.getOrNull()
        }

        val succeeded = if (outcome != null) {
            // Remember the scene, not just the crop, so the same page is not captured twice.
            lastCapturedQuad = detection?.quad ?: captureQuad
            _state.update {
                it.copy(
                    pages = it.pages + outcome,
                    busy = false,
                    error = null,
                    flashAt = System.currentTimeMillis(),
                )
            }
            true
        } else {
            _state.update {
                it.copy(busy = false, error = "That page could not be processed. Try capturing it again.")
            }
            false
        }
        captureInFlight = false
        return succeeded
    }

    suspend fun retake(pageId: Long) {
        val documentId = _state.value.documentId ?: return
        withContext(Dispatchers.IO) { documents.deletePage(pageId) }
        _state.update { current ->
            current.copy(pages = current.pages.filterNot { it.pageId == pageId })
        }
        lastCapturedQuad = null
    }

    /** Session document id, or null when nothing has been captured yet. */
    fun documentIdOrNull(): Long? = _state.value.documentId

    fun discard() {
        val documentId = _state.value.documentId ?: return
        viewModelScope.launch(Dispatchers.IO) { documents.deleteForever(documentId) }
        _state.value = ScannerUiState()
    }

    private suspend fun createSessionDocument(): Long {
        val id = documents.createDocument(
            title = documents.suggestedTitle(_state.value.mode.titlePrefix),
            source = DocumentSource.Scanned,
        )
        _state.update { it.copy(documentId = id) }
        return id
    }

    companion object {
        private const val STABLE_WINDOW_MS = 500L
        private const val AUTO_CAPTURE_COOLDOWN_MS = 1500L
        private const val STABILITY_TOLERANCE = 0.035f
        private const val SAME_DOCUMENT_TOLERANCE = 0.10f

        private fun maxCornerDelta(first: Quad, second: Quad): Float {
            val a = first.points
            val b = second.points
            var delta = 0f
            for (index in 0 until 4) {
                delta = maxOf(delta, kotlin.math.abs(a[index].x - b[index].x), kotlin.math.abs(a[index].y - b[index].y))
            }
            return delta
        }

        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                ScannerViewModel(
                    documents = container.documents,
                    storage = container.storage,
                    processor = container.scanProcessor,
                    settings = container.settings,
                )
            }
        }
    }
}
