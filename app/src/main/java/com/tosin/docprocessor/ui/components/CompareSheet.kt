package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.document.DocumentDiffPolicy

/**
 * Side-by-side-style comparison report (WF-B23): a scrollable list of
 * paragraph-level differences between the open document and a picked file.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompareSheet(
    result: DocumentDiffPolicy.ComparisonResult?,
    otherName: String,
    sheetState: SheetState,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Compare with $otherName",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            Text(
                text = when {
                    result == null -> "Loading…"
                    !result.hasDifferences -> "Documents are identical."
                    else -> "${result.addedCount} added · ${result.removedCount} removed · ${result.changedCount} changed"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            HorizontalDivider()
            if (result != null) {
                LazyColumn {
                    itemsIndexed(result.rows.filter { it.kind != DocumentDiffPolicy.DiffKind.SAME }) { _, row ->
                        CompareRow(row)
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun CompareRow(row: DocumentDiffPolicy.DiffRow) {
    val (label, color) = when (row.kind) {
        DocumentDiffPolicy.DiffKind.ADDED -> "+" to MaterialTheme.colorScheme.primary
        DocumentDiffPolicy.DiffKind.REMOVED -> "−" to MaterialTheme.colorScheme.error
        DocumentDiffPolicy.DiffKind.CHANGED -> "~" to MaterialTheme.colorScheme.tertiary
        DocumentDiffPolicy.DiffKind.SAME -> "" to MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(color.copy(alpha = 0.08f))
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = color,
            modifier = Modifier.padding(end = 8.dp)
        )
        Column {
            row.leftText?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
            row.rightText?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2
                )
            }
        }
    }
}
