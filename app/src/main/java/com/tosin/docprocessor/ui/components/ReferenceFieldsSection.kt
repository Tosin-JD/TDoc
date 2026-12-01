package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.document.FieldNodePolicy

/** Field list with lock and edit actions (WF-L4/L5). */
@Composable
internal fun FieldList(
    documentKey: Any?,
    onDescribeFields: () -> List<FieldNodePolicy.FieldDescriptor>,
    onOpenEditor: (Int) -> Unit,
    onSetLocked: (Int, Boolean) -> Unit,
    onUpdateAll: () -> Unit
) {
    val fields = remember(documentKey) { onDescribeFields() }
    if (fields.isEmpty()) {
        Text("This document has no fields.", style = MaterialTheme.typography.bodyMedium)
    }
    fields.forEach { descriptor ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "${descriptor.ordinal + 1}. ${descriptor.kind ?: "field"}",
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    descriptor.instruction.ifBlank { "(no instruction)" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = { onOpenEditor(descriptor.ordinal) }) {
                Text("Edit")
            }
            TextButton(onClick = { onSetLocked(descriptor.ordinal, !descriptor.locked) }) {
                Text(if (descriptor.locked) "Unlock" else "Lock")
            }
        }
    }
    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
    TextButton(onClick = onUpdateAll, modifier = Modifier.fillMaxWidth()) {
        Text("Update all fields")
    }
}

/** Field-code draft editor with shading and lock controls. */
@Composable
internal fun FieldCodeEditor(
    documentKey: Any?,
    ordinal: Int,
    draft: String,
    message: String?,
    onDraftChange: (String) -> Unit,
    onDescribeFields: () -> List<FieldNodePolicy.FieldDescriptor>,
    onApply: () -> Unit,
    onCancel: () -> Unit,
    onSetShading: (Int, String?) -> Unit,
    onSetLocked: (Int, Boolean) -> Unit
) {
    val descriptor = remember(documentKey) {
        onDescribeFields().firstOrNull { it.ordinal == ordinal }
    } ?: return
    OutlinedTextField(
        value = draft,
        onValueChange = onDraftChange,
        label = { Text("Field code (${descriptor.kind ?: "field"})") },
        supportingText = {
            message?.let { Text(it) }
                ?: Text("e.g. PAGE, DATE \\@ \"yyyy-MM-dd\", STYLEREF \"Heading 1\"")
        },
        isError = message != null,
        modifier = Modifier.fillMaxWidth()
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = onApply) { Text("Apply") }
        TextButton(onClick = onCancel) { Text("Cancel") }
    }
    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
    var shading by remember(ordinal) { mutableStateOf("") }
    OutlinedTextField(
        value = shading,
        onValueChange = { shading = it },
        label = { Text("Field shading (colour or blank)") },
        modifier = Modifier.fillMaxWidth()
    )
    Row {
        TextButton(onClick = { onSetShading(ordinal, shading.ifBlank { null }) }) {
            Text("Set shading")
        }
        TextButton(onClick = { onSetShading(ordinal, null) }) {
            Text("Clear")
        }
        Checkbox(
            checked = descriptor.locked,
            onCheckedChange = { onSetLocked(ordinal, it) }
        )
        Text("Locked", modifier = Modifier.align(Alignment.CenterVertically))
    }
}
