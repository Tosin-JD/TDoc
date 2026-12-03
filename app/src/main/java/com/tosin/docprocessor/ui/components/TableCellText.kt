package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.core.color.DocumentTextColorResolver
import com.tosin.docprocessor.domain.document.model.style.TableBorderSide
import com.tosin.docprocessor.domain.editor.DocumentAccessibilityPolicy
import com.tosin.docprocessor.domain.typography.TypographyMode
import com.tosin.docprocessor.ui.editor.renderer.AnnotatedStringMappers

/**
 * Renders one cell's text with document-authored alignment, wrap and padding.
 *
 * P5-T04/P5-T09: a cell never owns an IME field. It is plain selectable text;
 * an in-place edit is raised through [onCellEdit] as an "activate this cell"
 * signal that the document-wide native surface services. Keeping cells as
 * plain text is what lets mobile edit mode contain no `ThumbTextField`.
 */
@Composable
internal fun CellText(
    placement: CellPlacement,
    tokens: DocumentColorTokens,
    isDarkMode: Boolean,
    isEditable: Boolean = false,
    onCellEdit: ((row: Int, col: Int, content: AnnotatedString) -> Unit)? = null,
    typographyMode: TypographyMode = TypographyMode.PRINT,
    /** Rendered instead of the painted text for the cell being edited. */
    nativeEditor: (@Composable () -> Unit)? = null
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
            .fillMaxWidth()
            .semantics {
                contentDescription = DocumentAccessibilityPolicy.tableCellDescription(
                    row = placement.rowIndex,
                    column = placement.columnIndex,
                    text = cell.text,
                    rowSpan = cell.rowSpan,
                    columnSpan = cell.colSpan
                )
                if (isEditable && onCellEdit != null) {
                    // TalkBack can activate the cell; the document-wide native
                    // surface then owns the caret and IME.
                    onClick(label = "Edit cell") {
                        onCellEdit(placement.rowIndex, placement.columnIndex, annotated
                            ?: AnnotatedString(cell.text))
                        true
                    }
                }
            }
            .then(
                if (isEditable && onCellEdit != null) {
                    Modifier.clickable {
                        onCellEdit(placement.rowIndex, placement.columnIndex, annotated
                            ?: AnnotatedString(cell.text))
                    }
                } else {
                    Modifier
                }
            ),
        contentAlignment = cell.verticalAlignment.toAlignment()
    ) {
        when {
            // P5-T04: the active cell's text is owned by the native IME surface
            // so the caret and selection are real, not painted approximations.
            nativeEditor != null -> nativeEditor()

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
