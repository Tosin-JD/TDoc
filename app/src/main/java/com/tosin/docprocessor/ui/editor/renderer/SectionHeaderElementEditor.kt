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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.document.model.StyleCatalogue
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.typography.TypographyMode
import com.tosin.docprocessor.ui.editor.LocalSelectionDragController
import com.tosin.docprocessor.ui.theme.LocalAppIsDarkTheme

/** Commands used by [SectionHeaderElementEditor]; no document state lives here. */
public data class SectionHeaderEditorCallbacks(
    /** Report a text selection change. */
    val onSelectionChange: (DocumentSelection) -> Unit,
    /** Commit the whole heading text at [index] (caret offset + IME state included). */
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
 * Editable/read-only view of a section heading. Run formatting comes from the
 * document's own spans via [DocumentTextStyleMapper]; the heading level only
 * supplies the fallback base style for runs without authored sizes, and is
 * exposed to assistive technology.
 */
@Composable
public fun SectionHeaderElementEditor(
    element: DocumentElement.SectionHeader,
    index: Int,
    isEditable: Boolean,
    showHiddenText: Boolean,
    activeSelection: DocumentSelection?,
    pendingFocusElementId: String?,
    pendingFocusOffset: Int,
    pendingSelectAllElementId: String?,
    callbacks: SectionHeaderEditorCallbacks,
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
    // Expose heading levels to assistive technology so long documents
    // can be navigated by structure.
    val headingModifier = Modifier.semantics { heading() }
    var headerValue by remember(element.id) {
        mutableStateOf(TextFieldValue(textModel.text))
    }
    // Resync when the model text changes externally (merge, split,
    // fragment commit) while the element id survives; skip while an
    // IME composition is active so in-progress text is not clobbered.
    LaunchedEffect(element.id, textModel.text, isEditable) {
        if (headerValue.composition == null && headerValue.annotatedString != textModel.text) {
            val oldText = headerValue.text
            val nextText = textModel.text.text
            val cursor = headerValue.selection.end.coerceIn(0, nextText.length)
            headerValue = TextFieldValue(
                annotatedString = textModel.text,
                selection = if (oldText == nextText) headerValue.selection else TextRange(cursor)
            )
        }
    }
    val headerFocusRequester = remember { FocusRequester() }
    LaunchedEffect(pendingFocusElementId) {
        if (pendingFocusElementId == element.id) {
            headerValue = headerValue.copy(selection = TextRange(pendingFocusOffset))
            headerFocusRequester.requestFocus()
            callbacks.onConsumePendingFocus()
        }
    }
    LaunchedEffect(pendingSelectAllElementId) {
        if (pendingSelectAllElementId == element.id) {
            callbacks.onSelectAll()
            callbacks.onConsumeSelectAllRequest()
        }
    }
    // WF-C12/C13: reflect document-level selections as this field's
    // text selection slice (see the paragraph editor).
    LaunchedEffect(activeSelection) {
        headerValue = applyRendererSelectionSlice(headerValue, activeSelection, element.id)
    }
    val dragController = LocalSelectionDragController.current
    val surfaceKey = rendererSurfaceKey(element.id)
    val dragModifier = rendererSelectionDragModifier(surfaceKey)

    if (isEditable) {
        ThumbTextField(
            value = headerValue,
            onValueChange = {
                headerValue = it
                callbacks.onTextChange(index, it)
                if (it.composition == null) {
                    callbacks.onSelectionChange(
                        DocumentSelection(
                            elementId = element.id,
                            start = it.selection.min,
                            end = it.selection.max,
                            kind = DocumentSelection.Kind.HEADING_TEXT
                        )
                    )
                }
            },
            onSelectionChange = { value ->
                callbacks.onSelectionChange(
                    DocumentSelection(
                        elementId = element.id,
                        start = value.selection.min,
                        end = value.selection.max,
                        kind = DocumentSelection.Kind.HEADING_TEXT
                    )
                )
            },
            onSelectAll = callbacks.onSelectAll,
            onEnterKey = { value ->
                callbacks.onSplitAtCaret(element.id, value.selection.end)
                true
            },
            onBoundaryDelete = { value, backward ->
                if (!value.selection.collapsed) {
                    false
                } else {
                    val atBoundary =
                        if (backward) value.selection.end <= 0 else value.selection.end >= element.text.length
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
                        fieldSelection = headerValue.selection,
                        position = position,
                        endpoint = endpoint
                    )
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
                        kind = DocumentSelection.Kind.HEADING_TEXT,
                        layout = layout,
                        bounds = bounds,
                        fieldLength = headerValue.text.length,
                        fieldOffsetStart = 0,
                        contentStart = 0,
                        contentEnd = element.text.length,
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
                    )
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
                .focusRequester(headerFocusRequester),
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
                .then(headingModifier)
        )
    }
}
