package com.pawar47.scanly.core.imaging

import android.graphics.Bitmap

/** Minimal, allocation-aware bridge between Android bitmaps and the pure pixel pipeline. */
object Bitmaps {

    fun toArgb(source: Bitmap): IntArray {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)
        return pixels
    }

    fun fromArgb(pixels: IntArray, width: Int, height: Int): Bitmap =
        Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
}
