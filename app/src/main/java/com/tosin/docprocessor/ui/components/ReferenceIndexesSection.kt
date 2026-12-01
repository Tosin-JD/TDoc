package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.tosin.docprocessor.domain.document.model.IndexEntry
import com.tosin.docprocessor.domain.document.model.IndexKind

/** TOC, tables/figures, alphabetical index and bibliography actions (WF-L6–L10/L16). */
@Composable
internal fun IndexesSection(
    documentKey: Any?,
    onDescribeIndexEntries: () -> List<IndexEntry>,
    onInsertTableOfContents: () -> Unit,
    onUpdateTableOfContents: () -> Unit,
    onInsertTableOf: (IndexKind) -> Unit,
    onToggleIndexMark: (String?) -> Unit,
    onUpdateIndex: () -> Unit,
    onUpdateBibliography: () -> Unit
) {
    SectionLabel("Table of contents", color = MaterialTheme.colorScheme.onSurface, startPadding = 0.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = onInsertTableOfContents) { Text("Insert") }
        TextButton(onClick = onUpdateTableOfContents) { Text("Update") }
    }
    SectionLabel(
        "Tables of figures / tables / equations",
        color = MaterialTheme.colorScheme.onSurface,
        startPadding = 0.dp
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { onInsertTableOf(IndexKind.TABLE_OF_FIGURES) }) {
            Text("Figures")
        }
        TextButton(onClick = { onInsertTableOf(IndexKind.TABLE_OF_TABLES) }) {
            Text("Tables")
        }
        TextButton(onClick = { onInsertTableOf(IndexKind.TABLE_OF_EQUATIONS) }) {
            Text("Equations")
        }
    }
    SectionLabel("Alphabetical index", color = MaterialTheme.colorScheme.onSurface, startPadding = 0.dp)
    var indexEntry by remember { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = indexEntry,
            onValueChange = { indexEntry = it },
            label = { Text("Entry (uses selection when blank)") },
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = {
            onToggleIndexMark(indexEntry.ifBlank { null })
            indexEntry = ""
        }) { Text("Mark") }
    }
    val entries = remember(documentKey) { onDescribeIndexEntries() }
    entries.forEach { entry ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(entry.text, modifier = Modifier.weight(1f))
            TextButton(onClick = { onToggleIndexMark(entry.text) }) { Text("Unmark") }
        }
    }
    TextButton(onClick = onUpdateIndex, modifier = Modifier.fillMaxWidth()) {
        Text("Update index")
    }
    SectionLabel("Bibliography", color = MaterialTheme.colorScheme.onSurface, startPadding = 0.dp)
    TextButton(onClick = onUpdateBibliography, modifier = Modifier.fillMaxWidth()) {
        Text("Update bibliography")
    }
}
