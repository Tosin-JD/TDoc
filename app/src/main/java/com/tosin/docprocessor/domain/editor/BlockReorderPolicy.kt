package com.tosin.docprocessor.domain.editor

/**
 * Pure block-reorder helpers for drag-and-drop (WF-C33).
 *
 * Indices refer to positions in the full `documentElements` list (same as
 * [DocumentEditCommands.moveBlock]). Drop targets are derived from vertical
 * item bounds without Compose/Android types so JVM unit tests stay pure.
 */
object BlockReorderPolicy {

    /** Vertical extent of a list item in the same coordinate space as [dropIndexFor]'s dragY. */
    data class VerticalRange(val top: Float, val bottom: Float)

    /**
     * Clamps [toIndex] into `0 until size` and returns it when the move is
     * meaningful. Returns null for empty lists, out-of-range [fromIndex], or
     * when the clamped destination equals [fromIndex] (no-op).
     */
    fun normalizedTarget(fromIndex: Int, toIndex: Int, size: Int): Int? {
        if (size <= 0 || fromIndex !in 0 until size) return null
        val clampedTo = toIndex.coerceIn(0, size - 1)
        if (clampedTo == fromIndex) return null
        return clampedTo
    }

    /**
     * Maps [dragY] to a target element index using item midpoints.
     *
     * [itemBounds] entries are `(elementIndex, verticalRange)` — typically the
     * visible body rows with their true document indices. Empty bounds yield 0.
     * Y above an item's midpoint selects that item's index; past the last
     * midpoint selects the last item (end of list for [DocumentEditCommands.moveBlock]).
     */
    fun dropIndexFor(
        dragY: Float,
        itemBounds: List<Pair<Int, VerticalRange>>
    ): Int {
        if (itemBounds.isEmpty()) return 0
        val sorted = itemBounds.sortedBy { it.second.top }
        for ((elementIndex, range) in sorted) {
            val mid = (range.top + range.bottom) / 2f
            if (dragY < mid) return elementIndex
        }
        return sorted.last().first
    }

    /**
     * Returns the element index of the first visible item whose vertical
     * midpoint is below [dragY] — i.e. the item the dragged block should land
     * *before*. Returns null when the drag is past every midpoint (append at
     * the end of the list).
     */
    fun insertionBeforeIndex(
        dragY: Float,
        itemBounds: List<Pair<Int, VerticalRange>>
    ): Int? {
        if (itemBounds.isEmpty()) return null
        val sorted = itemBounds.sortedBy { it.second.top }
        for ((elementIndex, range) in sorted) {
            val mid = (range.top + range.bottom) / 2f
            if (dragY < mid) return elementIndex
        }
        return null
    }

    /**
     * Converts "insert before element [beforeElementIndex]" (null = end of
     * list) into the `toIndex` consumed by
     * [DocumentEditCommands.moveBlock]/`EditorViewModel.moveElementById`,
     * accounting for the index shift caused by removing [fromIndex] first.
     * Returns null for no-ops (same position, empty list, bad indices).
     */
    fun dropTargetIndex(
        fromIndex: Int,
        beforeElementIndex: Int?,
        size: Int
    ): Int? {
        if (size <= 0 || fromIndex !in 0 until size) return null
        val before = beforeElementIndex ?: size
        if (before !in 0..size) return null
        // before == fromIndex ("before itself") and before == fromIndex + 1
        // ("after itself") both collapse to `to == fromIndex` below and are
        // rejected as no-ops.
        val to = before - if (fromIndex < before) 1 else 0
        val clamped = to.coerceIn(0, size - 1)
        return clamped.takeIf { it != fromIndex }
    }
}
