package com.tosin.docprocessor.ui.editor.renderer

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.document.model.StyleCatalogue
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.typography.TypographyMode
import com.tosin.docprocessor.ui.theme.LocalAppIsDarkTheme

/**
 * Read-only view of one paragraph, with rich text styles and drop caps.
 *
 * This is a *renderer*, not an editor: editable paragraphs are mounted as
 * `ThumbTextField` surfaces by the layout (mobile canvas / print fragment
 * editors), so this composable owns no field state and no IME callbacks.
 */
@Composable
public fun ParagraphElementEditor(
    element: DocumentElement.Paragraph,
    showHiddenText: Boolean,
    catalogue: StyleCatalogue? = null,
    typographyMode: TypographyMode = TypographyMode.MOBILE_REFLOW,
    textStyleMapper: DocumentTextStyleMapper = remember { DocumentTextStyleMapper() },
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
            modifier = readModifier
        )
    }
}
