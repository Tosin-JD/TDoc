package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.domain.document.model.style.BorderLineStyle
import com.tosin.docprocessor.domain.document.model.style.FrameStyle
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.ui.editor.EditorViewModel
import com.tosin.docprocessor.ui.editor.renderer.ThumbTextField
import com.tosin.docprocessor.ui.theme.LocalAppIsDarkTheme

/**
 * Renders editable object elements introduced by WF-I15–I24.
 *
 * All authored state remains in [DocumentElement]; text changes are reported
 * to the caller which funnels them through `EditorViewModel`.
 */
@Composable
fun ObjectWidget(
    element: DocumentElement,
    isEditable: Boolean,
    viewModel: EditorViewModel,
    onTextChange: (String) -> Unit,
    onFormatClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showDataSheet by remember { mutableStateOf(false) }
    val tokens = if (LocalAppIsDarkTheme.current) DocumentColorTokens.Dark else DocumentColorTokens.Light
    val frame = when (element) {
        is DocumentElement.Shape -> element.frameStyle
        is DocumentElement.TextBox -> element.frameStyle
        is DocumentElement.WordArt -> element.frameStyle
        is DocumentElement.Chart -> element.frameStyle
        is DocumentElement.SmartArt -> element.frameStyle
        is DocumentElement.Icon -> element.frameStyle
        is DocumentElement.Equation -> element.frameStyle
        is DocumentElement.Media -> element.frameStyle
        is DocumentElement.EmbeddedObject -> element.frameStyle
        else -> FrameStyle()
    }
    val objectModifier = modifier
        .fillMaxWidth()
        .graphicsLayer { rotationZ = frame.rotationDegrees?.toFloat() ?: 0f }
        .then(
            if (isEditable) Modifier.clickable(onClick = onFormatClick) else Modifier
        )

    Column(
        modifier = objectModifier
            .padding(vertical = 4.dp)
            .border(
                width = if (frame.border?.style == BorderLineStyle.NONE) 0.dp else 1.dp,
                color = parseColor(frame.border?.color) ?: Color(tokens.placeholderBorder)
            )
            .padding(8.dp)
    ) {
        when (element) {
            is DocumentElement.Shape -> {
                ShapeCanvas(element.shapeType, frame, element.text)
                if (isEditable && element.text != null) {
                    ObjectTextField(element.text.orEmpty(), onTextChange, "Shape text")
                }
            }

            is DocumentElement.TextBox -> ObjectTextField(
                value = element.spans.joinToString("") { it.text },
                onValueChange = onTextChange,
                label = "Text box"
            )

            is DocumentElement.WordArt -> {
                Text(
                    text = element.text,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        color = parseColor(element.textStyle.color) ?: MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.padding(8.dp)
                )
                if (isEditable) ObjectTextField(element.text, onTextChange, "WordArt text")
            }

            is DocumentElement.Chart -> ChartPreview(element)
            is DocumentElement.SmartArt -> Text(
                text = element.nodes.joinToString("  →  ") { it.text }.ifBlank { "SmartArt diagram" },
                style = MaterialTheme.typography.bodyMedium
            )

            is DocumentElement.Icon -> {
                if (element.sourceUri != null) {
                    ImageWidget(
                        sourceUri = element.sourceUri.orEmpty(),
                        caption = element.iconName,
                        altText = element.iconName,
                        frameStyle = frame
                    )
                } else {
                    val glyph = iconGlyph(element.iconName)
                    if (glyph != null) {
                        Icon(
                            imageVector = glyph,
                            contentDescription = element.iconName,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(8.dp)
                        )
                    } else {
                        Text("Icon: ${element.iconName}", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            is DocumentElement.Equation -> EquationView(
                linear = element.linear,
                latex = element.latex,
                omml = element.omml,
                color = MaterialTheme.colorScheme.onSurface
            )

            is DocumentElement.Media -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Play media")
                    Text(element.caption ?: element.sourceUri, modifier = Modifier.padding(start = 8.dp))
                }
            }

            is DocumentElement.EmbeddedObject -> Text(
                text = "Embedded object: ${element.info.description ?: element.info.kind}",
                style = MaterialTheme.typography.bodyMedium
            )

            else -> Unit
        }

        val hasStructuredData = element is DocumentElement.Chart ||
                element is DocumentElement.SmartArt ||
                element is DocumentElement.WordArt ||
                element is DocumentElement.Equation ||
                element is DocumentElement.Media ||
                element is DocumentElement.Icon
        if (isEditable && hasStructuredData) {
            TextButton(onClick = { showDataSheet = true }) {
                Text("Edit data")
            }
        }
        TextButton(onClick = onFormatClick) {
            Text("Format")
        }
    }
    if (showDataSheet) {
        ObjectDataSheet(element = element, viewModel = viewModel, onDismiss = { showDataSheet = false })
    }
}

/**
 * Editable object text. Always uses [ThumbTextField] so caret and selection
 * handles stay thumb-friendly; [label] names the authored field for callers.
 */
@Composable
private fun ObjectTextField(value: String, onValueChange: (String) -> Unit, label: String) {
    val fieldValue = remember(value) { TextFieldValue(value) }
    ThumbTextField(
        value = fieldValue,
        onValueChange = { onValueChange(it.text) },
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .padding(4.dp),
        cursorColor = MaterialTheme.colorScheme.primary,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface)
    )
}
