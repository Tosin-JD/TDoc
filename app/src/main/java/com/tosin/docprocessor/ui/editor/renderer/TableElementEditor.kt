package com.tosin.docprocessor.ui.editor.renderer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.typography.TypographyMode
import com.tosin.docprocessor.ui.components.TableWidget

/**
 * Editable/read-only view of one table. Structural commands live in
 * [TableElementContextMenu]; cell text is edited on the native input surface
 * mounted for the active cell ([TableCellNativeEditor]).
 *
 * @param activeCell grid coordinates of the cell currently being edited, or
 *   null when no cell owns the IME.
 * @param onActivateCell raised when the user taps a cell; the caller makes it
 *   [activeCell] so the native host mounts over it.
 * @param onCellTextChange commits new plain text for a cell.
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
    onMoveCell: (rowDelta: Int, columnDelta: Int) -> Unit = { _, _ -> }
) {
    Box(modifier = modifier) {
        val cell = activeCell?.takeIf { isEditable }
        TableWidget(
            table = table,
            showGridlines = showGridlines,
            isEditable = isEditable,
            typographyMode = typographyMode,
            activeCell = cell,
            nativeCellEditor = if (cell != null) {
                { row, column ->
                    // The native host replaces only the active cell's painted
                    // text, so the grid geometry and every other cell stay as
                    // rendered while one IME target owns the caret.
                    TableCellNativeEditor(
                        table = table,
                        row = row,
                        column = column,
                        onActivate = { onSelectCell(row, column) },
                        onTextChange = { text ->
                            onCellEdit(row, column, AnnotatedString(text))
                        },
                        onMoveCell = onMoveCell
                    )
                }
            } else {
                null
            },
            onCellEdit = { row, col, content ->
                // Tapping a cell only activates it; text arrives from the
                // native host.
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
