package com.tosin.docprocessor.ui.editor.renderer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.document.model.style.RuleAnchor
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.ui.components.ImageWidget
import com.tosin.docprocessor.ui.components.ObjectWidget
import com.tosin.docprocessor.ui.editor.EditorViewModel
import com.tosin.docprocessor.ui.theme.LocalAppIsDarkTheme

/** Image element; click and resize callbacks are inert when read-only. */
@Composable
public fun ImageElementEditor(
    element: DocumentElement.Image,
    isEditable: Boolean,
    onClick: () -> Unit,
    onResize: (widthPoints: Double, heightPoints: Double) -> Unit,
    modifier: Modifier = Modifier
) {
    ImageWidget(
        sourceUri = element.sourceUri,
        caption = element.caption,
        altText = element.altText,
        frameStyle = element.frameStyle,
        onClick = if (isEditable) onClick else null,
        onResize = if (isEditable) onResize else null,
        modifier = modifier
    )
}

/** Horizontal rule painted with only document-authored colour/width/anchor. */
@Composable
public fun HorizontalRuleElement(
    element: DocumentElement.HorizontalRule,
    modifier: Modifier = Modifier
) {
    val style = element.style
    val ruleColor =
        style.color?.let { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() }
            ?: MaterialTheme.colorScheme.onSurfaceVariant
    val thicknessDp = style.thicknessPoints.coerceIn(0.25, 12.0).dp
    val widthFraction = style.widthFraction.coerceIn(0.05, 1.0).toFloat()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = when (style.anchor) {
            RuleAnchor.CENTER -> Alignment.Center
            RuleAnchor.RIGHT -> Alignment.CenterEnd
            RuleAnchor.LEFT -> Alignment.CenterStart
        }
    ) {
        HorizontalDivider(
            modifier = Modifier.fillMaxWidth(widthFraction),
            thickness = thicknessDp,
            color = ruleColor
        )
    }
}

/**
 * Control data and metadata records are deliberately not rendered as text.
 * The no-op keeps the renderer dispatch exhaustive without inventing UI.
 */
@Composable
public fun MetadataElementPlaceholder() {
    // Intentionally empty: control records have no mobile body representation.
}

/** Object element; [ObjectWidget] owns its sheets and needs the ViewModel. */
@Composable
public fun ObjectElementEditor(
    element: DocumentElement,
    isEditable: Boolean,
    viewModel: EditorViewModel,
    onTextChange: (text: String) -> Unit,
    onFormatClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ObjectWidget(
        element = element,
        isEditable = isEditable,
        viewModel = viewModel,
        onTextChange = onTextChange,
        onFormatClick = onFormatClick,
        modifier = modifier
    )
}

/**
 * Neutral, non-alarming surface shown for constructs the renderer cannot draw.
 * Never hidden: it names the construct and explains that it is preserved.
 */
@Composable
public fun UnsupportedPlaceholder(
    kind: String,
    description: String?,
    modifier: Modifier = Modifier
) {
    val isDarkMode = LocalAppIsDarkTheme.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
            alpha = if (isDarkMode) 0.9f else 1f
        ),
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Column {
                Text(
                    text = "Unsupported: $kind",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = description ?: "Preserved in the package; not rendered.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
