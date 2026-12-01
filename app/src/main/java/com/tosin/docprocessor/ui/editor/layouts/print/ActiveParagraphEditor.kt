package com.tosin.docprocessor.ui.editor.layouts.print

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.domain.editor.CaretDirection
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PositionedElement
import com.tosin.docprocessor.domain.pagination.UnitConverter
import com.tosin.docprocessor.ui.editor.LocalSelectionDragController
import com.tosin.docprocessor.ui.editor.renderer.DocumentTextStyleMapper
import com.tosin.docprocessor.ui.editor.renderer.ThumbTextField

/**
 * Single metric-matched editor for one paragraph fragment in Print Layout.
 *
 * The list label is isolated from the editable text so list markers cannot be
 * corrupted by typing. Caret/selection plumbing is shared with headings via
 * the helpers in this package.
 */
@Composable
internal fun ActiveParagraphEditor(
    positionedElement: PositionedElement,
    paragraph: DocumentElement.Paragraph,
    pageScale: Float,
    unitConverter: UnitConverter,
    tokens: DocumentColorTokens,
    isDarkMode: Boolean,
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
    val styleMapper = remember { DocumentTextStyleMapper() }
    val textModel = remember(paragraph, pageScale, isDarkMode) {
        styleMapper.map(
            paragraph = paragraph,
            baseStyle = TextStyle.Default,
            isDarkMode = isDarkMode,
            scale = pageScale,
            includeListLabel = false
        )
    }

    val initialCaret = (absoluteCaretOffset
        ?: (positionedElement.charStart + textModel.text.length)) - positionedElement.charStart
    var textFieldValue by remember(positionedElement.elementId) {
        mutableStateOf(
            TextFieldValue(
                annotatedString = textModel.text,
                selection = TextRange(initialCaret.coerceIn(0, textModel.text.length))
            )
        )
    }

    // Resync when the logical element's text changes without a remount
    // (e.g. forward merge into the element being edited); skip during IME
    // composition. Honors a pending absolute caret offset when present.
    LaunchedEffect(textModel.text, positionedElement.charStart, positionedElement.charEnd) {
        if (textFieldValue.composition == null && textFieldValue.text != textModel.text.text) {
            val caret = ((absoluteCaretOffset
                ?: (positionedElement.charStart + textFieldValue.selection.end))
                    - positionedElement.charStart).coerceIn(0, textModel.text.length)
            textFieldValue = TextFieldValue(
                annotatedString = textModel.text,
                selection = TextRange(caret)
            )
        }
    }

    fun reportSelection(value: TextFieldValue) {
        onSelectionChange(
            reportDocumentSelection(
                elementId = positionedElement.logicalElementId,
                value = value,
                kind = DocumentSelection.Kind.PARAGRAPH_TEXT,
                offsetBase = positionedElement.charStart
            )
        )
    }

    // WF-C12/C13: reflect document-level selections as this fragment's local
    // selection slice (logical offsets minus charStart).
    LaunchedEffect(activeSelection) {
        fieldSelectionFor(
            selection = activeSelection,
            elementId = positionedElement.logicalElementId,
            current = textFieldValue,
            offsetBase = positionedElement.charStart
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
        offsetBase = positionedElement.charStart
    )

    val entryEndOffset = positionedElement.charEnd
        .takeIf { it > positionedElement.charStart }
        ?: (positionedElement.charStart + textModel.text.length)
    val textLayoutCallback = dragController?.let { controller ->
        { layout: androidx.compose.ui.text.TextLayoutResult, bounds: androidx.compose.ui.geometry.Rect ->
            reportPrintTextLayout(
                dragController = controller,
                surfaceKey = surfaceKey,
                elementId = positionedElement.logicalElementId,
                kind = DocumentSelection.Kind.PARAGRAPH_TEXT,
                layout = layout,
                bounds = bounds,
                contentStart = positionedElement.charStart,
                contentEnd = entryEndOffset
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
                offsetBase = positionedElement.charStart
            )
        }
    }

    // Applies a one-shot pending caret (split/merge/paste/delete) exactly
    // once, then releases it so later edits are not snapped back.
    LaunchedEffect(absoluteCaretOffset) {
        if (absoluteCaretOffset != null) {
            val local = (absoluteCaretOffset - positionedElement.charStart)
                .coerceIn(0, textFieldValue.text.length)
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
        onEnterKey(positionedElement.charStart + value.selection.end)
        true
    }
    val deleteCallback: (TextFieldValue, Boolean) -> Boolean = { value, backward ->
        val offset = value.selection.end
        val atBoundary = value.selection.collapsed && if (backward) {
            positionedElement.charStart == 0 && offset == 0 && canMergeBackward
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
    LaunchedEffect(positionedElement.elementId) {
        focusRequester.requestFocus()
    }

    Box(
        modifier = positionedEditorModifier(
            positionedElement = positionedElement,
            pageScale = pageScale,
            unitConverter = unitConverter,
            modifier = modifier
        )
    ) {
        if (paragraph.listLabel != null) {
            val labelFontSize = (12f * pageScale).sp
            Row(modifier = Modifier.matchParentSize()) {
                Text(
                    text = "${paragraph.listLabel} ",
                    style = textModel.textStyle.copy(
                        fontSize = labelFontSize,
                        color = Color(tokens.contentText)
                    ),
                    modifier = Modifier.padding(end = (4f * pageScale).dp)
                )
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
                        .weight(1f)
                        .onGloballyPositioned { coords ->
                            dragController?.register(
                                surfaceKey = surfaceKey,
                                elementId = positionedElement.logicalElementId,
                                bounds = coords.boundsInRoot(),
                                startOffset = positionedElement.charStart,
                                endOffset = entryEndOffset
                            )
                        }
                        .focusRequester(focusRequester),
                    textStyle = textModel.textStyle.copy(
                        textAlign = textModel.textAlign,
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
        } else {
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
                            startOffset = positionedElement.charStart,
                            endOffset = entryEndOffset
                        )
                    }
                    .focusRequester(focusRequester),
                textStyle = textModel.textStyle.copy(
                    textAlign = textModel.textAlign,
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
}
