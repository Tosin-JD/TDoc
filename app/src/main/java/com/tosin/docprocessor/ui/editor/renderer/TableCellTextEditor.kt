package com.tosin.docprocessor.ui.editor.renderer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.core.color.DocumentTextColorResolver
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.editor.TableCellEditPolicy
import com.tosin.docprocessor.domain.editor.TextSpanPolicy
import com.tosin.docprocessor.domain.layout.SelectionRect
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.typography.TypographyMode
import com.tosin.docprocessor.ui.components.table.TableUiMapper
import com.tosin.docprocessor.ui.editor.selection.LocalSelectionSurfaceRegistry
import com.tosin.docprocessor.ui.editor.selection.SelectionSurfaceRegistry
import com.tosin.docprocessor.ui.theme.LocalAppIsDarkTheme

/**
 * Edits one table cell with a regular [ThumbTextField], so the cell gets the
 * same default caret, selection highlight and drag handles as every other
 * editable surface.
 *
 * Only the cell the user activated mounts this editor; every other cell stays
 * painted text. Commits go through the editor's rich mutation funnel
 * (`updateTableCell`), so a cell edit is never a direct projection write.
 *
 * TODO10D:
 * - D.3: [onSelectionChange] reports the field's `TextFieldValue` so the
 *   cell-scoped `tableCellSelection` state stays in sync (copy/cut/toolbar).
 * - D.4: the field renders the same styled [AnnotatedString] `CellText`
 *   paints (theme/contrast-resolved span styles). Styles are display-only —
 *   commits still diff plain text via `toTextSpans`, which never reads
 *   `spanStyles` back.
 * - D.5: cross-cell selection is deferred; the field's native selection is
 *   cell-scoped by construction.
 * - D.6: [onNavigationKey] handles arrow keys at text *and* grid boundaries;
 *   [onExitTable] escapes to the adjacent document element at grid edges.
 * - D.2: the mounted editor registers its own selection-surface record under
 *   `"cell:$tableId:$row:$column"` (the painted cell's record is suspended
 *   while the editor is composed).
 */
@Composable
fun TableCellTextEditor(
    table: DocumentElement.Table,
    row: Int,
    column: Int,
    onActivate: () -> Unit,
    onTextChange: (TextFieldValue) -> Unit,
    onSelectionChange: (TextFieldValue) -> Unit = {},
    onMoveCell: (rowDelta: Int, columnDelta: Int) -> Boolean = { _, _ -> false },
    onExitTable: (backward: Boolean) -> Unit = {},
    elementIndex: Int? = null,
    modifier: Modifier = Modifier
) {
    val isDarkMode = LocalAppIsDarkTheme.current
    val tokens = if (isDarkMode) DocumentColorTokens.Dark else DocumentColorTokens.Light
    // Match `CellText`'s effective local background (cell fill → page) so
    // contrast-resolved run colours look identical while editing.
    val uiModel = remember(table) { TableUiMapper().map(table) }
    val cellUi = uiModel.rows.getOrNull(row)?.cells?.getOrNull(column)
    val cellBackgroundArgb = cellUi?.backgroundColorSource
        ?.let { DocumentTextColorResolver.resolveBackgroundColor(it, tokens, isDarkMode) }
        ?: tokens.pageBackground
    val spans = remember(table, row, column) {
        TableCellEditPolicy.spansForGridCell(table, row, column)
    }
    // Cells always render hidden runs (CellText does not filter them), so the
    // field shows the full span text — offsets stay aligned with commits.
    val annotated = remember(spans, tokens, isDarkMode, cellBackgroundArgb) {
        spans?.let {
            AnnotatedStringMappers.spansToAnnotatedString(
                it, tokens, isDarkMode, cellBackgroundArgb,
                mode = TypographyMode.MOBILE_REFLOW
            )
        }
    }
    val text = annotated?.text ?: TextSpanPolicy.text(spans.orEmpty())
    var value by remember(table.id, row, column) {
        mutableStateOf(
            TextFieldValue(
                annotated ?: AnnotatedString(text),
                selection = TextRange(text.length)
            )
        )
    }
    var fieldLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val focusRequester = remember { FocusRequester() }

    // Mounting means this cell just became active — take IME ownership.
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    // An external edit (undo, formatting) can change the cell text underneath
    // the caret; resync unless an IME composition is in flight.
    LaunchedEffect(annotated, text) {
        if (value.composition == null && value.text != text) {
            val caret = value.selection.end.coerceIn(0, text.length)
            value = TextFieldValue(
                annotated ?: AnnotatedString(text),
                selection = TextRange(caret)
            )
        }
    }

    // TODO10D D.2: the active cell owns its surface record while mounted.
    val surfaceRegistry = LocalSelectionSurfaceRegistry.current
    var boxBounds by remember { mutableStateOf<SelectionRect?>(null) }
    val surfaceKey = "cell:${table.id}:$row:$column"
    LaunchedEffect(
        surfaceRegistry, surfaceKey, elementIndex, boxBounds, fieldLayout,
        value.text.length
    ) {
        val registry = surfaceRegistry ?: return@LaunchedEffect
        val bounds = boxBounds ?: return@LaunchedEffect
        val layout = fieldLayout ?: return@LaunchedEffect
        registry.registerLayout(
            surfaceKey = surfaceKey,
            elementId = table.id,
            elementIndex = elementIndex ?: 0,
            kind = DocumentSelection.Kind.TABLE,
            contentLength = value.text.length,
            labelPrefixLength = 0,
            bounds = bounds,
            layoutLeft = bounds.left,
            layoutTop = bounds.top,
            layout = layout,
            cell = SelectionSurfaceRegistry.CellRef(table.id, row, column)
        )
    }
    DisposableEffect(surfaceRegistry, surfaceKey) {
        onDispose { surfaceRegistry?.unregister(surfaceKey) }
    }

    // TODO10D D.6: grid/document boundary navigation. Returns false for
    // in-cell movement so the field handles the key natively; Shift/Ctrl
    // variants stay native (cross-cell selection is deferred, D.5).
    val navigationKeyHandler: (Key, Boolean, Boolean) -> Boolean = handler@{ key, shift, ctrlMeta ->
        if (shift || ctrlMeta) return@handler false
        val caret = value.selection.end.coerceIn(0, value.text.length)
        val collapsed = value.selection.collapsed
        fun boundaryMove(rowDelta: Int, columnDelta: Int, backward: Boolean): Boolean {
            if (!collapsed) return false
            return if (onMoveCell(rowDelta, columnDelta)) {
                true
            } else {
                onExitTable(backward)
                true
            }
        }
        when (key) {
            Key.DirectionLeft ->
                if (collapsed && caret == 0) boundaryMove(0, -1, backward = true) else false

            Key.DirectionRight ->
                if (collapsed && caret >= value.text.length) {
                    boundaryMove(0, 1, backward = false)
                } else {
                    false
                }

            Key.DirectionUp -> {
                val line = fieldLayout?.getLineForOffset(caret) ?: return@handler false
                if (collapsed && line == 0) boundaryMove(-1, 0, backward = true) else false
            }

            Key.DirectionDown -> {
                val layout = fieldLayout ?: return@handler false
                val line = layout.getLineForOffset(caret)
                if (collapsed && line == layout.lineCount - 1) {
                    boundaryMove(1, 0, backward = false)
                } else {
                    false
                }
            }

            else -> false
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { coordinates ->
                coordinates.boundsInRoot().let {
                    boxBounds = SelectionRect(it.left, it.top, it.right, it.bottom)
                }
            }
            // TODO10D D.6: Tab/Shift-Tab move between cells with row
            // wrap-around (moveActiveTableCell semantics); at the grid edge
            // focus would otherwise leave the table silently, so escape to
            // the adjacent document element instead.
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown || event.key != Key.Tab) {
                    return@onPreviewKeyEvent false
                }
                val backward = event.isShiftPressed
                if (onMoveCell(0, if (backward) -1 else 1)) {
                    true
                } else {
                    onExitTable(backward)
                    true
                }
            }
    ) {
        ThumbTextField(
            value = value,
            onValueChange = { newValue ->
                value = newValue
                onTextChange(newValue)
                onSelectionChange(newValue)
            },
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester),
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface
            ),
            cursorColor = MaterialTheme.colorScheme.primary,
            onTextLayout = { fieldLayout = it },
            onNavigationKey = navigationKeyHandler,
            onSelectionChange = onSelectionChange,
            // Enter is a soft line break inside the cell, never a new paragraph.
            onEnterKey = { fieldValue ->
                val caret = fieldValue.selection.end.coerceIn(0, fieldValue.text.length)
                val inserted = fieldValue.text.substring(0, caret) + "\n" +
                        fieldValue.text.substring(caret)
                val updated = fieldValue.copy(
                    text = inserted,
                    selection = TextRange(caret + 1)
                )
                value = updated
                onTextChange(updated)
                onSelectionChange(updated)
                true
            },
            // Backspace at the cell start / Delete at its end move between cells
            // (or escape the table at the grid edge) instead of merging
            // unrelated text; anywhere else the field's own delete applies.
            onBoundaryDelete = { fieldValue, backward ->
                val caret = fieldValue.selection.end.coerceIn(0, fieldValue.text.length)
                val atBoundary = fieldValue.selection.collapsed &&
                        if (backward) caret == 0 else caret >= fieldValue.text.length
                if (!atBoundary) {
                    false
                } else {
                    if (!onMoveCell(0, if (backward) -1 else 1)) {
                        onExitTable(backward)
                    }
                    true
                }
            },
            onFocusChanged = { hasFocus ->
                if (hasFocus) onActivate()
            }
        )
    }
}
