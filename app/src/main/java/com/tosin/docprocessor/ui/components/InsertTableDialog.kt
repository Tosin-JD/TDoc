package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding

/**
 * Insert-table dialog (WF-H11): picks row/column counts in
 * [MIN_TABLE_SIZE]..[MAX_TABLE_SIZE] and confirms via [onConfirm].
 */
@Composable
fun InsertTableDialog(
    onConfirm: (rowCount: Int, columnCount: Int, headerRow: Boolean) -> Unit,
    onDismiss: () -> Unit,
    minSize: Int = 1,
    maxSize: Int = 50,
    initialRows: Int = 2,
    initialColumns: Int = 2
) {
    var rowsText by remember { mutableStateOf(initialRows.toString()) }
    var columnsText by remember { mutableStateOf(initialColumns.toString()) }
    var headerRow by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun parse(): Pair<Int, Int>? {
        val rows = rowsText.trim().toIntOrNull()
        val columns = columnsText.trim().toIntOrNull()
        return if (rows != null && columns != null &&
            rows in minSize..maxSize && columns in minSize..maxSize
        ) {
            rows to columns
        } else {
            null
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Insert table") },
        text = {
            Column {
                Row {
                    OutlinedTextField(
                        value = rowsText,
                        onValueChange = {
                            rowsText = it.filter(Char::isDigit).take(3)
                            error = null
                        },
                        label = { Text("Rows") },
                        singleLine = true,
                        isError = error != null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = columnsText,
                        onValueChange = {
                            columnsText = it.filter(Char::isDigit).take(3)
                            error = null
                        },
                        label = { Text("Columns") },
                        singleLine = true,
                        isError = error != null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 8.dp)
                    )
                }
                Row(
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    androidx.compose.material3.Checkbox(
                        checked = headerRow,
                        onCheckedChange = { headerRow = it }
                    )
                    Text(
                        "Header row (repeat on each page)",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                error?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val dims = parse()
                if (dims != null) {
                    onConfirm(dims.first, dims.second, headerRow)
                } else {
                    error = "Enter whole numbers between $minSize and $maxSize"
                }
            }) { Text("Insert") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
