package com.tosin.docprocessor.domain.editor

/**
 * Pure selection math for the print preview's canvas-rendered text (WF-C32).
 *
 * The print pipeline retains an `android.text.StaticLayout` per positioned
 * element; the UI layer maps touch points to `(element, offset)` pairs and
 * asks this policy to order them into a document-order range and to clamp
 * offsets into each element's text. No Android types so it stays unit-testable.
 */
object PrintSelectionPolicy {

    /** One end of a selection: a positioned element plus a text offset. */
    data class Point(val elementKey: String, val offset: Int)

    /** Inclusive-start/exclusive-end range in document order. */
    data class Range(val start: Point, val end: Point)

    /**
     * Normalizes [anchor]/[focus] into document order. [order] maps each
     * element key to its reading-order index (lower = earlier). Points on the
     * same element order by offset; unknown elements sort last by key.
     */
    fun ordered(anchor: Point, focus: Point, order: Map<String, Int>): Range {
        fun rank(p: Point) = order[p.elementKey] ?: Int.MAX_VALUE
        val anchorFirst = when {
            rank(anchor) != rank(focus) -> rank(anchor) < rank(focus)
            anchor.elementKey != focus.elementKey -> anchor.elementKey < focus.elementKey
            else -> anchor.offset <= focus.offset
        }
        return if (anchorFirst) Range(anchor, focus) else Range(focus, anchor)
    }

    fun isCollapsed(range: Range): Boolean = range.start == range.end

    fun clampOffset(offset: Int, textLength: Int): Int =
        offset.coerceIn(0, textLength.coerceAtLeast(0))

    /**
     * Extracts the selected substring for one element. Returns null when the
     * element is outside [range]. Offsets are clamped to [text].
     */
    fun elementSlice(range: Range, elementKey: String, text: String): String? {
        val start = range.start
        val end = range.end
        val isFirst = start.elementKey == elementKey
        val isLast = end.elementKey == elementKey
        when {
            isFirst && isLast -> {
                val from = clampOffset(start.offset, text.length)
                val to = clampOffset(end.offset, text.length)
                return if (to <= from) "" else text.substring(from, to)
            }

            isFirst -> {
                val from = clampOffset(start.offset, text.length)
                return text.substring(from)
            }

            isLast -> {
                val to = clampOffset(end.offset, text.length)
                return text.substring(0, to)
            }

            else -> {
                // Middle element: fully selected. Callers must gate with
                // [intersects] so only elements inside the range reach here.
                return text
            }
        }
    }

    /**
     * Whether [elementKey] intersects [range] given [order]. Used to skip
     * elements that lie entirely before the start or after the end point.
     */
    fun intersects(range: Range, elementKey: String, order: Map<String, Int>): Boolean {
        val rank = order[elementKey] ?: return false
        val startRank = order[range.start.elementKey] ?: Int.MAX_VALUE
        val endRank = order[range.end.elementKey] ?: Int.MAX_VALUE
        if (rank < startRank || rank > endRank) return false
        if (elementKey == range.start.elementKey && elementKey == range.end.elementKey) {
            return clampOffset(range.end.offset, Int.MAX_VALUE) >
                    clampOffset(range.start.offset, Int.MAX_VALUE)
        }
        return true
    }

    /**
     * Joins per-element selected fragments into copyable plain text. Fragments
     * are joined with a newline (block boundary); trailing/leading soft breaks
     * inside a fragment are preserved.
     */
    fun joinText(parts: List<String>): String =
        parts.joinToString("\n") { it.trimEnd('\n') }
}
