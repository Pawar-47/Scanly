package com.pawar47.scanly.data.ocr

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.pawar47.scanly.domain.ocr.OcrLanguage
import com.pawar47.scanly.domain.ocr.OcrLine
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * ML Kit text recognition on device.
 *
 * Every script gets its own recogniser, created on first use and reused afterwards, because
 * creating one per page is measurably slower on a long document. The bundled models need no
 * download, so recognition works with no network at all.
 *
 * Arabic and Urdu have no bundled model in ML Kit; [supports] returns false for them instead of
 * quietly handing Urdu text to a Latin recogniser and returning nonsense.
 */
class MlKitOcrEngine : TextOcrEngine {

    private val recognisers = mutableMapOf<OcrLanguage, TextRecognizer>()

    override fun supports(language: OcrLanguage): Boolean = when (language) {
        OcrLanguage.Arabic, OcrLanguage.Urdu -> false
        else -> true
    }

    override suspend fun recognise(bitmap: Bitmap, language: OcrLanguage): String? {
        val recogniser = recogniserFor(language) ?: return null
        val image = InputImage.fromBitmap(bitmap, 0)
        val text: String? = suspendCancellableCoroutine { continuation ->
            recogniser.process(image)
                .addOnSuccessListener { result ->
                    if (continuation.isActive) continuation.resume(result.text.ifBlank { null })
                }
                .addOnFailureListener {
                    if (continuation.isActive) continuation.resume(null)
                }
        }
        return text
    }

    /**
     * Line text, boxes and confidence, from the same single inference.
     *
     * The boxes are normalised by the bitmap's own size, which is the image the recogniser was given, so a
     * box is a fraction of the page however large the page was. Confidence is ML Kit's; a line whose model
     * reports none keeps [OcrLine.UNMEASURED] rather than passing 0 off as a measurement.
     */
    override suspend fun recogniseLines(
        bitmap: Bitmap,
        language: OcrLanguage,
    ): List<OcrLine> {
        if (bitmap.width < 8 || bitmap.height < 8) return emptyList()
        val recogniser = recogniserFor(language) ?: return emptyList()
        val image = InputImage.fromBitmap(bitmap, 0)
        return suspendCancellableCoroutine { continuation ->
            recogniser.process(image)
                .addOnSuccessListener { result ->
                    if (!continuation.isActive) return@addOnSuccessListener
                    continuation.resume(linesOf(result, bitmap.width, bitmap.height))
                }
                .addOnFailureListener {
                    if (continuation.isActive) continuation.resume(emptyList())
                }
        }
    }

    private fun linesOf(result: Text, width: Int, height: Int): List<OcrLine> {
        val lines = ArrayList<OcrLine>()
        for (block in result.textBlocks) {
            for (line in block.lines) {
                val box = line.boundingBox ?: continue
                val text = line.text.trim()
                if (text.isEmpty()) continue
                val reported = line.confidence
                lines += OcrLine(
                    text = text,
                    left = box.left.toFloat() / width,
                    top = box.top.toFloat() / height,
                    right = box.right.toFloat() / width,
                    bottom = box.bottom.toFloat() / height,
                    confidence = if (reported <= 0f) OcrLine.UNMEASURED else reported,
                )
            }
        }
        return lines
    }

    override fun close() {
        recognisers.values.forEach { recogniser -> runCatching { recogniser.close() } }
        recognisers.clear()
    }

    private fun recogniserFor(language: OcrLanguage): TextRecognizer? {
        recognisers[language]?.let { return it }
        val created = when (language) {
            OcrLanguage.Latin ->
                TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            OcrLanguage.Devanagari ->
                TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
            OcrLanguage.Chinese ->
                TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
            OcrLanguage.Japanese ->
                TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
            OcrLanguage.Arabic, OcrLanguage.Urdu -> return null
        }
        recognisers[language] = created
        return created
    }
}
