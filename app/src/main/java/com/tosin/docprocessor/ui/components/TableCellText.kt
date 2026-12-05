package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.core.color.DocumentTextColorResolver
import com.tosin.docprocessor.domain.document.model.style.TableBorderSide
import com.tosin.docprocessor.domain.editor.DocumentAccessibilityPolicy
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.layout.SelectionRect
import com.tosin.docprocessor.domain.typography.TypographyMode
import com.tosin.docprocessor.ui.editor.renderer.AnnotatedStringMappers
import com.tosin.docprocessor.ui.editor.selection.LocalSelectionSurfaceRegistry
import com.tosin.docprocessor.ui.editor.selection.SelectionSurfaceRegistry

/**
 * Renders one cell's text with document-authored alignment, wrap and padding.
 *
 * P5-T04/P5-T09: a cell never owns an IME field until it is activated. It is
 * plain selectable text; an in-place edit is raised through [onCellEdit] as an
 * "activate this cell" signal that swaps in the cell's text-field editor.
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
    editor: (@Composable () -> Unit)? = null,
    /** Owning `DocumentElement.Table.id` — enables selection-surface registration (TODO10D D.2). */
    tableId: String? = null,
    /** Index of the table in `documentElements` for surface document order. */
    elementIndex: Int? = null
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

    // TODO10D D.2: register painted cell text as a selection surface. The
    // active cell's editor registers its own record under the same key, so
    // registration is suspended while [editor] is composed.
    val surfaceRegistry = LocalSelectionSurfaceRegistry.current
    var textBounds by remember { mutableStateOf<SelectionRect?>(null) }
    var textLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val paintedText = annotated?.text ?: cell.text
    val surfaceKey = tableId?.let { "cell:$it:${placement.rowIndex}:${placement.columnIndex}" }
    val registrable = surfaceRegistry != null && tableId != null && isEditable &&
            paintedText.isNotEmpty() && editor == null
    LaunchedEffect(
        surfaceRegistry, surfaceKey, tableId, elementIndex, registrable,
        paintedText.length, textBounds, textLayout
    ) {
        val registry = surfaceRegistry ?: return@LaunchedEffect
        val key = surfaceKey ?: return@LaunchedEffect
        val tid = tableId ?: return@LaunchedEffect
        val bounds = textBounds ?: return@LaunchedEffect
        val layout = textLayout ?: return@LaunchedEffect
        if (!registrable) {
            registry.unregister(key)
            return@LaunchedEffect
        }
        registry.registerLayout(
            surfaceKey = key,
            elementId = tid,
            elementIndex = elementIndex ?: 0,
            kind = DocumentSelection.Kind.TABLE,
            contentLength = paintedText.length,
            labelPrefixLength = 0,
            bounds = bounds,
            layoutLeft = bounds.left,
            layoutTop = bounds.top,
            layout = layout,
            cell = SelectionSurfaceRegistry.CellRef(tid, placement.rowIndex, placement.columnIndex)
        )
    }
    DisposableEffect(surfaceRegistry, surfaceKey) {
        onDispose { surfaceKey?.let { surfaceRegistry?.unregister(it) } }
    }
    val textPositionModifier = Modifier
        .fillMaxWidth()
        .onGloballyPositioned { coordinates ->
            coordinates.boundsInRoot().let {
                textBounds = SelectionRect(it.left, it.top, it.right, it.bottom)
            }
        }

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
                    // TalkBack can activate the cell; the cell editor then
                    // owns the caret and IME.
                    onClick(label = "Edit cell") {
                        onCellEdit(
                            placement.rowIndex, placement.columnIndex, annotated
                                ?: AnnotatedString(cell.text)
                        )
                        true
                    }
                }
            }
            .then(
                if (isEditable && onCellEdit != null) {
                    Modifier.clickable {
                        onCellEdit(
                            placement.rowIndex, placement.columnIndex, annotated
                                ?: AnnotatedString(cell.text)
                        )
                    }
                } else {
                    Modifier
                }
            ),
        contentAlignment = cell.verticalAlignment.toAlignment()
    ) {
        when {
            // The active cell's text is owned by its text-field editor so the
            // caret and selection are real, not painted approximations.
            editor != null -> editor()

            annotated != null && annotated.isNotEmpty() -> Text(
                text = annotated,
                modifier = textPositionModifier,
                color = fallbackColor,
                textAlign = cell.alignment.toTextAlign(),
                softWrap = cell.textWrap != "nowrap",
                maxLines = if (cell.textWrap == "nowrap") 1 else Int.MAX_VALUE,
                overflow = androidx.compose.ui.text.style.TextOverflow.Clip,
                onTextLayout = { textLayout = it }
            )

            cell.text.isNotEmpty() -> Text(
                text = cell.text,
                modifier = textPositionModifier,
                color = fallbackColor,
                textAlign = cell.alignment.toTextAlign(),
                softWrap = cell.textWrap != "nowrap",
                maxLines = if (cell.textWrap == "nowrap") 1 else Int.MAX_VALUE,
                overflow = androidx.compose.ui.text.style.TextOverflow.Clip,
                onTextLayout = { textLayout = it }
            )
        }
    }
}
