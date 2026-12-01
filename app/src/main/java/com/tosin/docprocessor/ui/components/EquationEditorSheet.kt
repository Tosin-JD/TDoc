package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.equation.EquationContentDefaults
import com.tosin.docprocessor.domain.equation.LinearEquationValidator
import com.tosin.docprocessor.domain.equation.palette.EquationPaletteInsertion
import com.tosin.docprocessor.domain.equation.palette.EquationPaletteItem
import com.tosin.docprocessor.domain.equation.palette.EquationPaletteProvider
import com.tosin.docprocessor.domain.equation.palette.EquationPaletteSelection
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.ui.editor.EditorViewModel
import com.tosin.docprocessor.ui.editor.renderer.ThumbTextField

/** Linear equation editor (WF-P1/P3 subset) using ThumbTextField for editable source. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EquationEditorSheet(
    element: DocumentElement.Equation,
    viewModel: EditorViewModel,
    onDismiss: () -> Unit
) {
    val initial = element.linear ?: element.latex ?: EquationContentDefaults.DEFAULT_LINEAR
    var value by remember(element.id) {
        mutableStateOf(TextFieldValue(initial, TextRange(initial.length)))
    }
    var selectedCategory by remember(element.id) { mutableStateOf(EquationPaletteProvider.categories().first()) }

    val validation = LinearEquationValidator.validate(value.text)
    val paletteItems = EquationPaletteProvider.items().filter { it.category == selectedCategory }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Edit equation", style = MaterialTheme.typography.titleMedium)
            Text(
                "Linear form (keyboard-friendly). Use the palette to insert symbols and structures.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            ThumbTextField(
                value = value,
                onValueChange = { value = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 96.dp)
                    .padding(vertical = 4.dp),
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface
                ),
                cursorColor = MaterialTheme.colorScheme.primary
            )

            if (!validation.isValid) {
                Text(
                    validation.errors.joinToString("; ") { it.message },
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            } else {
                Text(
                    "Preview: ${EquationContentDefaults.preferredDisplay(value.text, null, element.omml)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text("Symbols & structures", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EquationPaletteProvider.categories().forEach { category ->
                    FilterChip(
                        selected = selectedCategory == category,
                        onClick = { selectedCategory = category },
                        label = { Text(category) }
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                paletteItems.chunked(4).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { item ->
                            OutlinedButton(
                                onClick = { value = applyInsertion(value, item) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(item.label, maxLines = 1)
                            }
                        }
                        repeat((4 - rowItems.size).coerceAtLeast(0)) {
                            androidx.compose.foundation.layout.Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        viewModel.updateEquationContent(element.id, value.text)
                        onDismiss()
                    },
                    enabled = validation.isValid,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Save")
                }
            }
        }
    }
}

private fun applyInsertion(value: TextFieldValue, item: EquationPaletteItem): TextFieldValue {
    val insertion: EquationPaletteInsertion = EquationPaletteProvider.insert(
        text = value.text,
        selection = EquationPaletteSelection(value.selection.start, value.selection.end),
        item = item
    )
    return TextFieldValue(
        text = insertion.text,
        selection = TextRange(insertion.selection.start, insertion.selection.end)
    )
}
