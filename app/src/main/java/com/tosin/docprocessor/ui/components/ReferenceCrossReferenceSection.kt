package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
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
import com.tosin.docprocessor.domain.document.CrossReferencePolicy

/** Cross-reference target picker with page-number and hyperlink options (WF-L12). */
@Composable
internal fun CrossReferencePicker(
    documentKey: Any?,
    onDescribeTargets: () -> List<CrossReferencePolicy.Target>,
    onInsert: (CrossReferencePolicy.Target, Boolean, Boolean) -> Unit
) {
    var includePage by remember { mutableStateOf(true) }
    var includeLink by remember { mutableStateOf(true) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = includePage, onCheckedChange = { includePage = it })
        Text("Page number")
        Checkbox(checked = includeLink, onCheckedChange = { includeLink = it })
        Text("Hyperlink")
    }
    val targets = remember(documentKey) { onDescribeTargets() }
    if (targets.isEmpty()) {
        Text(
            "No headings, figures, tables or equations to reference yet.",
            style = MaterialTheme.typography.bodyMedium
        )
    }
    targets.forEach { target ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(target.preview, style = MaterialTheme.typography.bodyMedium)
                Text(
                    "${target.kind.name.lowercase()} · ${target.anchorName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = { onInsert(target, includePage, includeLink) }) {
                Text("Insert")
            }
        }
    }
}
