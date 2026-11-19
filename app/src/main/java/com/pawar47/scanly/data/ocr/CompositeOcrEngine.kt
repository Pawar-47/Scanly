package com.pawar47.scanly.data.ocr

import android.graphics.Bitmap
import com.pawar47.scanly.domain.ocr.OcrLanguage

/**
 * Sends each language to the first engine that actually has a model for it.
 *
 * Two engines are in use because they cover different scripts: ML Kit has the four bundled
 * text-recognition models, Tesseract has the Arabic and Urdu ones. Keeping the routing here means
 * no screen and no orchestration code knows that the app uses more than one recogniser.
 */
class CompositeOcrEngine(private val engines: List<TextOcrEngine>) : TextOcrEngine {

    override fun supports(language: OcrLanguage): Boolean =
        engines.any { engine -> engine.supports(language) }

    override suspend fun recognise(bitmap: Bitmap, language: OcrLanguage): String? {
        val engine = engines.firstOrNull { it.supports(language) } ?: return null
        return engine.recognise(bitmap, language)
    }

    override fun close() {
        engines.forEach { engine -> runCatching { engine.close() } }
    }
}
