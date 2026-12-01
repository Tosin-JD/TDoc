package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.core.color.DocumentTextColorResolver
import com.tosin.docprocessor.domain.document.model.style.TableBorderSide
import com.tosin.docprocessor.domain.typography.TypographyMode
import com.tosin.docprocessor.ui.editor.renderer.AnnotatedStringMappers
import com.tosin.docprocessor.ui.editor.renderer.ThumbTextField

/**
 * Renders one cell's text with document-authored alignment, wrap and padding.
 * Editable cells use [EditableCellText] so every edit still goes through
 * `ThumbTextField` and the editor's mutation funnel.
 */
@Composable
internal fun CellText(
    placement: CellPlacement,
    tokens: DocumentColorTokens,
    isDarkMode: Boolean,
    isEditable: Boolean = false,
    onCellEdit: ((row: Int, col: Int, content: AnnotatedString) -> Unit)? = null,
    typographyMode: TypographyMode = TypographyMode.PRINT
) {
    val cell = placement.cell
    // Effective local background for contrast: cell fill → table fill → page.
    val cellBackgroundArgb = cell.backgroundColorSource
        ?.let { DocumentTextColorResolver.resolveBackgroundColor(it, tokens, isDarkMode) }
        ?: tokens.pageBackground
    val annotated: AnnotatedString? = remember(
        cell.spans, tokens, isDarkMode, cellBackgroundArgb, typographyMode
    ) {
        if (cell.spans.isEmpty()) null
        else AnnotatedStringMappers.spansToAnnotatedString(
            cell.spans, tokens, isDarkMode, cellBackgroundArgb,
            mode = typographyMode
        )
    }
    val fallbackColor = Color(
        DocumentTextColorResolver.resolveTextColor(null, tokens, isDarkMode, cellBackgroundArgb)
    )

    Box(
        modifier = Modifier
            .padding(
                start = cell.paddingFor(TableBorderSide.LEFT).dp,
                top = cell.paddingFor(TableBorderSide.TOP).dp,
                end = cell.paddingFor(TableBorderSide.RIGHT).dp,
                bottom = cell.paddingFor(TableBorderSide.BOTTOM).dp
            )
            .fillMaxWidth(),
        contentAlignment = cell.verticalAlignment.toAlignment()
    ) {
        when {
            isEditable && onCellEdit != null -> EditableCellText(
                placement = placement,
                text = annotated ?: AnnotatedString(cell.text),
                fallbackColor = fallbackColor,
                onCellEdit = onCellEdit
            )

            annotated != null && annotated.isNotEmpty() -> Text(
                text = annotated,
                modifier = Modifier.fillMaxWidth(),
                color = fallbackColor,
                textAlign = cell.alignment.toTextAlign(),
                softWrap = cell.textWrap != "nowrap",
                maxLines = if (cell.textWrap == "nowrap") 1 else Int.MAX_VALUE,
                overflow = androidx.compose.ui.text.style.TextOverflow.Clip
            )

            cell.text.isNotEmpty() -> Text(
                text = cell.text,
                modifier = Modifier.fillMaxWidth(),
                color = fallbackColor,
                textAlign = cell.alignment.toTextAlign(),
                softWrap = cell.textWrap != "nowrap",
                maxLines = if (cell.textWrap == "nowrap") 1 else Int.MAX_VALUE,
                overflow = androidx.compose.ui.text.style.TextOverflow.Clip
            )
        }
    }
}

/**
 * In-place cell editor (WF-C23): a [ThumbTextField] bound to the cell's
 * styled [AnnotatedString]. Every change is committed through [onCellEdit]
 * (grid coordinates) so edits flow through the standard mutation funnel;
 * `\n` stays a soft line break inside the cell.
 */
@Composable
private fun EditableCellText(
    placement: CellPlacement,
    text: AnnotatedString,
    fallbackColor: Color,
    onCellEdit: (row: Int, col: Int, content: AnnotatedString) -> Unit
) {
    val cell = placement.cell
    var value by remember(placement.rowIndex, placement.columnIndex) {
        mutableStateOf(TextFieldValue(text))
    }
    // Resync only when the model text diverges (external edits); the field's
    // own commits round-trip to the same plain text and must not reset the
    // caret. Mirrors the paragraph editor's resync policy.
    LaunchedEffect(text) {
        if (value.composition == null && value.text != text.text) {
            val cursor = value.selection.end.coerceIn(0, text.text.length)
            value = TextFieldValue(text, TextRange(cursor))
        }
    }
    ThumbTextField(
        value = value,
        onValueChange = {
            value = it
            onCellEdit(placement.rowIndex, placement.columnIndex, it.annotatedString)
        },
        modifier = Modifier.fillMaxWidth(),
        textStyle = TextStyle(
            color = fallbackColor,
            textAlign = cell.alignment.toTextAlign()
        ),
        cursorColor = MaterialTheme.colorScheme.primary
    )
}
