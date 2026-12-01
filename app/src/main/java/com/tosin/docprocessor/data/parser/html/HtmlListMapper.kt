package com.tosin.docprocessor.data.parser.html

import com.tosin.docprocessor.data.parser.common.ListMarkerFormatter
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.ListMarker
import com.tosin.docprocessor.domain.document.model.style.ListKind
import com.tosin.docprocessor.domain.document.model.style.ListLevel
import com.tosin.docprocessor.domain.document.model.style.ListStyle
import org.jsoup.nodes.Element

/** Maps `ul`/`ol` nesting and stray `li` elements into list blocks. */
internal class HtmlListMapper(
    private val mapBlocks: (Element) -> List<BlockNode>,
    private val inline: HtmlInlineMapper
) {

    /** Maps an HTML list, preserving depth and the author's numbering format. */
    fun mapList(element: Element, ordered: Boolean): BlockNode.ListBlock {
        val depth = listDepth
        listDepth++
        try {
            val start = element.attr("start").trim().toIntOrNull() ?: 1
            val typeAttr = element.attr("type").trim().ifEmpty { null }
            val numberFormat = ListMarkerFormatter.parseFormat(typeAttr)
            val level = ListLevel(
                level = depth,
                format = if (ordered) typeAttr ?: "decimal" else "bullet",
                levelText = if (ordered) "%${depth + 1}." else null,
                start = if (ordered) start else null,
                bulletChar = if (ordered) null else "•"
            )
            val style = ListStyle(
                kind = if (ordered) ListKind.ORDERED else ListKind.UNORDERED,
                levels = mapOf(depth to level)
            )
            val items = mutableListOf<BlockNode.ListItem>()
            var index = 0
            for (child in element.childNodes()) {
                if (child is Element && child.tagName() == "li") {
                    val marker = ListMarker(
                        text = if (ordered) {
                            ListMarkerFormatter.render(
                                template = "%${depth + 1}.",
                                value = start + index,
                                format = numberFormat,
                                levelNumber = depth + 1
                            )
                        } else "•",
                        level = depth,
                        ordered = ordered,
                        numId = "html-list-$depth"
                    )
                    items += BlockNode.ListItem(
                        blocks = mapBlocks(child),
                        marker = marker
                    )
                    index++
                }
            }
            return BlockNode.ListBlock(kind = style.kind, style = style, items = items)
        } finally {
            listDepth--
        }
    }

    /** A `li` outside a list still carries a visible bullet. */
    fun strayListItem(element: Element): BlockNode {
        val inlines = inline.mapElement(element)
        return BlockNode.Paragraph(
            inlines = inlines,
            listMarker = ListMarker(text = "•", level = 0, ordered = false)
        )
    }

    private var listDepth = 0
}
