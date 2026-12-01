package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.ui.editor.renderer.AnnotatedStringMappers

/**
 * Image properties sheet (WF-C25): edit alt text and caption for the image
 * currently targeted by [EditorUiState.editingImageId].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImagePropertiesSheet(
    image: DocumentElement.Image?,
    onSave: (altText: String?, caption: String?) -> Unit,
    onDismiss: () -> Unit
) {
    var altText by remember(image?.id) { mutableStateOf(image?.altText.orEmpty()) }
    var caption by remember(image?.id) { mutableStateOf(image?.caption.orEmpty()) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 32.dp)) {
            Text("Image properties", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = altText,
                onValueChange = { altText = it },
                label = { Text("Alt text") },
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
            )
            OutlinedTextField(
                value = caption,
                onValueChange = { caption = it },
                label = { Text("Caption") },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
            Button(
                onClick = {
                    onSave(altText.trim().ifEmpty { null }, caption.trim().ifEmpty { null })
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
            ) {
                Text("Save")
            }
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text("Cancel")
            }
        }
    }
}
