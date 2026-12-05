package com.tosin.docprocessor.ui.editor.renderer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.TextFieldValue
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.typography.TypographyMode
import com.tosin.docprocessor.ui.components.TableWidget

/**
 * Editable/read-only view of one table. Structural commands live in
 * [TableElementContextMenu]; cell text is edited in place by the active
 * cell's [TableCellTextEditor].
 *
 * @param activeCell grid coordinates of the cell currently being edited, or
 *   null when no cell owns the IME.
 * @param onActivateCell raised when the user taps a cell; the caller makes it
 *   [activeCell] so the cell editor mounts over it.
 * @param onCellEdit commits new plain text for a cell (activation path).
 * @param onCellTextChange commits the active cell field's full
 *   [TextFieldValue] (TODO10D D.4 — carries caret offset + IME composition).
 * @param onCellSelectionChange reports the active cell field's selection
 *   (TODO10D D.3).
 * @param onMoveCell moves the active cell by a grid step; returns false at
 *   the grid edge so the editor can escape the table (TODO10D D.6).
 * @param onExitTable escapes to the adjacent document element (grid edge).
 * @param elementIndex index of the table in `documentElements` (surface order).
 */
@Composable
public fun TableElementEditor(
    table: DocumentElement.Table,
    isEditable: Boolean,
    showGridlines: Boolean,
    onSelectCell: (row: Int, col: Int) -> Unit,
    onCellEdit: (row: Int, col: Int, content: AnnotatedString) -> Unit,
    menuActions: TableContextMenuActions,
    modifier: Modifier = Modifier,
    typographyMode: TypographyMode = TypographyMode.MOBILE_REFLOW,
    activeCell: Pair<Int, Int>? = null,
    onActivateCell: (row: Int, col: Int) -> Unit = { _, _ -> },
    onMoveCell: (rowDelta: Int, columnDelta: Int) -> Boolean = { _, _ -> false },
    onExitTable: (backward: Boolean) -> Unit = {},
    onCellTextChange: (row: Int, col: Int, value: TextFieldValue) -> Unit = { _, _, _ -> },
    onCellSelectionChange: (row: Int, col: Int, value: TextFieldValue) -> Unit = { _, _, _ -> },
    elementIndex: Int? = null
) {
    Box(modifier = modifier) {
        val cell = activeCell?.takeIf { isEditable }
        TableWidget(
            table = table,
            showGridlines = showGridlines,
            isEditable = isEditable,
            typographyMode = typographyMode,
            activeCell = cell,
            elementIndex = elementIndex,
            cellEditor = if (cell != null) {
                { row, column ->
                    // The cell editor replaces only the active cell's painted
                    // text, so the grid geometry and every other cell stay as
                    // rendered while one IME target owns the caret.
                    TableCellTextEditor(
                        table = table,
                        row = row,
                        column = column,
                        onActivate = { onSelectCell(row, column) },
                        onTextChange = { value -> onCellTextChange(row, column, value) },
                        onSelectionChange = { value -> onCellSelectionChange(row, column, value) },
                        onMoveCell = onMoveCell,
                        onExitTable = onExitTable,
                        elementIndex = elementIndex
                    )
                }
            } else {
                null
            },
            onCellEdit = { row, col, content ->
                // Tapping a cell only activates it; text arrives from the
                // cell editor.
                onSelectCell(row, col)
                onActivateCell(row, col)
                if (content.text != cellTextAt(table, row, col)) {
                    onCellEdit(row, col, content)
                }
            }
        )
        if (isEditable) {
            TableElementContextMenu(
                actions = menuActions,
                modifier = Modifier.align(Alignment.TopEnd)
            )
        }
    }
}

private fun cellTextAt(table: DocumentElement.Table, row: Int, column: Int): String =
    com.tosin.docprocessor.domain.editor.TableCellEditPolicy
        .spansForGridCell(table, row, column)
        ?.let(com.tosin.docprocessor.domain.editor.TextSpanPolicy::text)
        .orEmpty()
