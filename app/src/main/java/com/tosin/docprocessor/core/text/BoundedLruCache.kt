package com.tosin.docprocessor.core.text

/**
 * Small thread-safe LRU cache used by the text measurement layer.
 *
 * Measurement is normally called from worker threads but the same measurer can
 * be shared across pages, so access is synchronized and bounded. The cache is
 * deliberately dependency-free so its eviction semantics can be tested on the
 * JVM.
 */
class BoundedLruCache<K, V>(private val maxEntries: Int) {

    init {
        require(maxEntries > 0) { "maxEntries must be positive" }
    }

    private val delegate = object : LinkedHashMap<K, V>(maxEntries, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean =
            size > maxEntries
    }

    @Synchronized
    fun get(key: K): V? = delegate[key]

    @Synchronized
    fun put(key: K, value: V): V? = delegate.put(key, value)

    @Synchronized
    fun getOrPut(key: K, create: () -> V): V =
        delegate[key] ?: create().also { delegate[key] = it }

    @Synchronized
    fun remove(key: K): V? = delegate.remove(key)

    @Synchronized
    fun clear() = delegate.clear()

    @Synchronized
    fun size(): Int = delegate.size

    @Synchronized
    fun entries(): List<Pair<K, V>> = delegate.entries.map { it.key to it.value }
}
