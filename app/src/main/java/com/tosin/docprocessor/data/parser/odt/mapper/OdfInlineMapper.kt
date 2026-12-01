package com.tosin.docprocessor.data.parser.odt.mapper

import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.attrNs
import com.tosin.docprocessor.data.parser.common.firstNs
import com.tosin.docprocessor.data.parser.common.matchesNs
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.CommentDefinition
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.SourceAnchor
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import org.w3c.dom.Element
import java.util.UUID

/**
 * Recursive ODF inline mapper: preserves child order across text nodes, spans,
 * links, spaces, tabs, breaks, notes, annotations and frames.
 *
 * Change tracking, fields and note/annotation bodies live in dedicated mappers;
 * this class owns dispatch and the collected note/comment maps.
 */
class OdfInlineMapper(
    private val context: OdfMapContext,
    private val frameMapper: OdfFrameMapper
) {

    lateinit var blockMapper: OdfBlockMapper
        private set

    private val notes = linkedMapOf<String, BlockNode>()
    private val comments = linkedMapOf<String, CommentDefinition>()
    private val changeTracker = OdfChangeTracker(context)
    private val fieldMapper = OdfFieldMapper()
    private val noteMapper = OdfNoteMapper(context, ::attachedBlockMapper, notes, comments)

    /** Links the block mapper needed to parse note and annotation bodies. */
    fun attach(blockMapper: OdfBlockMapper) {
        this.blockMapper = blockMapper
    }

    /** Notes gathered while mapping inline content, keyed by native id. */
    fun collectedNotes(): Map<String, BlockNode> = notes.toMap()

    /** Comments gathered while mapping inline content, keyed by native id. */
    fun collectedComments(): Map<String, CommentDefinition> = comments.toMap()

    private fun attachedBlockMapper(): OdfBlockMapper? =
        if (::blockMapper.isInitialized) blockMapper else null

    /** Maps the inline children of [container] using [style] as the base run style. */
    fun parse(container: Element, style: TextStyle): List<InlineNode> =
        changeTracker.parse(container, style, ::parseElement)

    private fun parseElement(element: Element, style: TextStyle): List<InlineNode> {
        val anchor = SourceAnchor(context.part, element.nodeName)
        return when {
            element.matchesNs(Ns.TEXT, "span") -> {
                val childStyle = style.mergedWith(context.styles.textStyle(element.attrNs(Ns.TEXT, "style-name")))
                listOf(InlineNode.Span(parse(element, childStyle), childStyle, anchor))
            }

            element.matchesNs(Ns.TEXT, "a") -> listOf(
                InlineNode.Hyperlink(
                    children = parse(element, style),
                    target = element.attrNs(Ns.XLINK, "href"),
                    tooltip = element.attrNs(Ns.OFFICE, "name") ?: element.attrNs(Ns.OFFICE, "title"),
                    anchor = anchor
                )
            )

            element.matchesNs(Ns.TEXT, "s") -> {
                val count = element.attrNs(Ns.TEXT, "c")?.toIntOrNull() ?: 1
                listOf(InlineNode.Text(" ".repeat(count.coerceIn(1, 64)), style, anchor))
            }

            element.matchesNs(Ns.TEXT, "tab") -> listOf(InlineNode.Tab(anchor))
            element.matchesNs(Ns.TEXT, "line-break") -> listOf(
                InlineNode.Break(
                    com.tosin.docprocessor.domain.document.model.BreakKind.LINE, anchor
                )
            )

            element.matchesNs(Ns.TEXT, "soft-page-break") -> listOf(
                InlineNode.Break(
                    com.tosin.docprocessor.domain.document.model.BreakKind.SOFT_PAGE, anchor
                )
            )

            element.matchesNs(Ns.TEXT, "bookmark") -> listOf(
                InlineNode.BookmarkBoundary(
                    bookmarkId = element.attrNs(Ns.TEXT, "id") ?: UUID.randomUUID().toString(),
                    name = element.attrNs(Ns.TEXT, "name"),
                    isStart = true,
                    anchor = SourceAnchor(
                        context.part, "text:bookmark",
                        nativeId = element.attrNs(Ns.TEXT, "id") ?: element.attrNs(Ns.TEXT, "name")
                    )
                )
            )

            element.matchesNs(Ns.TEXT, "bookmark-start") -> listOf(
                InlineNode.BookmarkBoundary(
                    bookmarkId = element.attrNs(Ns.TEXT, "id") ?: UUID.randomUUID().toString(),
                    name = element.attrNs(Ns.TEXT, "name"),
                    isStart = true,
                    anchor = SourceAnchor(
                        context.part, "text:bookmark-start",
                        nativeId = element.attrNs(Ns.TEXT, "id") ?: element.attrNs(Ns.TEXT, "name")
                    )
                )
            )

            element.matchesNs(Ns.TEXT, "bookmark-end") -> listOf(
                InlineNode.BookmarkBoundary(
                    bookmarkId = element.attrNs(Ns.TEXT, "id") ?: UUID.randomUUID().toString(),
                    isStart = false,
                    anchor = SourceAnchor(
                        context.part, "text:bookmark-end",
                        nativeId = element.attrNs(Ns.TEXT, "id") ?: element.attrNs(Ns.TEXT, "name")
                    )
                )
            )

            element.matchesNs(Ns.TEXT, "note") -> listOf(noteMapper.parseNote(element, style))
            element.matchesNs(Ns.OFFICE, "annotation") -> listOf(noteMapper.parseAnnotation(element))
            element.matchesNs(Ns.OFFICE, "annotation-end") -> listOf(
                InlineNode.CommentBoundary(
                    commentId = element.attrNs(Ns.OFFICE, "name") ?: UUID.randomUUID().toString(),
                    isStart = false,
                    anchor = anchor
                )
            )

            element.matchesNs(Ns.DRAW, "frame") -> listOf(frameMapper.parseInlineFrame(element))
            element.matchesNs(Ns.DRAW, "rect") || element.matchesNs(Ns.DRAW, "ellipse") ||
                    element.matchesNs(Ns.DRAW, "line") || element.matchesNs(Ns.DRAW, "custom-shape") ->
                listOf(frameMapper.parseInlineShape(element))

            element.matchesNs(Ns.TEXT, "change") -> {
                // Standalone marker; kind/author/date resolve via change-id (WF-M2).
                val cached = element.textContent?.trim().orEmpty()
                val definition = changeTracker.resolveChange(element)
                val id = changeTracker.changeId(element)
                listOf(
                    changeTracker.revisionNode(
                        id = id,
                        children = listOfNotNull(
                            cached.takeIf { it.isNotEmpty() }?.let { InlineNode.Text(it, style, anchor) }
                        ),
                        definition = definition,
                        anchorPath = "text:change"
                    )
                )
            }

            element.matchesNs(Ns.TEXT, "ruby") -> listOf(
                InlineNode.Ruby(
                    base = element.firstNs(Ns.TEXT, "ruby-base")?.let { parse(it, style) }.orEmpty(),
                    rubyText = element.firstNs(Ns.TEXT, "ruby-text")?.let { parse(it, style) }.orEmpty(),
                    anchor = anchor
                )
            )

            element.matchesNs(Ns.TEXT, "number") ->
                listOf(InlineNode.Text(element.textContent.orEmpty(), style, anchor))

            element.matchesNs(Ns.TEXT, "note-citation") -> emptyList()
            fieldMapper.isTextField(element) -> listOf(fieldMapper.map(element, style, anchor))

            else -> parse(element, style)
        }
    }
}
