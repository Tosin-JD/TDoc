package com.tosin.docprocessor.ui.editor.layouts.print

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Copy button shown above a preview-page text selection (WF-C32). */
@Composable
internal fun PageReadOnlyAffordance(
    selectedText: String?,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (selectedText == null) return
    Surface(
        tonalElevation = 6.dp,
        shadowElevation = 4.dp,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.padding(top = 8.dp)
    ) {
        TextButton(onClick = { onCopy(selectedText) }) {
            Text("Copy", style = MaterialTheme.typography.labelLarge)
        }
    }
}
