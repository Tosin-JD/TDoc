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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.mailmerge.MergeDataSource

/** Mail-merge field insertion and preview record controls (WF-L17). */
@Composable
internal fun MergeFieldSection(
    documentKey: Any?,
    dataSource: MergeDataSource?,
    selectedRecordIndex: Int,
    onDescribeDocumentNames: () -> List<String>,
    onDescribeDataSourceNames: () -> List<String>,
    onInsertMergeField: (String, String?) -> Unit,
    onApplyMergePreview: (Int) -> Unit,
    onClearMergePreview: () -> Unit
) {
    var fieldName by remember { mutableStateOf("") }
    var displayText by remember { mutableStateOf("") }
    OutlinedTextField(
        value = fieldName,
        onValueChange = { fieldName = it },
        label = { Text("Field name (e.g. FirstName)") },
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        value = displayText,
        onValueChange = { displayText = it },
        label = { Text("Display text (optional)") },
        modifier = Modifier.fillMaxWidth()
    )
    TextButton(onClick = {
        onInsertMergeField(fieldName, displayText.ifBlank { null })
    }) { Text("Insert merge field") }

    val names = remember(documentKey) {
        (onDescribeDocumentNames() + onDescribeDataSourceNames()).distinct()
    }
    if (names.isNotEmpty()) {
        SectionLabel(
            "Fields in document / data source",
            color = MaterialTheme.colorScheme.onSurface,
            startPadding = 0.dp
        )
        names.forEach { name ->
            TextButton(onClick = { onInsertMergeField(name, null) }) {
                Text(name)
            }
        }
    }

    if (dataSource != null) {
        SectionLabel(
            "Merge preview (${dataSource.records.size} records)",
            color = MaterialTheme.colorScheme.onSurface,
            startPadding = 0.dp
        )
        var recordIndex by remember { mutableIntStateOf(selectedRecordIndex) }
        OutlinedTextField(
            value = recordIndex.toString(),
            onValueChange = { recordIndex = it.toIntOrNull() ?: recordIndex },
            label = { Text("Record index") },
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { onApplyMergePreview(recordIndex) }) {
                Text("Preview record")
            }
            TextButton(onClick = onClearMergePreview) { Text("Clear preview") }
        }
    }
}
