package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.document.model.ChartSeries
import com.tosin.docprocessor.domain.document.model.ChartType
import com.tosin.docprocessor.domain.document.model.DiagramConnector
import com.tosin.docprocessor.domain.document.model.DiagramNode
import com.tosin.docprocessor.domain.document.model.SmartArtLayoutPresets
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.ui.editor.EditorViewModel

/** One-save editor for structured object data (WF-I18–I24). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ObjectDataSheet(
    element: DocumentElement,
    viewModel: EditorViewModel,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text("Object data", style = MaterialTheme.typography.titleMedium)
            when (element) {
                is DocumentElement.Chart -> ChartEditor(element, viewModel, onDismiss)
                is DocumentElement.SmartArt -> DiagramEditor(element, viewModel, onDismiss)
                is DocumentElement.WordArt -> {
                    var text by remember(element) { mutableStateOf(element.text) }
                    var fill by remember(element) { mutableStateOf(element.textStyle.color.orEmpty()) }
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text("WordArt text") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = fill,
                        onValueChange = { fill = it },
                        label = { Text("Fill colour (hex, e.g. #2E74B5)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    SaveButton(onDismiss) {
                        viewModel.updateObjectText(element.id, text)
                        viewModel.updateWordArtStyle(
                            element.id,
                            com.tosin.docprocessor.domain.document.model.style.TextStyle(
                                color = fill.trim().takeIf { it.isNotEmpty() }
                            )
                        )
                    }
                }

                is DocumentElement.Equation -> {
                    // Delegate linear equation authoring to the dedicated editor (WF-P1/P3).
                    EquationEditorSheet(element = element, viewModel = viewModel, onDismiss = onDismiss)
                    return@Column
                }

                is DocumentElement.Media -> {
                    var uri by remember(element) { mutableStateOf(element.sourceUri) }
                    var mime by remember(element) { mutableStateOf(element.mimeType.orEmpty()) }
                    var caption by remember(element) { mutableStateOf(element.caption.orEmpty()) }
                    OutlinedTextField(
                        value = uri,
                        onValueChange = { uri = it },
                        label = { Text("Media URI") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = mime,
                        onValueChange = { mime = it },
                        label = { Text("MIME type") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = caption,
                        onValueChange = { caption = it },
                        label = { Text("Caption") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    SaveButton(onDismiss) { viewModel.updateMediaData(element.id, uri, mime, caption) }
                }

                is DocumentElement.Icon -> {
                    var name by remember(element) { mutableStateOf(element.iconName) }
                    var uri by remember(element) { mutableStateOf(element.sourceUri.orEmpty()) }
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Icon name") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = uri,
                        onValueChange = { uri = it },
                        label = { Text("Source URI (optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    SaveButton(onDismiss) { viewModel.updateIconData(element.id, name, uri) }
                }

                else -> Text("This object has no editable data fields.", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun ChartEditor(element: DocumentElement.Chart, viewModel: EditorViewModel, onDismiss: () -> Unit) {
    var type by remember(element) { mutableStateOf(element.chartType) }
    var title by remember(element) { mutableStateOf(element.title.orEmpty()) }
    var categories by remember(element) { mutableStateOf(element.categories.joinToString(", ")) }
    var series by remember(element) {
        mutableStateOf(
            element.series.joinToString("\n") { "${it.name}: ${it.values.joinToString(", ")}" }
        )
    }
    val types = ChartType.entries.toList()
    var expanded by remember { mutableStateOf(false) }
    Column {
        Column(modifier = Modifier.clickable { expanded = true }) {
            OutlinedTextField(
                value = type.name,
                onValueChange = {},
                label = { Text("Chart type") },
                readOnly = true,
                trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) },
                modifier = Modifier.fillMaxWidth()
            )
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                types.forEach { value ->
                    DropdownMenuItem(
                        text = { Text(value.name) },
                        onClick = { type = value; expanded = false }
                    )
                }
            }
        }
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Title") },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = categories,
            onValueChange = { categories = it },
            label = { Text("Categories (comma separated)") },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = series,
            onValueChange = { series = it },
            label = { Text("Series (name: values, one per line)") },
            modifier = Modifier.fillMaxWidth()
        )
    }
    SaveButton(onDismiss) {
        val parsedSeries = series.lines().mapNotNull { line ->
            val split = line.split(":", limit = 2)
            if (split.size != 2) return@mapNotNull null
            val values = split[1].split(",").mapNotNull { it.trim().toDoubleOrNull() }
            if (values.isEmpty()) null else ChartSeries(split[0].trim(), values)
        }
        viewModel.updateChartData(
            targetId = element.id,
            chartType = type,
            title = title,
            categories = categories.split(",").map { it.trim() }.filter { it.isNotEmpty() },
            series = parsedSeries
        )
    }
}

@Composable
private fun DiagramEditor(element: DocumentElement.SmartArt, viewModel: EditorViewModel, onDismiss: () -> Unit) {
    var layout by remember(element) { mutableStateOf(element.layout.orEmpty()) }
    var nodes by remember(element) {
        mutableStateOf(element.nodes.joinToString("\n") { "${it.id}|${it.text}|${it.level}" })
    }
    var connectors by remember(element) {
        mutableStateOf(element.connectors.joinToString("\n") { "${it.from}|${it.to}" })
    }
    Column {
        var layoutExpanded by remember { mutableStateOf(false) }
        Column(modifier = Modifier.clickable { layoutExpanded = true }) {
            OutlinedTextField(
                value = layout,
                onValueChange = { layout = it },
                label = { Text("Layout") },
                trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) },
                modifier = Modifier.fillMaxWidth()
            )
            DropdownMenu(expanded = layoutExpanded, onDismissRequest = { layoutExpanded = false }) {
                SmartArtLayoutPresets.ALL.forEach { preset ->
                    DropdownMenuItem(
                        text = { Text(preset) },
                        onClick = { layout = preset; layoutExpanded = false }
                    )
                }
            }
        }
        OutlinedTextField(
            value = nodes,
            onValueChange = { nodes = it },
            label = { Text("Nodes (id|text|level)") },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = connectors,
            onValueChange = { connectors = it },
            label = { Text("Connectors (from|to)") },
            modifier = Modifier.fillMaxWidth()
        )
    }
    SaveButton(onDismiss) {
        val parsedNodes = nodes.lines().mapNotNull { line ->
            val parts = line.split("|")
            if (parts.size < 2 || parts[0].isBlank()) null
            else DiagramNode(parts[0].trim(), parts[1].trim(), parts.getOrNull(2)?.toIntOrNull() ?: 0)
        }
        val parsedConnectors = connectors.lines().mapNotNull { line ->
            val parts = line.split("|")
            if (parts.size < 2 || parts[0].isBlank() || parts[1].isBlank()) null
            else DiagramConnector(parts[0].trim(), parts[1].trim())
        }
        viewModel.updateSmartArtData(element.id, layout, parsedNodes, parsedConnectors)
    }
}

@Composable
private fun SaveButton(onDismiss: () -> Unit, onSave: () -> Unit) {
    Button(
        onClick = { onSave(); onDismiss() },
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
    ) {
        Text("Save")
    }
}
