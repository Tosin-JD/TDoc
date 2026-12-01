package com.tosin.docprocessor.data.writer.rtf

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ListMarker
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.document.model.style.TextStyle

/** Emits block, paragraph, section and table destinations into the RTF stream. */
internal class RtfBodyEmitter(private val session: RtfWriteSession) {
    private val inlines = RtfInlineEmitter(session) { block, document, tables, plan, out ->
        emitBlock(block, document, tables, plan, out)
    }

    fun emitBlock(
        block: BlockNode,
        document: ParsedDocument,
        tables: RtfTables.Tables,
        plan: RtfListPlan,
        out: StringBuilder
    ) {
        when (block) {
            is BlockNode.Paragraph -> emitParagraph(
                block.inlines, block.style, block.listMarker, document, tables, plan, out
            )

            is BlockNode.Heading -> emitHeading(block, document, tables, plan, out)

            is BlockNode.ListBlock -> block.items.forEach { item ->
                val itemMarker = item.marker ?: plan.synthesized[item]
                emitListItemBlocks(item.blocks, itemMarker, document, tables, plan, out)
            }

            is BlockNode.ListItem -> emitListItemBlocks(
                block.blocks, block.marker, document, tables, plan, out
            )

            is BlockNode.Table -> emitTable(block, document, tables, plan, out)
            is BlockNode.TableRow, is BlockNode.TableCell -> Unit
            is BlockNode.Figure -> emitFigure(block.resourceId, block.altText, document, tables, out)
            is BlockNode.TextBox -> {
                session.warnOnce("textbox", "Text boxes were flattened to plain paragraphs.")
                block.blocks.forEach { emitBlock(it, document, tables, plan, out) }
            }

            is BlockNode.Shape -> {
                session.warnOnce("shapes", "Vector shapes were flattened to text.")
                block.text?.takeIf { it.isNotBlank() }?.let {
                    out.append("\\pard ").append(RtfEscaping.escapeRtf(it)).append("\\par ")
                }
            }

            is BlockNode.WordArt -> out.append("\\pard ").append(RtfEscaping.escapeRtf(block.text)).append("\\par ")
            is BlockNode.Chart -> out.append("\\pard ").append(
                RtfEscaping.escapeRtf("Chart: ${block.title ?: block.chartType.name}")
            ).append("\\par ")

            is BlockNode.SmartArt -> out.append("\\pard ").append(
                RtfEscaping.escapeRtf(block.nodes.joinToString(" → ") { it.text })
            ).append("\\par ")

            is BlockNode.Icon -> out.append("\\pard ").append(RtfEscaping.escapeRtf("Icon: ${block.iconName}")).append("\\par ")
            is BlockNode.OleObject -> out.append("\\pard ").append(
                RtfEscaping.escapeRtf(block.info.description ?: block.info.kind)
            ).append("\\par ")

            is BlockNode.Equation -> out.append("\\pard ").append(RtfEscaping.escapeRtf(block.linear ?: block.latex ?: "Equation"))
                .append("\\par ")

            is BlockNode.Media -> out.append("\\pard ").append(RtfEscaping.escapeRtf(block.caption ?: "Media")).append("\\par ")

            is BlockNode.SectionBreak -> emitSection(block, out)
            is BlockNode.PageBreak -> out.append("\\page ")
            is BlockNode.HorizontalRule -> {
                val style = block.style
                val sz = (style.thicknessPoints * 20).toInt().coerceIn(1, 240)
                val color = style.color
                    ?.removePrefix("#")
                    ?.takeIf { it.length == 6 && it.all { c -> c.isDigit() || c.lowercaseChar() in 'a'..'f' } }
                out.append("\\pard\\brdrb\\brdrs\\brdrw").append(sz)
                color?.let { out.append("\\brdrcf").append(it.toInt(16)) }
                out.append("\\par ")
            }

            is BlockNode.IndexBlock -> {
                val label = block.title ?: block.kind.name
                out.append("\\pard ").append(RtfEscaping.escapeRtf(label)).append("\\par ")
            }

            is BlockNode.NoteBody -> session.warnOnce(
                "notes",
                "Footnotes/endnotes are not written back to RTF and were dropped."
            )

            is BlockNode.RevisionBlock -> block.blocks.forEach {
                emitBlock(it, document, tables, plan, out)
            }

            is BlockNode.NoteSeparator -> out.append("\\pard {\\pard\\brdrb\\brdrs\\brdrw10\\brsp20}\\par ")
            is BlockNode.NoteContinuationHeader -> out.append("\\pard ").append(RtfEscaping.escapeRtf("Continued")).append("\\par ")

            is BlockNode.Opaque -> session.warnOnce(
                "opaque",
                "Some unsupported content was simplified when saving as RTF."
            )
        }
    }

    private fun emitListItemBlocks(
        blocks: List<BlockNode>,
        marker: ListMarker?,
        document: ParsedDocument,
        tables: RtfTables.Tables,
        plan: RtfListPlan,
        out: StringBuilder
    ) {
        blocks.forEach { child ->
            when (child) {
                is BlockNode.Paragraph -> emitParagraph(
                    child.inlines, child.style, child.listMarker ?: marker,
                    document, tables, plan, out
                )

                else -> emitBlock(child, document, tables, plan, out)
            }
        }
    }

    private fun emitHeading(
        block: BlockNode.Heading,
        document: ParsedDocument,
        tables: RtfTables.Tables,
        plan: RtfListPlan,
        out: StringBuilder
    ) {
        out.append("\\pard\\b")
        emitParaProps(block.style, tables, out)
        inlines.emitInlines(block.inlines, document, tables, plan, out, TextStyle(bold = true))
        out.append("\\par ")
    }

    private fun emitParagraph(
        inlines: List<InlineNode>,
        style: ParagraphStyle,
        marker: ListMarker?,
        document: ParsedDocument,
        tables: RtfTables.Tables,
        plan: RtfListPlan,
        out: StringBuilder
    ) {
        out.append("\\pard ")
        emitParaProps(style, tables, out)
        val literal = marker?.let { plan.literals[it] ?: it.text }
        if (!literal.isNullOrBlank()) {
            out.append(RtfEscaping.escapeRtf(literal)).append(' ')
        }
        this.inlines.emitInlines(inlines, document, tables, plan, out, TextStyle())
        out.append("\\par")
    }

    private fun emitParaProps(style: ParagraphStyle, tables: RtfTables.Tables, out: StringBuilder) {
        when (style.alignment) {
            TextAlignment.START -> out.append("\\ql ")
            TextAlignment.CENTER -> out.append("\\qc ")
            TextAlignment.END -> out.append("\\qr ")
            TextAlignment.JUSTIFIED -> out.append("\\qj ")
            TextAlignment.DISTRIBUTED -> out.append("\\qd ")
            null -> Unit
        }
        style.indentationStartPoints?.let { out.append("\\li").append(RtfEscaping.twips(it)).append(' ') }
        style.indentationEndPoints?.let { out.append("\\ri").append(RtfEscaping.twips(it)).append(' ') }
        style.firstLineIndentPoints?.let { out.append("\\fi").append(RtfEscaping.twips(it)).append(' ') }
        style.hangingIndentPoints?.let { out.append("\\fi-").append(RtfEscaping.twips(it)).append(' ') }
        style.spaceBeforePoints?.let { out.append("\\sb").append(RtfEscaping.twips(it)).append(' ') }
        style.spaceAfterPoints?.let { out.append("\\sa").append(RtfEscaping.twips(it)).append(' ') }
        style.lineSpacing?.let { spacing ->
            if (style.lineSpacingRule.equals("auto", ignoreCase = true)) {
                out.append("\\sl").append(Math.round(spacing * 240)).append(' ')
            } else {
                out.append("\\sl").append(RtfEscaping.twips(spacing)).append(' ')
            }
        }
        if (style.keepNext == true) out.append("\\keepn ")
        if (style.keepLines == true) out.append("\\keep ")
        if (style.pageBreakBefore == true) out.append("\\pagebb ")
        if (style.widowControl == true) out.append("\\widowctl ")
    }

    private fun emitSection(block: BlockNode.SectionBreak, out: StringBuilder) {
        val page = block.style.page
        out.append("\\pard \\sect ")
        page.widthPoints?.let { out.append("\\pgwsxn").append(RtfEscaping.twips(it)).append(' ') }
        page.heightPoints?.let { out.append("\\pghsxn").append(RtfEscaping.twips(it)).append(' ') }
        if (page.orientation == com.tosin.docprocessor.domain.document.model.style.PageOrientation.LANDSCAPE) {
            out.append("\\landscape ")
        }
        val m = page.margins
        m.leftPoints?.let { out.append("\\margl").append(RtfEscaping.twips(it)).append(' ') }
        m.rightPoints?.let { out.append("\\margr").append(RtfEscaping.twips(it)).append(' ') }
        m.topPoints?.let { out.append("\\margt").append(RtfEscaping.twips(it)).append(' ') }
        m.bottomPoints?.let { out.append("\\margb").append(RtfEscaping.twips(it)).append(' ') }
        m.headerPoints?.let { out.append("\\headery").append(RtfEscaping.twips(it)).append(' ') }
        m.footerPoints?.let { out.append("\\footery").append(RtfEscaping.twips(it)).append(' ') }
        m.gutterPoints?.let { out.append("\\gutter").append(RtfEscaping.twips(it)).append(' ') }
        page.columns?.let { out.append("\\cols").append(it).append(' ') }
    }

    private fun emitTable(
        block: BlockNode.Table,
        document: ParsedDocument,
        tables: RtfTables.Tables,
        plan: RtfListPlan,
        out: StringBuilder
    ) {
        // Equal-width fallback: distribute ~9360 twips (6.5in) across max cells.
        val maxCells = block.rows.maxOfOrNull { it.cells.size } ?: 0
        if (maxCells == 0) return
        val colWidth = 9360 / maxCells
        block.rows.forEach { row ->
            out.append("\\trowd\\trgaph108")
            repeat(maxCells) { i ->
                out.append("\\cellx").append(colWidth * (i + 1)).append(' ')
            }
            row.cells.forEachIndexed { index, cell ->
                out.append("\\intbl\\pard ")
                cell.blocks.forEach { emitBlock(it, document, tables, plan, out) }
                out.append("\\cell ")
                if (index == row.cells.lastIndex) {
                    // pad missing cells so the row is rectangular
                    repeat(maxCells - row.cells.size) { out.append("\\intbl\\pard \\cell ") }
                }
            }
            out.append("\\row ")
        }
    }

    private fun emitFigure(
        resourceId: String?,
        altText: String?,
        document: ParsedDocument,
        tables: RtfTables.Tables,
        out: StringBuilder
    ) {
        inlines.emitImage(resourceId, document, out, altText)
    }
}
