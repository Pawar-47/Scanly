package com.pawar47.scanly.core.imaging

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

/**
 * Bitmap decoding and encoding.
 *
 * Decoding always goes through [ImageDecoder] so EXIF orientation, wide-gamut colour and
 * HEIC input are handled by the platform, and always allocates software bitmaps because the
 * processing pipeline needs pixel access.
 */
object BitmapIo {

    const val DEFAULT_MAX_DIMENSION = 2200

    fun decodeFile(file: File, maxDimension: Int = DEFAULT_MAX_DIMENSION): Bitmap? {
        if (!file.exists() || file.length() == 0L) return null
        return runCatching {
            decode(ImageDecoder.createSource(file), maxDimension)
        }.getOrNull()
    }

    fun decodeUri(context: Context, uri: Uri, maxDimension: Int = DEFAULT_MAX_DIMENSION): Bitmap? {
        return runCatching {
            decode(ImageDecoder.createSource(context.contentResolver, uri), maxDimension)
        }.getOrNull()
    }

    private fun decode(source: ImageDecoder.Source, maxDimension: Int): Bitmap {
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val longest = maxOf(info.size.width, info.size.height)
            var sample = 1
            while (longest / (sample * 2) >= maxDimension) sample *= 2
            decoder.setTargetSampleSize(sample)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = true
        }
    }

    fun saveJpeg(bitmap: Bitmap, file: File, quality: Int = 88): Boolean {
        file.parentFile?.mkdirs()
        return runCatching {
            FileOutputStream(file).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(40, 100), stream)
            }
        }.isSuccess
    }

    fun savePng(bitmap: Bitmap, file: File): Boolean {
        file.parentFile?.mkdirs()
        return runCatching {
            FileOutputStream(file).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            }
        }.isSuccess
    }

    fun thumbnail(bitmap: Bitmap, maxDimension: Int = 512): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxDimension) return bitmap
        val ratio = maxDimension.toFloat() / longest.toFloat()
        val width = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val height = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, width, height, true)
    }

    fun rotate(bitmap: Bitmap, degrees: Int): Bitmap {
        val normalised = ((degrees % 360) + 360) % 360
        if (normalised == 0) return bitmap
        val matrix = Matrix().apply { postRotate(normalised.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    /** Reads image dimensions without allocating a full bitmap. */
    fun dimensions(file: File): Pair<Int, Int>? {
        if (!file.exists()) return null
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, options)
        if (options.outWidth <= 0 || options.outHeight <= 0) return null
        return options.outWidth to options.outHeight
    }
}
