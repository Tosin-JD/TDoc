package com.tosin.docprocessor.ui.editor.renderer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.tosin.docprocessor.domain.editor.TableCellEditPolicy
import com.tosin.docprocessor.domain.editor.TextSpanPolicy
import com.tosin.docprocessor.domain.model.DocumentElement

/**
 * Edits one table cell with a regular [ThumbTextField], so the cell gets the
 * same default caret, selection highlight and drag handles as every other
 * editable surface.
 *
 * Only the cell the user activated mounts this editor; every other cell stays
 * painted text. Commits go through the editor's rich mutation funnel
 * (`updateTableCell`), so a cell edit is never a direct projection write.
 */
@Composable
fun TableCellTextEditor(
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
    var value by remember(table.id, row, column) {
        mutableStateOf(TextFieldValue(text, selection = TextRange(text.length)))
    }

    // An external edit (undo, formatting) can change the cell text underneath
    // the caret; resync unless an IME composition is in flight.
    LaunchedEffect(text) {
        if (value.composition == null && value.text != text) {
            val caret = value.selection.end.coerceIn(0, text.length)
            value = TextFieldValue(text, selection = TextRange(caret))
        }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        ThumbTextField(
            value = value,
            onValueChange = { newValue ->
                value = newValue
                if (newValue.text != text) onTextChange(newValue.text)
            },
            modifier = Modifier.fillMaxWidth(),
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface
            ),
            cursorColor = MaterialTheme.colorScheme.primary,
            // Enter is a soft line break inside the cell, never a new paragraph.
            onEnterKey = { fieldValue ->
                val caret = fieldValue.selection.end.coerceIn(0, fieldValue.text.length)
                val inserted = fieldValue.text.substring(0, caret) + "\n" +
                        fieldValue.text.substring(caret)
                val updated = fieldValue.copy(
                    text = inserted,
                    selection = TextRange(caret + 1)
                )
                value = updated
                onTextChange(inserted)
                true
            },
            // Backspace at the cell start / Delete at its end move between cells
            // instead of merging unrelated text; anywhere else the field's own
            // delete (including range deletion) applies.
            onBoundaryDelete = { fieldValue, backward ->
                val caret = fieldValue.selection.end.coerceIn(0, fieldValue.text.length)
                val atBoundary = fieldValue.selection.collapsed &&
                        if (backward) caret == 0 else caret >= fieldValue.text.length
                if (!atBoundary) {
                    false
                } else {
                    onMoveCell(0, if (backward) -1 else 1)
                    true
                }
            },
            onFocusChanged = { hasFocus ->
                if (hasFocus) onActivate()
            }
        )
    }
}
