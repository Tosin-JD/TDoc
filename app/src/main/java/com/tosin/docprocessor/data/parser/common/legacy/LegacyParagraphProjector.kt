package com.tosin.docprocessor.data.parser.common.legacy

import com.tosin.docprocessor.data.parser.internal.models.ListInfo
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.BreakKind
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.model.DocumentBreakType
import com.tosin.docprocessor.domain.model.DocumentElement
import java.util.UUID

/** Paragraph projection: page/column-break splitting and flat paragraph construction. */
internal class LegacyParagraphProjector(
    private val spans: LegacySpanProjector,
    private val styles: LegacyStyleMapper
) {

    /**
     * Projects [node] into flat elements. [stableId] is the rich block's
     * [com.tosin.docprocessor.domain.document.model.DocumentIdentity] id and is
     * attached to the first emitted paragraph so flat surfaces stay addressable
     * by model position; continuation fragments keep generated ids.
     */
    fun paragraphElements(node: BlockNode.Paragraph, stableId: String? = null): List<DocumentElement> {
        val split = splitFlow(node.inlines)
        if (split.breaks.isEmpty()) {
            val spanResult = spans.spans(node.inlines)
            return interleaveDrawings(
                paragraph(node, spanResult, stableId),
                spanResult
            ) + spanResult.bookmarks + spanResult.fields
        }

        val result = mutableListOf<DocumentElement>()
        split.segments.forEachIndexed { index, segment ->
            val spanResult = spans.spans(segment)
            // Only the first fragment carries the stable block id; later
            // fragments are distinct flat surfaces and must not share it.
            // They still need unique ids: passing null let them fall back to
            // the shared anchor nativeId, producing duplicate element ids
            // that crash keyed lazy lists ("key already used").
            val fragmentId = when {
                index == 0 -> stableId
                stableId != null -> "$stableId::frag$index"
                else -> node.anchor?.nativeId?.let { "$it::frag$index" }
            }
            val para = paragraph(node, spanResult, fragmentId)
            // Keep listLabel only on first segment of the split paragraph.
            // interleaveDrawings re-emits the paragraph (split around placed
            // drawings), so the adjusted copy must be fed into it — adding
            // `para` separately would duplicate the text and its element id.
            val adjusted = if (index == 0 || para !is DocumentElement.Paragraph) {
                para
            } else {
                para.copy(listLabel = null)
            }
            result += interleaveDrawings(adjusted, spanResult)
            result += spanResult.bookmarks
            result += spanResult.fields
            split.breaks.getOrNull(index)?.let { kind ->
                result += DocumentElement.PageBreak(
                    kind = when (kind) {
                        BreakKind.COLUMN -> DocumentBreakType.COLUMN
                        else -> DocumentBreakType.PAGE
                    }
                )
            }
        }
        return result
    }

    /**
     * Result of splitting inline content at flow breaks (R-09): [segments] are
     * the inline runs between breaks and [breaks] holds the break kind that
     * follows each segment except the last.
     */
    private class FlowSplit {
        val segments = mutableListOf<MutableList<InlineNode>>()
        val breaks = mutableListOf<BreakKind>()

        init {
            segments.add(mutableListOf())
        }
    }

    private fun isFlowBreak(inline: InlineNode): Boolean =
        inline is InlineNode.Break &&
                (inline.kind == BreakKind.PAGE || inline.kind == BreakKind.COLUMN)

    /**
     * Splits [nodes] at page/column breaks, descending into transparent inline
     * containers (Span/Hyperlink/Revision/ContentControl) so a break nested in
     * a hyperlink or revision still splits the paragraph.
     */
    private fun splitFlow(nodes: List<InlineNode>): FlowSplit {
        val out = FlowSplit()
        nodes.forEach { inline ->
            when {
                isFlowBreak(inline) -> {
                    out.breaks += (inline as InlineNode.Break).kind
                    out.segments.add(mutableListOf())
                }

                inline is InlineNode.Span -> absorbContainer(
                    out, splitFlow(inline.children)
                ) { children -> inline.copy(children = children) }

                inline is InlineNode.Hyperlink -> absorbContainer(
                    out, splitFlow(inline.children)
                ) { children -> inline.copy(children = children) }

                inline is InlineNode.Revision -> absorbContainer(
                    out, splitFlow(inline.children)
                ) { children -> inline.copy(children = children) }

                inline is InlineNode.ContentControl -> absorbContainer(
                    out, splitFlow(inline.children)
                ) { children -> inline.copy(children = children) }

                else -> out.segments.last() += inline
            }
        }
        return out
    }

    /**
     * Splices a container's inner [FlowSplit] into [out]: the first inner
     * segment continues the current outer segment, each inner break becomes an
     * outer break, and later inner segments start new outer segments.
     */
    private fun absorbContainer(
        out: FlowSplit,
        inner: FlowSplit,
        wrap: (List<InlineNode>) -> InlineNode
    ) {
        if (inner.breaks.isEmpty()) {
            out.segments.last() += wrap(inner.segments.first().toList())
            return
        }
        inner.segments.forEachIndexed { index, segment ->
            if (index > 0) {
                out.breaks += inner.breaks[index - 1]
                out.segments.add(mutableListOf())
            }
            if (segment.isNotEmpty()) {
                out.segments.last() += wrap(segment.toList())
            }
        }
    }

    /**
     * D-01: emits drawings/objects at the position they occurred inside the
     * paragraph's inline stream instead of dumping them all after the
     * paragraph. The paragraph is split into span-range fragments around each
     * placed drawing; `wp:inline` drawings therefore stay in reading order.
     */
    private fun interleaveDrawings(
        para: DocumentElement,
        spanResult: LegacySpanResult
    ): List<DocumentElement> {
        val placed = spanResult.drawings
        if (placed.isEmpty() || para !is DocumentElement.Paragraph) {
            return listOf(para) + placed.map { it.element }
        }
        val result = mutableListOf<DocumentElement>()
        var cursor = 0
        var emittedAny = false
        placed.sortedBy { it.spanIndex }.forEach { drawing ->
            val index = drawing.spanIndex.coerceIn(cursor, para.spans.size)
            val chunk = para.spans.subList(cursor, index)
            if (chunk.isNotEmpty()) {
                result += para.copy(
                    id = if (!emittedAny) para.id else UUID.randomUUID().toString(),
                    spans = chunk,
                    listLabel = if (!emittedAny) para.listLabel else null
                )
                emittedAny = true
            }
            result += drawing.element
            cursor = index
        }
        val tail = para.spans.subList(cursor, para.spans.size)
        if (tail.isNotEmpty()) {
            result += para.copy(
                id = UUID.randomUUID().toString(),
                spans = tail,
                listLabel = null
            )
        }
        return result.ifEmpty { listOf(para.copy(spans = emptyList())) }
    }

    private fun paragraph(
        node: BlockNode.Paragraph,
        spanResult: LegacySpanResult,
        stableId: String? = null
    ): DocumentElement {
        val style = node.style
        val listInfo = node.listMarker?.let { marker ->
            ListInfo(
                level = marker.level,
                format = marker.format ?: if (marker.ordered) "decimal" else "bullet",
                levelText = marker.levelText,
                startOverride = marker.startOverride,
                bulletFont = marker.bulletFont,
                listId = marker.numId,
                templateId = marker.templateId,
                isLegal = marker.isLegal,
                isCheckbox = marker.isCheckbox,
                isChecked = marker.isChecked,
                restart = marker.restart,
                continueFromListId = marker.continueFromListId,
                suffix = marker.suffix,
                bulletSizePoints = marker.bulletSizePoints,
                indentPoints = marker.indentPoints,
                indentHangingPoints = marker.indentHangingPoints,
                markerColor = marker.markerColor,
                markerBold = marker.markerBold,
                markerItalic = marker.markerItalic
            )
        }
        val hyperlink = spanResult.hyperlink
        return DocumentElement.Paragraph(
            id = stableId ?: node.anchor?.nativeId ?: UUID.randomUUID().toString(),
            spans = spanResult.spans,
            // The authored/rendered label stays here; continuation fragments of
            // a split paragraph deliberately keep listInfo but clear this label.
            listLabel = node.listMarker?.text,
            style = styles.paragraphStyle(style),
            hyperlink = hyperlink,
            listInfo = listInfo
        )
    }
}
