package com.tosin.docprocessor.ui.editor.renderer

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.document.model.StyleCatalogue
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.typography.TypographyMode
import com.tosin.docprocessor.ui.theme.LocalAppIsDarkTheme

/**
 * Read-only view of a section heading.
 *
 * This is a *renderer*, not an editor: editable headings are mounted as
 * `ThumbTextField` surfaces by the layout, so this composable owns no field
 * state and no IME callbacks. Run formatting comes from the document's
 * own spans via [DocumentTextStyleMapper]; the heading level only supplies the
 * fallback base style for runs without authored sizes, and is exposed to
 * assistive technology.
 */
@Composable
public fun SectionHeaderElementEditor(
    element: DocumentElement.SectionHeader,
    showHiddenText: Boolean,
    catalogue: StyleCatalogue? = null,
    typographyMode: TypographyMode = TypographyMode.MOBILE_REFLOW,
    textStyleMapper: DocumentTextStyleMapper = remember { DocumentTextStyleMapper() },
    modifier: Modifier = Modifier,
    /**
     * TODO10B B.2: optional geometry reporting for document-level selection.
     * [onTextLayout] mirrors the field's `onTextLayout` hook; [onTextBounds]
     * reports the post-padding text-area bounds in root pixels, matching the
     * [TextLayoutResult] coordinate space.
     */
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    onTextBounds: ((left: Float, top: Float, right: Float, bottom: Float) -> Unit)? = null
) {
    val isDarkMode = LocalAppIsDarkTheme.current
    // Level typography is only the fallback base: authored run sizes/bold
    // always win, so adjacent headings keep their document formatting.
    val baseStyle = when (element.level) {
        1 -> MaterialTheme.typography.headlineSmall
        2 -> MaterialTheme.typography.titleLarge
        else -> MaterialTheme.typography.titleMedium
    }.copy(color = MaterialTheme.colorScheme.onSurface)
    val textModel = remember(element, baseStyle, isDarkMode, showHiddenText, catalogue, typographyMode) {
        textStyleMapper.map(
            paragraph = DocumentElement.Paragraph(
                spans = element.contentSpans(),
                style = element.style
            ),
            baseStyle = baseStyle,
            isDarkMode = isDarkMode,
            includeListLabel = false,
            showHiddenText = showHiddenText,
            catalogue = catalogue,
            mode = typographyMode
        )
    }
    // Expose heading levels to assistive technology so long documents can be
    // navigated by structure.
    val headingModifier = Modifier.semantics { heading() }

    Text(
        text = textModel.text,
        style = textModel.textStyle,
        textAlign = textModel.textAlign,
        onTextLayout = { result -> onTextLayout?.invoke(result) },
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = textModel.indentStart,
                end = textModel.indentEnd,
                top = 4.dp + textModel.spaceBefore,
                bottom = 4.dp + textModel.spaceAfter
            )
            .then(
                if (onTextBounds != null) {
                    Modifier.onGloballyPositioned { coordinates ->
                        val bounds = coordinates.boundsInRoot()
                        onTextBounds(
                            bounds.left, bounds.top, bounds.right, bounds.bottom
                        )
                    }
                } else {
                    Modifier
                }
            )
            .then(headingModifier)
    )
}
