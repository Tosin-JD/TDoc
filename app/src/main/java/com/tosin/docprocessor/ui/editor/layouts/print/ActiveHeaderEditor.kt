package com.tosin.docprocessor.ui.editor.layouts.print

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PositionedElement
import com.tosin.docprocessor.domain.pagination.UnitConverter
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
    onPendingFocusConsumed: () -> Unit = {},
    activeSelection: DocumentSelection? = null,
    onNavigationKey: PrintNavigationKeyHandler? = null,
    suppressNativeSelection: Boolean = false,
    modifier: Modifier = Modifier
) {
    val initialCaret = (absoluteCaretOffset ?: header.text.length).coerceIn(0, header.text.length)
    // Key field state on the per-layout-pass fragment identity, not the
    // element id, so a re-fragmented heading remounts with fresh state
    // (TODO10A A.1).
    val fragmentKey = PrintFragmentResolver.key(positionedElement)
    var textFieldValue by remember(fragmentKey) {
        mutableStateOf(
            TextFieldValue(
                text = header.text,
                selection = TextRange(initialCaret)
            )
        )
    }

    // Resync when the heading text changes without a remount (merge into the
    // heading being edited keeps its id); skip during IME composition.
    LaunchedEffect(fragmentKey, header.text) {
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
    LaunchedEffect(activeSelection, fragmentKey) {
        fieldSelectionFor(
            selection = activeSelection,
            elementId = positionedElement.logicalElementId,
            current = textFieldValue,
            offsetBase = 0
        )?.let { textFieldValue = it }
    }

    // Applies a one-shot pending caret (split/merge/paste/delete) exactly
    // once, then releases it so later edits are not snapped back.
    LaunchedEffect(absoluteCaretOffset, fragmentKey) {
        if (absoluteCaretOffset != null) {
            val local = absoluteCaretOffset.coerceIn(0, textFieldValue.text.length)
            if (textFieldValue.selection != TextRange(local)) {
                textFieldValue = textFieldValue.copy(selection = TextRange(local))
            }
            onPendingFocusConsumed()
        }
    }

    val selectionCallback: (TextFieldValue) -> Unit = { reportSelection(it) }

    // TODO10C C.7: fragment-aware arrow/Home/End navigation (headings never
    // fragment, but share the element-boundary path with paragraphs).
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

    // TODO10C C.4/B.6: overlay-owned selections suppress the native highlight.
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
    LaunchedEffect(fragmentKey) {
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
}
