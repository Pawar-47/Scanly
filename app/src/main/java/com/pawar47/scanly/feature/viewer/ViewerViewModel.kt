package com.pawar47.scanly.feature.viewer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pawar47.scanly.core.share.ShareManager
import com.pawar47.scanly.data.export.DocxExporter
import com.pawar47.scanly.data.ocr.OcrProcessor
import com.pawar47.scanly.data.pdf.PdfExporter
import com.pawar47.scanly.data.prefs.AppSettings
import com.pawar47.scanly.data.prefs.SettingsRepository
import com.pawar47.scanly.data.repo.DocumentRepository
import com.pawar47.scanly.data.storage.DocumentStorage
import com.pawar47.scanly.di.AppContainer
import com.pawar47.scanly.domain.model.Document
import com.pawar47.scanly.domain.model.DocumentPage
import com.pawar47.scanly.domain.ocr.OcrLanguage
import com.pawar47.scanly.domain.ocr.OcrLine
import com.pawar47.scanly.domain.ocr.OcrText
import com.pawar47.scanly.domain.tools.InvoiceFields
import com.pawar47.scanly.domain.tools.InvoiceParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Transient feedback shown under the viewer header; never blocks the page. */
enum class ViewerNotice {
    PdfReady,
    PdfFailed,
    PdfCancelled,
    DocxReady,
    DocxFailed,
    DocxCancelled,
    OcrReady,
    OcrEmpty,
    OcrUnsupported,
    Copied,
}

data class ViewerUiState(
    val document: Document? = null,
    val pages: List<DocumentPage> = emptyList(),
    val loading: Boolean = true,
    val exportingPdf: Boolean = false,
    val exportingDocx: Boolean = false,
    val notice: ViewerNotice? = null,
    val pdfBytes: Long = 0L,
    val recognising: Boolean = false,
    val recognisedText: String = "",
    /** The recognised line under the last tap, or empty when none is selected. */
    val lineText: String = "",
    val invoice: InvoiceFields? = null,
)

class ViewerViewModel(
    private val documents: DocumentRepository,
    private val storage: DocumentStorage,
    private val settings: SettingsRepository,
    private val exporter: PdfExporter,
    private val docxExporter: DocxExporter,
    private val ocr: OcrProcessor,
    private val share: ShareManager,
    private val documentId: Long,
) : ViewModel() {

    private enum class ExportKind { Pdf, Docx }

    private data class ExportState(
        val running: Boolean = false,
        val kind: ExportKind? = null,
        val notice: ViewerNotice? = null,
        val bytes: Long = 0L,
    )

    private data class OcrState(
        val running: Boolean = false,
        val notice: ViewerNotice? = null,
        val text: String = "",
        /** The line under the last tap, shown in its own sheet; empty when nothing is selected. */
        val line: String = "",
    )

    private val exportState = MutableStateFlow(ExportState())
    private val ocrState = MutableStateFlow(OcrState())
    private val invoiceState = MutableStateFlow<InvoiceFields?>(null)

    /** The running export, so the screen can cancel it; null when nothing is running. */
    private var exportJob: Job? = null

    /** What the last export was, so a failure or a cancellation can be retried in one tap. */
    private var lastExport: ExportKind? = null

    val state: StateFlow<ViewerUiState> = combine(
        documents.observeDocument(documentId),
        documents.observePages(documentId),
        exportState,
        ocrState,
        invoiceState,
    ) { document, pages, export, text, invoice ->
        ViewerUiState(
            document = document,
            pages = pages,
            loading = false,
            exportingPdf = export.running && export.kind == ExportKind.Pdf,
            exportingDocx = export.running && export.kind == ExportKind.Docx,
            notice = export.notice ?: text.notice,
            pdfBytes = export.bytes,
            recognising = text.running,
            recognisedText = text.text,
            lineText = text.line,
            invoice = invoice,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ViewerUiState(),
    )

    fun rename(title: String) {
        viewModelScope.launch(Dispatchers.IO) { documents.rename(documentId, title) }
    }

    fun setFavourite(favourite: Boolean) {
        viewModelScope.launch(Dispatchers.IO) { documents.setFavourite(documentId, favourite) }
    }

    /** Adds a tag unless it is already there, ignoring case. */
    fun addTag(raw: String) {
        val tag = raw.trim()
        if (tag.isEmpty()) return
        val document = state.value.document ?: return
        if (document.tags.any { it.equals(tag, ignoreCase = true) }) return
        val next = document.tags + tag
        viewModelScope.launch(Dispatchers.IO) { documents.setTags(documentId, next) }
    }

    fun removeTag(tag: String) {
        val document = state.value.document ?: return
        val next = document.tags.filterNot { it.equals(tag, ignoreCase = true) }
        if (next.size == document.tags.size) return
        viewModelScope.launch(Dispatchers.IO) { documents.setTags(documentId, next) }
    }

    fun moveToTrash(onDone: () -> Unit) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { documents.setTrashed(documentId, true) }
            onDone()
        }
    }

    fun deleteForever(onDone: () -> Unit) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { documents.deleteForever(documentId) }
            onDone()
        }
    }

    fun deletePage(pageId: Long) {
        viewModelScope.launch(Dispatchers.IO) { documents.deletePage(pageId) }
    }

    /**
     * Cancels a running export.
     *
     * The exporters check for cancellation between pages (PDF) and between package parts (DOCX), and both
     * delete their scratch file in `finally`, so a cancelled export leaves no truncated file where the user
     * expects a readable one. The notice says it was cancelled rather than that it failed, because the two
     * are different things and only one of them is worth investigating.
     */
    fun cancelExport() {
        exportJob?.cancel()
        exportJob = null
    }

    /** Runs the last export again, after a failure or a cancellation. */
    fun retryExport() {
        when (lastExport) {
            ExportKind.Pdf -> exportPdf()
            ExportKind.Docx -> exportDocx()
            null -> Unit
        }
    }

    /**
     * Writes the document to a PDF with the user's page-size and compression defaults, records
     * the path so the library can show it as PDF-ready, then offers it through the share sheet.
     */
    fun exportPdf() = startPdfExport(watermark = null)

    /** The same PDF with the document's title across every page, drawn only because the user asked. */
    fun exportPdfWithWatermark() = startPdfExport(watermark = state.value.document?.title)

    private fun startPdfExport(watermark: String?) {
        val current = state.value
        val document = current.document ?: return
        if (current.pages.isEmpty() || exportState.value.running) return

        lastExport = ExportKind.Pdf
        exportJob = viewModelScope.launch {
            exportState.update { it.copy(running = true, kind = ExportKind.Pdf, notice = null) }
            try {
            val preferences = settings.settings.first()
            val result = exporter.export(
                document = document,
                pages = current.pages,
                pageSize = preferences.pdfPageSize,
                quality = preferences.pdfQuality,
                watermark = watermark,
            )

            if (result == null) {
                exportState.update { it.copy(running = false, kind = null, notice = ViewerNotice.PdfFailed) }
                return@launch
            }

            withContext(Dispatchers.IO) {
                documents.setPdfPath(documentId, result.file.absolutePath)
                val previous = document.pdfPath
                if (previous != null && previous != result.file.absolutePath) {
                    // A rename or a fresh export can leave the older PDF behind; drop it.
                    storage.deleteFile(previous)
                }
            }
            exportState.update {
                ExportState(running = false, kind = null, notice = ViewerNotice.PdfReady, bytes = result.sizeBytes)
            }
            share.shareFile(result.file, "application/pdf", document.title)
            } catch (cancelled: CancellationException) {
                exportState.update {
                    ExportState(running = false, kind = null, notice = ViewerNotice.PdfCancelled)
                }
                throw cancelled
            }
        }
    }

    /**
     * Creates an editable Word document. Missing page text is recognised first, then exported as
     * ordinary DOCX paragraphs rather than screenshots.
     */
    fun exportDocx() {
        val current = state.value
        val document = current.document ?: return
        if (current.pages.isEmpty() || exportState.value.running) return

        lastExport = ExportKind.Docx
        exportJob = viewModelScope.launch {
            exportState.update { it.copy(running = true, kind = ExportKind.Docx, notice = null) }
            try {
            val preferences = settings.settings.first()
            var pages = withContext(Dispatchers.IO) { documents.pages(documentId) }
            if (pages.any { it.ocrText.isNullOrBlank() }) {
                val language = primaryLanguage(preferences)
                if (language == null || !ocr.supports(language)) {
                    exportState.update {
                        it.copy(running = false, kind = null, notice = ViewerNotice.OcrUnsupported)
                    }
                    return@launch
                }
                val summary = runCatching { ocr.recogniseDocument(documentId, language) }.getOrNull()
                pages = withContext(Dispatchers.IO) { documents.pages(documentId) }
                if (summary?.hasText != true && pages.none { !it.ocrText.isNullOrBlank() }) {
                    exportState.update {
                        it.copy(running = false, kind = null, notice = ViewerNotice.OcrEmpty)
                    }
                    return@launch
                }
            }

            val result = docxExporter.export(document, pages)
            if (result == null) {
                exportState.update {
                    it.copy(running = false, kind = null, notice = ViewerNotice.DocxFailed)
                }
                return@launch
            }

            exportState.update {
                ExportState(running = false, kind = null, notice = ViewerNotice.DocxReady)
            }
            share.shareFile(
                result.file,
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                document.title,
            )
            } catch (cancelled: CancellationException) {
                exportState.update {
                    ExportState(running = false, kind = null, notice = ViewerNotice.DocxCancelled)
                }
                throw cancelled
            }
        }
    }

    /**
     * Recognises text on every page with the first script enabled in Settings, stores it on the
     * page rows (which is what makes library search find document contents) and hands the joined
     * text to the sheet.
     */
    fun recogniseText() {
        if (state.value.pages.isEmpty() || ocrState.value.running) return

        viewModelScope.launch {
            ocrState.value = OcrState(running = true)
            val preferences = settings.settings.first()
            val language = primaryLanguage(preferences)
            if (language == null) {
                ocrState.value = OcrState(notice = ViewerNotice.OcrUnsupported)
                return@launch
            }
            val summary = ocr.recogniseDocument(documentId, language)
            ocrState.value = if (summary.hasText) {
                OcrState(notice = ViewerNotice.OcrReady, text = summary.text)
            } else {
                OcrState(notice = ViewerNotice.OcrEmpty)
            }
        }
    }

    fun shareText() {
        val text = ocrState.value.text
        val title = state.value.document?.title ?: return
        if (text.isBlank()) return
        viewModelScope.launch { share.shareText(text, title) }
    }

    fun notifyCopied() {
        ocrState.update { it.copy(notice = ViewerNotice.Copied) }
    }

    fun closeText() {
        ocrState.update { it.copy(text = "") }
    }

    /**
     * Selects the recognised line under a tap on the page.
     *
     * The boxes stored beside the page are what makes this possible: the point is normalised to the page
     * the reader is looking at, and [OcrLine.at] answers the most specific line containing it. Nothing
     * happens on a page that has not been recognised, which is the honest answer rather than a guess.
     */
    fun selectLine(pageId: Long, x: Float, y: Float) {
        viewModelScope.launch {
            val page = withContext(Dispatchers.IO) { documents.page(pageId) } ?: return@launch
            val lines = withContext(Dispatchers.IO) { storage.readOcrLines(page.documentId, page.id) }
            val line = OcrLine.at(lines, x, y) ?: return@launch
            ocrState.update { it.copy(line = line.text) }
        }
    }

    fun closeLine() {
        ocrState.update { it.copy(line = "") }
    }

    /** Reads the invoice fields from the text already recognised on the pages. */
    fun showInvoiceFields() {
        if (state.value.pages.isEmpty()) return
        viewModelScope.launch {
            val pages = withContext(Dispatchers.IO) { documents.pages(documentId) }
            val text = OcrText.join(pages.mapNotNull { page -> page.ocrText })
            invoiceState.value = InvoiceParser.parse(text)
        }
    }

    fun clearInvoiceFields() {
        invoiceState.value = null
    }

    fun clearNotice() {
        exportState.update { it.copy(notice = null) }
        ocrState.update { it.copy(notice = null) }
    }

    private fun primaryLanguage(preferences: AppSettings): OcrLanguage? = when {
        preferences.ocrLatin -> OcrLanguage.Latin
        preferences.ocrDevanagari -> OcrLanguage.Devanagari
        preferences.ocrChinese -> OcrLanguage.Chinese
        preferences.ocrJapanese -> OcrLanguage.Japanese
        preferences.ocrArabic -> OcrLanguage.Arabic
        preferences.ocrUrdu -> OcrLanguage.Urdu
        else -> null
    }

    companion object {
        fun factory(container: AppContainer, documentId: Long): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    ViewerViewModel(
                        documents = container.documents,
                        storage = container.storage,
                        settings = container.settings,
                        exporter = container.pdfExporter,
                        docxExporter = container.docxExporter,
                        ocr = container.ocr,
                        share = container.share,
                        documentId = documentId,
                    )
                }
            }
    }
}
