package com.tosin.docprocessor.domain.pagination

import android.text.StaticLayout
import com.tosin.docprocessor.core.text.BoundedLruCache
import com.tosin.docprocessor.domain.model.layout.LayoutCacheKey

/**
 * Bounded cache of pre-measured `StaticLayout`s keyed by
 * `elementId + styleHash + viewportWidth` (TODO2 Phase 2 risk mitigation).
 *
 * Keys are produced by `RenderableElement.layoutCacheKey`; edits change the
 * element/style hash so stale layouts cannot be reused.
 */
class BlockLayoutCache(maxEntries: Int = DEFAULT_MAX_ENTRIES) {
    private val layouts = BoundedLruCache<LayoutCacheKey, StaticLayout>(maxEntries)

    fun get(key: LayoutCacheKey): StaticLayout? = layouts.get(key)

    fun put(key: LayoutCacheKey, layout: StaticLayout) {
        layouts.put(key, layout)
    }

    fun getOrPut(key: LayoutCacheKey, create: () -> StaticLayout): StaticLayout =
        layouts.getOrPut(key, create)

    fun invalidate(elementId: String) {
        layouts.entries()
            .filter { (key, _) -> key.elementId == elementId }
            .forEach { (key, _) -> layouts.remove(key) }
    }

    fun clear() = layouts.clear()

    fun size(): Int = layouts.size()

    companion object {
        const val DEFAULT_MAX_ENTRIES = 512
    }
}
