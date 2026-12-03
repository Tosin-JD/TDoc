package com.tosin.docprocessor.ui.editor.renderer

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.document.model.StyleCatalogue
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.typography.TypographyMode
import com.tosin.docprocessor.ui.theme.LocalAppIsDarkTheme

/**
 * Read-only view of one paragraph, with rich text styles and drop caps.
 *
 * P5-T04: this is a *renderer*, not an editor. Paragraph text is edited on the
 * single native document surface mounted by the layout
 * (`NativeDocumentEditHost`), which owns the caret, selection, cross-element
 * drag handles and IME callbacks. Keeping the field authority out of this
 * composable is what makes "native-only editing mode" true.
 */
@Composable
public fun ParagraphElementEditor(
    element: DocumentElement.Paragraph,
    showHiddenText: Boolean,
    catalogue: StyleCatalogue? = null,
    typographyMode: TypographyMode = TypographyMode.MOBILE_REFLOW,
    textStyleMapper: DocumentTextStyleMapper = remember { DocumentTextStyleMapper() },
    /**
     * Reports the painted glyph layout and root bounds. P5-T09: the native host
     * owns editing, so selection geometry has to come from the painted text.
     */
    onTextLayout: ((TextLayoutResult, Rect) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isDarkMode = LocalAppIsDarkTheme.current
    val baseStyle = MaterialTheme.typography.bodyLarge.copy(
        color = MaterialTheme.colorScheme.onSurface
    )
    val textModel = remember(element, baseStyle, isDarkMode, showHiddenText, catalogue, typographyMode) {
        textStyleMapper.map(
            paragraph = element,
            baseStyle = baseStyle,
            isDarkMode = isDarkMode,
            showHiddenText = showHiddenText,
            catalogue = catalogue,
            mode = typographyMode
        )
    }
    val dropCap = element.style.dropCap?.takeIf { element.listLabel == null }
    val capRange = dropCap?.let { spec -> textModel.text.dropCapRange(spec.lines, spec.distancePoints) }
    // Geometry holder, not snapshot state: the callbacks below run during
    // layout, and writing observable state there would invalidate composition
    // from inside layout.
    val painted = remember { PaintedParagraphGeometry() }
    val readModifier = modifier
        .fillMaxWidth()
        .padding(
            start = textModel.indentStart,
            end = textModel.indentEnd,
            top = 4.dp + textModel.spaceBefore,
            bottom = 4.dp + textModel.spaceAfter
        )
    if (capRange != null) {
        DropCapParagraphReadOnly(
            text = textModel.text,
            cap = capRange,
            style = textModel.textStyle,
            textAlign = textModel.textAlign,
            modifier = readModifier
        )
    } else {
        Text(
            text = textModel.text,
            style = textModel.textStyle,
            textAlign = textModel.textAlign,
            onTextLayout = { result ->
                painted.layout = result
                onTextLayout?.let { report ->
                    painted.bounds?.let { bounds -> report(result, bounds) }
                }
            },
            modifier = readModifier.onGloballyPositioned { coordinates ->
                painted.bounds = coordinates.boundsInRoot()
            }
        )
    }
}

/**
 * Captured painted-text geometry for one paragraph.
 *
 * Fields are plain `var`s on purpose: they are written from measure/placement
 * callbacks and read by the selection registry, so they must stay out of the
 * snapshot system.
 */
private class PaintedParagraphGeometry {
    var layout: TextLayoutResult? = null
    var bounds: Rect? = null
}
