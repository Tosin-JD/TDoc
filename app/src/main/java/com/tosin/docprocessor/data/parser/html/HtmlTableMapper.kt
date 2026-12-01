package com.tosin.docprocessor.data.parser.html

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.style.CellStyle
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.TableStyle
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import org.jsoup.nodes.Element

/** Maps HTML tables, including captions, header rows, spans and bold `th` runs. */
internal class HtmlTableMapper(
    private val ctx: HtmlParseContext,
    private val inline: HtmlInlineMapper,
    private val mapBlocks: (Element) -> List<BlockNode>
) {

    /** Returns the table plus an optional caption paragraph emitted before it. */
    fun mapTable(element: Element): List<BlockNode> {
        val out = mutableListOf<BlockNode>()
        val caption = element.getElementsByTag("caption").firstOrNull()
        if (caption != null) {
            val captionInlines = inline.mapNodes(caption.childNodes())
            if (captionInlines.isNotEmpty()) {
                out += BlockNode.Paragraph(
                    captionInlines,
                    style = ParagraphStyle(defaultRunStyle = TextStyle(italic = true))
                )
            }
        }

        val rows = mutableListOf<Pair<Element, Boolean>>()
        for (child in element.children()) {
            when (child.tagName()) {
                "tr" -> rows += child to false
                "thead" -> child.children().filter { it.tagName() == "tr" }
                    .forEach { rows += it to true }
                "tbody", "tfoot" -> child.children().filter { it.tagName() == "tr" }
                    .forEach { rows += it to false }
                else -> Unit
            }
        }
        // Rows may also appear deeper (malformed markup); jsoup normalizes most
        // cases, but pick up any stragglers not already collected.
        if (rows.isEmpty()) {
            element.getElementsByTag("tr").forEach { rows += it to false }
        }

        var maxColumns = 0
        val tableRows = rows.map { (tr, isHeader) ->
            val cells = tr.children()
                .filter { it.tagName() == "td" || it.tagName() == "th" }
                .map { cell ->
                    val colspan = cell.attr("colspan").trim().toIntOrNull()
                        ?.coerceIn(1, HtmlDomMapper.MAX_GRID_SPAN) ?: 1
                    if (cell.hasAttr("rowspan")) {
                        ctx.warnOnce(
                            "rowspan",
                            "Table cells spanning multiple rows (rowspan) were flattened " +
                                "to a single row."
                        )
                    }
                    var blocks = mapBlocks(cell)
                    if (cell.tagName() == "th") {
                        blocks = blocks.map { boldBlockRuns(it) }
                    }
                    maxColumns = maxOf(maxColumns, colspan)
                    BlockNode.TableCell(
                        blocks = blocks,
                        style = CellStyle(gridSpan = colspan)
                    )
                }
            maxColumns = maxOf(maxColumns, cells.sumOf { it.style.gridSpan })
            BlockNode.TableRow(cells = cells, isHeader = isHeader)
        }

        out += BlockNode.Table(
            style = TableStyle(),
            gridColumns = List(maxColumns) { null },
            rows = tableRows
        )
        return out
    }

    /** Applies [delta] to every text-bearing run inside [block]. */
    private fun boldBlockRuns(block: BlockNode): BlockNode = when (block) {
        is BlockNode.Paragraph -> block.copy(inlines = boldInlines(block.inlines))
        is BlockNode.Heading -> block.copy(inlines = boldInlines(block.inlines))
        is BlockNode.ListBlock -> block.copy(
            items = block.items.map { it.copy(blocks = it.blocks.map { b -> boldBlockRuns(b) }) }
        )
        is BlockNode.ListItem -> block.copy(blocks = block.blocks.map { boldBlockRuns(it) })
        is BlockNode.Table -> block.copy(
            rows = block.rows.map { row ->
                row.copy(cells = row.cells.map { it.copy(blocks = it.blocks.map { b -> boldBlockRuns(b) }) })
            }
        )
        is BlockNode.TextBox -> block.copy(blocks = block.blocks.map { boldBlockRuns(it) })
        is BlockNode.RevisionBlock -> block.copy(blocks = block.blocks.map { boldBlockRuns(it) })
        else -> block
    }

    private fun boldInlines(inlines: List<InlineNode>): List<InlineNode> {
        val bold = TextStyle(bold = true)
        return inlines.map { inline ->
            when (inline) {
                is InlineNode.Text -> inline.copy(style = inline.style.mergedWith(bold))
                is InlineNode.Span -> inline.copy(
                    style = inline.style.mergedWith(bold),
                    children = boldInlines(inline.children)
                )
                is InlineNode.Hyperlink -> inline.copy(children = boldInlines(inline.children))
                is InlineNode.Revision -> inline.copy(children = boldInlines(inline.children))
                is InlineNode.ContentControl -> inline.copy(children = boldInlines(inline.children))
                is InlineNode.Ruby -> inline.copy(
                    base = boldInlines(inline.base),
                    rubyText = boldInlines(inline.rubyText)
                )
                else -> inline
            }
        }
    }
}
