package com.pawar47.scanly.data.ocr

import android.graphics.Bitmap
import com.pawar47.scanly.domain.ocr.OcrLanguage
import com.pawar47.scanly.domain.ocr.OcrLine

/**
 * A local text recogniser.
 *
 * The interface exists so the document-level OCR orchestration never mentions ML Kit: swapping
 * the engine (a bundled Tesseract model for Urdu, for instance) is a constructor change in the
 * dependency container and nothing else.
 */
interface TextOcrEngine {

    /** True when this engine has an on-device model for [language]. */
    fun supports(language: OcrLanguage): Boolean

    /** Recognised text, or null when nothing was read or recognition failed. */
    suspend fun recognise(bitmap: Bitmap, language: OcrLanguage): String?

    /**
     * Line text, boxes and confidence, or an empty list when the engine cannot report boxes.
     *
     * The default is empty rather than invented: an engine without boxes (Tesseract here) says so, and the
     * caller falls back to [recognise] and to the row layout in the searchable PDF. An engine that does
     * report lines must report every line it read, because the caller uses them as the page's text too.
     */
    suspend fun recogniseLines(bitmap: Bitmap, language: OcrLanguage): List<OcrLine> = emptyList()

    /** Releases recognisers; safe to call more than once. */
    fun close()
}
