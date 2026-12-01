package com.tosin.docprocessor.ui.components.table

import com.tosin.docprocessor.data.parser.internal.models.RichTableCell
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.rendering.table.TablePresentation

/**
 * Shared column weight estimation for both table mapping paths. Explicit grid
 * widths win; otherwise each column is estimated from the longest text line,
 * clamped to [MIN_COLUMN_WEIGHT]..[MAX_COLUMN_WEIGHT].
 */
internal object TableColumnWeightResolver {

    fun presentationWeights(presentation: TablePresentation): List<Float> {
        val columnCount = presentation.columnCount
        val grid = presentation.gridColumnWidthsPt
        if (grid.size == columnCount && grid.all { it != null } && grid.sumOf { it!! } > 0.0) {
            return grid.map { it!!.toFloat().coerceAtLeast(1f) }
        }
        val weights = MutableList(columnCount) { MIN_COLUMN_WEIGHT }
        presentation.rows.forEach { row ->
            row.cells.forEach { cell ->
                if (cell.isCovered) return@forEach
                val weight = estimateWeight(cell.spans.joinToString("") { it.text })
                for (offset in 0 until cell.colSpan.coerceAtLeast(1)) {
                    val index = cell.columnIndex + offset
                    if (index in weights.indices) {
                        weights[index] = maxOf(weights[index], weight)
                    }
                }
            }
        }
        return weights
    }

    fun legacyWeights(
        table: DocumentElement.Table,
        richRows: List<List<RichTableCell>>?,
        columnCount: Int
    ): List<Float> {
        val grid = table.gridColumnWidthsPt
        if (grid.size == columnCount && grid.sum() > 0f) {
            return grid.map { it.coerceAtLeast(1f) }
        }

        val weights = MutableList(columnCount) { MIN_COLUMN_WEIGHT }
        table.rows.forEach { row ->
            row.forEachIndexed { column, text ->
                if (column < columnCount) {
                    weights[column] = maxOf(weights[column], estimateWeight(text))
                }
            }
        }
        richRows?.forEach { row ->
            var column = 0
            row.forEach { cell ->
                val span = cell.colSpan.coerceAtLeast(1)
                val weight = estimateWeight(cell.spans.joinToString("") { it.text })
                for (offset in 0 until span) {
                    val index = column + offset
                    if (index in 0 until columnCount) {
                        weights[index] = maxOf(weights[index], weight)
                    }
                }
                column += span
            }
        }
        return weights
    }

    private fun estimateWeight(text: String): Float {
        val longest = text
            .lineSequence()
            .maxOfOrNull { it.trim().length }
            ?.coerceAtLeast(1)
            ?: 1
        return (longest / CHARACTERS_PER_WEIGHT_UNIT).coerceIn(MIN_COLUMN_WEIGHT, MAX_COLUMN_WEIGHT)
    }

    private const val MIN_COLUMN_WEIGHT = 1f
    private const val MAX_COLUMN_WEIGHT = 8f
    private const val CHARACTERS_PER_WEIGHT_UNIT = 8f
}
