package com.pawar47.scanly.feature.tools

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pawar47.scanly.core.imaging.BitmapIo
import com.pawar47.scanly.core.share.ShareManager
import com.pawar47.scanly.data.export.DocumentExporter
import com.pawar47.scanly.data.pdf.PdfExporter
import com.pawar47.scanly.data.pdf.PdfPageTools
import com.pawar47.scanly.data.prefs.SettingsRepository
import com.pawar47.scanly.data.repo.DocumentRepository
import com.pawar47.scanly.data.repo.ImportManager
import com.pawar47.scanly.data.tools.BarcodeReader
import com.pawar47.scanly.data.tools.DuplicateScanner
import com.pawar47.scanly.di.AppContainer
import com.pawar47.scanly.domain.model.Document
import com.pawar47.scanly.domain.pdf.PdfPageSelection
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Outcome of a tool, resolved to a string by the screen. */
enum class ToolsNotice {
    Imported,
    ImportFailed,
    PdfShared,
    PdfFailed,
    CodesFound,
    NoCodes,
    BarcodeUnreadable,
    DuplicatesFound,
    NoDuplicates,
    DuplicatesTrashed,
    Copied,
    PdfPagesShared,
    PdfPagesSplit,
    PdfPagesFailed,
    PdfPagesUnreadable,
    PdfPagesBadSelection,
}

data class ToolsUiState(
    val busy: Boolean = false,
    val notice: ToolsNotice? = null,
    val codes: List<BarcodeReader.Detected> = emptyList(),
    val groups: List<List<Document>> = emptyList(),
    val scanned: Int = 0,
    /** PDFs picked for the page tools, held until the sheet is dismissed. */
    val pdfSources: List<PdfPageTools.Source> = emptyList(),
    val pdfSpec: String = "all",
    val pdfRotation: Int = 0,
)

/**
 * The Tools tab.
 *
 * Every tool here does real work on this device: importing files, turning a batch of photos into
 * one PDF, merging or reordering the pages of a PDF, reading codes from a still image, and finding
 * documents whose first page bytes match. Nothing runs unfinished, and nothing here needs the
 * network.
 */
class ToolsViewModel(
    private val context: Context,
    private val imports: ImportManager,
    private val documents: DocumentRepository,
    private val settings: SettingsRepository,
    private val exporter: PdfExporter,
    private val share: ShareManager,
    private val barcodes: BarcodeReader,
    private val duplicates: DuplicateScanner,
    private val pdfTools: PdfPageTools,
    private val archives: DocumentExporter,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val _state = MutableStateFlow(ToolsUiState())
    val state: StateFlow<ToolsUiState> = _state.asStateFlow()

    fun importFiles(uris: List<Uri>) {
        if (uris.isEmpty() || _state.value.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, notice = null) }
            val outcome = imports.importSelection(uris)
            _state.update {
                it.copy(
                    busy = false,
                    notice = if (outcome is ImportManager.Outcome.Imported) {
                        ToolsNotice.Imported
                    } else {
                        ToolsNotice.ImportFailed
                    },
                )
            }
        }
    }

    /** Imports the picked images as one document, writes a PDF and offers it to share. */
    fun imagesToPdf(uris: List<Uri>) {
        if (uris.isEmpty() || _state.value.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, notice = null) }

            val outcome = imports.importSelection(uris, titlePrefix = "Batch")
            if (outcome !is ImportManager.Outcome.Imported) {
                _state.update { it.copy(busy = false, notice = ToolsNotice.ImportFailed) }
                return@launch
            }

            val document = withContext(ioDispatcher) { documents.document(outcome.documentId) }
            if (document == null) {
                _state.update { it.copy(busy = false, notice = ToolsNotice.PdfFailed) }
                return@launch
            }
            val pages = withContext(ioDispatcher) { documents.pages(document.id) }
            val preferences = settings.settings.first()
            val result = exporter.export(
                document = document,
                pages = pages,
                pageSize = preferences.pdfPageSize,
                quality = preferences.pdfQuality,
            )
            if (result == null) {
                _state.update { it.copy(busy = false, notice = ToolsNotice.PdfFailed) }
                return@launch
            }

            withContext(ioDispatcher) { documents.setPdfPath(document.id, result.file.absolutePath) }
            _state.update { it.copy(busy = false, notice = ToolsNotice.PdfShared) }
            share.shareFile(result.file, "application/pdf", document.title)
        }
    }

    fun readBarcode(uri: Uri) {
        if (_state.value.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, notice = null, codes = emptyList()) }

            val bitmap = withContext(ioDispatcher) { BitmapIo.decodeUri(context, uri, 2400) }
            if (bitmap == null) {
                _state.update { it.copy(busy = false, notice = ToolsNotice.BarcodeUnreadable) }
                return@launch
            }
            val found = try {
                barcodes.read(bitmap)
            } finally {
                bitmap.recycle()
            }
            _state.update {
                it.copy(
                    busy = false,
                    codes = found,
                    notice = if (found.isEmpty()) ToolsNotice.NoCodes else ToolsNotice.CodesFound,
                )
            }
        }
    }

    fun findDuplicates() {
        if (_state.value.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, notice = null, groups = emptyList()) }
            val result = duplicates.scan()
            _state.update {
                it.copy(
                    busy = false,
                    groups = result.groups,
                    scanned = result.scanned,
                    notice = if (result.groups.isEmpty()) {
                        ToolsNotice.NoDuplicates
                    } else {
                        ToolsNotice.DuplicatesFound
                    },
                )
            }
        }
    }

    /** Keeps the oldest document of every group and moves the rest to Trash. */
    fun trashExtras() {
        val groups = _state.value.groups
        if (groups.isEmpty() || _state.value.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            withContext(ioDispatcher) {
                groups.forEach { group ->
                    group.drop(1).forEach { document -> documents.setTrashed(document.id, true) }
                }
            }
            _state.update {
                it.copy(busy = false, groups = emptyList(), notice = ToolsNotice.DuplicatesTrashed)
            }
        }
    }

    /**
     * Reads the picked PDFs and opens the page sheet. Nothing is written until the user asks, and
     * the cache copies are deleted when the sheet closes.
     */
    fun openPdfPages(uris: List<Uri>) {
        if (uris.isEmpty() || _state.value.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, notice = null) }
            val sources = pdfTools.inspect(uris)
            _state.update {
                it.copy(
                    busy = false,
                    pdfSources = sources,
                    pdfSpec = "all",
                    pdfRotation = 0,
                    notice = if (sources.isEmpty()) ToolsNotice.PdfPagesUnreadable else null,
                )
            }
        }
    }

    fun setPdfSpec(spec: String) = _state.update { it.copy(pdfSpec = spec) }

    fun cyclePdfRotation() = _state.update { it.copy(pdfRotation = (it.pdfRotation + 90) % 360) }

    fun clearPdfSources() {
        val sources = _state.value.pdfSources
        _state.update { it.copy(pdfSources = emptyList(), pdfSpec = "all", pdfRotation = 0) }
        if (sources.isEmpty()) return
        viewModelScope.launch { withContext(ioDispatcher) { pdfTools.discard(sources) } }
    }

    /**
     * Writes the result and opens the share sheet. One PDF keeps the pages named in the spec, in the
     * order written; several are concatenated in the order they were picked.
     */
    fun writePdfPages() {
        val current = _state.value
        val sources = current.pdfSources
        if (sources.isEmpty() || current.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, notice = null) }

            val outcome = if (sources.size == 1) {
                val source = sources.first()
                when (val selection = PdfPageSelection.parse(current.pdfSpec, source.pageCount)) {
                    is PdfPageSelection.Result.Invalid -> {
                        _state.update {
                            it.copy(busy = false, notice = ToolsNotice.PdfPagesBadSelection)
                        }
                        return@launch
                    }
                    is PdfPageSelection.Result.Pages -> pdfTools.writeSelection(
                        source = source,
                        selection = selection.indices,
                        rotationDegrees = current.pdfRotation,
                        target = pdfTools.exportTarget("${source.name} pages"),
                    )
                }
            } else {
                pdfTools.merge(
                    sources = sources,
                    rotationDegrees = current.pdfRotation,
                    target = pdfTools.exportTarget("Merged ${sources.size} PDFs"),
                )
            }

            if (outcome !is PdfPageTools.Outcome.Written) {
                _state.update { it.copy(busy = false, notice = ToolsNotice.PdfPagesFailed) }
                return@launch
            }
            _state.update {
                it.copy(
                    busy = false,
                    notice = ToolsNotice.PdfPagesShared,
                    pdfSources = emptyList(),
                    pdfSpec = "all",
                    pdfRotation = 0,
                )
            }
            share.shareFile(outcome.file, "application/pdf", outcome.file.nameWithoutExtension)
            withContext(ioDispatcher) { pdfTools.discard(sources) }
        }
    }

    /** Splits every page of the single picked PDF into its own file and shares them as one ZIP. */
    fun splitPdfPages() {
        val current = _state.value
        val source = current.pdfSources.singleOrNull()
        if (source == null || current.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, notice = null) }

            val baseName = "${source.name} pages"
            val files = pdfTools.splitEveryPage(
                source = source,
                rotationDegrees = current.pdfRotation,
                baseName = baseName,
            )
            val archive = if (files.isEmpty()) {
                null
            } else {
                withContext(ioDispatcher) { archives.zip(files, baseName) }
            }
            if (archive == null) {
                _state.update { it.copy(busy = false, notice = ToolsNotice.PdfPagesFailed) }
                return@launch
            }
            _state.update {
                it.copy(
                    busy = false,
                    notice = ToolsNotice.PdfPagesSplit,
                    pdfSources = emptyList(),
                    pdfSpec = "all",
                    pdfRotation = 0,
                )
            }
            share.shareFile(archive, "application/zip", archive.nameWithoutExtension)
            withContext(ioDispatcher) { pdfTools.discard(listOf(source)) }
        }
    }

    fun notifyCopied() = _state.update { it.copy(notice = ToolsNotice.Copied) }

    fun clearNotice() = _state.update { it.copy(notice = null) }

    fun clearCodes() = _state.update { it.copy(codes = emptyList()) }

    fun clearGroups() = _state.update { it.copy(groups = emptyList()) }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                ToolsViewModel(
                    context = container.context,
                    imports = container.imports,
                    documents = container.documents,
                    settings = container.settings,
                    exporter = container.pdfExporter,
                    share = container.share,
                    barcodes = container.barcodeReader,
                    duplicates = container.duplicateScanner,
                    pdfTools = container.pdfPageTools,
                    archives = container.documentExporter,
                )
            }
        }
    }
}
