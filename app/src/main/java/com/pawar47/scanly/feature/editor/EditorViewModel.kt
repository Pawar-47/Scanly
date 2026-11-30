package com.pawar47.scanly.feature.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pawar47.scanly.core.imaging.BitmapIo
import com.pawar47.scanly.core.imaging.ImageOps
import com.pawar47.scanly.data.prefs.SettingsRepository
import com.pawar47.scanly.data.repo.DocumentRepository
import com.pawar47.scanly.data.repo.SignatureRepository
import com.pawar47.scanly.data.scan.ScanProcessor
import com.pawar47.scanly.data.storage.DocumentStorage
import com.pawar47.scanly.di.AppContainer
import com.pawar47.scanly.domain.imaging.SkewEstimator
import com.pawar47.scanly.domain.model.Document
import com.pawar47.scanly.domain.model.DocumentPage
import com.pawar47.scanly.domain.model.FilterPreset
import com.pawar47.scanly.domain.model.Highlight
import com.pawar47.scanly.domain.model.InkStroke
import com.pawar47.scanly.domain.model.PageEdits
import com.pawar47.scanly.domain.model.PointF2
import com.pawar47.scanly.domain.model.Quad
import com.pawar47.scanly.domain.model.Redaction
import com.pawar47.scanly.domain.model.Signature
import com.pawar47.scanly.domain.model.SignaturePlacement
import com.pawar47.scanly.domain.model.TextNote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Outcome of a save, resolved to a string by the screen. */
enum class EditorMessage { Saved, SaveFailed, NothingToSave }

data class EditorUiState(
    val loading: Boolean = true,
    val document: Document? = null,
    val pages: List<DocumentPage> = emptyList(),
    val currentIndex: Int = 0,
    val draft: PageEdits = PageEdits.None,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val dirty: Boolean = false,
    val saving: Boolean = false,
    val previewPath: String? = null,
    val previewing: Boolean = false,
    val signatures: List<Signature> = emptyList(),
    val message: EditorMessage? = null,
) {
    val currentPage: DocumentPage? get() = pages.getOrNull(currentIndex)
    val placedSignature: SignaturePlacement? get() = draft.signatures.lastOrNull()
    val placedSignaturePath: String?
        get() = placedSignature?.let { placement ->
            signatures.firstOrNull { it.id == placement.signatureId }?.imagePath
        }
}

/**
 * Editor state.
 *
 * Edits are drafts in memory until saved; each page keeps its own draft, undo stack and redo
 * stack, so switching pages does not throw work away. Saving re-runs the pipeline from the
 * untouched original and writes a fresh derivative.
 */
class EditorViewModel(
    private val documents: DocumentRepository,
    private val processor: ScanProcessor,
    private val storage: DocumentStorage,
    private val settings: SettingsRepository,
    private val signatories: SignatureRepository,
    private val documentId: Long,
    private val initialPageId: Long? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    private val drafts = mutableMapOf<Long, PageEdits>()
    private val undoStacks = mutableMapOf<Long, MutableList<PageEdits>>()
    private val redoStacks = mutableMapOf<Long, MutableList<PageEdits>>()
    private var cropDragStart: PageEdits? = null
    private var signatureDragStart: PageEdits? = null
    private var redactionDragStart: PageEdits? = null
    private var previewJob: Job? = null

    val hasDrafts: Boolean get() = drafts.isNotEmpty()

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val document = documents.document(documentId)
        val pages = documents.pages(documentId)
        val initialIndex = initialPageId?.let { pageId -> pages.indexOfFirst { it.id == pageId } }
            ?.takeIf { it >= 0 } ?: 0
        val first = pages.getOrNull(initialIndex)
        drafts.clear()
        undoStacks.clear()
        redoStacks.clear()
        _state.value = EditorUiState(
            loading = false,
            document = document,
            pages = pages,
            currentIndex = initialIndex,
            draft = first?.edits ?: PageEdits.None,
            previewPath = first?.displayPath,
            signatures = withContext(Dispatchers.IO) { signatories.signatures() },
        )
        refreshHistory()
    }

    fun selectPage(index: Int) {
        val pages = _state.value.pages
        if (index !in pages.indices) return
        previewJob?.cancel()
        val page = pages[index]
        val draft = drafts[page.id] ?: page.edits
        _state.update {
            it.copy(currentIndex = index, draft = draft, previewPath = page.displayPath, message = null)
        }
        refreshHistory()
        schedulePreview(force = true)
    }

    fun rotateClockwise() = commit(_state.value.draft.rotatedBy(90))

    fun setFilter(preset: FilterPreset) {
        if (_state.value.draft.filter == preset) return
        commit(_state.value.draft.copy(filter = preset))
    }

    fun setBrightness(value: Float) {
        val adjustments = _state.value.draft.adjustments.copy(brightness = value)
        commit(_state.value.draft.copy(adjustments = adjustments), previewOnly = true)
    }

    fun setContrast(value: Float) {
        val adjustments = _state.value.draft.adjustments.copy(contrast = value)
        commit(_state.value.draft.copy(adjustments = adjustments), previewOnly = true)
    }

    /**
     * Curvature, like the brightness slider: a live control, so it previews without flooding the
     * undo stack on every pixel of travel.
     */
    fun setCurl(value: Float) {
        val clamped = value.coerceIn(-1f, 1f)
        if (_state.value.draft.curl == clamped) return
        commit(_state.value.draft.copy(curl = clamped), previewOnly = true)
    }

    /**
     * Straightening, in degrees, bounded the way the warp bounds it. A live control like
     * curvature: it previews without filling the undo stack.
     */
    fun setSkew(degrees: Float) {
        val clamped = degrees.coerceIn(-PageEdits.MAX_SKEW, PageEdits.MAX_SKEW)
        if (_state.value.draft.skew == clamped) return
        commit(_state.value.draft.copy(skew = clamped), previewOnly = true)
    }

    /**
     * Measures the tilt of the page's text lines in the current preview and adds it to the draft.
     *
     * It measures the *preview*, so what it reports is the residual tilt after everything already
     * applied — which is why the result is added to the current angle rather than replacing it.
     * Nothing happens when the page has no text lines to measure: the estimator answers zero, and
     * a tap that silently kept a page level is better than one that invented a rotation.
     */
    fun autoStraighten() {
        val page = _state.value.currentPage ?: return
        val source = _state.value.previewPath ?: page.displayPath
        viewModelScope.launch {
            val estimate = withContext(Dispatchers.Default) {
                val bitmap = BitmapIo.decodeFile(File(source), STRAIGHTEN_DIMENSION)
                    ?: return@withContext null
                try {
                    val pixels = IntArray(bitmap.width * bitmap.height)
                    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                    SkewEstimator.estimate(ImageOps.grayOf(pixels, bitmap.width, bitmap.height))
                } catch (error: Exception) {
                    null
                } finally {
                    bitmap.recycle()
                }
            } ?: return@launch
            if (estimate == 0f) return@launch
            val next = (_state.value.draft.skew + estimate)
                .coerceIn(-PageEdits.MAX_SKEW, PageEdits.MAX_SKEW)
            commit(_state.value.draft.copy(skew = next))
        }
    }

    fun resetEdits() = commit(
        _state.value.draft.copy(
            crop = Quad.FullFrame,
            rotationDegrees = 0,
            curl = 0f,
            skew = 0f,
        ),
    )

    /** Live crop drag: updates the draft without flooding the undo stack. */
    fun onCropDrag(quad: Quad) {
        val pageId = _state.value.currentPage?.id ?: return
        if (cropDragStart == null) cropDragStart = _state.value.draft
        val next = _state.value.draft.copy(crop = quad)
        drafts[pageId] = next
        _state.update { it.copy(draft = next) }
        schedulePreview()
    }

    /** Called once the finger lifts, so one drag is one undo step. */
    fun onCropCommit() {
        val pageId = _state.value.currentPage?.id ?: return
        val start = cropDragStart ?: return
        cropDragStart = null
        if (start == _state.value.draft) return
        undoStacks.getOrPut(pageId) { mutableListOf() }.add(start)
        redoStacks[pageId]?.clear()
        refreshHistory()
    }

    fun undo() {
        val pageId = _state.value.currentPage?.id ?: return
        val stack = undoStacks[pageId] ?: return
        if (stack.isEmpty()) return
        val previous = stack.removeAt(stack.lastIndex)
        redoStacks.getOrPut(pageId) { mutableListOf() }.add(_state.value.draft)
        drafts[pageId] = previous
        _state.update { it.copy(draft = previous) }
        refreshHistory()
        schedulePreview(force = true)
    }

    fun redo() {
        val pageId = _state.value.currentPage?.id ?: return
        val stack = redoStacks[pageId] ?: return
        if (stack.isEmpty()) return
        val next = stack.removeAt(stack.lastIndex)
        undoStacks.getOrPut(pageId) { mutableListOf() }.add(_state.value.draft)
        drafts[pageId] = next
        _state.update { it.copy(draft = next) }
        refreshHistory()
        schedulePreview(force = true)
    }

    fun clearMessage() = _state.update { it.copy(message = null) }

    /** Reloads the saved signatures after a new one has been drawn. */
    fun refreshSignatures() {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { signatories.signatures() }
            _state.update { it.copy(signatures = list) }
        }
    }

    /** Adds a text note near the top-left, where it can then be read in the preview. */
    fun addTextNote(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val note = TextNote(trimmed, left = 0.1f, top = 0.12f).clamped()
        commit(_state.value.draft.copy(notes = _state.value.draft.notes + note))
    }

    fun addHighlight(highlight: Highlight) {
        val clamped = highlight.clamped()
        if (clamped.width < Highlight.MIN_SIZE || clamped.height < Highlight.MIN_SIZE) return
        commit(_state.value.draft.copy(highlights = _state.value.draft.highlights + clamped))
    }

    fun addInkStroke(points: List<PointF2>) {
        if (points.size < 2) return
        val stroke = InkStroke(points).clamped()
        commit(_state.value.draft.copy(ink = _state.value.draft.ink + stroke))
    }

    /** Burns a region to solid black on the page; there is no layer to recover it from. */
    fun addRedaction(redaction: Redaction) {
        val clamped = redaction.clamped()
        if (clamped.width < Redaction.MIN_SIZE || clamped.height < Redaction.MIN_SIZE) return
        commit(_state.value.draft.copy(redactions = _state.value.draft.redactions + clamped))
    }

    /** Removes the most recent mark: a redaction first, then a note, ink, or a highlight. */
    fun removeLastAnnotation() {
        val draft = _state.value.draft
        val next = when {
            draft.redactions.isNotEmpty() -> draft.copy(redactions = draft.redactions.dropLast(1))
            draft.notes.isNotEmpty() -> draft.copy(notes = draft.notes.dropLast(1))
            draft.ink.isNotEmpty() -> draft.copy(ink = draft.ink.dropLast(1))
            draft.highlights.isNotEmpty() -> draft.copy(highlights = draft.highlights.dropLast(1))
            else -> return
        }
        commit(next)
    }

    /** Placed as a parameter, so a signature can be moved, resized, undone and re-saved. */
    fun addSignature(signatureId: Long) {
        if (signatureId <= 0L) return
        val placement = SignaturePlacement(
            signatureId = signatureId,
            left = 0.54f,
            top = 0.74f,
            width = 0.4f,
            height = 0.15f,
        ).clamped()
        commit(_state.value.draft.copy(signatures = _state.value.draft.signatures + placement))
    }

    fun removeSignature() {
        val draft = _state.value.draft
        if (draft.signatures.isEmpty()) return
        commit(draft.copy(signatures = draft.signatures.dropLast(1)))
    }

    /** Live drag of the placed signature; one gesture is one undo step once it ends. */
    fun onSignatureDrag(dx: Float, dy: Float) {
        if (signatureDragStart == null) signatureDragStart = _state.value.draft
        updatePlacement(previewOnly = true) { placement ->
            placement.copy(left = placement.left + dx, top = placement.top + dy).clamped()
        }
    }

    fun onSignatureResize(dw: Float, dh: Float) {
        if (signatureDragStart == null) signatureDragStart = _state.value.draft
        updatePlacement(previewOnly = true) { placement ->
            placement.copy(width = placement.width + dw, height = placement.height + dh).clamped()
        }
    }

    fun onSignatureCommit() {
        val pageId = _state.value.currentPage?.id ?: return
        val start = signatureDragStart ?: return
        signatureDragStart = null
        if (start == _state.value.draft) return
        undoStacks.getOrPut(pageId) { mutableListOf() }.add(start)
        redoStacks[pageId]?.clear()
        refreshHistory()
    }

    /** Turns the placed signature inside its box; each tap is one undo step. */
    fun rotateSignature(deltaDegrees: Float) {
        updatePlacement(previewOnly = false) { placement ->
            placement.copy(rotationDegrees = placement.rotationDegrees + deltaDegrees).clamped()
        }
    }

    /** Live move of the last redaction region; one gesture is one undo step once it ends. */
    fun onRedactionDrag(dx: Float, dy: Float) {
        if (redactionDragStart == null) redactionDragStart = _state.value.draft
        updateLastRedaction(previewOnly = true) { redaction ->
            redaction.copy(left = redaction.left + dx, top = redaction.top + dy).clamped()
        }
    }

    fun onRedactionResize(dw: Float, dh: Float) {
        if (redactionDragStart == null) redactionDragStart = _state.value.draft
        updateLastRedaction(previewOnly = true) { redaction ->
            redaction.copy(width = redaction.width + dw, height = redaction.height + dh).clamped()
        }
    }

    fun onRedactionCommit() {
        val pageId = _state.value.currentPage?.id ?: return
        val start = redactionDragStart ?: return
        redactionDragStart = null
        if (start == _state.value.draft) return
        undoStacks.getOrPut(pageId) { mutableListOf() }.add(start)
        redoStacks[pageId]?.clear()
        refreshHistory()
    }

    private fun updateLastRedaction(
        previewOnly: Boolean,
        transform: (Redaction) -> Redaction,
    ) {
        val draft = _state.value.draft
        val last = draft.redactions.lastOrNull() ?: return
        val updated = transform(last)
        if (updated == last) return
        commit(
            draft.copy(redactions = draft.redactions.dropLast(1) + updated),
            previewOnly = previewOnly,
        )
    }

    private fun updatePlacement(
        previewOnly: Boolean,
        transform: (SignaturePlacement) -> SignaturePlacement,
    ) {
        val draft = _state.value.draft
        val last = draft.signatures.lastOrNull() ?: return
        val updated = transform(last)
        if (updated == last) return
        commit(
            draft.copy(signatures = draft.signatures.dropLast(1) + updated),
            previewOnly = previewOnly,
        )
    }

    /** Moves the current page one step earlier or later in the document. */
    fun movePage(delta: Int) {
        val pages = _state.value.pages
        val index = _state.value.currentIndex
        val target = index + delta
        if (index !in pages.indices || target !in pages.indices) return
        val documentId = pages[index].documentId
        viewModelScope.launch {
            withContext(Dispatchers.IO) { documents.movePage(documentId, index, target) }
            refreshPages(target)
        }
    }

    /** Appends a copy of the current page, keeping its edits and its files. */
    fun duplicateCurrentPage() {
        val page = _state.value.currentPage ?: return
        viewModelScope.launch {
            val newId = withContext(Dispatchers.IO) { documents.duplicatePage(page.id) }
            if (newId != null) refreshPages(_state.value.pages.size)
        }
    }

    /** Deletes the current page unless it is the last remaining one. */
    fun deleteCurrentPage() {
        val pages = _state.value.pages
        val page = pages.getOrNull(_state.value.currentIndex) ?: return
        if (pages.size <= 1) return
        val index = _state.value.currentIndex
        viewModelScope.launch {
            withContext(Dispatchers.IO) { documents.deletePage(page.id) }
            drafts.remove(page.id)
            undoStacks.remove(page.id)
            redoStacks.remove(page.id)
            refreshPages(index)
        }
    }

    /**
     * Reloads the page list without touching the drafts or the undo stacks, so moving,
     * duplicating or deleting a page never throws away unsaved work on the other pages.
     */
    private suspend fun refreshPages(selectIndex: Int) {
        val pages = withContext(Dispatchers.IO) { documents.pages(documentId) }
        if (pages.isEmpty()) return
        val index = selectIndex.coerceIn(0, pages.lastIndex)
        val page = pages[index]
        _state.update {
            it.copy(
                pages = pages,
                currentIndex = index,
                draft = drafts[page.id] ?: page.edits,
                previewPath = page.displayPath,
                message = null,
            )
        }
        refreshHistory()
        schedulePreview(force = true)
    }

    /** Saves every page whose draft differs from what is stored. */
    suspend fun saveAll(): Boolean {
        val pages = _state.value.pages
        if (pages.isEmpty()) return false
        val pending = pages.filter { page -> (drafts[page.id] ?: page.edits) != page.edits }
        if (pending.isEmpty()) {
            _state.update { it.copy(message = EditorMessage.NothingToSave) }
            return true
        }

        _state.update { it.copy(saving = true, message = null) }
        val quality = settings.settings.first().jpegQuality
        var allSaved = true
        var anySaved = false

        withContext(Dispatchers.IO) {
            pending.forEach { page ->
                val edits = drafts[page.id] ?: page.edits
                val files = signatories.filesFor(edits.signatures)
                val rendered = processor.reprocess(page, edits, quality, signatureFiles = files)
                if (rendered == null) {
                    allSaved = false
                } else {
                    documents.updatePageEdits(page.id, edits, rendered.path)
                    anySaved = true
                }
            }
            documents.pages(documentId).firstOrNull()?.let { first ->
                documents.setThumbnail(
                    documentId,
                    storage.writeThumbnail(documentId, File(first.displayPath)),
                )
            }
            if (anySaved) {
                // A saved page has changed; an older exported PDF must never be shared as if it
                // contained the new crop, filter, redaction or signature.
                val previousPdf = documents.document(documentId)?.pdfPath
                if (!previousPdf.isNullOrBlank()) {
                    documents.setPdfPath(documentId, null)
                    storage.deleteFile(previousPdf)
                }
            }
        }

        val refreshed = withContext(Dispatchers.IO) { documents.pages(documentId) }
        drafts.clear()
        undoStacks.clear()
        redoStacks.clear()
        val page = refreshed.getOrNull(_state.value.currentIndex)
        _state.update {
            it.copy(
                pages = refreshed,
                saving = false,
                draft = page?.edits ?: PageEdits.None,
                previewPath = page?.displayPath ?: it.previewPath,
                message = if (allSaved) EditorMessage.Saved else EditorMessage.SaveFailed,
                canUndo = false,
                canRedo = false,
                dirty = false,
            )
        }
        return allSaved
    }

    private fun commit(next: PageEdits, previewOnly: Boolean = false) {
        val pageId = _state.value.currentPage?.id ?: return
        if (next == _state.value.draft) return
        if (!previewOnly) {
            undoStacks.getOrPut(pageId) { mutableListOf() }.add(_state.value.draft)
            redoStacks[pageId]?.clear()
        }
        drafts[pageId] = next
        _state.update { it.copy(draft = next) }
        refreshHistory()
        schedulePreview()
    }

    private fun refreshHistory() {
        val pageId = _state.value.currentPage?.id ?: return
        _state.update {
            it.copy(
                canUndo = undoStacks[pageId]?.isNotEmpty() == true,
                canRedo = redoStacks[pageId]?.isNotEmpty() == true,
                dirty = drafts.isNotEmpty(),
            )
        }
    }

    private fun schedulePreview(force: Boolean = false) {
        val page = _state.value.currentPage ?: return
        val draft = _state.value.draft
        if (!force && draft.isNeutral) {
            _state.update { it.copy(previewPath = page.originalPath) }
            return
        }
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            delay(140)
            _state.update { it.copy(previewing = true) }
            val files = withContext(Dispatchers.IO) {
                signatories.filesFor(_state.value.draft.signatures)
            }
            val path = processor.renderPreview(page, draft, signatureFiles = files)
            _state.update { current ->
                current.copy(previewPath = path ?: current.previewPath, previewing = false)
            }
        }
    }

    companion object {
        /**
         * Long side the tilt is measured at: enough for text lines to separate, small enough that
         * tapping Auto feels instant.
         */
        private const val STRAIGHTEN_DIMENSION = 640

        fun factory(
            container: AppContainer,
            documentId: Long,
            initialPageId: Long? = null,
        ): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    EditorViewModel(
                        documents = container.documents,
                        processor = container.scanProcessor,
                        storage = container.storage,
                        settings = container.settings,
                        signatories = container.signatures,
                        documentId = documentId,
                        initialPageId = initialPageId,
                    )
                }
            }
    }
}
