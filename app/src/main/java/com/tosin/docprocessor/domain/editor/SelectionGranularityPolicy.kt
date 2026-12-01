package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PageModel

/**
 * Granular "Select …" commands (WF-C12): expands a caret/selection into a
 * word, sentence, paragraph, printed page, or the whole document body.
 *
 * All results are [DocumentSelection] values — [DocumentSelection.Range] for
 * single-block results, [DocumentSelection.Parts] for multi-block ones — so
 * copy/cut/delete consume them uniformly.
 *
 * Selection offsets are content offsets: paragraph text excludes the rendered
 * list label, matching [ParagraphSplitPolicy].
 */
object SelectionGranularityPolicy {

    enum class Granularity { WORD, SENTENCE, PARAGRAPH, PAGE, ALL }

    /** Content length of an editable element (list label excluded). */
    fun contentLength(element: DocumentElement): Int = when (element) {
        is DocumentElement.Paragraph -> TextSpanPolicy.length(element.spans)
        is DocumentElement.SectionHeader -> element.text.length
        else -> 0
    }

    /** Plain text of an editable element (list label excluded). */
    fun contentText(element: DocumentElement): String = when (element) {
        is DocumentElement.Paragraph -> TextSpanPolicy.text(element.spans)
        is DocumentElement.SectionHeader -> element.text
        else -> ""
    }

    fun kindOf(element: DocumentElement): DocumentSelection.Kind = when (element) {
        is DocumentElement.SectionHeader -> DocumentSelection.Kind.HEADING_TEXT
        else -> DocumentSelection.Kind.PARAGRAPH_TEXT
    }

    /** Word at [offset] inside [elementId], or null for non-text elements. */
    fun word(
        elements: List<DocumentElement>,
        elementId: String,
        offset: Int
    ): DocumentSelection.Range? {
        val element = elements.firstOrNull { it.id == elementId } ?: return null
        val text = contentText(element)
        if (text.isEmpty()) return null
        val range = WordBoundaryPolicy.wordRangeAt(text, offset) ?: return null
        return DocumentSelection.Range(elementId, range.first, range.last + 1, kindOf(element))
    }

    /** Sentence at [offset] inside [elementId]. */
    fun sentence(
        elements: List<DocumentElement>,
        elementId: String,
        offset: Int
    ): DocumentSelection.Range? {
        val element = elements.firstOrNull { it.id == elementId } ?: return null
        val text = contentText(element)
        if (text.isEmpty()) return null
        val range = WordBoundaryPolicy.sentenceRangeAt(text, offset) ?: return null
        return DocumentSelection.Range(elementId, range.first, range.last + 1, kindOf(element))
    }

    /** The whole block containing [elementId] (paragraph or heading). */
    fun paragraph(
        elements: List<DocumentElement>,
        elementId: String
    ): DocumentSelection.Range? {
        val element = elements.firstOrNull { it.id == elementId } ?: return null
        val length = contentLength(element)
        if (length <= 0) return null
        return DocumentSelection.Range(elementId, 0, length, kindOf(element))
    }

    /**
     * All body text on [page] (print view only). Fragments of one logical
     * element merge into a single range via their `charStart`/`charEnd`
     * coverage; parts are ordered by document order.
     */
    fun page(page: PageModel, elements: List<DocumentElement>): DocumentSelection? {
        val spansByElement = LinkedHashMap<String, MutableList<Pair<Int, Int>>>()
        page.elements.forEach { positioned ->
            val element = positioned.element
            if (element !is DocumentElement.Paragraph && element !is DocumentElement.SectionHeader) {
                return@forEach
            }
            spansByElement.getOrPut(positioned.logicalElementId) { mutableListOf() }
                .add(positioned.charStart to positioned.charEnd)
        }
        if (spansByElement.isEmpty()) return null
        val order = elements.withIndex().associate { it.value.id to it.index }
        val ranges = spansByElement.mapNotNull { (elementId, spans) ->
            val element = elements.firstOrNull { it.id == elementId } ?: return@mapNotNull null
            val start = spans.minOf { it.first }
            // Non-paragraph elements report charEnd == 0; fall back to the
            // element's content length so whole blocks are not dropped.
            val end = spans.maxOf { it.second }
                .let { if (it <= 0) contentLength(element) else it }
            if (end <= start) return@mapNotNull null
            DocumentSelection.Range(elementId, start, end, kindOf(element)) to (order[elementId] ?: Int.MAX_VALUE)
        }.sortedBy { it.second }.map { it.first }
        return singleOrParts(ranges)
    }

    /** Every text-bearing body element in document order. */
    fun all(elements: List<DocumentElement>): DocumentSelection? {
        val ranges = elements.mapNotNull { element ->
            val length = contentLength(element)
            if (length <= 0) return@mapNotNull null
            DocumentSelection.Range(element.id, 0, length, kindOf(element))
        }
        return singleOrParts(ranges)
    }

    /**
     * Expands the current caret/selection to [granularity].
     *
     * @param selection the current [EditorUiState.activeSelection] analogue;
     *   its anchor element + minimum offset seed word/sentence expansion.
     * @param fallbackElementId caret element when no selection is reported.
     * @param page required for [Granularity.PAGE]; ignored otherwise.
     */
    fun expand(
        elements: List<DocumentElement>,
        selection: DocumentSelection?,
        fallbackElementId: String?,
        granularity: Granularity,
        page: PageModel? = null
    ): DocumentSelection? = when (granularity) {
        Granularity.WORD -> {
            val (elementId, offset) = anchorOf(selection, fallbackElementId) ?: return null
            word(elements, elementId, offset)
        }

        Granularity.SENTENCE -> {
            val (elementId, offset) = anchorOf(selection, fallbackElementId) ?: return null
            sentence(elements, elementId, offset)
        }

        Granularity.PARAGRAPH -> {
            val elementId = anchorOf(selection, fallbackElementId)?.first ?: return null
            paragraph(elements, elementId)
        }

        Granularity.PAGE -> page?.let { page(it, elements) }
        Granularity.ALL -> all(elements)
    }

    /** Collapses multi-ranges to a [DocumentSelection.Range] when only one remains. */
    private fun singleOrParts(ranges: List<DocumentSelection.Range>): DocumentSelection? = when {
        ranges.isEmpty() -> null
        ranges.size == 1 -> ranges.single()
        else -> DocumentSelection.Parts(ranges)
    }

    private fun anchorOf(
        selection: DocumentSelection?,
        fallbackElementId: String?
    ): Pair<String, Int>? = when (selection) {
        is DocumentSelection.Range -> selection.elementId to selection.min
        is DocumentSelection.Parts -> selection.parts.first().let { it.elementId to it.min }
        null -> fallbackElementId?.let { it to 0 }
    }
}
