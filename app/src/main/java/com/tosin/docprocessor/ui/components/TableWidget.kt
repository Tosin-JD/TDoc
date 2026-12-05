package com.tosin.docprocessor.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.AnnotatedString
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.typography.TypographyMode
import com.tosin.docprocessor.ui.components.table.TableUiMapper
import com.tosin.docprocessor.ui.components.table.model.TableCellUi

/**
 * Convenience overload for callers that still hold a [DocumentElement.Table].
 * The mapping/normalization is delegated to [TableUiMapper].
 */
@Composable
public fun TableWidget(
    table: DocumentElement.Table,
    showGridlines: Boolean = true,
    isEditable: Boolean = false,
    onCellEdit: ((row: Int, col: Int, content: AnnotatedString) -> Unit)? = null,
    typographyMode: TypographyMode = TypographyMode.PRINT,
    /** Grid coordinates of the cell whose text is being edited in place. */
    activeCell: Pair<Int, Int>? = null,
    /** Composes the editor for the active cell. */
    cellEditor: (@Composable (row: Int, column: Int) -> Unit)? = null,
    /** Index of the table in `documentElements` for surface document order. */
    elementIndex: Int? = null
) {
    val mapper = remember { TableUiMapper() }
    val model = remember(table) { mapper.map(table) }
    DocumentTable(
        model = model,
        showGridlines = showGridlines,
        isEditable = isEditable,
        onCellEdit = onCellEdit,
        typographyMode = typographyMode,
        activeCell = activeCell,
        cellEditor = cellEditor,
        tableId = table.id,
        elementIndex = elementIndex
    )
}

/** Points (1/72in) to dp (1/160in): dp = pt * 160 / 72. */
internal fun pointsToDp(points: Double): Float = (points * 160.0 / 72.0).toFloat()

/** One visible (non-covered) grid cell with its source row/column indices. */
internal data class CellPlacement(
    val rowIndex: Int,
    val columnIndex: Int,
    val cell: TableCellUi
)
