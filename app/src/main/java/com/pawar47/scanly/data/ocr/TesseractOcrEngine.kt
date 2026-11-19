package com.pawar47.scanly.data.ocr

import android.content.Context
import android.graphics.Bitmap
import com.googlecode.tesseract.android.TessBaseAPI
import com.pawar47.scanly.domain.ocr.OcrLanguage
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Tesseract OCR, adopted for the scripts ML Kit has no bundled model for.
 *
 * ML Kit covers Latin, Devanagari, Chinese and Japanese on device and does it well, but it ships
 * no Arabic or Urdu recogniser, and Urdu is the language this product is asked for. Rather than
 * hand-writing a recogniser or calling a cloud service, the app adopts Tesseract4Android
 * (Apache-2.0, Tesseract 5.5.1) for exactly those two scripts, behind the same [TextOcrEngine]
 * interface the rest of the app already talks to.
 *
 * The models are `ara.traineddata` and `urd.traineddata` from `tesseract-ocr/tessdata_fast`
 * (Apache-2.0), bundled as assets so recognition needs no network. Tesseract reads its data from
 * a real directory, so each model is copied into app-private storage on first use — the model
 * never leaves the device and nothing is downloaded at runtime.
 *
 * `TessBaseAPI` is not thread-safe and holds native memory, so one instance is kept and every
 * call is serialised through a [Mutex]; [close] releases it. Accuracy for Urdu and Arabic is
 * **not measured** — see `docs/TESTING.md`.
 */
class TesseractOcrEngine(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : TextOcrEngine {

    private val appContext = context.applicationContext
    private val mutex = Mutex()
    private var api: TessBaseAPI? = null
    private var loadedLanguage: String? = null

    /** True only when the bundled model for [language] is actually present in the APK. */
    override fun supports(language: OcrLanguage): Boolean {
        val code = tessLanguage(language) ?: return false
        return assetExists("$ASSET_ROOT/$code.traineddata")
    }

    override suspend fun recognise(bitmap: Bitmap, language: OcrLanguage): String? =
        withContext(ioDispatcher) {
            val code = tessLanguage(language) ?: return@withContext null
            mutex.withLock {
                val engine = prepare(code)
                if (engine == null) {
                    null
                } else {
                    // Called as a method, not as a property: this binding of TessBaseAPI exposes
                    // getUTF8Text() only as a function.
                    val text = runCatching {
                        engine.setImage(bitmap)
                        engine.getUTF8Text()
                    }.getOrNull()
                    engine.clear()
                    text?.takeIf { it.isNotBlank() }
                }
            }
        }

    override fun close() {
        val current = api
        api = null
        loadedLanguage = null
        if (current != null) runCatching { current.recycle() }
    }

    /** Returns an initialised engine for [code], reusing the instance when it already matches. */
    private fun prepare(code: String): TessBaseAPI? {
        if (!copyModel(code)) return null

        val existing = api
        if (existing != null && loadedLanguage == code) return existing
        if (existing != null) {
            runCatching { existing.recycle() }
            api = null
            loadedLanguage = null
        }

        val created = TessBaseAPI()
        val dataPath = File(appContext.filesDir, DATA_DIRECTORY).absolutePath
        val ready = runCatching { created.init(dataPath, code) }.getOrDefault(false)
        if (!ready) {
            runCatching { created.recycle() }
            return null
        }
        api = created
        loadedLanguage = code
        return created
    }

    /** Copies `tessdata/<code>.traineddata` out of the APK once; Tesseract needs a real file. */
    private fun copyModel(code: String): Boolean {
        val directory = File(appContext.filesDir, "$DATA_DIRECTORY/tessdata")
        val target = File(directory, "$code.traineddata")
        if (target.length() > 0L) return true
        if (!directory.exists() && !directory.mkdirs()) return false

        return runCatching {
            appContext.assets.open("$ASSET_ROOT/$code.traineddata").use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            true
        }.getOrElse {
            // A half-written model would fail every later call, so never leave one behind.
            target.delete()
            false
        }
    }

    private fun assetExists(path: String): Boolean =
        runCatching { appContext.assets.open(path).close() }.isSuccess

    private fun tessLanguage(language: OcrLanguage): String? = when (language) {
        OcrLanguage.Arabic -> "ara"
        OcrLanguage.Urdu -> "urd"
        else -> null
    }

    private companion object {
        const val DATA_DIRECTORY = "tesseract"
        const val ASSET_ROOT = "tessdata"
    }
}
