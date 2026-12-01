package com.tosin.docprocessor.data.parser.docx.mapper

import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.OpaqueFragmentCapture.capture
import com.tosin.docprocessor.data.parser.common.matchesNs
import com.tosin.docprocessor.data.parser.common.w
import com.tosin.docprocessor.data.parser.common.wAttr
import com.tosin.docprocessor.data.parser.common.wFirst
import com.tosin.docprocessor.data.parser.docx.resolve.DocxSectionProperties
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.RevisionDetails
import com.tosin.docprocessor.domain.document.model.RevisionKind
import com.tosin.docprocessor.domain.document.model.SourceAnchor
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import org.w3c.dom.Element

/**
 * Maps a block-level container (body, table cell, SDT content) into an ordered
 * list of [BlockNode]s. Owns paragraph/table/revision/SDT block dispatch.
 */
class DocxBlockMapper(private val context: DocxMapContext) {

    private val paragraphMapper = DocxParagraphMapper(context).also { it.attach(this) }
    lateinit var tableMapper: DocxTableMapper
        private set

    fun attach(tableMapper: DocxTableMapper) {
        this.tableMapper = tableMapper
    }

    /** Number of section breaks emitted so far (body paragraphs carrying `sectPr`). */
    var sectionBreakCount = 0
        private set

    fun parseBlocks(container: Element): List<BlockNode> {
        val blocks = mutableListOf<BlockNode>()
        val children = container.childNodes
        // Block-level comment-range markers attach to the neighbouring
        // paragraph's inline flow so spanning ranges are not lost (WF-M1).
        var pendingBoundaries = mutableListOf<InlineNode>()

        fun markerParagraph(boundaries: List<InlineNode>) = BlockNode.Paragraph(
            inlines = boundaries,
            style = ParagraphStyle(),
            anchor = SourceAnchor(context.part, "w:commentRange")
        )

        /** Emits pending start markers as a standalone paragraph. */
        fun flushBoundaries() {
            if (pendingBoundaries.isEmpty()) return
            blocks += markerParagraph(pendingBoundaries)
            pendingBoundaries = mutableListOf()
        }

        /** Prepends pending start markers to a text-bearing block. */
        fun prependBoundaries(block: BlockNode): BlockNode {
            if (pendingBoundaries.isEmpty()) return block
            val boundaries = pendingBoundaries
            pendingBoundaries = mutableListOf()
            return when (block) {
                is BlockNode.Paragraph -> block.copy(inlines = boundaries + block.inlines)
                is BlockNode.Heading -> block.copy(inlines = boundaries + block.inlines)
                else -> {
                    blocks += markerParagraph(boundaries)
                    block
                }
            }
        }

        /** Appends an end marker to the previous text-bearing block. */
        fun appendBoundary(node: InlineNode) {
            when (val last = blocks.lastOrNull()) {
                is BlockNode.Paragraph ->
                    blocks[blocks.lastIndex] = last.copy(inlines = last.inlines + node)

                is BlockNode.Heading ->
                    blocks[blocks.lastIndex] = last.copy(inlines = last.inlines + node)

                else -> pendingBoundaries += node
            }
        }

        for (i in 0 until children.length) {
            val child = children.item(i) as? Element ?: continue
            when {
                child.matchesNs(Ns.W, "p") -> {
                    blocks += prependBoundaries(paragraphMapper.parseParagraph(child))
                    // Paragraph-level section properties close the current section.
                    child.wFirst("pPr")?.wFirst("sectPr")?.let { sectPr ->
                        DocxChangeMarkers.warnUnhandled(sectPr, context.diagnostics, "w:sectPr")
                        blocks += BlockNode.SectionBreak(
                            style = DocxSectionProperties.parse(
                                sectPr, sectionBreakCount + 1, context.evenAndOddHeaders
                            ),
                            anchor = SourceAnchor(context.part, "w:sectPr")
                        )
                        sectionBreakCount++
                    }
                }

                child.matchesNs(Ns.W, "tbl") -> {
                    flushBoundaries()
                    blocks += tableMapper.parseTable(child)
                }

                child.matchesNs(Ns.W, "sdt") -> {
                    flushBoundaries()
                    val content = child.wFirst("sdtContent")
                    if (content != null) blocks += parseBlocks(content)
                    else context.diagnostics.preserve("w:sdt", "block")
                }

                child.matchesNs(Ns.W, "ins") -> {
                    flushBoundaries()
                    blocks += revisionBlock(RevisionKind.INSERTION, child, "w:ins")
                }

                child.matchesNs(Ns.W, "del") -> {
                    flushBoundaries()
                    blocks += revisionBlock(RevisionKind.DELETION, child, "w:del")
                }

                child.matchesNs(Ns.W, "moveFrom") -> {
                    flushBoundaries()
                    blocks += revisionBlock(RevisionKind.MOVE_FROM, child, "w:moveFrom")
                }

                child.matchesNs(Ns.W, "moveTo") -> {
                    flushBoundaries()
                    blocks += revisionBlock(RevisionKind.MOVE_TO, child, "w:moveTo")
                }

                child.matchesNs(Ns.W, "sectPr") -> Unit // handled by the document mapper
                child.matchesNs(Ns.W, "commentRangeStart") -> pendingBoundaries += InlineNode.CommentBoundary(
                    commentId = child.wAttr("id").orEmpty(),
                    isStart = true,
                    anchor = SourceAnchor(context.part, "w:commentRangeStart", nativeId = child.wAttr("id"))
                )

                child.matchesNs(Ns.W, "commentRangeEnd") -> {
                    // Keep marker order when a start has no intervening text.
                    flushBoundaries()
                    appendBoundary(
                        InlineNode.CommentBoundary(
                            commentId = child.wAttr("id").orEmpty(),
                            isStart = false,
                            anchor = SourceAnchor(context.part, "w:commentRangeEnd", nativeId = child.wAttr("id"))
                        )
                    )
                }

                child.matchesNs(Ns.W, "altChunk") -> {
                    flushBoundaries()
                    context.diagnostics.preserve("w:altChunk", "body")
                    blocks += BlockNode.Opaque(
                        capture(
                            child,
                            SourceAnchor(context.part, "w:altChunk"),
                            "altChunk merge not supported; content preserved"
                        )
                    )
                }

                child.matchesNs(Ns.W, "bookmarkStart") || child.matchesNs(Ns.W, "bookmarkEnd") ||
                        child.matchesNs(Ns.W, "proofErr") || child.matchesNs(Ns.W, "tcPr") ||
                        child.matchesNs(Ns.W, "tblPr") || child.matchesNs(Ns.W, "trPr") ||
                        child.matchesNs(Ns.W, "pPr") -> Unit

                else -> {
                    flushBoundaries()
                    context.diagnostics.preserve("w:${child.localName ?: child.nodeName}", "body")
                    blocks += BlockNode.Opaque(
                        capture(child, SourceAnchor(context.part, "w:${child.localName}"), "unknown block")
                    )
                }
            }
        }
        flushBoundaries()
        return blocks
    }

    /**
     * Wraps a block-level revision container (`w:ins`/`w:del`/`w:moveFrom`/`w:moveTo`)
     * into a [BlockNode.RevisionBlock], preserving author/date attribution (F11/F12).
     */
    private fun revisionBlock(kind: RevisionKind, element: Element, localName: String): BlockNode.RevisionBlock =
        BlockNode.RevisionBlock(
            kind = kind,
            author = element.wAttr("author")?.takeIf { it.isNotBlank() },
            date = element.wAttr("date")?.takeIf { it.isNotBlank() },
            blocks = parseBlocks(element),
            details = RevisionDetails(
                changeId = element.wAttr("id")?.takeIf { it.isNotBlank() },
                rsid = element.wAttr("rsid")?.takeIf { it.isNotBlank() },
                kind = kind,
                author = element.wAttr("author")?.takeIf { it.isNotBlank() },
                date = element.wAttr("date")?.takeIf { it.isNotBlank() }
            ),
            anchor = SourceAnchor(context.part, localName, nativeId = element.wAttr("id"))
        )
}
