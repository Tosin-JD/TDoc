package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.data.writer.odt.OdtSerializationConstants.MAX_LEVELS
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ListMarker
import com.tosin.docprocessor.domain.document.model.NoteKind
import com.tosin.docprocessor.domain.document.model.TocEntry
import com.tosin.docprocessor.domain.document.model.style.HorizontalRuleStyle
import com.tosin.docprocessor.domain.document.model.style.RuleAnchor

/** Content flow and block emission, including the mutually recursive list/textbox paths. */
internal class OdtBodySerializer(
    private val context: OdtSerializationContext,
    private val paragraph: OdtParagraphSerializer,
    private val table: OdtTableSerializer,
    private val graphic: OdtGraphicSerializer,
    private val inline: OdtInlineSerializer,
    private val listPlanBuilder: OdtListPlanBuilder,
    private val support: OdtXmlSupport
) : OdtFlowEmitter {

    private sealed interface OdtFlow {
        data class Marked(
            val marker: ListMarker,
            val styleName: String,
            val content: String,
            val identity: String
        ) : OdtFlow

        data class Plain(val xml: String) : OdtFlow
    }

    private class ListNode(val level: Int, val flow: OdtFlow.Marked) {
        val children = mutableListOf<ListNode>()
    }

    override fun emit(
        blocks: List<BlockNode>,
        imagePaths: Map<String, String>,
        plan: OdtListPlan
    ): String {
        val flows = buildFlow(blocks, imagePaths, plan)
        val out = StringBuilder()
        var index = 0
        while (index < flows.size) {
            val flow = flows[index]
            if (flow !is OdtFlow.Marked) {
                out.append((flow as OdtFlow.Plain).xml)
                index++
                continue
            }
            val group = mutableListOf<OdtFlow.Marked>()
            while (index < flows.size && flows[index] is OdtFlow.Marked &&
                (flows[index] as OdtFlow.Marked).identity == flow.identity
            ) {
                group += flows[index] as OdtFlow.Marked
                index++
            }
            out.append(renderList(group))
        }
        return out.toString()
    }

    override fun emitBlocks(
        blocks: List<BlockNode>,
        imagePaths: Map<String, String>,
        plan: OdtListPlan
    ): String = blocks.joinToString("") { block(it, imagePaths, plan) }

    private fun buildFlow(
        blocks: List<BlockNode>,
        imagePaths: Map<String, String>,
        plan: OdtListPlan
    ): List<OdtFlow> = buildList {
        blocks.forEach { node ->
            when (node) {
                is BlockNode.Paragraph -> {
                    val xml = paragraph.paragraph(node, this@OdtBodySerializer, imagePaths, plan)
                    val marker = node.listMarker
                    add(
                        if (marker != null) {
                            OdtFlow.Marked(marker, plan.styleOf(marker), xml, plan.identityOf(marker))
                        } else {
                            OdtFlow.Plain(xml)
                        }
                    )
                }

                is BlockNode.ListBlock -> node.items.forEach { item ->
                    val marker = item.marker ?: plan.synthesized[item] ?: listPlanBuilder.synthesizedMarker(node)
                    val content = emit(item.blocks, imagePaths, plan)
                    add(OdtFlow.Marked(marker, plan.styleOf(marker), content, plan.identityOf(marker)))
                }

                is BlockNode.ListItem -> {
                    val content = emit(node.blocks, imagePaths, plan)
                    val marker = node.marker
                    add(
                        if (marker != null) {
                            OdtFlow.Marked(marker, plan.styleOf(marker), content, plan.identityOf(marker))
                        } else {
                            OdtFlow.Plain(content)
                        }
                    )
                }

                else -> add(OdtFlow.Plain(block(node, imagePaths, plan)))
            }
        }
    }

    private fun renderList(units: List<OdtFlow.Marked>): String {
        val roots = mutableListOf<ListNode>()
        val stack = mutableListOf<ListNode>()
        units.forEach { unit ->
            val level = unit.marker.level.coerceIn(0, MAX_LEVELS - 1)
            val node = ListNode(level, unit)
            while (stack.isNotEmpty() && stack.last().level >= level) stack.removeAt(stack.lastIndex)
            if (stack.isEmpty()) roots += node else stack.last().children += node
            stack += node
        }
        return renderNodes(roots)
    }

    private fun renderNodes(nodes: List<ListNode>): String {
        if (nodes.isEmpty()) return ""
        val first = nodes.first().flow
        return buildString {
            append("<text:list text:style-name=\"${support.attr(first.styleName)}\"")
            first.marker.startOverride?.let { append(" text:start-value=\"$it\"") }
            if (first.marker.restart) append(" text:restart=\"true\"")
            append(">")
            nodes.forEach { node ->
                append("<text:list-item>${node.flow.content}")
                if (node.children.isNotEmpty()) append(renderNodes(node.children))
                append("</text:list-item>")
            }
            append("</text:list>")
        }
    }

    private fun block(node: BlockNode, imagePaths: Map<String, String>, plan: OdtListPlan): String = when (node) {
        is BlockNode.Paragraph -> paragraph.paragraph(node, this, imagePaths, plan)

        is BlockNode.Heading -> paragraph.heading(node, this, imagePaths, plan)

        is BlockNode.ListBlock -> emit(node.items.flatMap { it.blocks }, imagePaths, plan)
        is BlockNode.ListItem -> emit(node.blocks, imagePaths, plan)

        is BlockNode.Table -> table.table(node, this, imagePaths, plan)

        is BlockNode.TableRow, is BlockNode.TableCell -> ""
        is BlockNode.Figure -> "<text:p>${graphic.image(node.resourceId, node.altText, imagePaths, node.frameStyle)}</text:p>"
        is BlockNode.PageBreak -> """<text:p text:style-name="TDocPageBreak"/>"""
        is BlockNode.HorizontalRule -> horizontalRuleParagraph(node.style)
        is BlockNode.SectionBreak -> sectionBreakParagraph(node.style.masterPageName)
        is BlockNode.TextBox -> graphic.shapeFrame(
            node.frameStyle,
            emitBlocks(node.blocks, imagePaths, plan)
        )

        is BlockNode.Shape -> graphic.shapeFrame(node.frameStyle, support.text(node.text.orEmpty()), node.shapeType.odfElement())
        is BlockNode.WordArt -> "<text:p>${support.text(node.text)}</text:p>"
        is BlockNode.Chart -> "<text:p>${
            support.text(
                listOfNotNull(
                    node.title,
                    "(${node.chartType.name})"
                ).joinToString(" ")
            )
        }</text:p>"

        is BlockNode.SmartArt -> "<text:p>${
            support.text(node.nodes.joinToString(" → ") { it.text }.ifBlank { "SmartArt" })
        }</text:p>"

        is BlockNode.Icon -> "<text:p>${support.text("Icon: ${node.iconName}")}</text:p>"
        is BlockNode.OleObject -> "<text:p>${support.text("Embedded object: ${node.info.description ?: node.info.kind}")}</text:p>"
        is BlockNode.Equation -> "<text:p>${node.omml?.takeIf { it.isNotBlank() } ?: support.text(node.linear ?: node.latex ?: "Equation")}</text:p>"
        is BlockNode.Media -> "<text:p>${support.text(node.caption ?: "Media: ${node.sourceUri}")}</text:p>"
        is BlockNode.IndexBlock -> "<text:p>${support.text(node.title ?: node.kind.name)}</text:p>" +
                node.entries.joinToString("") { entry ->
                    indexEntryParagraph(entry, imagePaths, plan)
                } + node.textEntries.joinToString("") { "<text:p>${support.text(it)}</text:p>" }

        is BlockNode.NoteBody -> emit(node.blocks, imagePaths, plan)
        is BlockNode.RevisionBlock -> emit(node.blocks, imagePaths, plan)
        // WF-L15: real ODF note separator element.
        is BlockNode.NoteSeparator -> """<text:note-sep text:label="${
            support.attr(if (node.kind == NoteKind.ENDNOTE) "Endnote separator" else "Footnote separator")
        }"/>"""

        is BlockNode.NoteContinuationHeader -> "<text:p>${support.text("Continued")}</text:p>"
        is BlockNode.Opaque -> throw IllegalArgumentException("Cannot export opaque block ${node.node.localName}: ${node.node.reason.orEmpty()}")
    }

    /**
     * Horizontal rule as a paragraph bottom border (WF-O4). Default rules use
     * the built-in `Horizontal_Line` style; customised rules get a generated
     * automatic paragraph style carrying `fo:border-bottom`.
     */
    private fun horizontalRuleParagraph(style: HorizontalRuleStyle): String {
        if (style == HorizontalRuleStyle()) {
            return """<text:p text:style-name="Horizontal_Line"/>"""
        }
        val key = "${style.thicknessPoints}|${style.widthFraction}|${style.color}|${style.anchor}"
        val styleName = context.horizontalRuleStyleNames.getOrPut(key) {
            val generated = "TDocHorizontalRule${context.horizontalRuleStyleNames.size + 1}"
            val thickness = style.thicknessPoints.coerceIn(0.25, 12.0)
            val color = style.color
                ?.takeIf { it.startsWith("#") || it.startsWith("rgb") }
                ?: "#000000"
            val width = style.widthFraction.coerceIn(0.05, 1.0)
            val (leftPct, rightPct) = when (style.anchor) {
                RuleAnchor.CENTER -> {
                    val side = ((1.0 - width) / 2.0 * 100).toInt()
                    side to side
                }

                RuleAnchor.RIGHT -> 0 to ((1.0 - width) * 100).toInt()

                RuleAnchor.LEFT -> ((1.0 - width) * 100).toInt() to 0
            }
            context.automaticStyleDefs += """<style:style style:name="$generated" style:family="paragraph"><style:paragraph-properties fo:border-bottom="${thickness}pt solid $color" fo:margin-left="${leftPct}%" fo:margin-right="${rightPct}%"/></style:style>"""
            generated
        }
        return """<text:p text:style-name="$styleName"/>"""
    }

    /** Paragraph that ends the current page and switches ODT master page. */
    private fun sectionBreakParagraph(masterPageName: String?): String {
        if (masterPageName == null) return """<text:p text:style-name="TDocPageBreak"/>"""
        val styleName = context.sectionBreakStyleNames.getOrPut(masterPageName) {
            val generated = "TDocSectionBreak${context.sectionBreakStyleNames.size + 1}"
            context.automaticStyleDefs += """<style:style style:name="$generated" style:family="paragraph"><style:paragraph-properties fo:break-before="page" style:master-page-name="${
                support.attr(masterPageName)
            }"/></style:style>"""
            generated
        }
        return """<text:p text:style-name="$styleName"/>"""
    }

    /** One index/TOC entry line: indented text, tab, page number (WF-L6–L10). */
    private fun indexEntryParagraph(
        entry: TocEntry,
        imagePaths: Map<String, String>,
        plan: OdtListPlan
    ): String {
        val indent = "    ".repeat((entry.level - 1).coerceAtLeast(0))
        val page = entry.pageNumber?.toString().orEmpty()
        return "<text:p>" +
                """<text:span xml:space="preserve">${support.text(indent + entry.text)}</text:span>""" +
                "<text:tab/>" +
                """<text:span xml:space="preserve">${support.text(page)}</text:span>""" +
                entry.subEntries.joinToString("") {
                    indexEntryParagraph(
                        it.copy(level = it.level + 1),
                        imagePaths,
                        plan
                    )
                } +
                "</text:p>"
    }
}
