package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentElement

/**
 * Deletes a [DocumentSelection] from the element list (WF-C15, shared by
 * WF-C13 multi-block selections).
 *
 * Semantics:
 *  - Single-block selections trim the range; the block always survives
 *    (deleting all of its text leaves an empty paragraph).
 *  - Multi-block selections trim partial edge blocks and remove fully-covered
 *    text blocks, plus covered non-text body elements (tables, images,
 *    drawings, embedded objects, page breaks).
 *  - Structural/metadata elements (`Section`, `HeaderFooter`, `Metadata`,
 *    `Field`, `Bookmark`, `Comment`, `Note`) are never removed.
 *  - The document always keeps at least one editable block: if deletion
 *    would remove every paragraph/heading, an empty paragraph is inserted.
 */
object SelectionDeletePolicy {

    sealed interface DeleteResult {
        data class Success(
            val elements: List<DocumentElement>,
            val caretElementId: String,
            val caretOffset: Int
        ) : DeleteResult

        data object EmptySelection : DeleteResult
        data object Blocked : DeleteResult
    }

    fun delete(elements: List<DocumentElement>, selection: DocumentSelection?): DeleteResult {
        val ranges = selection
            ?.let { CrossSelectionPolicy.slices(it.normalized()) }
            ?.values
            ?.filter { !it.collapsed }
            ?.sortedBy { range -> elements.indexOfFirst { it.id == range.elementId } }
            ?: return DeleteResult.EmptySelection
        if (ranges.isEmpty()) return DeleteResult.EmptySelection

        val firstIndex = elements.indexOfFirst { it.id == ranges.first().elementId }
        val lastIndex = elements.indexOfLast { it.id == ranges.last().elementId }
        if (firstIndex < 0 || lastIndex < 0 || firstIndex > lastIndex) {
            return DeleteResult.Blocked
        }

        val multiBlock = firstIndex != lastIndex
        val rangesByElement = ranges.groupBy { it.elementId }
        val result = mutableListOf<DocumentElement>()

        elements.forEachIndexed { index, element ->
            when {
                index < firstIndex || index > lastIndex -> result += element

                else -> {
                    val parts = rangesByElement[element.id].orEmpty()
                    when {
                        element is DocumentElement.Paragraph ||
                                element is DocumentElement.SectionHeader ->
                            handleTextBlock(element, parts, index, firstIndex, lastIndex, multiBlock, result)

                        isCoveredNonText(element) -> Unit // drop covered object
                        else -> result += element // structural/metadata: keep
                    }
                }
            }
        }

        // Multi-block deletions merge the surviving edge blocks when they end
        // up adjacent (WF-C15): the tail of the last block joins the head
        // block, which keeps its identity and style.
        var caret: Pair<String, Int>? = null
        if (multiBlock) {
            val fi = result.indexOfFirst { it.id == ranges.first().elementId }
            val li = result.indexOfFirst { it.id == ranges.last().elementId }
            if (fi >= 0 && li == fi + 1 && fi != li &&
                isMergeableText(result[fi]) && isMergeableText(result[li])
            ) {
                when (val merged = BlockMergePolicy.mergeForward(result, fi)) {
                    is BlockMergePolicy.MergeResult.Merged -> {
                        result.clear()
                        result.addAll(merged.elements)
                        caret = merged.caretElementId to merged.caretOffset
                    }

                    else -> Unit
                }
            }
        }

        // Last-block guard: never leave the document without an editable block.
        if (result.none { it is DocumentElement.Paragraph || it is DocumentElement.SectionHeader }) {
            result.add(
                firstIndex.coerceIn(0, result.size),
                DocumentElement.Paragraph(spans = listOf(TextSpan("")))
            )
        }

        // Caret: junction of the deletion — start of the first surviving
        // trimmed block, else the block that slid into the gap.
        val firstPart = ranges.first()
        val lastPart = ranges.last()
        val resolvedCaret = caret ?: when {
            result.any { it.id == firstPart.elementId } -> {
                val survivor = result.first { it.id == firstPart.elementId }
                survivor.id to firstPart.min.coerceIn(
                    0, SelectionGranularityPolicy.contentLength(survivor)
                )
            }

            result.any { it.id == lastPart.elementId } -> {
                val survivor = result.first { it.id == lastPart.elementId }
                survivor.id to lastPart.min.coerceIn(
                    0, SelectionGranularityPolicy.contentLength(survivor)
                )
            }

            else -> {
                val survivor = result.getOrNull(firstIndex.coerceIn(0, result.lastIndex))
                    ?: return DeleteResult.Blocked
                survivor.id to 0
            }
        }

        return DeleteResult.Success(
            elements = result,
            caretElementId = resolvedCaret.first,
            caretOffset = resolvedCaret.second
        )
    }

    private fun handleTextBlock(
        element: DocumentElement,
        parts: List<DocumentSelection.Range>,
        index: Int,
        firstIndex: Int,
        lastIndex: Int,
        multiBlock: Boolean,
        out: MutableList<DocumentElement>
    ) {
        val sorted = parts.map { it.normalized() }.sortedBy { it.min }
        val length = SelectionGranularityPolicy.contentLength(element)
        val fullyCovered = sorted.isNotEmpty() &&
                sorted.first().min <= 0 && sorted.last().max >= length

        if (sorted.isEmpty()) {
            // Inside the span but with no selected range: an empty text block
            // strictly between the edges is covered → drop; anything else is
            // preserved to avoid deleting unselected content.
            if (multiBlock && index > firstIndex && index < lastIndex && length == 0) return
            out += element
            return
        }

        if (fullyCovered && multiBlock) {
            // Whole block text selected inside a multi-block deletion: the
            // block itself is removed (paragraph mark included).
            return
        }

        when (element) {
            is DocumentElement.Paragraph -> {
                var spans = element.spans
                sorted.forEach { spans = TextSpanPolicy.removeRange(spans, it.min, it.max) }
                out += element.copy(spans = spans)
            }

            is DocumentElement.SectionHeader -> {
                var spans = element.contentSpans()
                sorted.forEach { range ->
                    spans = TextSpanPolicy.removeRange(spans, range.min, range.max)
                }
                out += element.copy(
                    text = TextSpanPolicy.text(spans),
                    spans = spans
                )
            }

            else -> out += element
        }
    }

    private fun isMergeableText(element: DocumentElement): Boolean =
        element is DocumentElement.Paragraph || element is DocumentElement.SectionHeader

    /** Non-text body elements removed when inside the selection span. */
    private fun isCoveredNonText(element: DocumentElement): Boolean = when (element) {
        is DocumentElement.Table,
        is DocumentElement.Image,
        is DocumentElement.Drawing,
        is DocumentElement.EmbeddedObject,
        is DocumentElement.PageBreak -> true

        else -> false
    }
}
