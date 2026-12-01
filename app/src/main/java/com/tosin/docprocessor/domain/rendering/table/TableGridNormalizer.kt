package com.tosin.docprocessor.domain.rendering.table

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.style.VerticalMerge

/**
 * Grid normalization for rich tables.
 *
 * Places every logical cell on a dense grid, resolving `gridSpan` and `vMerge`
 * (RESTART/CONTINUE) into anchor spans and covered positions. Shared by the
 * presentation resolver so every consumer sees the same grid.
 */
internal object TableGridNormalizer {

    /** One logical cell anchored at a grid position, including its merged span. */
    class Anchor(
        val row: Int,
        val cellIndex: Int,
        val cell: BlockNode.TableCell,
        val col: Int,
        val colSpan: Int,
        var rowSpan: Int = 1,
        var covered: Boolean = false,
        /** Row in which [rowSpan] was last extended (dedupe multi-column continues). */
        var lastExtendedRow: Int = -1
    ) {
        val bottomRow: Int get() = row + rowSpan - 1
        val rightCol: Int get() = col + colSpan - 1
    }

    /**
     * Places every logical cell on the grid, resolving `gridSpan` and
     * `vMerge` (RESTART/CONTINUE) into anchor spans and covered positions.
     */
    fun placeAnchors(table: BlockNode.Table): List<Anchor> {
        val anchors = mutableListOf<Anchor>()
        // Start column of each cell per row (advancing by grid span).
        val startColumns = table.rows.map { row ->
            var column = 0
            row.cells.map { cell ->
                val start = column
                column += cell.style.gridSpan.coerceAtLeast(1)
                start
            }
        }
        val columnCount = maxOf(
            table.rows.maxOfOrNull { row -> row.cells.sumOf { it.style.gridSpan.coerceAtLeast(1) } } ?: 0,
            table.gridColumns.size,
            0
        )
        if (columnCount == 0) return emptyList()

        // occupancy[row][col] -> anchor covering that position (for neighbour lookups)
        val occupancy = List(table.rows.size) { arrayOfNulls<Anchor>(columnCount) }
        val active = mutableMapOf<Int, Anchor>()

        fun close(column: Int) {
            active.remove(column)
        }

        table.rows.forEachIndexed { rowIndex, row ->
            val seenColumns = mutableSetOf<Int>()
            row.cells.forEachIndexed { cellIndex, cell ->
                val col = startColumns[rowIndex].getOrElse(cellIndex) { seenColumns.size }
                if (col >= columnCount) {
                    seenColumns += col
                    return@forEachIndexed
                }
                val span = cell.style.gridSpan.coerceIn(1, columnCount - col)
                when (cell.style.verticalMerge) {
                    VerticalMerge.CONTINUE -> {
                        val anchor = active[col]
                        if (anchor != null && anchor.lastExtendedRow != rowIndex) {
                            anchor.rowSpan++
                            anchor.lastExtendedRow = rowIndex
                            val covered = Anchor(
                                row = rowIndex, cellIndex = cellIndex, cell = cell,
                                col = col, colSpan = span, covered = true
                            )
                            anchors += covered
                            mark(occupancy, rowIndex, col, span, anchor, columnCount)
                        } else {
                            // Orphaned continuation: render as an ordinary cell.
                            val orphan = Anchor(
                                row = rowIndex, cellIndex = cellIndex, cell = cell,
                                col = col, colSpan = span
                            )
                            anchors += orphan
                            mark(occupancy, rowIndex, col, span, orphan, columnCount)
                        }
                    }

                    VerticalMerge.RESTART -> {
                        close(col)
                        val anchor = Anchor(
                            row = rowIndex, cellIndex = cellIndex, cell = cell,
                            col = col, colSpan = span
                        )
                        anchors += anchor
                        active[col] = anchor
                        mark(occupancy, rowIndex, col, span, anchor, columnCount)
                    }

                    VerticalMerge.NONE -> {
                        close(col)
                        val anchor = Anchor(
                            row = rowIndex, cellIndex = cellIndex, cell = cell,
                            col = col, colSpan = span
                        )
                        anchors += anchor
                        mark(occupancy, rowIndex, col, span, anchor, columnCount)
                    }
                }
                seenColumns += col
            }
            // Columns no longer carrying a merge continuation close their span.
            active.keys.toList().filterNot { it in seenColumns }.forEach(::close)
        }
        return anchors
    }

    private fun mark(
        occupancy: List<Array<Anchor?>>,
        row: Int,
        col: Int,
        span: Int,
        anchor: Anchor,
        columnCount: Int
    ) {
        for (c in col until (col + span).coerceAtMost(columnCount)) {
            occupancy[row][c] = anchor
        }
    }

    /** Dense grid of anchors per (row, column); null = empty grid position. */
    fun buildGrid(
        anchors: List<Anchor>,
        rowCount: Int,
        columnCount: Int
    ): Array<Array<Anchor?>> {
        val grid = Array(rowCount) { arrayOfNulls<Anchor>(columnCount) }
        anchors.forEach { anchor ->
            for (r in anchor.row..anchor.bottomRow.coerceAtMost(rowCount - 1)) {
                for (c in anchor.col..anchor.rightCol.coerceAtMost(columnCount - 1)) {
                    grid[r][c] = anchor
                }
            }
        }
        return grid
    }
}
