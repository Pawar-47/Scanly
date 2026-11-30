package com.pawar47.scanly.di

import android.content.Context
import com.pawar47.scanly.BuildConfig
import com.pawar47.scanly.core.common.di.AppDispatchers
import com.pawar47.scanly.core.common.log.ScanlyLog
import com.pawar47.scanly.core.share.ShareManager
import com.pawar47.scanly.domain.imaging.PageBoundaryDetector
import com.pawar47.scanly.data.db.ScanlyDatabase
import com.pawar47.scanly.data.export.DocxExporter
import com.pawar47.scanly.data.export.DocumentExporter
import com.pawar47.scanly.data.ocr.CompositeOcrEngine
import com.pawar47.scanly.data.ocr.MlKitOcrEngine
import com.pawar47.scanly.data.ocr.OcrProcessor
import com.pawar47.scanly.data.ocr.TesseractOcrEngine
import com.pawar47.scanly.data.ocr.TextOcrEngine
import com.pawar47.scanly.data.pdf.PdfBoxExporter
import com.pawar47.scanly.data.pdf.PdfExporter
import com.pawar47.scanly.data.pdf.PdfPageTools
import com.pawar47.scanly.data.pdf.PdfRasterizer
import com.pawar47.scanly.data.prefs.SettingsRepository
import com.pawar47.scanly.data.repo.DocumentRepository
import com.pawar47.scanly.data.repo.FolderRepository
import com.pawar47.scanly.data.repo.ImportManager
import com.pawar47.scanly.data.repo.SignatureRepository
import com.pawar47.scanly.data.scan.ModelPageDetector
import com.pawar47.scanly.data.scan.ScanProcessor
import com.pawar47.scanly.data.security.LockStore
import com.pawar47.scanly.data.storage.DocumentStorage
import com.pawar47.scanly.data.tools.BarcodeReader
import com.pawar47.scanly.data.tools.DuplicateScanner

/**
 * Manual dependency container.
 *
 * A single-module app with a handful of collaborators does not need an annotation processor
 * to wire itself: this container gives the same testability (every field is an interface or
 * a fake-able class) with zero build-time cost and no generated code. ViewModels receive
 * their dependencies explicitly through factories.
 */
class AppContainer(context: Context) {

    private val appContext: Context = context.applicationContext

    val context: Context get() = appContext

    /** Named dispatchers, so a test can replace one kind of work without replacing the others. */
    val dispatchers: AppDispatchers = AppDispatchers.Default

    init {
        // Debug builds narrate; a shipped APK does not describe what the scanner is doing.
        ScanlyLog.enabled = BuildConfig.DEBUG
    }

    val database: ScanlyDatabase by lazy { ScanlyDatabase.build(appContext) }

    val storage: DocumentStorage by lazy { DocumentStorage(appContext) }

    val settings: SettingsRepository by lazy { SettingsRepository(appContext) }

    val documents: DocumentRepository by lazy {
        DocumentRepository(
            documentDao = database.documentDao(),
            pageDao = database.pageDao(),
            storage = storage,
        )
    }

    val folders: FolderRepository by lazy {
        FolderRepository(
            folderDao = database.folderDao(),
            documentDao = database.documentDao(),
        )
    }

    val signatures: SignatureRepository by lazy {
        SignatureRepository(
            signatureDao = database.signatureDao(),
            storage = storage,
        )
    }

    /**
     * The bundled DocAligner corner model. It is constructed eagerly but loads lazily on the first
     * still, and every failure — missing asset, bad tensor shape, interpreter that will not start —
     * makes it answer `null`, which leaves the classical detector in charge.
     */
    val modelDetector: PageBoundaryDetector by lazy {
        ModelPageDetector(appContext, dispatchers)
    }

    val scanProcessor: ScanProcessor by lazy {
        ScanProcessor(storage, dispatchers, modelDetector)
    }

    val documentExporter: DocumentExporter by lazy { DocumentExporter(storage) }

    val docxExporter: DocxExporter by lazy { DocxExporter(storage) }

    val pdfExporter: PdfExporter by lazy { PdfExporter(storage) }

    val pdfBoxExporter: PdfBoxExporter by lazy { PdfBoxExporter(appContext, storage) }

    val pdfRasterizer: PdfRasterizer by lazy { PdfRasterizer(appContext, storage) }

    /** Page-level PDF operations on files the user already has: merge, extract, reorder, rotate. */
    val pdfPageTools: PdfPageTools by lazy { PdfPageTools(appContext, storage) }

    /**
     * ML Kit handles the four scripts it ships models for; Tesseract handles Arabic and Urdu,
     * which ML Kit has no model for. CompositeOcrEngine routes each language to whichever
     * engine can actually read it, so no caller has to know there are two.
     */
    val ocrEngine: TextOcrEngine by lazy {
        CompositeOcrEngine(
            listOf(
                MlKitOcrEngine(),
                TesseractOcrEngine(appContext),
            ),
        )
    }

    val ocr: OcrProcessor by lazy { OcrProcessor(ocrEngine, documents, storage) }

    val barcodeReader: BarcodeReader by lazy { BarcodeReader() }

    val lockStore: LockStore by lazy { LockStore(appContext) }

    val duplicateScanner: DuplicateScanner by lazy { DuplicateScanner(documents) }

    val imports: ImportManager by lazy {
        ImportManager(
            context = appContext,
            documents = documents,
            storage = storage,
            settings = settings,
            pdfs = pdfRasterizer,
            ocr = ocr,
        )
    }

    val share: ShareManager by lazy { ShareManager(appContext, storage) }
}
