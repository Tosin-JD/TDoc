package com.tosin.docprocessor.ui.home

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Decodes bundled template preview PNGs from `assets/` for the gallery grid.
 *
 * Decode happens on [Dispatchers.IO] with `inSampleSize` downscaling (capped
 * at [MAX_DECODE_PX] on the long edge) and results are memoized in an
 * [LruCache] so flinging the grid never re-decodes. Returns null for missing
 * or undecodable assets — callers fall back to a placeholder icon.
 */
@Singleton
class AssetThumbnailLoader @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val cache = object : LruCache<String, ImageBitmap>(MAX_CACHE_ENTRIES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            value.width * value.height * 4
    }

    suspend fun load(assetPath: String): ImageBitmap? {
        cache.get(assetPath)?.let { return it }
        val decoded = withContext(Dispatchers.IO) { decode(assetPath) } ?: return null
        cache.put(assetPath, decoded)
        return decoded
    }

    private fun decode(assetPath: String): ImageBitmap? {
        val bytes = runCatching {
            context.assets.open(assetPath).use { it.readBytes() }
        }.getOrNull() ?: return null

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight)
        }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            ?: return null
        return bitmap.asImageBitmap()
    }

    private fun sampleSizeFor(width: Int, height: Int): Int {
        val longEdge = maxOf(width, height)
        var sample = 1
        while (longEdge / (sample * 2) >= MAX_DECODE_PX) sample *= 2
        return sample
    }

    private companion object {
        const val MAX_DECODE_PX = 720
        const val MAX_CACHE_ENTRIES = 32
    }
}
