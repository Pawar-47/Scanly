package com.pawar47.scanly.data.ocr

import android.graphics.Bitmap
import com.pawar47.scanly.domain.ocr.OcrLanguage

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

    /** Releases recognisers; safe to call more than once. */
    fun close()
}
