package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.style.StyleLibraryPolicy

/**
 * Style manager for one style kind (WF-E16 paragraph / WF-D30 character).
 *
 * The library lists every catalogue style with a formatting preview, applies
 * a style to the active selection, and creates, restyles, renames and deletes
 * styles. All mutations run through callbacks that land on the ViewModel, so
 * the sheet stays a pure projection of editor state.
 */
@Composable
internal fun StyleLibrarySection(
    kind: StyleLibraryPolicy.Kind,
    entries: List<StyleLibraryPolicy.Entry>,
    currentStyleId: String?,
    canEdit: Boolean,
    onApply: (String) -> Unit,
    onCreateFromSelection: (String) -> String?,
    onUpdateFromSelection: (String) -> Boolean,
    onRename: (String, String) -> String?,
    onDelete: (String) -> Boolean,
    onValidateName: (String, String?) -> String?
) {
    val label = if (kind == StyleLibraryPolicy.Kind.PARAGRAPH) "Paragraph style" else "Character style"
    var managerOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<StyleLibraryPolicy.Entry?>(null) }
    var creating by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<StyleLibraryPolicy.Entry?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxWidth()) {
        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 216.dp)) {
            items(entries, key = { it.id }) { entry ->
                StyleRow(
                    entry = entry,
                    active = entry.id == currentStyleId,
                    canEdit = canEdit,
                    onApply = { onApply(entry.id) },
                    onEdit = { editing = entry }
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ActionButton("New from selection", Modifier.weight(1f)) {
                if (canEdit) {
                    creating = true
                } else {
                    message = "Switch to edit mode to change styles"
                }
            }
            ActionButton("Manage", Modifier.weight(1f)) { managerOpen = true }
        }
        message?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }
    }

    if (managerOpen) {
        AlertDialog(
            onDismissRequest = { managerOpen = false },
            title = { Text("$label library", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        "Create a style from the current selection, restyle it from the " +
                                "selection's formatting, rename it, or delete it.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                        items(entries, key = { it.id }) { entry ->
                            StyleRow(
                                entry = entry,
                                active = entry.id == currentStyleId,
                                canEdit = canEdit,
                                onApply = { onApply(entry.id); managerOpen = false },
                                onEdit = { editing = entry; managerOpen = false }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { managerOpen = false }) { Text("Close") }
            }
        )
    }

    if (creating) {
        StyleNameDialog(
            title = "New $label".replaceFirstChar { it.uppercase() },
            initialName = "",
            confirmLabel = "Create",
            onDismiss = { creating = false },
            onValidate = { name -> onValidateName(name, null) },
            onConfirm = { name ->
                val created = onCreateFromSelection(name)
                creating = false
                message = if (created != null) null
                else "Put the cursor in the text you want to capture, then try again."
            }
        )
    }

    editing?.let { entry ->
        StyleEditorDialog(
            entry = entry,
            canEdit = canEdit,
            onDismiss = { editing = null },
            onApply = { onApply(entry.id); editing = null },
            onUpdateFromSelection = {
                val updated = onUpdateFromSelection(entry.id)
                editing = null
                message = if (updated) null else "Nothing to update from the selection"
            },
            onRename = { name ->
                val renamed = onRename(entry.id, name)
                editing = null
                message = if (renamed != null) null else "Could not rename that style"
            },
            onDeleteRequest = { pendingDelete = entry; editing = null },
            onValidateName = { name -> onValidateName(name, entry.id) }
        )
    }

    pendingDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete \"${entry.name}\"?") },
            text = {
                Text(
                    if (entry.kind == StyleLibraryPolicy.Kind.PARAGRAPH) {
                        "Paragraphs using this style keep their formatting but fall back to its parent style."
                    } else {
                        "Text using this character style is cleared and keeps the formatting it already has."
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val deleted = onDelete(entry.id)
                    pendingDelete = null
                    message = if (deleted) null else "That style cannot be deleted"
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun StyleRow(
    entry: StyleLibraryPolicy.Entry,
    active: Boolean,
    canEdit: Boolean,
    onApply: () -> Unit,
    onEdit: () -> Unit
) {
    val summary = entry.preview.summary()
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FormatChip(
            label = entry.name,
            active = active,
            modifier = Modifier.weight(1f)
        ) { onApply() }
        if (summary.isNotEmpty()) {
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp),
                maxLines = 1
            )
        }
        if (canEdit) {
            IconButton(onClick = onEdit) {
                Icon(Icons.Default.MoreVert, contentDescription = "Manage ${entry.name}")
            }
        }
    }
}

/** Creates a style, or renames one, with inline name validation. */
@Composable
private fun StyleNameDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onValidate: (String) -> String?,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    label = { Text("Style name") },
                    isError = error != null,
                    singleLine = true
                )
                error?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val problem = onValidate(name)
                if (problem != null) error = problem else onConfirm(name.trim())
            }) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/** Per-style actions: apply, restyle from selection, rename, delete. */
@Composable
private fun StyleEditorDialog(
    entry: StyleLibraryPolicy.Entry,
    canEdit: Boolean,
    onDismiss: () -> Unit,
    onApply: () -> Unit,
    onUpdateFromSelection: () -> Unit,
    onRename: (String) -> Unit,
    onDeleteRequest: () -> Unit,
    onValidateName: (String) -> String?
) {
    var renaming by remember { mutableStateOf(false) }
    val summary = entry.preview.summary()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(entry.name, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = buildString {
                        append(if (entry.kind == StyleLibraryPolicy.Kind.PARAGRAPH) "Paragraph style" else "Character style")
                        if (entry.isBuiltIn) append(" · Built-in")
                        if (summary.isNotEmpty()) append(" · $summary")
                    },
                    style = MaterialTheme.typography.bodySmall
                )
                TextButton(onClick = onApply) { Text("Apply to selection") }
                if (canEdit) {
                    TextButton(onClick = onUpdateFromSelection) {
                        Text("Update style from selection")
                    }
                    if (!entry.isBuiltIn) {
                        TextButton(onClick = { renaming = true }) { Text("Rename") }
                        TextButton(onClick = onDeleteRequest) {
                            Text("Delete", color = MaterialTheme.colorScheme.error)
                        }
                    } else {
                        Text(
                            "Built-in styles can be restyled but not renamed or deleted.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
    if (renaming) {
        StyleNameDialog(
            title = "Rename style",
            initialName = entry.name,
            confirmLabel = "Rename",
            onDismiss = { renaming = false },
            onValidate = onValidateName,
            onConfirm = { name ->
                renaming = false
                onRename(name)
            }
        )
    }
}
