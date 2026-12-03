package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentPosition
import com.tosin.docprocessor.domain.document.model.DocumentRange
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.StableNodeId

/**
 * P4-T12: bidirectional bridge between the rich [DocumentRange] stored by
 * [RichDocumentStore] and the flat [DocumentSelection] the Compose/native
 * surfaces still render.
 *
 * The flat projection only exposes top-level paragraph/heading blocks as
 * editable elements, so positions inside nested containers (table cells,
 * text boxes, stories) cannot be represented and resolve to null. Offsets
 * are clamped to each block's text length so stale positions degrade to the
 * nearest valid caret instead of dropping the whole selection.
 */
object RichSelectionProjection {

    /**
     * Projects a rich [DocumentRange] onto the flat selection model.
     * Returns null when neither endpoint resolves to an editable top-level
     * text block.
     */
    fun toFlatSelection(
        document: ParsedDocument,
        range: DocumentRange
    ): DocumentSelection? {
        val locations = RichDocumentTraversal.allBlocks(document, includeStories = false)
            .filter { location ->
                location.depth == 0 &&
                        (location.block is BlockNode.Paragraph || location.block is BlockNode.Heading)
            }
        if (locations.isEmpty()) return null
        val indexById = locations.mapIndexed { index, location -> location.id.value to index }.toMap()

        val anchorIndex = indexById[range.anchor.blockId.value] ?: return null
        val focusIndex = indexById[range.focus.blockId.value] ?: return null

        // Document order comes from traversal order, not block-id string order.
        val (start, end, startIndex, endIndex) = if (anchorIndex <= focusIndex) {
            Quad(range.anchor, range.focus, anchorIndex, focusIndex)
        } else {
            Quad(range.focus, range.anchor, focusIndex, anchorIndex)
        }

        val parts = (startIndex..endIndex).map { index ->
            val location = locations[index]
            val length = RichDocumentTraversal.textLength(location.block)
            val partStart = if (index == startIndex) {
                start.utf16Offset.coerceIn(0, length)
            } else 0
            val partEnd = if (index == endIndex) {
                end.utf16Offset.coerceIn(0, length)
            } else length
            DocumentSelection(
                elementId = location.id.value,
                start = partStart,
                end = partEnd,
                kind = if (location.block is BlockNode.Heading) {
                    DocumentSelection.Kind.HEADING_TEXT
                } else {
                    DocumentSelection.Kind.PARAGRAPH_TEXT
                }
            )
        }
        return when (parts.size) {
            0 -> null
            1 -> parts.single()
            else -> DocumentSelection.Parts(parts)
        }
    }

    /**
     * Converts the flat [DocumentSelection] back into a rich [DocumentRange].
     * For [DocumentSelection.Parts] the anchor is the first resolvable part's
     * start and the focus the last resolvable part's end. Returns null when no
     * part resolves to an editable top-level text block.
     */
    fun fromFlatSelection(
        document: ParsedDocument,
        selection: DocumentSelection?
    ): DocumentRange? {
        selection ?: return null
        val parts = when (selection) {
            is DocumentSelection.Range -> listOf(selection)
            is DocumentSelection.Parts -> selection.parts
        }
        val resolved = parts.mapNotNull { part ->
            val anchor = position(document, part.elementId, part.start) ?: return@mapNotNull null
            val focus = position(document, part.elementId, part.end) ?: return@mapNotNull null
            anchor to focus
        }
        val first = resolved.firstOrNull() ?: return null
        val last = resolved.last()
        return DocumentRange(first.first, last.second)
    }

    private fun position(
        document: ParsedDocument,
        elementId: String,
        offset: Int
    ): DocumentPosition? {
        val location = RichDocumentTraversal.find(
            document, StableNodeId(elementId), includeStories = false
        ) ?: return null
        if (location.depth != 0) return null
        if (location.block !is BlockNode.Paragraph && location.block !is BlockNode.Heading) {
            return null
        }
        return DocumentPosition(
            location.id,
            utf16Offset = offset.coerceIn(0, RichDocumentTraversal.textLength(location.block))
        )
    }

    private data class Quad(
        val start: DocumentPosition,
        val end: DocumentPosition,
        val startIndex: Int,
        val endIndex: Int
    )
}
