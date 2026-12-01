package com.tosin.docprocessor.ui.editor.layouts.print

import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.domain.editor.CaretDirection
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PositionedElement
import com.tosin.docprocessor.domain.pagination.UnitConverter
import com.tosin.docprocessor.ui.editor.LocalSelectionDragController
import com.tosin.docprocessor.ui.editor.renderer.ThumbTextField

/**
 * Single metric-matched editor for one section heading in Print Layout.
 *
 * Selection/caret mapping is shared with paragraph fragments through the
 * helpers in this package; the heading's own text offsets need no `charStart`
 * adjustment.
 */
@Composable
internal fun ActiveHeaderEditor(
    positionedElement: PositionedElement,
    header: DocumentElement.SectionHeader,
    pageScale: Float,
    unitConverter: UnitConverter,
    tokens: DocumentColorTokens,
    onCommitText: (TextFieldValue) -> Unit,
    onSelectionChange: (DocumentSelection) -> Unit = {},
    onEnterKey: (Int) -> Unit = {},
    onBoundaryDelete: (Boolean) -> Unit = {},
    absoluteCaretOffset: Int? = null,
    canMergeBackward: Boolean = true,
    canMergeForward: Boolean = true,
    selectAllRequested: Boolean = false,
    onSelectAllConsumed: () -> Unit = {},
    onPendingFocusConsumed: () -> Unit = {},
    activeSelection: DocumentSelection? = null,
    modifier: Modifier = Modifier
) {
    val initialCaret = (absoluteCaretOffset ?: header.text.length).coerceIn(0, header.text.length)
    var textFieldValue by remember(header.id) {
        mutableStateOf(
            TextFieldValue(
                text = header.text,
                selection = TextRange(initialCaret)
            )
        )
    }

    // Resync when the heading text changes without a remount (merge into the
    // heading being edited keeps its id); skip during IME composition.
    LaunchedEffect(header.text) {
        if (textFieldValue.composition == null && textFieldValue.text != header.text) {
            val caret = (absoluteCaretOffset ?: textFieldValue.selection.end)
                .coerceIn(0, header.text.length)
            textFieldValue = TextFieldValue(
                text = header.text,
                selection = TextRange(caret)
            )
        }
    }

    fun reportSelection(value: TextFieldValue) {
        onSelectionChange(
            reportDocumentSelection(
                elementId = positionedElement.logicalElementId,
                value = value,
                kind = DocumentSelection.Kind.HEADING_TEXT
            )
        )
    }

    // WF-C12/C13: reflect document-level selections as this field's slice.
    LaunchedEffect(activeSelection) {
        fieldSelectionFor(
            selection = activeSelection,
            elementId = positionedElement.logicalElementId,
            current = textFieldValue,
            offsetBase = 0
        )?.let { textFieldValue = it }
    }

    val dragController = LocalSelectionDragController.current
    val surfaceKey = printSurfaceKey(positionedElement)
    DisposableEffect(surfaceKey, dragController) {
        onDispose { dragController?.unregister(surfaceKey) }
    }
    val dragHandleCallback = handleDragPosition(
        dragController = dragController,
        surfaceKey = surfaceKey,
        elementId = positionedElement.logicalElementId,
        selection = activeSelection,
        fieldSelection = textFieldValue.selection,
        offsetBase = 0
    )
    val textLayoutCallback = dragController?.let { controller ->
        { layout: androidx.compose.ui.text.TextLayoutResult, bounds: androidx.compose.ui.geometry.Rect ->
            reportPrintTextLayout(
                dragController = controller,
                surfaceKey = surfaceKey,
                elementId = positionedElement.logicalElementId,
                kind = DocumentSelection.Kind.HEADING_TEXT,
                layout = layout,
                bounds = bounds,
                contentStart = 0,
                contentEnd = header.text.length
            )
        }
    }
    val navigationCallback = dragController?.let { controller ->
        { value: TextFieldValue, direction: CaretDirection ->
            reportPrintNavigationKey(
                controller = controller,
                surfaceKey = surfaceKey,
                elementId = positionedElement.logicalElementId,
                value = value,
                direction = direction,
                offsetBase = 0
            )
        }
    }

    // Applies a one-shot pending caret (split/merge/paste/delete) exactly
    // once, then releases it so later edits are not snapped back.
    LaunchedEffect(absoluteCaretOffset) {
        if (absoluteCaretOffset != null) {
            val local = absoluteCaretOffset.coerceIn(0, textFieldValue.text.length)
            if (textFieldValue.selection != TextRange(local)) {
                textFieldValue = textFieldValue.copy(selection = TextRange(local))
            }
            onPendingFocusConsumed()
        }
    }

    LaunchedEffect(selectAllRequested) {
        if (selectAllRequested) {
            textFieldValue = textFieldValue.copy(
                selection = TextRange(0, textFieldValue.text.length)
            )
            reportSelection(textFieldValue)
            onSelectAllConsumed()
        }
    }

    val selectionCallback: (TextFieldValue) -> Unit = { reportSelection(it) }
    val enterCallback: (TextFieldValue) -> Boolean = { value ->
        onEnterKey(value.selection.end)
        true
    }
    val deleteCallback: (TextFieldValue, Boolean) -> Boolean = { value, backward ->
        val offset = value.selection.end
        val atBoundary = value.selection.collapsed && if (backward) {
            offset == 0 && canMergeBackward
        } else {
            offset == textFieldValue.text.length && canMergeForward
        }
        if (!atBoundary) {
            false
        } else {
            onBoundaryDelete(backward)
            true
        }
    }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(header.id) {
        focusRequester.requestFocus()
    }

    val baseFontSizePt = when (header.level) {
        1 -> 24f
        2 -> 18f
        else -> 14f
    }
    val scaledFontSize = (baseFontSizePt * pageScale).sp
    val scaledLineHeight = (baseFontSizePt * 1.3f * pageScale).sp

    Box(
        modifier = positionedEditorModifier(
            positionedElement = positionedElement,
            pageScale = pageScale,
            unitConverter = unitConverter,
            modifier = modifier
        )
    ) {
        ThumbTextField(
            value = textFieldValue,
            onValueChange = { newValue ->
                textFieldValue = newValue
                onCommitText(newValue)
            },
            onSelectionChange = selectionCallback,
            onEnterKey = enterCallback,
            onBoundaryDelete = deleteCallback,
            onHandleDragPosition = dragHandleCallback,
            onHandleDragEnd = { dragController?.end() },
            onTextLayoutResult = textLayoutCallback,
            onNavigationKey = navigationCallback,
            modifier = Modifier
                .matchParentSize()
                .onGloballyPositioned { coords ->
                    dragController?.register(
                        surfaceKey = surfaceKey,
                        elementId = positionedElement.logicalElementId,
                        bounds = coords.boundsInRoot(),
                        startOffset = 0,
                        endOffset = header.text.length
                    )
                }
                .focusRequester(focusRequester),
            textStyle = TextStyle(
                fontSize = scaledFontSize,
                lineHeight = scaledLineHeight,
                fontWeight = FontWeight.Bold,
                color = Color(tokens.contentText),
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Proportional,
                    trim = LineHeightStyle.Trim.None
                )
            ),
            cursorColor = MaterialTheme.colorScheme.primary,
            decorationBox = { innerTextField -> innerTextField() },
        )
    }
}
