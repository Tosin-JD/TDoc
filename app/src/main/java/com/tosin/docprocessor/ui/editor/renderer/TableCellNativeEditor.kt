package com.tosin.docprocessor.ui.editor.renderer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.tosin.docprocessor.domain.editor.DocumentAccessibilityPolicy
import com.tosin.docprocessor.domain.editor.TableCellEditPolicy
import com.tosin.docprocessor.domain.editor.TextSpanPolicy
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.ui.editor.input.NativeDocumentEditHost

/**
 * P5-T04 / P5-T09: edits one table cell on the *native* document input surface
 * instead of a Compose text field.
 *
 * Every cell still renders as painted text
 * ([com.tosin.docprocessor.ui.components.CellText]); only the cell the user
 * activated mounts this host, which owns the IME caret for that cell. Commits
 * go through the editor's rich mutation funnel (`updateTableCell`), so a cell
 * edit is never a direct projection write.
 */
@Composable
fun TableCellNativeEditor(
    table: DocumentElement.Table,
    row: Int,
    column: Int,
    onActivate: () -> Unit,
    onTextChange: (String) -> Unit,
    onMoveCell: (rowDelta: Int, columnDelta: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val text = TableCellEditPolicy.spansForGridCell(table, row, column)
        ?.let(TextSpanPolicy::text)
        .orEmpty()
    var caret by remember(table.id, row, column) { mutableStateOf(text.length) }

    // An external edit (undo, formatting) can shorten the cell text underneath
    // the caret.
    LaunchedEffect(text) {
        if (caret > text.length) caret = text.length
    }

    Box(modifier = modifier.fillMaxWidth()) {
        NativeDocumentEditHost(
            elementId = "${table.id}:$row:$column",
            text = text,
            selectionStart = caret,
            selectionEnd = caret,
            isActive = true,
            onActivate = onActivate,
            onTextChange = { previous, updated, _, end, _ ->
                caret = end.coerceIn(0, updated.length)
                if (updated != previous) onTextChange(updated)
            },
            onSelectionChange = { start, end -> caret = end.coerceAtLeast(start) },
            // Enter is a soft line break inside the cell, never a new paragraph.
            onEnter = { offset ->
                val safe = offset.coerceIn(0, text.length)
                onTextChange(text.substring(0, safe) + "\n" + text.substring(safe))
                caret = safe + 1
            },
            // Backspace at the cell start / Delete at its end move between cells
            // instead of merging unrelated text.
            onBoundaryDelete = { backward ->
                if (backward && (caret == 0 || text.isEmpty())) {
                    onMoveCell(0, -1)
                } else if (!backward && caret >= text.length) {
                    onMoveCell(0, 1)
                } else {
                    val from = if (backward) (caret - 1) else caret
                    val to = if (backward) caret else (caret + 1)
                    if (from in 0..text.length && to in 0..text.length && from != to) {
                        onTextChange(text.removeRange(from.coerceAtMost(text.length), to.coerceAtMost(text.length)))
                        caret = from.coerceIn(0, text.length)
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            contentDescription = DocumentAccessibilityPolicy.tableCellDescription(
                row = row,
                column = column,
                text = text,
                rowSpan = richCell(table, row, column)?.rowSpan ?: 1,
                columnSpan = richCell(table, row, column)?.colSpan ?: 1
            )
        )
    }
}

private fun richCell(table: DocumentElement.Table, row: Int, column: Int) =
    TableCellEditPolicy.effectiveRichRows(table).getOrNull(row)?.getOrNull(column)
