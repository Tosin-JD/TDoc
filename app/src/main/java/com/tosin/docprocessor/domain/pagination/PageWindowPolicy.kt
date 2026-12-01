package com.tosin.docprocessor.domain.pagination

/**
 * Pure window math for lazy page generation/retention.
 *
 * The policy never depends on Compose or Android types: the UI reports visible
 * page indices and the ViewModel asks the engine for exactly the range returned
 * here.
 */
object PageWindowPolicy {

    data class Window(val range: IntRange, val totalPages: Int) {
        val isEmpty: Boolean get() = range.first > range.last
        fun contains(index: Int): Boolean = index in range
    }

    /**
     * Builds a clamped, symmetric window around the visible pages.
     * `totalPages <= 0` means the true count is not known yet; the prefetch is
     * still applied so placeholders can be generated while pagination catches
     * up.
     */
    fun windowFor(
        visibleIndices: Collection<Int>,
        prefetch: Int,
        totalEstimatedPages: Int,
        maxRetainedPages: Int = DEFAULT_MAX_RETAINED_PAGES
    ): Window {
        val safePrefetch = prefetch.coerceAtLeast(0)
        val maxPages = maxRetainedPages.coerceAtLeast(1)
        val knownTotal = totalEstimatedPages.coerceAtLeast(0)

        val centre = visibleIndices.filter { it >= 0 }.minOrNull()
            ?: return Window(0..-1, knownTotal)

        val visibleMax = visibleIndices.filter { it >= 0 }.maxOrNull() ?: centre
        var start = (centre - safePrefetch).coerceAtLeast(0)
        var end = visibleMax + safePrefetch
        if (knownTotal > 0) end = end.coerceAtMost(knownTotal - 1)

        if (end - start + 1 > maxPages) {
            start = centre.coerceAtMost((knownTotal - maxPages).coerceAtLeast(0))
            end = start + maxPages - 1
            if (knownTotal > 0) end = end.coerceAtMost(knownTotal - 1)
        }

        return Window(start..end, knownTotal)
    }

    fun shouldGenerate(index: Int, window: Window): Boolean = index in window.range

    /** Retained pages outside the window (plus its prefetch) are evictable. */
    fun evictionCandidates(
        retained: Collection<Int>,
        window: Window
    ): List<Int> {
        // No visible pages yet (initial layout): retain everything rather than
        // evicting the whole cache before a window is known.
        if (window.isEmpty) return emptyList()
        return retained.filter { it !in window.range }.sorted()
    }

    const val DEFAULT_PREFETCH_PAGES = 2
    const val DEFAULT_MAX_RETAINED_PAGES = 12
}
