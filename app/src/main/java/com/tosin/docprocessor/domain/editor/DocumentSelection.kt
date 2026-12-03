package com.tosin.docprocessor.domain.editor

/**
 * Document-level text selection (WF-C4/C12/C13).
 *
 * [Range] is the classic single-block selection reported by each editable
 * field. [Parts] is an ordered set of per-element ranges produced by the
 * granularity commands (Select word/sentence/paragraph/page/all, WF-C12) and
 * by cross-element drag selection (WF-C13). All selection consumers
 * (copy/cut/delete/format) must handle both shapes.
 */
sealed interface DocumentSelection {
    enum class Kind { PARAGRAPH_TEXT, HEADING_TEXT, TABLE, OBJECT }

    /** First element of the selection; for [Range] the only element. */
    val elementId: String
    val start: Int
    val end: Int
    val kind: Kind

    val min: Int get() = minOf(start, end)
    val max: Int get() = maxOf(start, end)
    val collapsed: Boolean get() = start == end
    val range: IntRange get() = min..max

    fun contains(offset: Int): Boolean = offset in min..max

    fun normalized(): DocumentSelection

    /** Single-element selection. Offsets are content offsets (no list label). */
    data class Range(
        override val elementId: String,
        override val start: Int,
        override val end: Int,
        override val kind: Kind = Kind.PARAGRAPH_TEXT
    ) : DocumentSelection {
        override fun normalized(): Range = copy(start = min, end = max)
    }

    /**
     * Ordered, non-overlapping per-element ranges across multiple blocks.
     * [parts] must be in document order; producers should run the result
     * through [CrossSelectionPolicy.normalize] when order is not guaranteed.
     */
    data class Parts(val parts: List<Range>) : DocumentSelection {
        init {
            require(parts.isNotEmpty()) { "Parts requires at least one range" }
        }

        override val elementId: String get() = parts.first().elementId
        override val start: Int get() = parts.first().start
        override val end: Int get() = parts.first().end
        override val kind: Kind get() = parts.first().kind

        /** Collapsed only when every part is collapsed. */
        override val collapsed: Boolean get() = parts.all { it.collapsed }

        /** The slice covering [elementId], or null when the element is not selected. */
        fun sliceFor(elementId: String): Range? =
            parts.firstOrNull { it.elementId == elementId }

        /** True when the selection covers exactly one element. */
        fun isSingleElement(): Boolean = parts.size == 1

        /** All per-element ranges as a flat list (document order). */
        fun ranges(): List<Range> = parts

        override fun normalized(): Parts = copy(parts = parts.map { it.normalized() })
    }

    companion object {
        /**
         * Source-compatible factory so existing `DocumentSelection(id, s, e, kind)`
         * call sites keep working and produce a [Range].
         */
        operator fun invoke(
            elementId: String,
            start: Int,
            end: Int,
            kind: Kind = Kind.PARAGRAPH_TEXT
        ): Range = Range(elementId, start, end, kind)
    }
}
