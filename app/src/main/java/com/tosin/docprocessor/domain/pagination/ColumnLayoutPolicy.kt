package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.model.layout.PageDimensions
import kotlin.math.max

/**
 * Multi-column flow geometry (WF-J8).
 *
 * Columns occupy the body width (`printableWidth`) left-to-right. When
 * [PageDimensions.columnWidthsPt] is empty the width is split equally after
 * reserving [PageDimensions.columnSpacingPt] between columns; explicit widths
 * are scaled to fit the printable width.
 */
object ColumnLayoutPolicy {

    data class Column(val index: Int, val leftPt: Float, val widthPt: Float)

    /** Ordered column rects for the current page body; empty when single-column. */
    fun columns(dimensions: PageDimensions): List<Column> {
        val count = dimensions.columnCount.coerceAtLeast(1)
        if (count <= 1) return emptyList()
        val totalWidth = dimensions.printableWidth
        val spacing = dimensions.columnSpacingPt.coerceAtLeast(0f)
        val widths = resolveWidths(dimensions, count, totalWidth, spacing)
        val columns = mutableListOf<Column>()
        var left = dimensions.marginLeft
        widths.forEachIndexed { index, width ->
            columns += Column(index, left, width)
            left += width + spacing
        }
        return columns
    }

    /**
     * A [PageDimensions] whose body flow is restricted to column [index].
     * `printableWidth` becomes the column width and `marginLeft` the column's
     * left edge, so all existing measure/bounds code works unchanged. Vertical
     * metrics (bodyTop/bodyBottom/header/footer rects) are irrelevant for body
     * flow and intentionally keep page-level values.
     */
    fun flowDimensions(dimensions: PageDimensions, index: Int): PageDimensions {
        val cols = columns(dimensions)
        if (cols.isEmpty()) return dimensions
        val column = cols.getOrNull(index.coerceIn(0, cols.lastIndex)) ?: return dimensions
        // printableWidth = width - marginLeft - marginRight must equal column width.
        return dimensions.copy(
            width = column.leftPt + column.widthPt + dimensions.marginRight,
            marginLeft = column.leftPt
        )
    }

    private fun resolveWidths(
        dimensions: PageDimensions,
        count: Int,
        totalWidth: Float,
        spacing: Float
    ): List<Float> {
        val explicit = dimensions.columnWidthsPt
        if (explicit.size == count && explicit.all { it > 0f }) {
            val scale = (totalWidth - spacing * (count - 1)) / explicit.sum()
            return explicit.map { max(it * scale, 1f) }
        }
        val available = (totalWidth - spacing * (count - 1)).coerceAtLeast(count.toFloat())
        val base = available / count
        return List(count) { base }
    }
}
