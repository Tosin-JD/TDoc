package com.tosin.docprocessor.ui.editor.renderer

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.document.model.StyleCatalogue
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.typography.TypographyMode
import com.tosin.docprocessor.ui.theme.LocalAppIsDarkTheme

/**
 * Read-only view of a section heading.
 *
 * P5-T04: this is a *renderer*, not an editor. Paragraph and heading text is
 * edited on the single native document surface mounted by the layout
 * (`NativeDocumentEditHost`), so this composable owns no `ThumbTextField`, no
 * field state and no IME callbacks. Run formatting comes from the document's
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
    modifier: Modifier = Modifier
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
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = textModel.indentStart,
                end = textModel.indentEnd,
                top = 4.dp + textModel.spaceBefore,
                bottom = 4.dp + textModel.spaceAfter
            )
            .then(headingModifier)
    )
}
