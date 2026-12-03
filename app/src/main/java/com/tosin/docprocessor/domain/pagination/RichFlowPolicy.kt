package com.tosin.docprocessor.domain.pagination

/**
 * P4-T05: deterministic rich-document flow pagination policy.
 *
 * Operates on measured flow [RichFlowUnit]s (line counts supplied by the
 * layout measurer) and assigns every unit to a page while honouring the
 * paragraph pagination rules that [com.tosin.docprocessor.domain.document.model.style.ParagraphStyle]
 * carries: `pageBreakBefore`, `keepNext`, `keepLines`, and `widowControl`
 * (widow/orphan control).
 *
 * The policy is pure Kotlin: no Android, Compose, or flat `DocumentElement`
 * types. Layout fragments produced here keep stable model identities
 * ([RichFlowUnit.blockId] plus line offsets), so caret/selection remap
 * survives repagination.
 */
object RichFlowPolicy {

    /** Minimum lines left at the bottom of a page (widow) / top of next (orphan). */
    data class KeepRules(
        val minLinesBefore: Int = 2,
        val minLinesAfter: Int = 2
    )

    /** A splittable paragraph/heading measured in lines. */
    data class Paragraph(
        override val blockId: String,
        /** Total laid-out line count. */
        override val height: Int,
        val keepNext: Boolean = false,
        val keepLines: Boolean = false,
        val pageBreakBefore: Boolean = false,
        val widowControl: Boolean = true
    ) : RichFlowUnit

    /** An unsplittable block (table fragment group, image, object, rule). */
    data class Atomic(
        override val blockId: String,
        override val height: Int
    ) : RichFlowUnit

    /** Explicit page/section break: forces the next unit onto a new page. */
    data class ForcedBreak(override val blockId: String) : RichFlowUnit {
        override val height: Int get() = 0
    }

    /** One laid-out piece of a unit on a page. [startLine]/[endLine] are
     * 0-based line offsets inside the unit ([endLine] exclusive); atomic
     * units always span their full height. */
    data class RichFlowFragment(
        val blockId: String,
        val startLine: Int,
        val endLine: Int,
        val isAtomic: Boolean = false
    ) {
        val lineCount: Int get() = endLine - startLine
    }

    data class RichFlowPage(
        val pageIndex: Int,
        val fragments: List<RichFlowFragment>
    ) {
        val lineCount: Int get() = fragments.sumOf { it.lineCount }
    }

    /**
     * Legal internal line breakpoints of one [unit] measured in lines.
     *
     * These are the 0-based *take* counts at which a page may end inside the
     * unit: taking `take` lines leaves `height - take` for the next page.
     * Honours `keepLines` and widow/orphan minimums. A paragraph that cannot
     * satisfy the rules but is taller than one page exposes every break so the
     * caller can always make progress.
     *
     * Shared by [paginate] and the live paginator bridge so both use exactly
     * the same breakpoint algebra.
     */
    fun legalInternalBreaks(
        unit: RichFlowUnit,
        linesPerPage: Int,
        keepRules: KeepRules = KeepRules()
    ): Set<Int> {
        if (unit !is Paragraph || unit.height <= 1) return emptySet()
        val oversized = unit.height > linesPerPage
        if (unit.keepLines && !oversized) return emptySet()
        val breaks = mutableSetOf<Int>()
        for (take in 1 until unit.height) {
            if (!unit.widowControl) {
                breaks += take
                continue
            }
            val left = take
            val right = unit.height - take
            if (left >= keepRules.minLinesBefore && right >= keepRules.minLinesAfter) {
                breaks += take
            }
        }
        if (breaks.isEmpty() && oversized) {
            for (take in 1 until unit.height) breaks += take
        }
        return breaks
    }

    /**
     * Paginates [units] into pages of at most [linesPerPage] lines.
     *
     * Breakpoint legality:
     * - Paragraphs may break between lines only when widow/orphan control
     *   permits (unless the paragraph is taller than a whole page, in which
     *   case it must split and the largest legal break is used).
     * - `keepLines` paragraphs never split unless taller than a page.
     * - A page may not end immediately after a `keepNext` paragraph: the
     *   paragraph must share its final page with the start of the next unit.
     *   When the pair cannot share a page (e.g. the paragraph alone fills a
     *   page) the rule is relaxed so pagination always terminates.
     * - `pageBreakBefore` and [ForcedBreak] force page boundaries.
     */
    fun paginate(
        units: List<RichFlowUnit>,
        linesPerPage: Int,
        keepRules: KeepRules = KeepRules()
    ): List<RichFlowPage> {
        if (linesPerPage <= 0) return emptyList()
        // Forced breaks partition the flow; each partition starts a new page.
        val partitions = mutableListOf<MutableList<RichFlowUnit>>()
        var current = mutableListOf<RichFlowUnit>()
        units.forEach { unit ->
            val forcesBreak = unit is ForcedBreak ||
                    (unit is Paragraph && unit.pageBreakBefore && current.isNotEmpty())
            if (forcesBreak) {
                partitions += current
                current = mutableListOf()
                if (unit is ForcedBreak) return@forEach
            }
            current += unit
        }
        partitions += current

        val pages = mutableListOf<RichFlowPage>()
        var pageIndex = 0
        partitions.forEach { partition ->
            paginatePartition(partition, linesPerPage, keepRules).forEach { spans ->
                pages += RichFlowPage(
                    pageIndex = pageIndex++,
                    fragments = spans.map { (unit, start, end) ->
                        RichFlowFragment(
                            blockId = unit.blockId,
                            startLine = start,
                            endLine = end,
                            isAtomic = unit is Atomic
                        )
                    }
                )
            }
        }
        return pages
    }

    /** Returns per-page lists of (unit, startLine, endLine) spans. */
    private fun paginatePartition(
        units: List<RichFlowUnit>,
        linesPerPage: Int,
        keepRules: KeepRules
    ): List<List<Triple<RichFlowUnit, Int, Int>>> {
        if (units.isEmpty()) return emptyList()

        // Cumulative line offsets; breakpoints are expressed in this space.
        val starts = IntArray(units.size)
        val ends = IntArray(units.size)
        var cursor = 0
        units.forEachIndexed { index, unit ->
            starts[index] = cursor
            cursor += unit.height
            ends[index] = cursor
        }
        val total = cursor

        // Legal internal breakpoints per unit: line offsets (relative) where
        // a page may end inside the unit.
        fun legalInternalBreaks(unit: RichFlowUnit, index: Int): Set<Int> =
            this@RichFlowPolicy.legalInternalBreaks(unit, linesPerPage, keepRules)

        val internalBreaks = units.mapIndexed { index, unit ->
            legalInternalBreaks(unit, index).map { starts[index] + it }.toSet()
        }

        // Unit-end breakpoints: offset just after each unit.
        // A breakpoint directly after a keepNext paragraph is illegal: the
        // paragraph must share its final page with the start of the next
        // unit. The rule is relaxed only when the next unit is an oversized
        // atomic block that can never share a page, which would otherwise
        // make every break illegal and stall pagination.
        fun isLegalUnitEnd(index: Int): Boolean {
            val unit = units[index]
            if (unit is Paragraph && unit.keepNext && index + 1 < units.size) {
                val next = units[index + 1]
                if (next is Atomic && next.height > linesPerPage) return true
                return false
            }
            return true
        }

        val pages = mutableListOf<List<Triple<RichFlowUnit, Int, Int>>>()
        var pos = 0
        var unitIndex = 0

        fun advanceUnitIndex(offset: Int) {
            while (unitIndex < units.size && ends[unitIndex] <= offset) unitIndex++
        }

        while (pos < total) {
            advanceUnitIndex(pos)
            val limit = pos + linesPerPage
            // Largest legal breakpoint in (pos, limit]. Internal line breaks
            // of every unit overlapping the window are candidates, as are
            // unit-end breakpoints (except keepNext-violating ones).
            var best = -1
            var i = unitIndex
            while (i < units.size && starts[i] < limit) {
                val unit = units[i]
                val windowStart = maxOf(pos, starts[i])
                val windowEnd = minOf(limit, ends[i])
                if (windowEnd > windowStart) {
                    internalBreaks[i]
                        .filter { it > windowStart && it <= windowEnd }
                        .maxOrNull()
                        ?.let { best = maxOf(best, it) }
                }
                val end = ends[i]
                if (end > pos && end <= limit && isLegalUnitEnd(i)) {
                    best = maxOf(best, end)
                }
                i++
            }
            if (best <= pos) {
                // No legal break fits: overflow — take the first legal
                // breakpoint after pos (guaranteed to exist for oversized
                // paragraphs; otherwise take the next unit end).
                best = units.indices
                    .map { index ->
                        val unit = units[index]
                        if (unit is Paragraph) {
                            internalBreaks[index].filter { it > pos }.minOrNull()
                                ?: ends[index].takeIf { it > pos }
                        } else {
                            ends[index].takeIf { it > pos }
                        }
                    }
                    .filterNotNull()
                    .minOrNull()
                    ?: total
            }

            // Emit fragments for (pos, best].
            val fragments = mutableListOf<Triple<RichFlowUnit, Int, Int>>()
            var cursorPos = pos
            var j = unitIndex
            while (cursorPos < best && j < units.size) {
                val unit = units[j]
                val overlapStart = maxOf(cursorPos, starts[j])
                val overlapEnd = minOf(best, ends[j])
                if (overlapEnd > overlapStart) {
                    fragments += Triple(
                        unit,
                        overlapStart - starts[j],
                        overlapEnd - starts[j]
                    )
                }
                if (ends[j] <= best) j++ else break
            }
            pages += fragments
            pos = best
        }
        return pages
    }
}

/** A unit of rich flow content for [RichFlowPolicy]. */
sealed interface RichFlowUnit {
    val blockId: String
    val height: Int
}
