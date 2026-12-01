package com.tosin.docprocessor.data.writer.html

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.RuleAnchor
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import java.util.Base64

/** Emits rich document blocks as semantic HTML, grouping adjacent list blocks. */
internal class HtmlBlockEmitter(
    private val lists: HtmlListPlanner,
    private val inlines: HtmlInlineEmitter,
    private val support: HtmlStyleEscapeSupport
) {

    /** Emits blocks in order, rendering consecutive list units as one list. */
    fun emitBlocks(
        blocks: List<BlockNode>,
        document: ParsedDocument,
        plan: HtmlPlan,
        out: StringBuilder
    ) {
        var index = 0
        while (index < blocks.size) {
            val units = unitsFor(blocks[index], document, plan)
            if (units.isEmpty()) {
                emitBlock(blocks[index], document, plan, out)
                index++
                continue
            }
            val identity = units.first().identity
            val group = mutableListOf<HtmlUnit>()
            while (index < blocks.size) {
                val next = unitsFor(blocks[index], document, plan)
                if (next.isEmpty() || next.first().identity != identity) break
                group += next
                index++
            }
            out.append(lists.renderHtmlList(group))
        }
    }

    private fun unitsFor(block: BlockNode, document: ParsedDocument, plan: HtmlPlan) = lists.unitsFor(
        block = block,
        plan = plan,
        paragraph = { paragraphHtml(it, document, plan) },
        children = { childrenHtml(it, document, plan) }
    )

    private fun paragraphHtml(block: BlockNode.Paragraph, document: ParsedDocument, plan: HtmlPlan): String {
        val out = StringBuilder()
        out.append("<p")
        support.paragraphStyleAttr(block.style, out)
        out.append('>')
        inlines.emitInlines(block.inlines, TextStyle(), document, out)
        out.append("</p>\n")
        return out.toString()
    }

    private fun childrenHtml(blocks: List<BlockNode>, document: ParsedDocument, plan: HtmlPlan): String {
        val out = StringBuilder()
        emitBlocks(blocks, document, plan, out)
        return out.toString()
    }

    /** Emits one non-list block, flattening content the HTML subset cannot express. */
    internal fun emitBlock(
        block: BlockNode,
        document: ParsedDocument,
        plan: HtmlPlan,
        out: StringBuilder
    ) {
        when (block) {
            is BlockNode.Paragraph -> {
                // A paragraph carrying only a bottom border is the <hr> mapping.
                if (block.inlines.isEmpty() && block.style.borders.isNotEmpty()) {
                    out.append("<hr>\n")
                    return
                }
                out.append("<p")
                support.paragraphStyleAttr(block.style, out)
                out.append('>')
                inlines.emitInlines(block.inlines, TextStyle(), document, out)
                out.append("</p>\n")
            }

            is BlockNode.Heading -> {
                val level = block.level.coerceIn(1, 6)
                out.append("<h").append(level).append('>')
                inlines.emitInlines(block.inlines, TextStyle(), document, out)
                out.append("</h").append(level).append(">\n")
            }

            is BlockNode.ListBlock -> emitBlocks(listOf(block), document, plan, out)

            is BlockNode.ListItem -> {
                // Standalone/unstructured item: no list container supplies a
                // marker, so the metadata-derived literal label is emitted here.
                out.append("<ul><li>")
                block.marker?.let { marker ->
                    val label = marker.text
                        ?: if (marker.isCheckbox) if (marker.isChecked) "☑" else "☐" else null
                    label?.let { out.append(support.escapeText(it)).append(' ') }
                }
                block.blocks.forEach { emitBlock(it, document, plan, out) }
                out.append("</li></ul>\n")
            }

            is BlockNode.Table -> emitTable(block, document, plan, out)
            is BlockNode.TableRow, is BlockNode.TableCell -> Unit
            is BlockNode.Figure -> emitImage(block.resourceId, block.altText, document, out)
            is BlockNode.TextBox -> {
                support.warnOnce("textbox", "Text boxes were flattened to plain content.")
                emitBlocks(block.blocks, document, plan, out)
            }

            is BlockNode.Shape -> {
                support.warnOnce("shapes", "Vector shapes were flattened to text.")
                block.text?.takeIf { it.isNotBlank() }?.let {
                    out.append("<p>").append(support.escapeText(it)).append("</p>\n")
                }
            }

            is BlockNode.WordArt -> out.append("<p><strong>")
                .append(support.escapeText(block.text)).append("</strong></p>\n")
            is BlockNode.Chart -> out.append("<p>")
                .append(support.escapeText("Chart: ${block.title ?: block.chartType.name}"))
                .append("</p>\n")

            is BlockNode.SmartArt -> out.append("<p>")
                .append(support.escapeText(block.nodes.joinToString(" → ") { it.text }))
                .append("</p>\n")

            is BlockNode.Icon -> out.append("<p>")
                .append(support.escapeText("Icon: ${block.iconName}")).append("</p>\n")
            is BlockNode.OleObject -> out.append("<p>")
                .append(support.escapeText(block.info.description ?: block.info.kind))
                .append("</p>\n")

            is BlockNode.Equation -> out.append("<p>")
                .append(support.escapeText(block.linear ?: block.latex ?: "Equation"))
                .append("</p>\n")

            is BlockNode.Media -> out.append("<p>")
                .append(support.escapeText(block.caption ?: "Media")).append("</p>\n")

            is BlockNode.SectionBreak -> support.warnOnce(
                "sections",
                "Section/page setup is not represented in HTML and was dropped."
            )

            is BlockNode.PageBreak -> out.append("<div style=\"page-break-before:always\"></div>\n")
            is BlockNode.HorizontalRule -> {
                val style = block.style
                val thickness = style.thicknessPoints.coerceIn(0.25, 12.0)
                val color = style.color?.let { c ->
                    if (c.startsWith("#") || c.startsWith("rgb")) c else null
                } ?: "currentColor"
                val widthPct = (style.widthFraction.coerceIn(0.05, 1.0) * 100).toInt()
                val margin = when (style.anchor) {
                    RuleAnchor.CENTER -> "margin-left:auto;margin-right:auto;"
                    RuleAnchor.RIGHT -> "margin-left:auto;margin-right:0;"
                    RuleAnchor.LEFT -> "margin-left:0;margin-right:auto;"
                }
                out.append("<hr style=\"border:none;border-top:${thickness}pt solid $color;width:$widthPct%;$margin\">\n")
            }

            is BlockNode.IndexBlock -> {
                block.title?.let {
                    out.append("<p><strong>").append(support.escapeText(it)).append("</strong></p>\n")
                }
                if (block.entries.isNotEmpty()) {
                    out.append("<ul>\n")
                    block.entries.forEach {
                        out.append("<li>").append(support.escapeText(it.text)).append("</li>\n")
                    }
                    out.append("</ul>\n")
                }
            }

            is BlockNode.NoteSeparator -> out.append("<hr>\n")
            is BlockNode.NoteContinuationHeader -> out.append("<p><em>Continued</em></p>\n")

            is BlockNode.NoteBody -> {
                support.warnOnce("notes", "Footnotes/endnotes were written as plain content.")
                out.append("<aside>\n")
                emitBlocks(block.blocks, document, plan, out)
                out.append("</aside>\n")
            }

            is BlockNode.RevisionBlock -> emitBlocks(block.blocks, document, plan, out)
            is BlockNode.Opaque -> {
                support.warnOnce("opaque", "Some unsupported content was simplified when saving as HTML.")
                block.node.reason?.let {
                    out.append("<p>").append(support.escapeText(it)).append("</p>\n")
                }
            }
        }
    }

    /** Emits a table with header cells and colspan metadata. */
    private fun emitTable(block: BlockNode.Table, document: ParsedDocument, plan: HtmlPlan, out: StringBuilder) {
        out.append("<table>\n")
        block.rows.forEach { row ->
            out.append("<tr>")
            row.cells.forEach { cell ->
                val tag = if (row.isHeader) "th" else "td"
                out.append('<').append(tag)
                if (cell.style.gridSpan > 1) {
                    out.append(" colspan=\"").append(cell.style.gridSpan).append('"')
                }
                out.append('>')
                emitBlocks(cell.blocks, document, plan, out)
                out.append("</").append(tag).append(">")
            }
            out.append("</tr>\n")
        }
        out.append("</table>\n")
    }

    /** Emits a figure as a data URI image, or its alt text when bytes are missing. */
    private fun emitImage(
        resourceId: String?,
        altText: String?,
        document: ParsedDocument,
        out: StringBuilder
    ) {
        val resource = resourceId?.let { document.resources[it] }
        val bytes = resource?.bytes
        if (resource != null && bytes != null && bytes.isNotEmpty()) {
            out.append("<img src=\"data:")
                .append(resource.mimeType ?: "application/octet-stream")
                .append(";base64,")
                .append(Base64.getEncoder().encodeToString(bytes))
                .append("\" alt=\"").append(support.escapeAttr(altText.orEmpty())).append("\">\n")
        } else {
            // No decodable bytes: fall back to the alt text as content.
            out.append("<p>").append(support.escapeText(altText ?: "[Image]")).append("</p>\n")
        }
    }
}
