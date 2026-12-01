package com.tosin.docprocessor.data.parser.doc

import com.tosin.docprocessor.data.parser.doc.DocSprm.PapDelta
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.style.CellStyle
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.TableStyle
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.document.model.style.VerticalMerge

/**
 * Projects resolved DOC properties into paragraph and table block styles,
 * including TAP-driven grid spans, vertical merges and column boundaries.
 */
internal class DocTableAssembler {

    /** Maps effective PAP properties to a [ParagraphStyle]. */
    fun paragraphStyle(eff: PapDelta): ParagraphStyle {
        val align = when (eff.jc) {
            0 -> TextAlignment.START
            1 -> TextAlignment.CENTER
            2 -> TextAlignment.END
            3 -> TextAlignment.JUSTIFIED
            else -> null
        }
        val left1 = eff.dxaLeft1
        return ParagraphStyle(
            alignment = align,
            indentationStartPoints = eff.dxaLeft?.let { it / 20.0 },
            indentationEndPoints = eff.dxaRight?.let { it / 20.0 },
            firstLineIndentPoints = left1?.takeIf { it > 0 }?.let { it / 20.0 },
            hangingIndentPoints = left1?.takeIf { it < 0 }?.let { -it / 20.0 },
            spaceBeforePoints = eff.dyaBefore?.let { it / 20.0 },
            spaceAfterPoints = eff.dyaAfter?.let { it / 20.0 },
            keepNext = eff.keepNext,
            keepLines = eff.keepLines,
            pageBreakBefore = eff.pageBreakBefore,
            widowControl = eff.widowControl,
            outlineLevel = eff.outlineLevel
        )
    }

    /** Builds a table block from accumulated rows and their TAP properties. */
    fun buildTable(rows: List<DocRow>): BlockNode.Table {
        val tableRows = ArrayList<BlockNode.TableRow>()
        var pendingVMerge = HashMap<Int, VerticalMerge>()
        for (row in rows) {
            val cells = ArrayList<BlockNode.TableCell>()
            row.cells.forEachIndexed { cellIdx, cellBlocks ->
                val tapCell = row.tap?.cells?.getOrNull(cellIdx)
                var gridSpan = 1
                var vm = VerticalMerge.NONE
                if (tapCell != null) {
                    if (tapCell.horzCont) {
                        // Horizontal continuation folds into the previous cell.
                        val prev = cells.lastOrNull()
                        if (prev != null) {
                            cells[cells.lastIndex] = prev.copy(
                                blocks = prev.blocks,
                                style = prev.style.copy(gridSpan = prev.style.gridSpan + 1)
                            )
                            return@forEachIndexed
                        }
                    }
                    gridSpan = if (tapCell.horzFirst) row.tap.cells.count { it.horzCont } + 1 else 1
                    vm = when {
                        tapCell.vertRestart -> VerticalMerge.RESTART
                        tapCell.vertCont -> VerticalMerge.CONTINUE
                        else -> VerticalMerge.NONE
                    }
                }
                cells += BlockNode.TableCell(
                    blocks = if (cellBlocks.isEmpty()) listOf(BlockNode.Paragraph(emptyList())) else cellBlocks,
                    style = CellStyle(gridSpan = gridSpan, verticalMerge = vm)
                )
            }
            tableRows += BlockNode.TableRow(cells = cells, isHeader = row.tap?.header == true)
        }
        // Column grid from first row's TAP boundaries when available.
        val grid = rows.firstNotNullOfOrNull { it.tap?.boundaries }
            ?.map { (it / 20.0) }
        return BlockNode.Table(
            style = TableStyle(),
            gridColumns = grid ?: emptyList(),
            rows = tableRows
        )
    }
}
