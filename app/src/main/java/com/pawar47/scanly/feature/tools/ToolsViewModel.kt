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
import com.pawar47.scanly.data.pdf.PdfExporter
import com.pawar47.scanly.data.prefs.SettingsRepository
import com.pawar47.scanly.data.repo.DocumentRepository
import com.pawar47.scanly.data.repo.ImportManager
import com.pawar47.scanly.data.tools.BarcodeReader
import com.pawar47.scanly.data.tools.DuplicateScanner
import com.pawar47.scanly.di.AppContainer
import com.pawar47.scanly.domain.model.Document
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
}

data class ToolsUiState(
    val busy: Boolean = false,
    val notice: ToolsNotice? = null,
    val codes: List<BarcodeReader.Detected> = emptyList(),
    val groups: List<List<Document>> = emptyList(),
    val scanned: Int = 0,
)

/**
 * The Tools tab.
 *
 * Every tool here does real work on this device: importing files, turning a batch of photos into
 * one PDF, reading codes from a still image, and finding documents whose first page bytes match.
 * Nothing runs unfinished, and nothing here needs the network.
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
                )
            }
        }
    }
}
