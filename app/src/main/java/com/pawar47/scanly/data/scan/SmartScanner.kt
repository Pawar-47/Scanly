package com.pawar47.scanly.data.scan

import android.app.Activity
import android.content.IntentSender
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning

/**
 * Google's on-device document scanner: the app's default capture path.
 *
 * This is the one place in the app where a *trained* page model does the work: ML Kit's scanner
 * finds the page, crops it, corrects rotation, cleans the paper and lets the user fix its own
 * suggestions before returning JPEG pages. It is the honest answer to "where is the machine
 * learning" for a project that cannot train and validate its own segmentation network.
 *
 * Two things keep it from being the whole story, and both are stated in the UI rather than hidden:
 *
 *  * its flow is a Google-owned activity, not this app's viewfinder, so none of the live overlay,
 *    coaching, auto-capture or frame-quality gating applies inside it — Scanly's own viewfinder is
 *    kept in Tools for exactly those;
 *  * the scanning logic and models are delivered by Google Play services, which means the first use
 *    on a device may download a small module, and a device without Play services cannot use it at
 *    all. That device falls back to the own viewfinder instead of a dead screen.
 *
 * The pages it returns are ordinary images, so they land in the library as a normal document and
 * every later feature — editor, OCR, PDF, redaction — works on them unchanged.
 */
object SmartScanner {

    /** Most pages one smart scan may return; the flow shows its own counter. */
    const val PAGE_LIMIT = 30

    /**
     * Asks for the scanner's launch intent.
     *
     * The caller launches it with `ActivityResultContracts.StartIntentSenderForResult`, then hands
     * the returned intent to [com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult].
     * The task fails when Play services cannot provide the scanner, which is the signal to tell the
     * user that this device cannot run it.
     */
    fun startIntent(activity: Activity): Task<IntentSender> {
        val options = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(PAGE_LIMIT)
            .setResultFormats(
                GmsDocumentScannerOptions.RESULT_FORMAT_JPEG,
                GmsDocumentScannerOptions.RESULT_FORMAT_PDF,
            )
            // FULL adds the image-cleaning stage (stains, fingers, shadows) on top of crop and
            // filters. It is the mode the brief's "professional result" asks for.
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
        return GmsDocumentScanning.getClient(options).getStartScanIntent(activity)
    }
}
