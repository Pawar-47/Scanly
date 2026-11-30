package com.pawar47.scanly.feature.scanner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pawar47.scanly.core.common.log.ScanlyLog
import com.pawar47.scanly.data.ocr.OcrProcessor
import com.pawar47.scanly.data.prefs.SettingsRepository
import com.pawar47.scanly.data.repo.DocumentRepository
import com.pawar47.scanly.data.scan.ScanProcessor
import com.pawar47.scanly.data.storage.DocumentStorage
import com.pawar47.scanly.di.AppContainer
import com.pawar47.scanly.domain.imaging.DocumentDetector
import com.pawar47.scanly.domain.model.DocumentSource
import com.pawar47.scanly.domain.ocr.OcrLanguage
import com.pawar47.scanly.domain.scanner.CaptureCoach
import com.pawar47.scanly.domain.scanner.CaptureGate
import com.pawar47.scanly.domain.scanner.CaptureMode
import com.pawar47.scanly.domain.scanner.Coaching
import com.pawar47.scanly.domain.scanner.FrameQuality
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

data class ScannedPage(
    val pageId: Long,
    val thumbnailPath: String?,
    /** True when the page carries nothing. It is still a page; the screen says so. */
    val blank: Boolean = false,
)

data class ScannerUiState(
    val documentId: Long? = null,
    val pages: List<ScannedPage> = emptyList(),
    val detection: DocumentDetector.Detection? = null,
    /** True when the page in view is confident enough for the automatic capture path. */
    val readyToCapture: Boolean = false,
    val frameAspect: Float = 0.75f,
    val autoCapture: Boolean = true,
    val flashOn: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val flashAt: Long = 0L,
    val mode: CaptureMode = CaptureMode.Document,
    /** Focus, exposure and glare of the frame most recently analysed. */
    val quality: FrameQuality? = null,
    /** The one thing the capture screen should ask for next. */
    val coaching: Coaching = Coaching.Idle,
    /**
     * True when the frame is dim enough that the camera's own low-light boost should be on. The
     * screen applies it, because the camera belongs to the screen's session rather than to here.
     */
    val lowLight: Boolean = false,
    /**
     * True when the camera's night extension should be bound. The screen applies it, because the
     * camera belongs to its session; a device without the extension reports that and stays as it was.
     */
    val nightMode: Boolean = false,
    /** True when the camera's HDR extension should be bound; the two extension modes exclude each other. */
    val hdrMode: Boolean = false,
)

/**
 * Drives one scanning session.
 *
 * Pages are written to the library as they are captured, so backing out of the camera never loses
 * work; "discard" is an explicit, confirmed action instead of the default one.
 *
 * Two rules keep consecutive captures independent, and both were bugs before they became rules:
 *
 *  1. the capture lock is taken by [beginCapture] *before* the shutter, not by [saveCapture] after
 *     the file has been written, so two captures can never overlap;
 *  2. a frame that arrives while the lock is held is dropped, and the preview's detection is
 *     cleared when the lock is taken, so nothing about the page just captured — its outline, its
 *     confidence or its stability window — reaches the next one.
 *
 * The crop is never taken from the preview. [ScanProcessor.processCapture] re-detects the page in
 * the still it is handed, because the preview quad comes from a throttled, downscaled frame whose
 * geometry does not have to match the saved JPEG.
 */
class ScannerViewModel(
    private val documents: DocumentRepository,
    private val storage: DocumentStorage,
    private val processor: ScanProcessor,
    private val settings: SettingsRepository,
    private val ocr: OcrProcessor,
) : ViewModel() {

    private val _state = MutableStateFlow(ScannerUiState())
    val state = _state.asStateFlow()

    private val _autoCaptureRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val autoCaptureRequests = _autoCaptureRequests.asSharedFlow()

    /** Stability, cooldown and "same sheet" rules, in a class unit-tested on the JVM. */
    private val gate = CaptureGate()

    /** True from the moment a capture starts until its page is written, or it fails. */
    private var captureInFlight = false

    /** Mirrors the last verdict handed to the camera, so a mode is set once, not every frame. */
    private var lowLightRequested = false

    init {
        viewModelScope.launch {
            val current = settings.settings.first()
            _state.update { it.copy(autoCapture = current.autoCapture) }
        }
    }

    /**
     * One analysed frame from the camera.
     *
     * [detection] is published only while no capture is running, so the outline on screen always
     * belongs to the scene in front of the camera and never to the page just taken.
     */
    fun onFrame(
        detection: DocumentDetector.Detection?,
        aspect: Float,
        quality: FrameQuality? = null,
    ) {
        if (captureInFlight) return

        val confident = detection?.takeIf {
            it.confidence >= DocumentDetector.AUTO_CAPTURE_CONFIDENCE
        }
        // A frame that is out of focus, badly exposed or covered in glare must not fire the
        // shutter, however still the page is. A frame that could not be measured is not a bad
        // frame: `null` leaves the decision to the detector alone.
        val qualityOk = quality?.isUsable ?: true
        val ready = confident != null && qualityOk
        val lowLight = trackLowLight(quality)

        if (!_state.value.autoCapture) {
            gate.reset()
            _state.update {
                it.copy(
                    detection = detection,
                    frameAspect = aspect,
                    quality = quality,
                    readyToCapture = ready,
                    lowLight = lowLight,
                    coaching = CaptureCoach.advise(
                        hasPage = detection != null,
                        confident = confident != null,
                        stable = false,
                        quality = quality,
                    ),
                )
            }
            return
        }

        val decision = gate.onFrame(confident?.quad, System.currentTimeMillis(), qualityOk)
        _state.update {
            it.copy(
                detection = detection,
                frameAspect = aspect,
                quality = quality,
                readyToCapture = ready,
                lowLight = lowLight,
                coaching = CaptureCoach.advise(
                    hasPage = detection != null,
                    confident = confident != null,
                    stable = decision == CaptureGate.Decision.Capture,
                    quality = quality,
                ),
            )
        }
        if (decision == CaptureGate.Decision.Capture) {
            _autoCaptureRequests.tryEmit(Unit)
        }
    }

    /**
     * Hysteresis for the low-light boost: it comes on below [DIM_LUMINANCE] and goes off again only
     * above [BRIGHT_LUMINANCE], so a page under a lamp that sits near one threshold cannot make the
     * camera flip the mode on alternate frames.
     */
    private fun trackLowLight(quality: FrameQuality?): Boolean {
        val brightness = quality?.brightness ?: return lowLightRequested
        if (!lowLightRequested && brightness < DIM_LUMINANCE) {
            lowLightRequested = true
        } else if (lowLightRequested && brightness > BRIGHT_LUMINANCE) {
            lowLightRequested = false
        }
        return lowLightRequested
    }

    fun setAutoCapture(enabled: Boolean) {
        if (_state.value.autoCapture == enabled) return
        // Turning it back on starts from a clean slate: a window left over from before must not
        // fire the shutter the instant the switch is pressed.
        gate.reset()
        _state.update { it.copy(autoCapture = enabled) }
        viewModelScope.launch { settings.setAutoCapture(enabled) }
    }

    fun setFlash(on: Boolean) = _state.update { it.copy(flashOn = on) }

    /** Night mode is a camera capability, not a preference: the screen applies it and reports a refusal. */
    fun setNightMode(enabled: Boolean) {
        if (_state.value.nightMode == enabled) return
        // One extension can be bound at a time, so turning one on turns the other off.
        _state.update { it.copy(nightMode = enabled, hdrMode = if (enabled) false else it.hdrMode) }
    }

    /** HDR is the same kind of capability, bound through the same session-level extension mechanism. */
    fun setHdrMode(enabled: Boolean) {
        if (_state.value.hdrMode == enabled) return
        _state.update { it.copy(hdrMode = enabled, nightMode = if (enabled) false else it.nightMode) }
    }

    /** Switches what is being scanned; the guide, the starting preset and the title follow it. */
    fun setMode(mode: CaptureMode) {
        if (_state.value.mode == mode) return
        gate.reset()
        _state.update { it.copy(mode = mode) }
    }

    fun onFlashFeedback() = _state.update { it.copy(flashAt = System.currentTimeMillis()) }

    fun onCameraError(message: String) {
        // Privacy-safe by construction: ScanlyLog redacts paths and URIs before anything reaches logcat.
        ScanlyLog.warn("Scanner", message)
        _state.update { it.copy(error = message) }
    }

    fun clearError() = _state.update { it.copy(error = null) }

    /**
     * Takes the capture lock and marks the session busy. Returns false when a capture is already
     * running, in which case the caller must not open the shutter.
     *
     * Called synchronously before any work is launched, which is what makes overlapping captures
     * impossible rather than merely unlikely.
     */
    fun beginCapture(): Boolean {
        if (captureInFlight) return false
        captureInFlight = true

        // Remember the sheet being captured, then clear the overlay: the page on screen belongs to
        // this capture, and nothing about it may be drawn over the next one.
        val confident = _state.value.detection?.takeIf {
            it.confidence >= DocumentDetector.AUTO_CAPTURE_CONFIDENCE
        }
        gate.onCaptured(confident?.quad, System.currentTimeMillis())
        _state.update {
            it.copy(busy = true, error = null, detection = null, readyToCapture = false)
        }
        return true
    }

    /** Releases the lock when the shutter itself failed, so the scanner is never left stuck. */
    fun abortCapture() {
        if (!captureInFlight) return
        captureInFlight = false
        _state.update { it.copy(busy = false) }
    }

    /**
     * Processes a freshly captured JPEG into the open session.
     *
     * [beginCapture] must have been called first: the shutter and the processing of one capture
     * deliberately share a single lock, so this does not take one of its own.
     */
    suspend fun saveCapture(tempFile: File): Boolean {
        if (!captureInFlight) {
            tempFile.delete()
            return false
        }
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
                // No preview geometry is passed in: the still is detected and cropped on its own.
                val processed = processor.processCapture(
                    documentId = documentId,
                    originalFile = files.original,
                    processedFile = files.processed,
                    preset = preset,
                    quality = current.jpegQuality,
                )
                if (processed == null) {
                    // Nothing usable came out of the still: do not leave the capture's files or a
                    // half-written derivative behind for the next capture to trip over.
                    files.original.delete()
                    files.processed.delete()
                    return@runCatching null
                }

                // A two-page spread is split into the two pages it contains, at the gutter the
                // splitter finds on the finished page. No gutter means one page: guessing a split is
                // worse than not splitting a spread.
                val pages = if (mode == CaptureMode.Spread) {
                    processor.splitCapture(processed.page, current.jpegQuality)
                        .ifEmpty { listOf(processed.page) }
                } else {
                    listOf(processed.page)
                }
                val ids = documents.appendPages(documentId, pages)
                documents.setThumbnail(documentId, processed.thumbnailPath)
                ScannedPage(
                    pageId = ids.firstOrNull() ?: 0L,
                    thumbnailPath = processed.pageThumbnailPath ?: processed.thumbnailPath,
                    blank = processed.blank,
                )
            }.getOrNull()
        }

        val succeeded = outcome != null

        // The session document is created lazily by the first capture. A first capture that fails
        // must therefore not leave an empty document behind: it would appear in the library with no
        // pages and no thumbnail, and read as a scan the user lost rather than one that never
        // happened.
        if (!succeeded && _state.value.pages.isEmpty()) {
            val emptyDocument = _state.value.documentId
            if (emptyDocument != null) {
                withContext(Dispatchers.IO) { documents.deleteForever(emptyDocument) }
                _state.update { it.copy(documentId = null) }
            }
        }

        _state.update {
            it.copy(
                pages = if (outcome == null) it.pages else it.pages + outcome,
                busy = false,
                error = if (succeeded) {
                    null
                } else {
                    "That page could not be processed. Try capturing it again."
                },
                flashAt = if (succeeded) System.currentTimeMillis() else it.flashAt,
            )
        }
        captureInFlight = false
        if (succeeded) outcome?.pageId?.takeIf { it > 0L }?.let(::scheduleAutoOcr)
        return succeeded
    }

    private fun scheduleAutoOcr(pageId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val preferences = settings.settings.first()
            if (!preferences.ocrAutoIndex) return@launch
            val language = when {
                preferences.ocrLatin -> OcrLanguage.Latin
                preferences.ocrDevanagari -> OcrLanguage.Devanagari
                preferences.ocrChinese -> OcrLanguage.Chinese
                preferences.ocrJapanese -> OcrLanguage.Japanese
                preferences.ocrArabic -> OcrLanguage.Arabic
                preferences.ocrUrdu -> OcrLanguage.Urdu
                else -> null
            } ?: return@launch
            if (ocr.supports(language)) {
                runCatching { ocr.recognisePage(pageId, language) }
            }
        }
    }

    suspend fun retake(pageId: Long) {
        val documentId = _state.value.documentId ?: return
        withContext(Dispatchers.IO) { documents.deletePage(pageId) }
        _state.update { current ->
            current.copy(pages = current.pages.filterNot { it.pageId == pageId })
        }
        // The page is about to be scanned again, quite possibly in the same spot: forget that this
        // position was already captured so the automatic path works there again.
        gate.reset()
    }

    /** Session document id, or null when nothing has been captured yet. */
    fun documentIdOrNull(): Long? = _state.value.documentId

    fun discard() {
        val documentId = _state.value.documentId ?: return
        viewModelScope.launch(Dispatchers.IO) { documents.deleteForever(documentId) }
        gate.reset()
        captureInFlight = false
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
        /** Below this mean luminance the low-light boost is asked for. */
        private const val DIM_LUMINANCE = 0.30f

        /** Above this it is released again; the gap is the hysteresis. */
        private const val BRIGHT_LUMINANCE = 0.45f

        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                ScannerViewModel(
                    documents = container.documents,
                    storage = container.storage,
                    processor = container.scanProcessor,
                    settings = container.settings,
                    ocr = container.ocr,
                )
            }
        }
    }
}
