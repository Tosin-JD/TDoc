package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.model.DocumentElement
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure selection math for ranges spanning multiple [DocumentElement]s
 * (WF-C13). Works on a virtual "flat" offset space: the concatenation of all
 * selectable text blocks in document order. Non-text elements occupy no flat
 * space but are covered by [SelectionDeletePolicy] when they sit between the
 * first and last selected blocks.
 *
 * All offsets are content offsets (paragraph list labels excluded), matching
 * [DocumentSelection.Range].
 */
object CrossSelectionPolicy {

    /** One selectable text block in document order. */
    data class TextBlock(
        val elementId: String,
        val kind: DocumentSelection.Kind,
        val length: Int,
        val elementIndex: Int
    )

    /** An endpoint of a selection gesture: element + content offset. */
    data class Anchor(val elementId: String, val offset: Int)

    /** Selectable text blocks (paragraphs/headings) in document order. */
    fun textBlocks(elements: List<DocumentElement>): List<TextBlock> =
        elements.mapIndexedNotNull { index, element ->
            val length = SelectionGranularityPolicy.contentLength(element)
            if (length <= 0) return@mapIndexedNotNull null
            TextBlock(
                elementId = element.id,
                kind = SelectionGranularityPolicy.kindOf(element),
                length = length,
                elementIndex = index
            )
        }

    /** Cumulative flat offset at which each block starts. */
    fun flatStarts(blocks: List<TextBlock>): IntArray {
        val starts = IntArray(blocks.size)
        var acc = 0
        blocks.forEachIndexed { i, block ->
            starts[i] = acc
            acc += block.length
        }
        return starts
    }

    /** Flat offset of [offset] inside [elementId]; null when unknown/empty. */
    fun flatOffsetOf(blocks: List<TextBlock>, starts: IntArray, elementId: String, offset: Int): Int? {
        val index = blocks.indexOfFirst { it.elementId == elementId }
        if (index < 0) return null
        return starts[index] + offset.coerceIn(0, blocks[index].length)
    }

    /** Block + inner offset for a flat offset; clamps to the last block. */
    fun locate(blocks: List<TextBlock>, starts: IntArray, flat: Int): Pair<TextBlock, Int>? {
        if (blocks.isEmpty()) return null
        val clamped = flat.coerceIn(0, starts.last() + blocks.last().length)
        var index = -1
        for (i in blocks.indices) {
            if (starts[i] <= clamped) index = i else break
        }
        if (index < 0) index = 0
        return blocks[index] to (clamped - starts[index]).coerceIn(0, blocks[index].length)
    }

    /**
     * The selection between two anchors, normalized so the earlier document
     * position is the start. Returns a [DocumentSelection.Range] for
     * single-block results, [DocumentSelection.Parts] otherwise, or a
     * collapsed [DocumentSelection.Range] when both anchors coincide.
     */
    fun selectionBetween(
        elements: List<DocumentElement>,
        anchor: Anchor,
        focus: Anchor
    ): DocumentSelection? = selectionBetweenBlocks(textBlocks(elements), anchor, focus)

    /**
     * The selection between two anchors over an explicit block list, in
     * document order. [blocks] may come from any catalog (flat projection or
     * rich traversal) as long as ids match the surfaces being dragged across.
     */
    fun selectionBetweenBlocks(
        blocks: List<TextBlock>,
        anchor: Anchor,
        focus: Anchor
    ): DocumentSelection? {
        val starts = flatStarts(blocks)
        val flatAnchor = flatOffsetOf(blocks, starts, anchor.elementId, anchor.offset) ?: return null
        val flatFocus = flatOffsetOf(blocks, starts, focus.elementId, focus.offset) ?: return null
        val lo = minOf(flatAnchor, flatFocus)
        val hi = maxOf(flatAnchor, flatFocus)
        if (lo == hi) {
            val (block, inner) = locate(blocks, starts, lo) ?: return null
            return DocumentSelection.Range(block.elementId, inner, inner, block.kind)
        }

        val ranges = blocks.mapIndexedNotNull { index, block ->
            val blockStart = starts[index]
            val blockEnd = blockStart + block.length
            if (blockEnd <= lo || blockStart >= hi) return@mapIndexedNotNull null
            val from = maxOf(lo - blockStart, 0).coerceIn(0, block.length)
            val to = minOf(hi - blockStart, block.length).coerceIn(0, block.length)
            if (from >= to) return@mapIndexedNotNull null
            DocumentSelection.Range(block.elementId, from, to, block.kind)
        }
        return when {
            ranges.isEmpty() -> null
            ranges.size == 1 -> ranges.single()
            else -> DocumentSelection.Parts(ranges)
        }
    }

    /** Sorts parts into document order and merges overlapping ranges of one element. */
    fun normalize(selection: DocumentSelection, elements: List<DocumentElement>): DocumentSelection =
        normalize(
            selection,
            elements.withIndex().associate { it.value.id to it.index }
        )

    /**
     * [normalize] over an explicit elementId → document-order index map, so
     * callers that do not hold [DocumentElement]s (e.g. [SelectionCatalog])
     * can order parts identically.
     */
    fun normalize(selection: DocumentSelection, order: Map<String, Int>): DocumentSelection {
        val ranges = when (selection) {
            is DocumentSelection.Range -> listOf(selection)
            is DocumentSelection.Parts -> selection.parts
        }
        val sorted = ranges.sortedBy { order[it.elementId] ?: Int.MAX_VALUE }
        val merged = mutableListOf<DocumentSelection.Range>()
        sorted.forEach { range ->
            val normalized = range.normalized()
            val last = merged.lastOrNull()
            if (last != null && last.elementId == normalized.elementId &&
                normalized.min <= last.max
            ) {
                merged[merged.lastIndex] = last.copy(
                    start = minOf(last.start, normalized.start),
                    end = maxOf(last.end, normalized.end)
                )
            } else {
                merged += normalized
            }
        }
        return when {
            merged.isEmpty() -> DocumentSelection.Range("", 0, 0)
            merged.size == 1 -> merged.single()
            else -> DocumentSelection.Parts(merged)
        }
    }

    /** Per-element slices of [selection] keyed by element id (first wins). */
    fun slices(selection: DocumentSelection): Map<String, DocumentSelection.Range> =
        when (selection) {
            is DocumentSelection.Range -> mapOf(selection.elementId to selection.normalized())
            is DocumentSelection.Parts -> selection.parts
                .map { it.normalized() }
                .associateBy { it.elementId }
        }
}
