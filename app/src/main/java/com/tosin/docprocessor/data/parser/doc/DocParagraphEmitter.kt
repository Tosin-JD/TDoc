package com.tosin.docprocessor.data.parser.doc

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ListMarker
import com.tosin.docprocessor.domain.document.model.style.ListKind
import com.tosin.docprocessor.domain.document.model.style.ListStyle

/**
 * Accumulates emitted block nodes for the DOC assembly loop: paragraphs and
 * headings, list blocks, and tables closed by cell/row marks in the text.
 */
internal class DocParagraphEmitter(
    private val stylesheet: DocStyleSheet,
    private val tableAssembler: DocTableAssembler
) {
    private val blocks = ArrayList<BlockNode>()
    private var cell = CellAcc()
    private val rowCells = ArrayList<List<BlockNode>>()
    private val rows = ArrayList<DocRow>()
    private var listItems = ArrayList<Pair<ListMarker, List<BlockNode>>>()
    private var listIlfo = -1

    private fun flushList() {
        if (listItems.isEmpty()) return
        blocks += BlockNode.ListBlock(
            kind = if (listItems.any { it.first.ordered }) ListKind.ORDERED else ListKind.UNORDERED,
            style = ListStyle(),
            items = listItems.map { (marker, itemBlocks) ->
                BlockNode.ListItem(blocks = itemBlocks, marker = marker)
            }
        )
        listItems = ArrayList()
        listIlfo = -1
    }

    private fun flushTable() {
        if (rows.isEmpty() && rowCells.isEmpty() && cell.blocks.isEmpty()) return
        if (rowCells.isNotEmpty() || cell.blocks.isNotEmpty()) {
            val last = cell.take()
            rowCells += if (last.isEmpty()) listOf(BlockNode.Paragraph(emptyList())) else last
        }
        if (rowCells.isNotEmpty()) {
            rows += DocRow(rowCells.toList(), null)
            rowCells.clear()
        }
        if (rows.isEmpty()) return
        blocks += tableAssembler.buildTable(rows)
        rows.clear()
    }

    /** Emits a heading, list item or paragraph for the given effective properties. */
    fun emitParagraph(pap: EffectivePap, inlines: List<InlineNode>) {
        val eff = pap.effective
        val style = tableAssembler.paragraphStyle(eff)
        val level = stylesheet.get(pap.istd).headingLevel ?: eff.outlineLevel
        val ilfo = eff.ilfo ?: 0
        val inList = ilfo != 0 && ilfo != ILFO_SUPPRESS
        if (level != null && inlines.isNotEmpty()) {
            flushList()
            flushTable()
            blocks += BlockNode.Heading(
                inlines = inlines,
                level = level.coerceIn(1, 9),
                style = style
            )
            return
        }
        if (inList) {
            if (ilfo != listIlfo) flushList()
            listIlfo = ilfo
            val marker = ListMarker(
                text = null,
                level = (eff.ilvl ?: 0).coerceIn(0, 8),
                ordered = true,
                numId = "ilfo-$ilfo"
            )
            listItems += marker to listOf(BlockNode.Paragraph(inlines, style))
            return
        }
        flushList()
        if (inlines.isNotEmpty() || eff.dyaBefore != null || eff.dyaAfter != null) {
            blocks += BlockNode.Paragraph(inlines, style)
        }
    }

    /** Handles a paragraph/table cell terminator from the character stream. */
    fun onParagraphEnd(c: Char, pap: EffectivePap, inlines: List<InlineNode>) {
        val eff = pap.effective
        val inTable = eff.inTable == true || eff.ttp == true
        if (inTable) {
            val inner = (eff.itap ?: 1) > 1 || eff.innerCell == true || eff.innerTtp == true
            if (inlines.isNotEmpty()) {
                cell.blocks += BlockNode.Paragraph(inlines, tableAssembler.paragraphStyle(eff))
            }
            if (!inner && c == '\u0007') {
                // Cell mark: close current cell; TTP also closes the row.
                val cellBlocks = cell.take()
                rowCells += if (cellBlocks.isEmpty()) {
                    listOf(BlockNode.Paragraph(emptyList()))
                } else cellBlocks
                if (eff.ttp == true) {
                    rows += DocRow(rowCells.toList(), eff.tap)
                    rowCells.clear()
                }
            }
        } else {
            flushTable()
            flushList()
            emitParagraph(pap, inlines)
        }
    }

    /** Flushes any pending table/list state and returns the assembled blocks. */
    fun finish(): List<BlockNode> {
        flushTable()
        flushList()
        return blocks
    }

    companion object {
        private const val ILFO_SUPPRESS = 0xF801
    }
}
