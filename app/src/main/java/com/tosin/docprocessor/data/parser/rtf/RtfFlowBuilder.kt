package com.tosin.docprocessor.data.parser.rtf

import com.tosin.docprocessor.data.parser.common.DiagnosticsCollector
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.BreakKind
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ListMarker
import com.tosin.docprocessor.domain.document.model.style.CellStyle
import com.tosin.docprocessor.domain.document.model.style.SectionStyle
import com.tosin.docprocessor.domain.document.model.style.TableStyle
import java.nio.charset.Charset

// ---------------------------------------------------------------------------------------------
// Flow builder: body, headers/footers, footnotes, annotations
// ---------------------------------------------------------------------------------------------

internal open class RtfFlowBuilder(
    private val resolverProvider: () -> RtfStyleResolver,
    private val charsetProvider: () -> Charset,
    private val diagnostics: DiagnosticsCollector,
    private val markerFor: (RtfParaProps) -> ListMarker?
) : RtfSink {

    val blocks = mutableListOf<BlockNode>()
    private var para = ParaAcc()
    private var table: TableBuilder? = null
    private var lastProps = RtfParaProps()
    private var binaryWarned = false

    private fun resolver() = resolverProvider()

    private fun currentAcc(): ParaAcc =
        if (table?.expectingCell == true) table!!.cellAcc else para

    override fun text(str: String, props: RtfCharProps) {
        if (table != null && table?.expectingCell == false) closeTable()
        currentAcc().text(str, props, resolver())
    }

    override fun byte(value: Int, props: RtfCharProps) {
        text(RtfTextDecoder.decodeSingleByte(value, charsetProvider()), props)
    }

    override fun symbol(char: String, props: RtfCharProps) {
        when (char) {
            "~", " " -> text("\u00A0", props)
            "-" -> routeInline(InlineNode.SoftHyphen())
            "_" -> routeInline(InlineNode.NoBreakHyphen())
            "|" -> Unit // formula character, no text equivalent
            else -> text(char, props)
        }
    }

    override fun inline(node: InlineNode) {
        routeInline(node)
    }

    override fun inlines(nodes: List<InlineNode>) {
        if (table != null && table?.expectingCell == false) closeTable()
        val acc = currentAcc()
        val r = resolver()
        nodes.forEach { acc.inline(it, r) }
    }

    private fun routeInline(node: InlineNode) {
        if (table != null && table?.expectingCell == false) closeTable()
        currentAcc().inline(node, resolver())
    }

    override fun lineBreak() {
        routeInline(InlineNode.Break(BreakKind.LINE))
    }

    override fun tab() {
        routeInline(InlineNode.Tab())
    }

    override fun endParagraph(props: RtfParaProps) {
        lastProps = props
        if (table?.expectingCell == true) {
            val t = table!!
            t.cellParagraphs += t.cellAcc.finish(props, resolver(), markerFor(props))
            t.cellAcc = ParaAcc()
        } else {
            if (table != null) closeTable()
            blocks += para.finish(props, resolver(), markerFor(props))
            para = ParaAcc()
        }
    }

    override fun beginRow() {
        flushPendingPara()
        val t = table ?: TableBuilder().also { table = it }
        // Close a previous row that was never terminated by \row.
        if (t.expectingCell && t.hasContent()) endRowInternal(t)
        t.startRow()
    }

    override fun cellPosition(twips: Int) {
        table?.addCellX(twips)
    }

    override fun endCell() {
        table?.let { if (it.expectingCell) endCellInternal(it) }
    }

    override fun endRow() {
        table?.let { endRowInternal(it) }
    }

    private fun endCellInternal(t: TableBuilder) {
        flushAcc(t.cellAcc, t.cellParagraphs, lastProps)
        val index = t.cells.size
        t.cells += BlockNode.TableCell(
            blocks = t.cellParagraphs.toList(),
            style = CellStyle(widthPoints = t.cellWidth(index))
        )
        t.cellParagraphs = mutableListOf()
        t.cellAcc = ParaAcc()
    }

    private fun endRowInternal(t: TableBuilder) {
        if (t.expectingCell && t.hasContent()) endCellInternal(t)
        if (t.cells.isNotEmpty()) {
            t.rows += BlockNode.TableRow(cells = t.cells.toList())
        }
        t.cells = mutableListOf()
        t.cellParagraphs = mutableListOf()
        t.cellAcc = ParaAcc()
        t.markRowEnded()
    }

    private fun flushAcc(acc: ParaAcc, into: MutableList<BlockNode>, props: RtfParaProps) {
        if (!acc.isEmpty()) {
            into += acc.finish(props, resolver(), markerFor(props))
        }
    }

    override fun sectionBreak(style: SectionStyle) {
        flushPendingPara()
        closeTable()
        blocks += BlockNode.SectionBreak(style = style)
    }

    override fun binary(bytes: ByteArray) {
        if (!binaryWarned) {
            binaryWarned = true
            diagnostics.info("Rtf", "Embedded binary data outside an image was skipped.")
        }
    }

    /** Flush a trailing paragraph that had no `\par`, then close any open table. */
    fun finish(trailingProps: RtfParaProps): List<BlockNode> {
        flushPendingPara(trailingProps)
        table?.let { endRowInternal(it) }
        closeTable()
        return blocks.toList()
    }

    private fun flushPendingPara(props: RtfParaProps? = null) {
        val useProps = props ?: lastProps
        if (table?.expectingCell == true) {
            val t = table!!
            flushAcc(t.cellAcc, t.cellParagraphs, useProps)
            t.cellAcc = ParaAcc()
        } else if (!para.isEmpty()) {
            blocks += para.finish(useProps, resolver(), markerFor(useProps))
            para = ParaAcc()
        }
    }

    private fun closeTable() {
        val t = table ?: return
        table = null
        if (t.rows.isEmpty()) {
            diagnostics.warning("Rtf", "Table markup was incomplete and was dropped.")
            return
        }
        blocks += BlockNode.Table(
            style = TableStyle(),
            gridColumns = t.gridColumns(),
            rows = t.rows.toList()
        )
    }
}
