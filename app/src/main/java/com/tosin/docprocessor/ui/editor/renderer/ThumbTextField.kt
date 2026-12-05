package com.tosin.docprocessor.ui.editor.renderer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue

/**
 * BasicTextField wrapper that preserves editor keyboard and mutation callbacks
 * while using Compose's native caret, selection handles, and toolbar.
 */
@Composable
fun ThumbTextField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = TextStyle.Default,
    cursorColor: Color,
    decorationBox: @Composable (innerTextField: @Composable () -> Unit) -> Unit = { it() },
    onSelectionChange: ((TextFieldValue) -> Unit)? = null,
    onEnterKey: ((TextFieldValue) -> Boolean)? = null,
    onBoundaryDelete: ((TextFieldValue, backward: Boolean) -> Boolean)? = null,
    onFocusChanged: ((Boolean) -> Unit)? = null,
    onSelectAll: (() -> Unit)? = null,
    caretColorOverride: Color? = null,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    /**
     * TODO10B B.8: first shot at arrow/Home/End keys for document-level
     * boundary navigation. Return true when handled; false falls through
     * to the field's native handling unchanged.
     */
    onNavigationKey: ((key: Key, shiftPressed: Boolean, ctrlOrMetaPressed: Boolean) -> Boolean)? = null
) {
    Box(
        modifier = modifier
    ) {
        BasicTextField(
            value = value,
            onValueChange = {
                // Report selection-only changes (caret moves, handle drags,
                // select-all) through onSelectionChange; text/composition
                // edits are committed via onValueChange instead so pending
                // caret formatting is consumed by the edit, not cleared
                // before it (TODO6).
                val selectionOnly = it.annotatedString == value.annotatedString &&
                        it.composition == value.composition
                if (selectionOnly) onSelectionChange?.invoke(it)
                onValueChange(it)
            },
            modifier = Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    if (onNavigationKey != null &&
                        com.tosin.docprocessor.ui.editor.selection
                            .DocumentCaretNavigator.isNavigationKey(event.key) &&
                        onNavigationKey(
                            event.key,
                            event.isShiftPressed,
                            event.isCtrlPressed || event.isMetaPressed
                        )
                    ) {
                        return@onPreviewKeyEvent true
                    }
                    when (event.key) {
                        Key.Enter -> {
                            if (event.isShiftPressed) false else onEnterKey?.invoke(value) == true
                        }

                        Key.Backspace -> {
                            value.selection.collapsed &&
                                    onBoundaryDelete?.invoke(value, true) == true
                        }

                        Key.Delete -> {
                            value.selection.collapsed &&
                                    onBoundaryDelete?.invoke(value, false) == true
                        }

                        Key.A -> {
                            val ctrlOrMeta = event.isCtrlPressed || event.isMetaPressed
                            if (ctrlOrMeta && onSelectAll != null) {
                                onSelectAll()
                                true
                            } else {
                                false
                            }
                        }

                        else -> false
                    }
                }
                .onFocusChanged {
                    onFocusChanged?.invoke(it.isFocused)
                },
            textStyle = textStyle,
            onTextLayout = { result -> onTextLayout?.invoke(result) },
            cursorBrush = androidx.compose.ui.graphics.SolidColor(caretColorOverride ?: cursorColor),
            decorationBox = decorationBox
        )
    }
}
