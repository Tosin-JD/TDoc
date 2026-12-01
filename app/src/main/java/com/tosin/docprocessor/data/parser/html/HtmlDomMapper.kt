package com.tosin.docprocessor.data.parser.html

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

/**
 * Maps HTML block-level content to [BlockNode]s.
 *
 * Mapping summary: `h1`–`h6` → [BlockNode.Heading]; `p` → [BlockNode.Paragraph];
 * `pre` → monospace paragraph with line breaks; `blockquote` → indented
 * paragraphs; `ul`/`ol`/`li` → [BlockNode.ListBlock]/[BlockNode.ListItem] with
 * nesting preserved; `table` → [BlockNode.Table] (`thead` → header rows, `th`
 * → bold runs, `colspan` → `gridSpan`, `rowspan` → flattened + warning);
 * `hr` → an empty paragraph carrying a bottom border; `img` → [BlockNode.Figure]
 * for `data:` URIs, placeholder text otherwise; `script`/`style`/`noscript`/
 * `template` and embedded objects are skipped (counted once as INFO);
 * transparent containers (`div`, `section`, …) are unwrapped; anything
 * unrecognized is unwrapped so text is never dropped.
 */
internal class HtmlDomMapper(private val ctx: HtmlParseContext) {

    private val inline = HtmlInlineMapper(ctx)
    private val styleParser = HtmlParagraphStyleParser()
    private val listMapper = HtmlListMapper(::mapBlocks, inline)
    private val tableMapper = HtmlTableMapper(ctx, inline, ::mapBlocks)
    private val special = HtmlSpecialBlockMapper(ctx, ::mapBlocks)

    /** Maps the children of [parent] (typically `body`) to ordered blocks. */
    fun mapBlocks(parent: Element): List<BlockNode> {
        val out = mutableListOf<BlockNode>()
        val pending = mutableListOf<Node>()

        fun flush() {
            if (pending.isEmpty()) return
            val nodes = pending.toList()
            pending.clear()
            val inlines = inline.mapNodes(nodes)
            if (inlines.isNotEmpty()) {
                out += BlockNode.Paragraph(inlines)
            }
        }

        for (node in parent.childNodes()) {
            when (node) {
                is TextNode -> pending.add(node)
                is Element -> {
                    val tag = node.tagName()
                    when {
                        tag in SKIPPED_HEAD_TAGS -> Unit
                        tag in IGNORED_CONTENT_TAGS -> {
                            flush()
                            ctx.noteIgnoredElement()
                        }
                        tag == "img" -> {
                            flush()
                            out += special.mapImageBlock(node)
                        }
                        tag in BLOCK_TAGS -> {
                            flush()
                            out += mapBlockElement(node)
                        }
                        else -> pending.add(node)
                    }
                }
                // Comments, doctype, PIs: not document content.
                else -> Unit
            }
        }
        flush()
        return out
    }

    // -----------------------------------------------------------------------------------------
    // Block element dispatch
    // -----------------------------------------------------------------------------------------

    private fun mapBlockElement(element: Element): List<BlockNode> {
        val tag = element.tagName()
        return when (tag) {
            "h1", "h2", "h3", "h4", "h5", "h6" ->
                listOf(BlockNode.Heading(inline.mapElement(element), level = tag[1] - '0'))
            "p" -> listOf(
                BlockNode.Paragraph(inline.mapElement(element), style = styleParser.parse(element))
            )
            "pre" -> special.preBlocks(element)
            "blockquote" -> special.quoteBlocks(element)
            "ul" -> listOf(listMapper.mapList(element, ordered = false))
            "ol" -> listOf(listMapper.mapList(element, ordered = true))
            "li" -> listOf(listMapper.strayListItem(element))
            "table" -> tableMapper.mapTable(element)
            "hr" -> listOf(special.horizontalRule())
            "dl" -> mapBlocks(element)
            "dt" -> listOf(
                BlockNode.Paragraph(
                    inline.mapElement(element),
                    style = ParagraphStyle(defaultRunStyle = TextStyle(bold = true))
                )
            )
            "dd" -> mapBlocks(element).map { block ->
                if (block is BlockNode.Paragraph) {
                    block.copy(style = block.style.mergedWith(QUOTE_INDENT))
                } else block
            }
            "figcaption" -> listOf(
                BlockNode.Paragraph(
                    inline.mapElement(element),
                    style = ParagraphStyle(defaultRunStyle = TextStyle(italic = true))
                )
            )
            "br" -> listOf(BlockNode.Paragraph(emptyList()))
            // Transparent containers and anything else: unwrap, never drop.
            else -> mapBlocks(element)
        }
    }

    companion object {
        internal const val MONOSPACE_FONT = "monospace"
        internal const val MAX_SRC_LOG = 80
        internal const val MAX_GRID_SPAN = 64

        internal val QUOTE_INDENT = ParagraphStyle(indentationStartPoints = 24.0)

        /** Elements whose children are block-level or should end a paragraph. */
        internal val BLOCK_TAGS = setOf(
            "p", "div", "section", "article", "header", "footer", "main", "aside",
            "nav", "h1", "h2", "h3", "h4", "h5", "h6", "ul", "ol", "li", "dl",
            "dt", "dd", "table", "pre", "blockquote", "hr", "figure", "figcaption",
            "form", "fieldset", "address", "center", "details", "summary", "body",
            "html", "thead", "tbody", "tfoot", "tr", "td", "th", "caption", "br"
        )

        /** Non-text embedded/script content: skipped and counted once as INFO. */
        internal val IGNORED_CONTENT_TAGS = setOf(
            "script", "style", "noscript", "template", "iframe", "object", "embed",
            "applet", "canvas", "svg", "math", "video", "audio"
        )

        /** Head-internal metadata elements: never body content. */
        internal val SKIPPED_HEAD_TAGS = setOf("head", "title", "meta", "link", "base")
    }
}
