package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.editor.ParagraphStyleGalleryPolicy

/** Paragraph-style gallery launcher and picker dialog. */
@Composable
internal fun StyleSection(
    entries: List<ParagraphStyleGalleryPolicy.Entry>,
    currentStyleId: String?,
    onApplyStyle: (ParagraphStyleGalleryPolicy.Entry) -> Unit,
    onSaveStyle: (ParagraphStyleGalleryPolicy.Entry) -> Unit = {},
    onDeleteStyle: (String) -> Unit = {}
) {
    var expanded by remember { mutableStateOf(false) }
    var newStyleName by remember { mutableStateOf("") }
    ActionButton(
        label = entries.firstOrNull { it.id == currentStyleId }?.name ?: "Paragraph style",
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
    ) { expanded = true }
    if (expanded) {
        AlertDialog(
            onDismissRequest = { expanded = false },
            title = { Text("Paragraph style") },
            text = {
                Column {
                    OutlinedTextField(value = newStyleName, onValueChange = { newStyleName = it }, label = { Text("Style name to save") })
                    TextButton(onClick = {
                        val current = entries.firstOrNull { it.id == currentStyleId }
                        if (current != null && newStyleName.isNotBlank()) onSaveStyle(current.copy(id = newStyleName.trim().replace(' ', '_'), name = newStyleName.trim()))
                        newStyleName = ""
                    }) { Text("Create or update style from selection") }
                    LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                        items(entries) { entry ->
                            androidx.compose.foundation.layout.Row {
                                TextButton(onClick = { onApplyStyle(entry); expanded = false }) { Text(entry.name) }
                                if (!entry.id.equals("Normal", true) && !entry.id.startsWith("Heading", true))
                                    TextButton(onClick = { onDeleteStyle(entry.id) }) { Text("Delete") }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { expanded = false }) { Text("Close") } }
        )
    }
}
