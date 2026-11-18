package com.pawar47.scanly.core.ui

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.pawar47.scanly.core.designsystem.ScanlyTheme
import com.pawar47.scanly.core.imaging.BitmapIo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Shared bitmap cache for thumbnails and page previews.
 *
 * A memory-bound LRU keyed by path plus the requested size: scrolling the library reuses
 * decoded bitmaps instead of re-reading JPEGs, and nothing is ever recycled while a screen
 * might still draw it.
 */
private val imageCache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
}

@Composable
fun rememberFileBitmap(path: String?, maxDimension: Int): Bitmap? {
    val state = produceState<Bitmap?>(initialValue = cacheLookup(path), path, maxDimension) {
        if (value == null) {
            value = withContext(Dispatchers.IO) { loadBitmap(path, maxDimension) }
        }
    }
    return state.value
}

private fun cacheKey(path: String, maxDimension: Int) = "$path@$maxDimension"

private fun cacheLookup(path: String?): Bitmap? {
    if (path.isNullOrBlank()) return null
    return imageCache.get(path)
}

private fun loadBitmap(path: String?, maxDimension: Int): Bitmap? {
    if (path.isNullOrBlank()) return null
    imageCache.get(cacheKey(path, maxDimension))?.let { return it }
    val file = File(path)
    if (!file.exists()) return null
    val bitmap = BitmapIo.decodeFile(file, maxDimension) ?: return null
    imageCache.put(cacheKey(path, maxDimension), bitmap)
    return bitmap
}

/** Draws a bitmap from disk, showing the sunken surface while it decodes. */
@Composable
fun FileImage(
    path: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    maxDimension: Int = 720,
    contentScale: ContentScale = ContentScale.Crop,
    shape: Shape = RectangleShape,
) {
    val bitmap = rememberFileBitmap(path, maxDimension)
    val described = contentDescription
    val semantics = if (described != null) {
        Modifier.semantics { this.contentDescription = described }
    } else {
        Modifier
    }

    Box(modifier = modifier.clip(shape).background(ScanlyTheme.colors.surfaceSunken).then(semantics)) {
        val image: ImageBitmap? = bitmap?.asImageBitmap()
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = described,
                contentScale = contentScale,
                modifier = Modifier.clip(shape),
            )
        }
    }
}
