package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import com.tosin.docprocessor.domain.document.model.NoteKind
import com.tosin.docprocessor.ui.editor.CaptionTarget
import com.tosin.docprocessor.ui.editor.NoteDescriptor

/** Citation input and bibliography refresh (WF-L16). */
@Composable
internal fun CitationSection(
    onInsertCitation: (String, String?, String?) -> Unit,
    onUpdateBibliography: () -> Unit
) {
    var sourceKey by remember { mutableStateOf("") }
    var displayText by remember { mutableStateOf("") }
    var pageNumber by remember { mutableStateOf("") }
    OutlinedTextField(
        value = sourceKey,
        onValueChange = { sourceKey = it },
        label = { Text("Source key") },
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        value = displayText,
        onValueChange = { displayText = it },
        label = { Text("Display text (optional)") },
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        value = pageNumber,
        onValueChange = { pageNumber = it },
        label = { Text("Page (optional)") },
        modifier = Modifier.fillMaxWidth()
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = {
            onInsertCitation(
                sourceKey,
                displayText.ifBlank { null },
                pageNumber.ifBlank { null }
            )
        }) { Text("Insert citation") }
        TextButton(onClick = onUpdateBibliography) { Text("Update bibliography") }
    }
}

/** Caption editor for figures, tables and equations (WF-L11). */
@Composable
internal fun CaptionSection(
    documentKey: Any?,
    onDescribeTargets: () -> List<CaptionTarget>,
    onSetCaption: (Int, String) -> Unit
) {
    val targets = remember(documentKey) { onDescribeTargets() }
    if (targets.isEmpty()) {
        Text(
            "No figures, tables or equations to caption yet.",
            style = MaterialTheme.typography.bodyMedium
        )
    }
    targets.forEach { target ->
        var text by remember(target.ordinal) { mutableStateOf(target.currentText) }
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text(
                "${target.kind} ${target.ordinal + 1}" +
                        (target.anchorName?.let { " · $it" } ?: ""),
                style = MaterialTheme.typography.labelLarge
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { onSetCaption(target.ordinal, text) }) {
                    Text("Set")
                }
            }
        }
    }
}

/** Footnote/endnote kind picker, insertion and per-note editing (WF-L13–L15). */
@Composable
internal fun NoteSection(
    documentKey: Any?,
    onDescribeNotes: (NoteKind) -> List<NoteDescriptor>,
    onInsertNote: (NoteKind) -> Unit,
    onUpdateNote: (String, String) -> Unit,
    onDeleteNote: (String) -> Unit
) {
    var kind by remember { mutableStateOf(NoteKind.FOOTNOTE) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { kind = NoteKind.FOOTNOTE }) {
            Text(if (kind == NoteKind.FOOTNOTE) "• Footnote" else "Footnote")
        }
        TextButton(onClick = { kind = NoteKind.ENDNOTE }) {
            Text(if (kind == NoteKind.ENDNOTE) "• Endnote" else "Endnote")
        }
    }
    TextButton(onClick = { onInsertNote(kind) }, modifier = Modifier.fillMaxWidth()) {
        Text("Insert ${kind.name.lowercase()}")
    }
    val notes = remember(documentKey, kind) { onDescribeNotes(kind) }
    if (notes.isEmpty()) {
        Text(
            "No ${kind.name.lowercase()}s yet.",
            style = MaterialTheme.typography.bodyMedium
        )
    }
    notes.forEach { note ->
        var text by remember(note.noteId) { mutableStateOf(note.text) }
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text(
                "${kind.name.lowercase()} ${note.noteId.take(8)}",
                style = MaterialTheme.typography.labelLarge
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { onUpdateNote(note.noteId, text) }) {
                    Text("Save")
                }
                TextButton(onClick = { onDeleteNote(note.noteId) }) {
                    Text("Delete")
                }
            }
        }
    }
}

/** Edit or remove comments already present in the document. */
@Composable
internal fun CommentSection(
    documentKey: Any?,
    comments: List<com.tosin.docprocessor.domain.document.model.CommentDefinition>,
    onUpdate: (String, String) -> Unit,
    onDelete: (String) -> Unit
) {
    if (comments.isEmpty()) {
        Text("No comments in this document.", style = MaterialTheme.typography.bodyMedium)
    }
    comments.forEach { comment ->
        var text by remember(documentKey, comment.id) { mutableStateOf(comment.text) }
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text("${comment.author ?: "Comment"} · ${comment.status.name.lowercase()}", style = MaterialTheme.typography.labelLarge)
            OutlinedTextField(value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onUpdate(comment.id, text) }) { Text("Save") }
                TextButton(onClick = { onDelete(comment.id) }) { Text("Delete") }
            }
        }
    }
}
