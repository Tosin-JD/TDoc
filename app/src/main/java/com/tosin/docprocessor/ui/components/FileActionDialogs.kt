package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.document.DocumentOutputTarget
import com.tosin.docprocessor.domain.document.ExportDocumentPolicy
import com.tosin.docprocessor.domain.export.ExportFormatCapabilityPolicy
import com.tosin.docprocessor.domain.document.RenameDocumentPolicy
import com.tosin.docprocessor.domain.document.RenameResult

/**
 * Rename dialog shared by Home and the editor (WF-A21). Validates through
 * [RenameDocumentPolicy] before confirming.
 */
@Composable
fun RenameDocumentDialog(
    currentName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf(currentName) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename document") },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        error = null
                    },
                    label = { Text("Name") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = { error?.let { Text(it) } },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        imeAction = ImeAction.Done
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when (val result = RenameDocumentPolicy.validateFileName(text)) {
                    is RenameResult.Success -> onConfirm(result.name)
                    is RenameResult.Error -> error = result.message
                }
            }) { Text("Rename") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/** Format picker for Export (WF-A24). [onSelect] receives the chosen format. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportFormatSheet(
    onSelect: (ExportDocumentPolicy.ExportChoice) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "Export as",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
            )
            ExportDocumentPolicy.ExportChoice.entries.forEach { choice ->
                ListItem(
                    modifier = Modifier.clickable { onSelect(choice) },
                    headlineContent = { Text(choice.label) }
                )
            }
            UnavailableFormatsSection()
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            Text(
                text = "For PDF output use “Export as PDF” in the document menu.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
        }
    }
}

/** Format picker for Save As (WF-A26). PDF is shown disabled with an explanation. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveAsFormatSheet(
    onSelect: (DocumentOutputTarget) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "Save as type",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
            )
            DocumentOutputTarget.entries.forEach { target ->
                ListItem(
                    modifier = Modifier.clickable { onSelect(target) },
                    headlineContent = { Text(target.label) },
                    trailingContent = {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                )
            }
            UnavailableFormatsSection()
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            Text(
                text = "For PDF output use “Export as PDF” in the document menu.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
        }
    }
}

/**
 * Formats the app cannot produce yet (WF-S7 Phase A), listed disabled with the
 * reason from [ExportFormatCapabilityPolicy] so unsupported output is reported
 * honestly rather than failing ambiguously.
 */
@Composable
private fun UnavailableFormatsSection() {
    if (ExportFormatCapabilityPolicy.unavailable.isEmpty()) return
    Text(
        text = "Not available",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp, start = 24.dp, end = 24.dp)
    )
    ExportFormatCapabilityPolicy.unavailable.forEach { capability ->
        ListItem(
            headlineContent = { Text(capability.label) },
            supportingContent = { Text(capability.reason) }
        )
    }
}

/** Confirmation shown after the user picks a destination folder for Move (WF-A23). */
@Composable
fun MoveConfirmDialog(
    documentName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move document") },
        text = { Text("Move \"$documentName\" to the selected folder?") },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("Move") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
