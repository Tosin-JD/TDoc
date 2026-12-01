package com.tosin.docprocessor.domain.editor

/**
 * Pure rules for grouping consecutive edits into a single undo step (WF-C21).
 * Typing bursts share a [coalesceKey] (e.g. `"text:$elementId"`); structural
 * edits pass a null key so they never merge with neighbors.
 */
object HistoryCoalescePolicy {

    const val DEFAULT_WINDOW_MS = 1_000L

    /**
     * True when [nextKey] continues the same burst as [previousKey] and the
     * elapsed time since [previousAt] is still inside [windowMs].
     */
    fun shouldCoalesce(
        previousKey: String?,
        nextKey: String?,
        previousAt: Long,
        now: Long,
        windowMs: Long = DEFAULT_WINDOW_MS
    ): Boolean {
        if (previousKey == null || nextKey == null) return false
        if (previousKey != nextKey) return false
        return now - previousAt < windowMs
    }
}
