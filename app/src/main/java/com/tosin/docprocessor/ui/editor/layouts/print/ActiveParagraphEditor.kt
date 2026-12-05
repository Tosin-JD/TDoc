package com.tosin.docprocessor.ui.editor.layouts.print

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PositionedElement
import com.tosin.docprocessor.domain.pagination.UnitConverter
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
    onPendingFocusConsumed: () -> Unit = {},
    activeSelection: DocumentSelection? = null,
    selectionOffsetBase: Int = positionedElement.charStart,
    markerLabel: String? = paragraph.listLabel,
    onNavigationKey: PrintNavigationKeyHandler? = null,
    suppressNativeSelection: Boolean = false,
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
        ?: (selectionOffsetBase + textModel.text.length)) - selectionOffsetBase
    // Fragments of one logical element share `element.id`; key field state on
    // the per-layout-pass fragment identity so switching fragments remounts
    // the field with the right text and caret (TODO10A A.1).
    val fragmentKey = PrintFragmentResolver.key(positionedElement)
    var textFieldValue by remember(fragmentKey) {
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
    LaunchedEffect(fragmentKey, textModel.text, selectionOffsetBase, positionedElement.charEnd) {
        if (textFieldValue.composition == null && textFieldValue.text != textModel.text.text) {
            val caret = ((absoluteCaretOffset
                ?: (selectionOffsetBase + textFieldValue.selection.end))
                    - selectionOffsetBase).coerceIn(0, textModel.text.length)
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
                offsetBase = selectionOffsetBase
            )
        )
    }

    // WF-C12/C13: reflect document-level selections as this fragment's local
    // selection slice (logical offsets minus charStart).
    LaunchedEffect(activeSelection, fragmentKey) {
        fieldSelectionFor(
            selection = activeSelection,
            elementId = positionedElement.logicalElementId,
            current = textFieldValue,
            offsetBase = selectionOffsetBase
        )?.let { textFieldValue = it }
    }

    // Applies a one-shot pending caret (split/merge/paste/delete) exactly
    // once, then releases it so later edits are not snapped back.
    LaunchedEffect(absoluteCaretOffset, fragmentKey) {
        if (absoluteCaretOffset != null) {
            val local = (absoluteCaretOffset - selectionOffsetBase)
                .coerceIn(0, textFieldValue.text.length)
            if (textFieldValue.selection != TextRange(local)) {
                textFieldValue = textFieldValue.copy(selection = TextRange(local))
            }
            onPendingFocusConsumed()
        }
    }

    val selectionCallback: (TextFieldValue) -> Unit = { reportSelection(it) }

    // TODO10C C.7: fragment-aware arrow/Home/End navigation. The field's own
    // TextLayoutResult supplies first/last-line info; the handler in
    // PrintLayout owns fragment/document boundary decisions.
    var fieldLayout by remember(fragmentKey) { mutableStateOf<TextLayoutResult?>(null) }
    val navigationKeyHandler: ((Key, Boolean, Boolean) -> Boolean)? =
        onNavigationKey?.let { handler ->
            { key, shift, ctrlMeta ->
                val caret = textFieldValue.selection.end
                    .coerceIn(0, textFieldValue.text.length)
                val line = fieldLayout?.getLineForOffset(caret)
                handler.onNavigationKey(
                    key = key,
                    shiftPressed = shift,
                    ctrlOrMetaPressed = ctrlMeta,
                    caretOffset = caret,
                    selectionCollapsed = textFieldValue.selection.collapsed,
                    isFirstLine = line == 0,
                    isLastLine = fieldLayout != null && line == fieldLayout!!.lineCount - 1
                )
            }
        }

    // TODO10C C.4/B.6: when the print overlay owns the selection, suppress
    // the field's native highlight (same rule as mobile).
    val fieldColors = if (suppressNativeSelection) {
        remember {
            TextSelectionColors(
                handleColor = Color.Transparent,
                backgroundColor = Color.Transparent
            )
        }
    } else {
        LocalTextSelectionColors.current
    }

    val enterCallback: (TextFieldValue) -> Boolean = { value ->
        onEnterKey(selectionOffsetBase + value.selection.end)
        true
    }
    val deleteCallback: (TextFieldValue, Boolean) -> Boolean = { value, backward ->
        val offset = value.selection.end
        // canMergeBackward is charStart == 0 (first fragment = block start);
        // selectionOffsetBase is charStart - labelOffset (-3 on a split
        // list's first fragment) and must not gate the boundary (TODO10C C.6).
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
    LaunchedEffect(fragmentKey) {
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
        if (markerLabel != null) {
            val labelFontSize = (12f * pageScale).sp
            Row(modifier = Modifier.matchParentSize()) {
                Text(
                    text = "$markerLabel ",
                    style = textModel.textStyle.copy(
                        fontSize = labelFontSize,
                        color = Color(tokens.contentText)
                    ),
                    modifier = Modifier.padding(end = (4f * pageScale).dp)
                )
                CompositionLocalProvider(LocalTextSelectionColors provides fieldColors) {
                    ThumbTextField(
                        value = textFieldValue,
                        onValueChange = { newValue ->
                            textFieldValue = newValue
                            onCommitText(newValue)
                        },
                        onSelectionChange = selectionCallback,
                        onEnterKey = enterCallback,
                        onBoundaryDelete = deleteCallback,
                        onNavigationKey = navigationKeyHandler,
                        onTextLayout = { fieldLayout = it },
                        modifier = Modifier.weight(1f).focusRequester(focusRequester),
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
        } else {
            CompositionLocalProvider(LocalTextSelectionColors provides fieldColors) {
                ThumbTextField(
                    value = textFieldValue,
                    onValueChange = { newValue ->
                        textFieldValue = newValue
                        onCommitText(newValue)
                    },
                    onSelectionChange = selectionCallback,
                    onEnterKey = enterCallback,
                    onBoundaryDelete = deleteCallback,
                    onNavigationKey = navigationKeyHandler,
                    onTextLayout = { fieldLayout = it },
                    modifier = Modifier.matchParentSize().focusRequester(focusRequester),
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
}
