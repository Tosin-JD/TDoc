package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.editor.PasteMode
import com.tosin.docprocessor.data.clipboard.ClipboardContent

/**
 * Paste-options sheet (WF-C18): choose Keep Source Formatting, Merge
 * Formatting, or Plain Text for a rich clipboard payload.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasteOptionsSheet(
    content: ClipboardContent?,
    onSelect: (PasteMode) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(bottom = 32.dp)) {
            Text(
                "Paste options",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            PasteOptionRow("Keep source formatting", PasteMode.KEEP_SOURCE, onSelect)
            PasteOptionRow("Merge formatting", PasteMode.MERGE_FORMATTING, onSelect)
            PasteOptionRow("Plain text", PasteMode.PLAIN_TEXT, onSelect)
        }
    }
}

@Composable
private fun PasteOptionRow(
    label: String,
    mode: PasteMode,
    onSelect: (PasteMode) -> Unit
) {
    TextButton(
        onClick = { onSelect(mode) },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
    ) {
        Text(label, modifier = Modifier.fillMaxWidth())
    }
}
