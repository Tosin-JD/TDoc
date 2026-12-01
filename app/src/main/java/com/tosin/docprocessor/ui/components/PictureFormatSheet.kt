package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.editor.PictureFormat

/**
 * Shared picture properties sheet (WF-I10–I14).
 *
 * Owns only transient draft values; the final [PictureFormat] is sent to
 * `EditorViewModel.updatePictureFormat`, which is the single mutation point.
 */
@Composable
fun PictureFormatSheet(
    initial: PictureFormat,
    onSave: (PictureFormat) -> Unit,
    onDismiss: () -> Unit,
    onReplaceImage: (() -> Unit)? = null
) {
    var draft by remember(initial) { mutableStateOf(PictureFormatDraft.from(initial)) }
    val change: (PictureFormatDraft) -> Unit = { draft = it }
    FormatSheetHost(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Picture format", style = MaterialTheme.typography.titleMedium)

            OutlinedTextField(
                value = draft.altText,
                onValueChange = { change(draft.copy(altText = it)) },
                label = { Text("Alt text") },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = draft.caption,
                onValueChange = { change(draft.copy(caption = it)) },
                label = { Text("Caption") },
                modifier = Modifier.fillMaxWidth()
            )

            PictureGeometryFields(draft, change, onReplaceImage)
            PictureAppearanceFields(draft, change)

            Button(
                onClick = {
                    onSave(draft.toPictureFormat())
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) {
                Text("Save")
            }
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text("Cancel")
            }
        }
    }
}
