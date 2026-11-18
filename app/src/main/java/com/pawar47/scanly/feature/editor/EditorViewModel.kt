package com.pawar47.scanly.feature.editor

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
import com.pawar47.scanly.domain.model.Document
import com.pawar47.scanly.domain.model.DocumentPage
import com.pawar47.scanly.domain.model.FilterPreset
import com.pawar47.scanly.domain.model.PageEdits
import com.pawar47.scanly.domain.model.Quad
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
    val message: EditorMessage? = null,
) {
    val currentPage: DocumentPage? get() = pages.getOrNull(currentIndex)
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
    private val documentId: Long,
) : ViewModel() {

    private val _state = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    private val drafts = mutableMapOf<Long, PageEdits>()
    private val undoStacks = mutableMapOf<Long, MutableList<PageEdits>>()
    private val redoStacks = mutableMapOf<Long, MutableList<PageEdits>>()
    private var cropDragStart: PageEdits? = null
    private var previewJob: Job? = null

    val hasDrafts: Boolean get() = drafts.isNotEmpty()

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val document = documents.document(documentId)
        val pages = documents.pages(documentId)
        val first = pages.firstOrNull()
        drafts.clear()
        undoStacks.clear()
        redoStacks.clear()
        _state.value = EditorUiState(
            loading = false,
            document = document,
            pages = pages,
            currentIndex = 0,
            draft = first?.edits ?: PageEdits.None,
            previewPath = first?.displayPath,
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

    fun resetEdits() = commit(_state.value.draft.copy(crop = Quad.FullFrame, rotationDegrees = 0))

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

        withContext(Dispatchers.IO) {
            pending.forEach { page ->
                val edits = drafts[page.id] ?: page.edits
                val rendered = processor.reprocess(page, edits, quality)
                if (rendered == null) {
                    allSaved = false
                } else {
                    documents.updatePageEdits(page.id, edits, rendered.path)
                }
            }
            documents.pages(documentId).firstOrNull()?.let { first ->
                documents.setThumbnail(
                    documentId,
                    storage.writeThumbnail(documentId, File(first.displayPath)),
                )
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
            val path = processor.renderPreview(page, draft)
            _state.update { current ->
                current.copy(previewPath = path ?: current.previewPath, previewing = false)
            }
        }
    }

    companion object {
        fun factory(container: AppContainer, documentId: Long): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    EditorViewModel(
                        documents = container.documents,
                        processor = container.scanProcessor,
                        storage = container.storage,
                        settings = container.settings,
                        documentId = documentId,
                    )
                }
            }
    }
}
