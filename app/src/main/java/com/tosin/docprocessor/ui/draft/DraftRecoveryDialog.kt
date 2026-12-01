package com.tosin.docprocessor.ui.draft

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.draft.DocumentDraft
import java.text.DateFormat
import java.util.Date

/**
 * Crash-recovery prompt (WF-A31): lists autosave drafts found on app start and
 * lets the user restore one into the editor or discard it.
 */
@Composable
fun DraftRecoveryDialog(
    viewModel: DraftRecoveryViewModel,
    onRestore: (DocumentDraft) -> Unit,
    onDismiss: () -> Unit
) {
    val drafts by viewModel.drafts.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()

    LaunchedEffect(Unit) { viewModel.refresh() }

    if (isLoading && drafts.isEmpty()) return
    if (drafts.isEmpty()) {
        onDismiss()
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Recovered drafts") },
        text = {
            LazyColumn {
                items(drafts, key = { it.id }) { draft ->
                    DraftRow(
                        draft = draft,
                        onRestore = { onRestore(draft) },
                        onDiscard = { viewModel.discard(draft.documentKey) }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Later") }
        }
    )
}

@Composable
private fun DraftRow(
    draft: DocumentDraft,
    onRestore: () -> Unit,
    onDiscard: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    draft.fileName,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${draft.sourceFormat.name.lowercase()} · " +
                        DateFormat.getDateTimeInstance(
                            DateFormat.SHORT, DateFormat.SHORT
                        ).format(Date(draft.modifiedAt)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onRestore) { Text("Restore") }
            TextButton(onClick = onDiscard) { Text("Discard") }
        }
    }
}
