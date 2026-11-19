package com.pawar47.scanly.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pawar47.scanly.core.share.ShareManager
import com.pawar47.scanly.data.export.DocumentExporter
import com.pawar47.scanly.data.pdf.PdfBoxExporter
import com.pawar47.scanly.data.pdf.PdfExporter
import com.pawar47.scanly.data.prefs.SettingsRepository
import com.pawar47.scanly.data.repo.DocumentRepository
import com.pawar47.scanly.data.repo.FolderRepository
import com.pawar47.scanly.di.AppContainer
import com.pawar47.scanly.domain.model.Document
import com.pawar47.scanly.domain.model.DocumentFilter
import com.pawar47.scanly.domain.model.DocumentSort
import com.pawar47.scanly.domain.model.Folder
import com.pawar47.scanly.domain.model.LibraryQuery
import com.pawar47.scanly.domain.ocr.OcrText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class LibraryUiState(
    val documents: List<Document> = emptyList(),
    val folders: List<Folder> = emptyList(),
    val query: String = "",
    val sort: DocumentSort = DocumentSort.DateNewest,
    val filter: DocumentFilter = DocumentFilter.All,
    val layout: DocumentLayout = DocumentLayout.Grid,
    val selection: Set<Long> = emptySet(),
    val loading: Boolean = true,
    val busy: Boolean = false,
)

private data class QueryState(
    val query: String,
    val sort: DocumentSort,
    val filter: DocumentFilter,
    val textMatches: Set<Long>,
    val selection: Set<Long>,
)

class LibraryViewModel(
    private val documents: DocumentRepository,
    private val folders: FolderRepository,
    private val settings: SettingsRepository,
    private val exporter: PdfExporter,
    private val exporterFiles: DocumentExporter,
    private val textLayers: PdfBoxExporter,
    private val share: ShareManager,
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val sort = MutableStateFlow(DocumentSort.DateNewest)
    private val filter = MutableStateFlow(DocumentFilter.All)
    private val textMatches = MutableStateFlow<Set<Long>>(emptySet())
    private val selection = MutableStateFlow<Set<Long>>(emptySet())
    private val busy = MutableStateFlow(false)
    private var searchJob: Job? = null

    val state: StateFlow<LibraryUiState> = combine(
        combine(documents.observeDocuments(), folders.observeFolders()) { docs, folderList ->
            docs to folderList
        },
        combine(query, sort, filter, textMatches, selection) { q, s, f, ids, selected ->
            QueryState(q, s, f, ids, selected)
        },
        settings.settings,
        busy,
    ) { documentsAndFolders, queryState, preferences, isBusy ->
        val docs = documentsAndFolders.first
        val folderList = documentsAndFolders.second
        val filtered = LibraryQuery.applySort(
            LibraryQuery.applyFilter(
                documents = docs,
                filter = queryState.filter,
                textMatchIds = queryState.textMatches,
                query = queryState.query,
            ),
            queryState.sort,
        )
        LibraryUiState(
            documents = filtered,
            folders = folderList,
            query = queryState.query,
            sort = queryState.sort,
            filter = queryState.filter,
            layout = if (preferences.gridLayout) DocumentLayout.Grid else DocumentLayout.List,
            selection = queryState.selection,
            loading = false,
            busy = isBusy,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LibraryUiState(),
    )

    init {
        viewModelScope.launch {
            sort.value = settings.settings.first().sort
        }
    }

    fun onQueryChange(value: String) {
        query.value = value
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (value.isBlank()) {
                textMatches.value = emptySet()
                return@launch
            }
            delay(220)
            textMatches.value = withContext(Dispatchers.IO) { documents.searchDocumentIds(value) }
        }
    }

    fun setSort(value: DocumentSort) {
        sort.value = value
        viewModelScope.launch { settings.setSort(value) }
    }

    fun setFilter(value: DocumentFilter) {
        filter.value = value
        selection.value = emptySet()
    }

    fun toggleLayout() {
        viewModelScope.launch {
            val current = settings.settings.first()
            settings.setGridLayout(!current.gridLayout)
        }
    }

    fun toggleSelection(id: Long) {
        selection.value = if (selection.value.contains(id)) {
            selection.value - id
        } else {
            selection.value + id
        }
    }

    fun startSelection(id: Long) {
        selection.value = selection.value + id
    }

    fun clearSelection() {
        selection.value = emptySet()
    }

    fun selectAll() {
        selection.value = state.value.documents.map { it.id }.toSet()
    }

    fun setFavourite(ids: Set<Long>, favourite: Boolean) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            busy.value = true
            withContext(Dispatchers.IO) { ids.forEach { documents.setFavourite(it, favourite) } }
            busy.value = false
            selection.value = emptySet()
        }
    }

    fun moveToTrash(ids: Set<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            busy.value = true
            withContext(Dispatchers.IO) { ids.forEach { documents.setTrashed(it, true) } }
            busy.value = false
            selection.value = emptySet()
        }
    }

    fun restore(ids: Set<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            busy.value = true
            withContext(Dispatchers.IO) { ids.forEach { documents.setTrashed(it, false) } }
            busy.value = false
            selection.value = emptySet()
        }
    }

    fun deleteForever(ids: Set<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            busy.value = true
            withContext(Dispatchers.IO) { ids.forEach { documents.deleteForever(it) } }
            busy.value = false
            selection.value = emptySet()
        }
    }

    fun duplicate(ids: Set<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            busy.value = true
            withContext(Dispatchers.IO) { ids.forEach { documents.duplicate(it) } }
            busy.value = false
            selection.value = emptySet()
        }
    }

    fun rename(id: Long, title: String) {
        viewModelScope.launch(Dispatchers.IO) { documents.rename(id, title) }
    }

    /**
     * Exports every selected document to a PDF with the user's PDF defaults, records each path
     * so the library shows them as PDF-ready, then hands the files to the share sheet.
     */
    fun exportPdf(ids: Set<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            busy.value = true
            val files = withContext(Dispatchers.IO) {
                val preferences = settings.settings.first()
                val exported = mutableListOf<File>()
                ids.forEach { id ->
                    val document = documents.document(id) ?: return@forEach
                    val pages = documents.pages(id)
                    val result = exporter.export(
                        document = document,
                        pages = pages,
                        pageSize = preferences.pdfPageSize,
                        quality = preferences.pdfQuality,
                    )
                    if (result != null) {
                        documents.setPdfPath(id, result.file.absolutePath)
                        exported += result.file
                    }
                }
                exported
            }
            busy.value = false
            selection.value = emptySet()
            if (files.isNotEmpty()) share.shareFiles(files, "application/pdf", "Scanly PDFs")
        }
    }

    /**
     * Shares the selected documents as image files, or as one ZIP when [zip] is set.
     *
     * JPEG copies each page as it was processed; PNG re-encodes it losslessly, which is larger
     * but keeps every pixel. Exports are staged in the cache, never in the document directory.
     */
    fun exportImages(ids: Set<Long>, png: Boolean, zip: Boolean) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            busy.value = true
            val format = if (png) DocumentExporter.Format.Png else DocumentExporter.Format.Jpeg
            val files = withContext(Dispatchers.IO) {
                val collected = mutableListOf<File>()
                ids.forEach { id ->
                    val document = documents.document(id) ?: return@forEach
                    val pages = documents.pages(id)
                    collected += exporterFiles.pageFiles(document, pages, format)
                }
                collected
            }
            val archive = if (zip) {
                withContext(Dispatchers.IO) {
                    exporterFiles.zip(
                        files,
                        if (ids.size == 1) "Scanly document" else "Scanly documents",
                    )
                }
            } else {
                null
            }
            busy.value = false
            selection.value = emptySet()
            when {
                archive != null -> share.shareFile(archive, "application/zip", "Scanly images")
                files.isNotEmpty() -> share.shareFiles(
                    files,
                    if (png) "image/png" else "image/jpeg",
                    "Scanly pages",
                )
            }
        }
    }

    /**
     * Writes one searchable PDF per selected document: each page carries its recognised text as an
     * invisible layer, so another reader can select and search the words.
     */
    fun exportSearchablePdf(ids: Set<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            busy.value = true
            val preferences = settings.settings.first()
            val files = withContext(Dispatchers.IO) {
                ids.mapNotNull { id ->
                    val document = documents.document(id) ?: return@mapNotNull null
                    val pages = documents.pages(id)
                    textLayers.exportWithTextLayer(
                        document = document,
                        pages = pages,
                        pageSize = preferences.pdfPageSize,
                        quality = preferences.pdfQuality,
                    )?.file
                }
            }
            busy.value = false
            selection.value = emptySet()
            if (files.isNotEmpty()) share.shareFiles(files, "application/pdf", "Searchable PDFs")
        }
    }

    /** Shares the recognised text of the selected documents as plain-text files. */
    fun exportText(ids: Set<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            busy.value = true
            val files = withContext(Dispatchers.IO) {
                ids.mapNotNull { id ->
                    val document = documents.document(id) ?: return@mapNotNull null
                    val pages = documents.pages(id)
                    exporterFiles.textFile(
                        document.title,
                        exporterFiles.recognisedText(pages),
                    )
                }
            }
            busy.value = false
            selection.value = emptySet()
            if (files.isNotEmpty()) share.shareFiles(files, "text/plain", "Recognised text")
        }
    }

    fun moveToFolder(ids: Set<Long>, folderId: Long?) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            busy.value = true
            withContext(Dispatchers.IO) { documents.move(ids.toList(), folderId) }
            busy.value = false
            selection.value = emptySet()
        }
    }

    fun createFolder(name: String) {
        viewModelScope.launch(Dispatchers.IO) { folders.create(name) }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                LibraryViewModel(
                    documents = container.documents,
                    folders = container.folders,
                    settings = container.settings,
                    exporter = container.pdfExporter,
                    exporterFiles = container.documentExporter,
                    textLayers = container.pdfBoxExporter,
                    share = container.share,
                )
            }
        }
    }
}
