package com.tosin.docprocessor.ui.editor.renderer

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

/**
 * Commands behind the table options menu. Each lambda maps to one
 * `EditorViewModel` command; the menu itself owns only its expanded state.
 */
public data class TableContextMenuActions(
    /** Insert a row above (`true`) or below (`false`) the active row. */
    val onInsertRow: (atBeginning: Boolean) -> Unit,
    /** Insert a column left (`true`) or right (`false`) of the active column. */
    val onInsertColumn: (atBeginning: Boolean) -> Unit,
    /** Delete the active row. */
    val onDeleteRow: () -> Unit,
    /** Delete the active column. */
    val onDeleteColumn: () -> Unit,
    /** Merge the selected cells horizontally. */
    val onMergeHorizontally: () -> Unit,
    /** Merge the selected cells vertically. */
    val onMergeVertically: () -> Unit,
    /** Split the active cell. */
    val onSplitCell: () -> Unit,
    /** Sort rows by the active column, ascending or descending. */
    val onSortRows: (ascending: Boolean) -> Unit,
    /** Align text inside the active cell(s). */
    val onSetCellAlignment: (com.tosin.docprocessor.domain.document.model.style.TextAlignment) -> Unit,
    /** Toggle text wrapping inside the active cell(s). */
    val onSetCellTextWrap: (nowrap: Boolean) -> Unit,
    /** Align the table on the page. */
    val onSetTableAlignment: (com.tosin.docprocessor.domain.document.model.style.TextAlignment) -> Unit,
    /** Change the table's anchor/float behaviour. */
    val onSetTableAnchorKind: (com.tosin.docprocessor.domain.document.model.style.TableAnchorKind) -> Unit
)

/**
 * Table options button and dropdown for the mobile renderer.
 *
 * All commands are supplied by [actions]; the active cell used by sort is
 * resolved by the caller at click time, so no transient state is copied here.
 */
@Composable
public fun TableElementContextMenu(
    actions: TableContextMenuActions,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val close = { expanded = false }

    Box(modifier = modifier) {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Default.TableChart, contentDescription = "Table options")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = close) {
            MenuAction("Insert row above", close) { actions.onInsertRow(true) }
            MenuAction("Insert row below", close) { actions.onInsertRow(false) }
            MenuAction("Insert column left", close) { actions.onInsertColumn(true) }
            MenuAction("Insert column right", close) { actions.onInsertColumn(false) }
            MenuAction("Delete row", close, actions.onDeleteRow)
            MenuAction("Delete column", close, actions.onDeleteColumn)
            HorizontalDivider()
            MenuAction("Merge cells horizontally", close, actions.onMergeHorizontally)
            MenuAction("Merge cells vertically", close, actions.onMergeVertically)
            MenuAction("Split cell", close, actions.onSplitCell)
            HorizontalDivider()
            MenuAction("Sort rows A→Z", close) { actions.onSortRows(true) }
            MenuAction("Sort rows Z→A", close) { actions.onSortRows(false) }
            HorizontalDivider()
            MenuAction("Cell align left", close) {
                actions.onSetCellAlignment(com.tosin.docprocessor.domain.document.model.style.TextAlignment.START)
            }
            MenuAction("Cell align center", close) {
                actions.onSetCellAlignment(com.tosin.docprocessor.domain.document.model.style.TextAlignment.CENTER)
            }
            MenuAction("Cell align right", close) {
                actions.onSetCellAlignment(com.tosin.docprocessor.domain.document.model.style.TextAlignment.END)
            }
            MenuAction("No text wrap", close) { actions.onSetCellTextWrap(true) }
            MenuAction("Auto text wrap", close) { actions.onSetCellTextWrap(false) }
            HorizontalDivider()
            MenuAction("Table align left", close) {
                actions.onSetTableAlignment(com.tosin.docprocessor.domain.document.model.style.TextAlignment.START)
            }
            MenuAction("Table align center", close) {
                actions.onSetTableAlignment(com.tosin.docprocessor.domain.document.model.style.TextAlignment.CENTER)
            }
            MenuAction("Table align right", close) {
                actions.onSetTableAlignment(com.tosin.docprocessor.domain.document.model.style.TextAlignment.END)
            }
            HorizontalDivider()
            MenuAction("Anchor: inline", close) {
                actions.onSetTableAnchorKind(com.tosin.docprocessor.domain.document.model.style.TableAnchorKind.INLINE)
            }
            MenuAction("Float left", close) {
                actions.onSetTableAnchorKind(com.tosin.docprocessor.domain.document.model.style.TableAnchorKind.FLOAT_LEFT)
            }
            MenuAction("Float right", close) {
                actions.onSetTableAnchorKind(com.tosin.docprocessor.domain.document.model.style.TableAnchorKind.FLOAT_RIGHT)
            }
            MenuAction("Absolute position", close) {
                actions.onSetTableAnchorKind(com.tosin.docprocessor.domain.document.model.style.TableAnchorKind.ABSOLUTE)
            }
        }
    }
}

/** A menu item that dismisses the menu before invoking its command. */
@Composable
private fun MenuAction(label: String, onDismiss: () -> Unit, action: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label) },
        onClick = {
            onDismiss()
            action()
        }
    )
}
