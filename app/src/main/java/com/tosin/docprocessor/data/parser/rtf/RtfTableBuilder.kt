package com.tosin.docprocessor.data.parser.rtf

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.Units

// ---------------------------------------------------------------------------------------------
// Table builder (data holder; FlowBuilder drives the lifecycle)
// ---------------------------------------------------------------------------------------------

internal class TableBuilder {
    val rows = mutableListOf<BlockNode.TableRow>()
    var cells = mutableListOf<BlockNode.TableCell>()
    private var cellX = mutableListOf<Int>()
    var cellAcc = ParaAcc()
    var cellParagraphs = mutableListOf<BlockNode>()
    var expectingCell = true
        private set

    fun startRow() {
        cells = mutableListOf()
        cellX = mutableListOf()
        cellParagraphs = mutableListOf()
        cellAcc = ParaAcc()
        expectingCell = true
    }

    fun markRowEnded() {
        expectingCell = false
    }

    fun hasContent(): Boolean =
        !cellAcc.isEmpty() || cellParagraphs.isNotEmpty() || cells.isNotEmpty()

    fun addCellX(twips: Int) {
        cellX += twips
    }

    /** Column width in points for cell [index], from `\cellx` positions (twips). */
    fun cellWidth(index: Int): Double? {
        val sorted = cellX.sorted()
        if (sorted.isEmpty()) return null
        val pos = sorted.getOrNull(index) ?: return null
        val prev = if (index > 0) sorted.getOrNull(index - 1) ?: 0 else 0
        return Units.twipsToPoints(pos - prev)
    }

    fun gridColumns(): List<Double?> {
        val sorted = cellX.sorted()
        if (sorted.isEmpty()) return emptyList()
        val widths = mutableListOf<Double?>()
        var prev = 0
        sorted.forEach { pos ->
            widths += Units.twipsToPoints(pos - prev)
            prev = pos
        }
        return widths
    }
}
