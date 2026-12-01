package com.tosin.docprocessor.core.rendering

import android.graphics.Bitmap

/**
 * Byte-bounded LRU for decoded bitmaps.
 *
 * Implemented with `LinkedHashMap` instead of `android.util.LruCache` so the
 * loader (and the ViewModels that reference it) can be constructed in JVM unit
 * tests without Android framework stubs. Eviction is access-ordered and keeps
 * both the byte budget and the newest entries. All methods stay synchronized;
 * the loader may dispatch decodes concurrently.
 */
internal class ByteBoundedBitmapCache(private val maxBytes: Int) {
    private val entries = object : LinkedHashMap<CacheKey, Bitmap>(16, 0.75f, true) {}
    private var bytes = 0L

    @Synchronized
    fun get(key: CacheKey): Bitmap? = entries[key]

    @Synchronized
    fun put(key: CacheKey, value: Bitmap): Bitmap? {
        val previous = entries.put(key, value)
        if (previous != null) bytes -= sizeOf(previous)
        bytes += sizeOf(value)
        evictToBudget()
        return previous
    }

    @Synchronized
    fun remove(key: CacheKey): Bitmap? {
        val removed = entries.remove(key) ?: return null
        bytes -= sizeOf(removed)
        return removed
    }

    @Synchronized
    fun snapshot(): Map<CacheKey, Bitmap> = entries.toMap()

    @Synchronized
    fun evictAll() {
        entries.clear()
        bytes = 0L
    }

    @Synchronized
    fun bytes(): Int = bytes.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

    @Synchronized
    fun entryCount(): Int = entries.size

    private fun sizeOf(bitmap: Bitmap): Long = bitmap.allocationByteCount.coerceAtLeast(1).toLong()

    private fun evictToBudget() {
        while (bytes > maxBytes && entries.isNotEmpty()) {
            val eldest = entries.entries.first().key
            val removed = entries.remove(eldest) ?: break
            bytes -= sizeOf(removed)
        }
    }
}
