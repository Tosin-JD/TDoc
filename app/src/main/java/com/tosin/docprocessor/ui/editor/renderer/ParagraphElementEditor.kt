package com.tosin.docprocessor.ui.editor.renderer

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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.document.model.StyleCatalogue
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.editor.ParagraphSplitPolicy
import com.tosin.docprocessor.domain.editor.TextSpanPolicy
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.typography.TypographyMode
import com.tosin.docprocessor.ui.editor.LocalSelectionDragController
import com.tosin.docprocessor.ui.theme.LocalAppIsDarkTheme

/**
 * Commands used by [ParagraphElementEditor]. All document changes are made by
 * the caller through `EditorViewModel`; this editor only reports intent.
 */
public data class ParagraphEditorCallbacks(
    /** Report a text selection change. */
    val onSelectionChange: (DocumentSelection) -> Unit,
    /** Commit the whole paragraph text at [index] (caret offset + IME state included). */
    val onTextChange: (index: Int, value: TextFieldValue) -> Unit,
    /** Split the block at a content offset. */
    val onSplitAtCaret: (elementId: String, offset: Int) -> Unit,
    /** Merge this block into the previous one. */
    val onMergeBackward: (elementId: String) -> Unit,
    /** Merge the next block into this one. */
    val onMergeForward: (elementId: String) -> Unit,
    /** Clear the one-shot focus request after honouring it. */
    val onConsumePendingFocus: () -> Unit,
    /** Clear the one-shot select-all request after honouring it. */
    val onConsumeSelectAllRequest: () -> Unit,
    /** Select all editable text in the document, not only this field. */
    val onSelectAll: () -> Unit,
    /** Report whether this field owns keyboard focus (for chrome such as drag handles). */
    val onFocusChanged: (Boolean) -> Unit
)

/**
 * Editable/read-only view of one paragraph, with rich text styles, pending
 * focus/select-all requests and cross-element selection handles (WF-C11–C13).
 */
@Composable
public fun ParagraphElementEditor(
    element: DocumentElement.Paragraph,
    index: Int,
    isEditable: Boolean,
    showHiddenText: Boolean,
    activeSelection: DocumentSelection?,
    pendingFocusElementId: String?,
    pendingFocusOffset: Int,
    pendingSelectAllElementId: String?,
    callbacks: ParagraphEditorCallbacks,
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
    var fieldValue by remember(element.id) {
        mutableStateOf(TextFieldValue(textModel.text))
    }
    LaunchedEffect(element.id, textModel.text, isEditable) {
        if (fieldValue.composition == null && fieldValue.annotatedString != textModel.text) {
            val oldText = fieldValue.text
            val nextText = textModel.text.text
            val cursor = fieldValue.selection.end.coerceIn(0, nextText.length)
            fieldValue = TextFieldValue(
                annotatedString = textModel.text,
                selection = if (oldText == nextText) fieldValue.selection else TextRange(cursor)
            )
        }
    }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(pendingFocusElementId) {
        if (pendingFocusElementId == element.id) {
            val offset = ParagraphSplitPolicy.fieldOffsetForContentOffset(element, pendingFocusOffset)
            fieldValue = fieldValue.copy(selection = TextRange(offset))
            focusRequester.requestFocus()
            callbacks.onConsumePendingFocus()
        }
    }
    LaunchedEffect(pendingSelectAllElementId) {
        if (pendingSelectAllElementId == element.id) {
            callbacks.onSelectAll()
            callbacks.onConsumeSelectAllRequest()
        }
    }
    // WF-C12/C13: reflect document-level selections (granularity commands,
    // cross-element drags) as this field's text selection slice so every
    // covered block highlights independently.
    LaunchedEffect(activeSelection) {
        fieldValue = applyRendererSelectionSlice(fieldValue, activeSelection, element.id) {
            ParagraphSplitPolicy.fieldOffsetForContentOffset(element, it)
        }
    }
    val dragController = LocalSelectionDragController.current
    val surfaceKey = rendererSurfaceKey(element.id)
    val labelLength = element.listLabel?.let { "$it ".length } ?: 0
    val contentLength = TextSpanPolicy.length(element.spans)
    val dragModifier = rendererSelectionDragModifier(surfaceKey)

    if (isEditable) {
        ThumbTextField(
            value = fieldValue,
            onValueChange = {
                fieldValue = it
                // Commit before reporting the selection so a pending
                // collapsed-caret format is consumed by the edit itself and
                // only cleared afterwards by caret-move handling. During IME
                // composition the pending format must survive until the
                // non-composing commit, so the report is skipped (TODO6).
                callbacks.onTextChange(index, it)
                if (it.composition == null) {
                    callbacks.onSelectionChange(
                        DocumentSelection(
                            elementId = element.id,
                            start = ParagraphSplitPolicy.contentOffsetForFieldOffset(element, it.selection.min),
                            end = ParagraphSplitPolicy.contentOffsetForFieldOffset(element, it.selection.max),
                            kind = DocumentSelection.Kind.PARAGRAPH_TEXT
                        )
                    )
                }
            },
            onSelectionChange = { value ->
                callbacks.onSelectionChange(
                    DocumentSelection(
                        elementId = element.id,
                        start = ParagraphSplitPolicy.contentOffsetForFieldOffset(element, value.selection.min),
                        end = ParagraphSplitPolicy.contentOffsetForFieldOffset(element, value.selection.max),
                        kind = DocumentSelection.Kind.PARAGRAPH_TEXT
                    )
                )
            },
            onSelectAll = callbacks.onSelectAll,
            onEnterKey = { value ->
                callbacks.onSplitAtCaret(
                    element.id,
                    ParagraphSplitPolicy.contentOffsetForFieldOffset(element, value.selection.end)
                )
                true
            },
            onBoundaryDelete = { value, backward ->
                if (!value.selection.collapsed) {
                    false
                } else {
                    val offset = ParagraphSplitPolicy.contentOffsetForFieldOffset(element, value.selection.end)
                    val length = TextSpanPolicy.length(element.spans)
                    val atBoundary = if (backward) offset <= 0 else offset >= length
                    if (!atBoundary) {
                        false
                    } else {
                        if (backward) callbacks.onMergeBackward(element.id) else callbacks.onMergeForward(element.id)
                        true
                    }
                }
            },
            onHandleDragPosition = dragController?.let { controller ->
                { position: Offset, endpoint: Int ->
                    reportRendererHandleDrag(
                        controller = controller,
                        surfaceKey = surfaceKey,
                        elementId = element.id,
                        slice = rendererSelectionSlice(activeSelection, element.id),
                        fieldSelection = fieldValue.selection,
                        position = position,
                        endpoint = endpoint
                    ) { offset ->
                        ParagraphSplitPolicy.contentOffsetForFieldOffset(element, offset)
                    }
                }
            },
            onHandleDragEnd = { dragController?.end() },
            onFocusChanged = { focused ->
                callbacks.onFocusChanged(focused)
            },
            onTextLayoutResult = dragController?.let { controller ->
                { layout, bounds ->
                    reportRendererTextLayout(
                        controller = controller,
                        surfaceKey = surfaceKey,
                        elementId = element.id,
                        elementIndex = index,
                        kind = DocumentSelection.Kind.PARAGRAPH_TEXT,
                        layout = layout,
                        bounds = bounds,
                        fieldLength = fieldValue.text.length,
                        fieldOffsetStart = labelLength,
                        contentStart = 0,
                        contentEnd = contentLength,
                        offsetBase = 0
                    )
                }
            },
            onNavigationKey = dragController?.let { controller ->
                { value, direction ->
                    reportRendererNavigationKey(
                        controller = controller,
                        surfaceKey = surfaceKey,
                        elementId = element.id,
                        value = value,
                        direction = direction
                    ) { offset ->
                        ParagraphSplitPolicy.contentOffsetForFieldOffset(element, offset)
                    }
                }
            },
            selectionBackgroundOverride = if (activeSelection != null) Color.Transparent else null,
            caretColorOverride = if (activeSelection != null) Color.Transparent else null,
            modifier = modifier
                .fillMaxWidth()
                .padding(
                    start = textModel.indentStart,
                    end = textModel.indentEnd,
                    top = 4.dp + textModel.spaceBefore,
                    bottom = 4.dp + textModel.spaceAfter
                )
                .then(dragModifier)
                .focusRequester(focusRequester),
            textStyle = textModel.textStyle.copy(textAlign = textModel.textAlign),
            cursorColor = MaterialTheme.colorScheme.primary
        )
    } else {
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
        )
    }
}
