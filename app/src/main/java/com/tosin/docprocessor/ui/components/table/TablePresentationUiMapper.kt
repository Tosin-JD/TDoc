package com.tosin.docprocessor.ui.components.table

import androidx.compose.ui.graphics.Color
import com.tosin.docprocessor.domain.document.model.style.VerticalCellAlign
import com.tosin.docprocessor.domain.editor.TableCellEditPolicy
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.rendering.table.TableCellPresentation
import com.tosin.docprocessor.domain.rendering.table.TablePresentation
import com.tosin.docprocessor.ui.components.table.model.TableCellUi
import com.tosin.docprocessor.ui.components.table.model.TableRowUi
import com.tosin.docprocessor.ui.components.table.model.TableUiModel

/**
 * Faithful projection of a resolved [TablePresentation] into UI cells:
 * document-authored shading, borders, margins, spans and alignment are kept
 * as-is, with only editability derived from the document element.
 */
internal object TablePresentationUiMapper {

    fun map(table: DocumentElement.Table, presentation: TablePresentation): TableUiModel {
        if (presentation.isEmpty) {
            return TableUiModel(columnCount = 0, rows = emptyList(), columnWeights = emptyList())
        }
        val columnCount = presentation.columnCount
        val rows = presentation.rows.mapIndexed { rowIndex, row ->
            TableRowUi(
                cells = row.cells.mapIndexed { column, cell ->
                    cell.toUi(plainRow = null).let { ui ->
                        if (ui.isCovered) ui
                        else ui.copy(
                            isCellEditable = TableCellEditPolicy.isEditableGridCell(
                                table, rowIndex, column
                            )
                        )
                    }
                },
                isHeader = row.isHeader
            )
        }
        return TableUiModel(
            columnCount = columnCount,
            rows = rows,
            columnWeights = TableColumnWeightResolver.presentationWeights(presentation),
            tableBackground = parseColor(presentation.shading?.fill),
            tableBackgroundSource = presentation.shading?.fill,
            outerBorders = null,
            isStriped = false,
            sourceWidthsPt = presentation.gridColumnWidthsPt.mapNotNull { it?.toFloat() },
            preferredWidthPt = presentation.widthPoints?.toFloat(),
            tableAlignment = presentation.alignment.toCellAlignment()
        )
    }

    private fun TableCellPresentation.toUi(plainRow: List<String>?): TableCellUi {
        val text = spans.joinToString("") { it.text }
        return TableCellUi(
            text = text,
            alignment = horizontalAlign.toCellAlignment(),
            colSpan = colSpan.coerceAtLeast(1),
            rowSpan = rowSpan.coerceAtLeast(1),
            isCovered = isCovered,
            backgroundColor = shading?.fill?.let(::parseColor) ?: Color.Transparent,
            backgroundColorSource = shading?.fill,
            spans = spans,
            borders = paintBorders,
            paintBordersResolved = true,
            margins = margins,
            verticalAlignment = verticalAlign ?: VerticalCellAlign.TOP
        )
    }
}
