package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.model.DocumentElement

/** Pure table column width resolution (authored grid first, then heuristic). */
internal object TableColumnWidthCalculator {

    fun columnCount(element: DocumentElement.Table): Int {
        val richColumns = element.richRows.maxOfOrNull { row ->
            row.sumOf { it.colSpan.coerceAtLeast(1) }
        } ?: 0
        val plainColumns = element.rows.maxOfOrNull { it.size } ?: 0
        return maxOf(richColumns, plainColumns, element.gridColumnWidthsPt.size, 1)
    }

    fun resolve(
        element: DocumentElement.Table,
        targetWidthPt: Float,
        columnCount: Int
    ): List<Float> {
        val grid = element.gridColumnWidthsPt
        return if (grid.size == columnCount && grid.sum() > 0f) {
            val scale = targetWidthPt / grid.sum()
            allocate(grid.map { it * scale }, targetWidthPt)
        } else {
            calculate(element, targetWidthPt, columnCount)
        }
    }

    /**
     * Autofit resolution (`w:tblLayout` absent or `autofit`, WF-T3): columns
     * take the widest of their measured content width, authored grid width and
     * the minimum column width. The table only shrinks to content — widths
     * scale down proportionally when the preferred total exceeds
     * [maxWidthPt].
     */
    fun resolveAutofit(
        element: DocumentElement.Table,
        maxWidthPt: Float,
        columnCount: Int,
        contentWidthsPt: List<Float>
    ): List<Float> {
        if (columnCount <= 0) return emptyList()
        if (columnCount == 1) {
            return listOf(preferredWidth(0, contentWidthsPt).coerceAtMost(maxWidthPt))
        }
        val grid = element.gridColumnWidthsPt
        val preferred = (0 until columnCount).map { column ->
            val gridWidth = grid.getOrNull(column)?.takeIf { it > 0f } ?: 0f
            maxOf(preferredWidth(column, contentWidthsPt), gridWidth)
        }
        val total = preferred.sum()
        return if (total <= maxWidthPt) preferred else allocate(preferred, maxWidthPt)
    }

    private fun preferredWidth(
        column: Int,
        contentWidthsPt: List<Float>
    ): Float = maxOf(
        contentWidthsPt.getOrNull(column) ?: 0f,
        PrintPaginationConstants.MIN_TABLE_COLUMN_WIDTH_PT
    )

    private fun calculate(
        element: DocumentElement.Table,
        totalWidthPt: Float,
        columnCount: Int
    ): List<Float> {
        if (columnCount == 1) return listOf(totalWidthPt)

        val rawWeights = MutableList(columnCount) { 1f }
        element.rows.forEach { row ->
            repeat(columnCount) { columnIndex ->
                val text = row.getOrNull(columnIndex).orEmpty()
                rawWeights[columnIndex] = maxOf(rawWeights[columnIndex], estimateWeight(text))
            }
        }
        element.richRows.forEach { row ->
            var column = 0
            row.forEach { cell ->
                val span = cell.colSpan.coerceAtLeast(1)
                val weight = estimateWeight(cell.spans.joinToString("") { it.text }) / span
                for (offset in 0 until span) {
                    val index = column + offset
                    if (index in 0 until columnCount) {
                        rawWeights[index] = maxOf(rawWeights[index], weight)
                    }
                }
                column += span
            }
        }
        return allocate(rawWeights, totalWidthPt)
    }

    private fun allocate(weights: List<Float>, totalWidthPt: Float): List<Float> {
        if (weights.isEmpty()) return emptyList()
        val minimum = PrintPaginationConstants.MIN_TABLE_COLUMN_WIDTH_PT
            .coerceAtMost(totalWidthPt / weights.size)
        val weightSum = weights.sum().takeIf { it > 0f } ?: weights.size.toFloat()
        val remaining = (totalWidthPt - minimum * weights.size).coerceAtLeast(0f)
        val widths = weights.map { minimum + remaining * (it.coerceAtLeast(0f) / weightSum) }.toMutableList()
        widths[widths.lastIndex] += totalWidthPt - widths.sum()
        return widths
    }

    private fun estimateWeight(text: String): Float {
        val longestSegment = text.lineSequence().map { it.trim().length }.maxOrNull()
            ?.coerceAtLeast(1) ?: 1
        return (longestSegment / 8f).coerceIn(1f, PrintPaginationConstants.MAX_TABLE_COLUMN_WEIGHT)
    }
}
