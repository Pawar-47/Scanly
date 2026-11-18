package com.pawar47.scanly.data.tools

import android.graphics.Bitmap
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Reads QR codes and other barcodes from a still image with ML Kit.
 *
 * Still images rather than a live camera feed: a scan already captured, a photo of a code and a
 * shared image all go through one path, and nothing needs the camera permission. A live camera
 * reader is a separate feature and is not claimed here.
 */
class BarcodeReader {

    data class Detected(
        val value: String,
        val format: String,
    )

    private val scanner: BarcodeScanner by lazy {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_QR_CODE,
                Barcode.FORMAT_DATA_MATRIX,
                Barcode.FORMAT_AZTEC,
                Barcode.FORMAT_PDF417,
                Barcode.FORMAT_EAN_13,
                Barcode.FORMAT_EAN_8,
                Barcode.FORMAT_CODE_128,
                Barcode.FORMAT_CODE_39,
            )
            .build()
        BarcodeScanning.getClient(options)
    }

    suspend fun read(bitmap: Bitmap): List<Detected> {
        val image = InputImage.fromBitmap(bitmap, 0)
        val codes: List<Barcode>? = suspendCancellableCoroutine { continuation ->
            scanner.process(image)
                .addOnSuccessListener { result ->
                    if (continuation.isActive) continuation.resume(result)
                }
                .addOnFailureListener {
                    if (continuation.isActive) continuation.resume(null)
                }
        }
        return codes
            ?.mapNotNull { code ->
                val value = code.rawValue?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                Detected(value = value, format = formatName(code.format))
            }
            ?.distinctBy { it.value }
            ?: emptyList()
    }

    fun close() {
        runCatching { scanner.close() }
    }

    private fun formatName(format: Int): String = when (format) {
        Barcode.FORMAT_QR_CODE -> "QR code"
        Barcode.FORMAT_DATA_MATRIX -> "Data Matrix"
        Barcode.FORMAT_AZTEC -> "Aztec"
        Barcode.FORMAT_PDF417 -> "PDF417"
        Barcode.FORMAT_EAN_13 -> "EAN-13"
        Barcode.FORMAT_EAN_8 -> "EAN-8"
        Barcode.FORMAT_CODE_128 -> "Code 128"
        Barcode.FORMAT_CODE_39 -> "Code 39"
        else -> "Barcode"
    }
}
