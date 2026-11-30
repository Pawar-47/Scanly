package com.pawar47.scanly.core.common.di

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * Named dispatchers for every kind of work the scanner does.
 *
 * One `Dispatchers.Default` at every call site reads the same everywhere and hides the intent: a
 * capture decode, a Sobel pass and an OCR run are not the same load, and a test that wants to
 * serialise them cannot reach a private `Dispatchers` singleton. Naming them here makes the intent
 * explicit in a constructor and lets a test inject a single-threaded or unconfined one.
 *
 * `camera`, `inference`, `image` and `ocr` are CPU-bound, so they share the default pool by
 * default; `io` is for files and the export cache and may block on read or write. They are separate
 * names rather than separate pools: the point is that a caller says what it is doing, and that a
 * future device-tier profile can give inference its own pool without touching a call site.
 */
data class AppDispatchers(
    /** Camera analysis work, which must never delay a preview frame. */
    val camera: CoroutineDispatcher = Dispatchers.Default,
    /** Model inference, when a model is present. */
    val inference: CoroutineDispatcher = Dispatchers.Default,
    /** Pixel maths: geometry, warping and enhancement. */
    val image: CoroutineDispatcher = Dispatchers.Default,
    /** Text recognition. */
    val ocr: CoroutineDispatcher = Dispatchers.Default,
    /** Files, databases and the export cache. */
    val io: CoroutineDispatcher = Dispatchers.IO,
) {
    companion object {
        /** The production set. */
        val Default = AppDispatchers()
    }
}
