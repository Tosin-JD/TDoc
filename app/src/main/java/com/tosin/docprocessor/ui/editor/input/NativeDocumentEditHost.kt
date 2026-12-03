package com.tosin.docprocessor.ui.editor.input

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.focusable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.editableText
import androidx.compose.ui.semantics.insertTextAtCursor
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setText
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.sp

@Composable
fun NativeDocumentEditHost(
    elementId: String,
    text: String,
    selectionStart: Int,
    selectionEnd: Int,
    isActive: Boolean,
    onActivate: () -> Unit,
    onTextChange: (String, String, Int, Int, Boolean) -> Unit,
    onSelectionChange: (Int, Int) -> Unit,
    onEnter: (Int) -> Unit,
    onBoundaryDelete: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    textSizeSp: Float = 16f,
    textColor: Color = Color(0xFF202124),
    /**
     * False when an external overlay (mobile selection registry, print canvas)
     * owns caret/selection paint; the native view keeps IME + hit-testing only.
     */
    paintsOwnSelection: Boolean = true,
    /** TalkBack label for surfaces without their own painted text node. */
    contentDescription: String? = null
) {
    val density = LocalDensity.current
    val controller = remember(elementId) { NativeDocumentEditController() }
    controller.onActivate = onActivate
    controller.onTextChange = onTextChange
    controller.onSelectionChange = onSelectionChange
    controller.onEnter = onEnter
    controller.onBoundaryDelete = onBoundaryDelete
    SideEffect { controller.sync(text, selectionStart, selectionEnd) }

    LaunchedEffect(elementId, isActive) {
        if (isActive) controller.requestFocus = true
    }
    val requestFocus = controller.requestFocus

    // Compose/accessibility text entry inserts at the caret or replaces the
    // selection, matching the IME path so both routes agree.
    fun commitSemanticText(inserted: String) {
        val current = controller.text
        val start = controller.selectionStart.coerceIn(0, current.length)
        val end = controller.selectionEnd.coerceIn(0, current.length)
        val committed = current.substring(0, minOf(start, end)) +
                inserted +
                current.substring(maxOf(start, end).coerceAtMost(current.length))
        val caret = minOf(start, end) + inserted.length
        onTextChange(current, committed, caret, caret, false)
    }

    DocumentEditingAndroidView(
        host = controller,
        displayText = controller.text,
        selectionStart = controller.selectionStart,
        selectionEnd = controller.selectionEnd,
        requestFocus = requestFocus,
        isActive = isActive,
        textSizePx = with(density) { textSizeSp.sp.toPx() },
        textColor = textColor.toArgbInt(),
        paintsOwnSelection = paintsOwnSelection,
        // P3-T07 / P5-T08: the Android view is the IME target; this Compose
        // semantics node mirrors it so TalkBack, Compose test tooling and
        // accessibility services can address the same editable surface.
        modifier = modifier
            // Focusable so accessibility services and test tooling can request
            // focus of the editable surface. The Android view still owns the
            // real IME session; focus is handed to it by the activation effect
            // above, not from this node's focus state — forwarding each Compose
            // focus change would make the two focus targets fight and never
            // settle.
            .focusable()
            .semantics(mergeDescendants = true) {
                editableText = AnnotatedString(controller.text)
                contentDescription?.let { this.contentDescription = it }
                setText { incoming ->
                    commitSemanticText(incoming.text)
                    true
                }
                insertTextAtCursor { incoming ->
                    commitSemanticText(incoming.text)
                    true
                }
            },
        contentDescription = contentDescription
    )
}

private fun Color.toArgbInt(): Int = android.graphics.Color.argb(
    (alpha * 255).toInt(),
    (red * 255).toInt(),
    (green * 255).toInt(),
    (blue * 255).toInt()
)

private class NativeDocumentEditController : DocumentEditingView.Host {
    var text by mutableStateOf("")
        private set
    var selectionStart by mutableStateOf(0)
        private set
    var selectionEnd by mutableStateOf(0)
        private set
    var requestFocus by mutableStateOf(false)

    var onActivate: () -> Unit = {}
    var onTextChange: (String, String, Int, Int, Boolean) -> Unit = { _, _, _, _, _ -> }
    var onSelectionChange: (Int, Int) -> Unit = { _, _ -> }
    var onEnter: (Int) -> Unit = {}
    var onBoundaryDelete: (Boolean) -> Unit = {}

    private var composingStart: Int? = null
    private var composingEnd: Int? = null

    fun sync(nextText: String, start: Int, end: Int) {
        if (composingStart != null) return
        if (text != nextText) {
            text = nextText
            selectionStart = selectionStart.coerceIn(0, text.length)
            selectionEnd = selectionEnd.coerceIn(0, text.length)
        }
        setSelectionState(start, end)
    }

    override fun onActivated() {
        onActivate()
    }

    override fun onFocusChanged(hasFocus: Boolean) {
        if (hasFocus) requestFocus = false
    }

    override fun requestFocusWhenAttached(): Boolean = requestFocus

    override fun onFocusRequested() {
        requestFocus = false
    }

    override fun textBeforeCaret(limit: Int): CharSequence {
        val caret = minOf(selectionStart, selectionEnd)
        return text.subSequence((caret - limit.coerceAtLeast(0)).coerceAtLeast(0), caret)
    }

    override fun textAfterCaret(limit: Int): CharSequence {
        val caret = maxOf(selectionStart, selectionEnd)
        return text.subSequence(caret, (caret + limit.coerceAtLeast(0)).coerceAtMost(text.length))
    }

    override fun selectedText(): CharSequence =
        text.subSequence(minOf(selectionStart, selectionEnd), maxOf(selectionStart, selectionEnd))

    override fun commitText(text: CharSequence, newCursor: Int) {
        replaceSelection(text, newCursor, composing = false)
    }

    override fun setComposingText(text: CharSequence, newCursor: Int) {
        replaceSelection(text, newCursor, composing = true)
    }

    private fun replaceSelection(inserted: CharSequence, newCursor: Int, composing: Boolean) {
        val previousText = text
        val start = composingStart ?: minOf(selectionStart, selectionEnd)
        val end = composingEnd ?: maxOf(selectionStart, selectionEnd)
        val before = this.text.substring(0, start)
        val after = this.text.substring(end)
        val next = before + inserted + after
        val insertedEnd = start + inserted.length
        val caret = if (newCursor > 0) {
            insertedEnd + newCursor - 1
        } else {
            start + newCursor
        }.coerceIn(0, next.length)
        text = next
        selectionStart = caret
        selectionEnd = caret
        if (composing) {
            composingStart = start
            composingEnd = insertedEnd
        } else {
            composingStart = null
            composingEnd = null
        }
        onTextChange(previousText, next, caret, caret, composing)
        if (!composing) onSelectionChange(caret, caret)
    }

    override fun setComposingRegion(start: Int, end: Int) {
        composingStart = minOf(start, end).coerceIn(0, text.length)
        composingEnd = maxOf(start, end).coerceIn(0, text.length)
    }

    override fun deleteBeforeCaret(length: Int) {
        deleteRange(backward = true, length = length)
    }

    override fun deleteAfterCaret(length: Int) {
        deleteRange(backward = false, length = length)
    }

    private fun deleteRange(backward: Boolean, length: Int) {
        if (length <= 0) return
        val start: Int
        val end: Int
        if (selectionStart != selectionEnd) {
            start = minOf(selectionStart, selectionEnd)
            end = maxOf(selectionStart, selectionEnd)
        } else if (backward) {
            if (selectionStart == 0) {
                onBoundaryDelete(true)
                return
            }
            start = (selectionStart - length).coerceAtLeast(0)
            end = selectionStart
        } else {
            if (selectionEnd == text.length) {
                onBoundaryDelete(false)
                return
            }
            start = selectionEnd
            end = (selectionEnd + length).coerceAtMost(text.length)
        }
        val next = text.removeRange(start, end)
        val previousText = text
        text = next
        selectionStart = start
        selectionEnd = start
        composingStart = null
        composingEnd = null
        onTextChange(previousText, next, start, start, false)
        onSelectionChange(start, start)
    }

    override fun enterKey() {
        val caret = minOf(selectionStart, selectionEnd)
        if (selectionStart != selectionEnd) {
            val previousText = text
            val next = text.removeRange(caret, maxOf(selectionStart, selectionEnd))
            text = next
            selectionStart = caret
            selectionEnd = caret
            onTextChange(previousText, next, caret, caret, false)
            onSelectionChange(caret, caret)
        }
        composingStart = null
        composingEnd = null
        onEnter(caret)
    }

    override fun setSelection(start: Int, end: Int) {
        setSelectionState(start, end)
        onSelectionChange(selectionStart, selectionEnd)
    }

    override fun moveSelectionRelative(dx: Int, dy: Int) {
        val current = selectionEnd
        val target = when {
            dy < 0 -> {
                val lineStart = text.lastIndexOf('\n', (current - 1).coerceAtLeast(0))
                val previousEnd = lineStart
                val previousStart = text.lastIndexOf('\n', (previousEnd - 1).coerceAtLeast(0)) + 1
                (previousStart + (current - (text.lastIndexOf('\n', (current - 1).coerceAtLeast(0)) + 1)))
                    .coerceAtMost(previousEnd)
            }

            dy > 0 -> {
                val lineEnd = text.indexOf('\n', current).let { if (it < 0) text.length else it }
                val nextStart = (lineEnd + 1).coerceAtMost(text.length)
                val nextEnd = text.indexOf('\n', nextStart).let { if (it < 0) text.length else it }
                (nextStart + current - (text.lastIndexOf('\n', (current - 1).coerceAtLeast(0)) + 1))
                    .coerceAtMost(nextEnd)
            }

            else -> (current + dx).coerceIn(0, text.length)
        }
        setSelection(target, target)
    }

    override fun extendSelectionRelative(dx: Int, dy: Int) {
        val anchor = selectionStart
        val current = selectionEnd
        val target = (current + dx).coerceIn(0, text.length)
        setSelectionState(anchor, target)
        onSelectionChange(selectionStart, selectionEnd)
    }

    override fun selectAll() {
        setSelectionState(0, text.length)
        onSelectionChange(selectionStart, selectionEnd)
    }

    override fun moveToLineBoundary(forward: Boolean) {
        val current = selectionEnd
        val target = if (forward) {
            text.indexOf('\n', current).let { if (it < 0) text.length else it }
        } else {
            text.lastIndexOf('\n', (current - 1).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }
        }
        setSelectionState(target, target)
        onSelectionChange(selectionStart, selectionEnd)
    }

    override fun onDoubleTap(offset: Int) {
        val start = (offset - 1).coerceAtLeast(0)
        val end = offset.coerceAtMost(text.length)
        val wordStart = text.lastIndexOfAny(charArrayOf(' ', '\n', '\t', '.', ',', ';', ':'), start)
            .let { if (it < 0) 0 else it + 1 }
        val wordEnd = text.indexOfAny(charArrayOf(' ', '\n', '\t', '.', ',', ';', ':'), end)
            .let { if (it < 0) text.length else it }
        setSelectionState(wordStart, wordEnd)
        onSelectionChange(selectionStart, selectionEnd)
    }

    override fun onLongPress(offset: Int) {
        setSelectionState(offset, offset)
        onSelectionChange(selectionStart, selectionEnd)
    }

    override fun finishComposition() {
        composingStart = null
        composingEnd = null
        onTextChange(text, text, selectionEnd, selectionEnd, false)
        onSelectionChange(selectionEnd, selectionEnd)
    }

    override fun onKeyAction(action: DocumentKeyAction): Boolean = when (action) {
        is DocumentKeyAction.MoveCaret -> {
            when (action.direction) {
                CaretMoveDirection.LEFT -> {
                    if (action.extendSelection) extendSelectionRelative(-1, 0)
                    else moveSelectionRelative(-1, 0)
                }

                CaretMoveDirection.RIGHT -> {
                    if (action.extendSelection) extendSelectionRelative(1, 0)
                    else moveSelectionRelative(1, 0)
                }

                CaretMoveDirection.UP -> {
                    if (action.extendSelection) extendSelectionRelative(0, -1)
                    else moveSelectionRelative(0, -1)
                }

                CaretMoveDirection.DOWN -> {
                    if (action.extendSelection) extendSelectionRelative(0, 1)
                    else moveSelectionRelative(0, 1)
                }

                CaretMoveDirection.LINE_START -> moveToLineBoundary(forward = false)
                CaretMoveDirection.LINE_END -> moveToLineBoundary(forward = true)
                CaretMoveDirection.PAGE_UP -> moveSelectionRelative(0, -1)
                CaretMoveDirection.PAGE_DOWN -> moveSelectionRelative(0, 1)
                CaretMoveDirection.DOC_START -> {
                    if (action.extendSelection) setSelectionState(selectionStart, 0)
                    else setSelectionState(0, 0)
                }

                CaretMoveDirection.DOC_END -> {
                    if (action.extendSelection) setSelectionState(selectionStart, text.length)
                    else setSelectionState(text.length, text.length)
                }
            }
            onSelectionChange(selectionStart, selectionEnd)
            true
        }

        DocumentKeyAction.InsertNewline -> {
            enterKey()
            true
        }

        DocumentKeyAction.Backspace -> {
            deleteBeforeCaret(1)
            true
        }

        DocumentKeyAction.DeleteForward -> {
            deleteAfterCaret(1)
            true
        }

        DocumentKeyAction.SelectAll -> {
            selectAll()
            true
        }

        else -> false
    }

    private fun setSelectionState(start: Int, end: Int) {
        selectionStart = start.coerceIn(0, text.length)
        selectionEnd = end.coerceIn(0, text.length)
    }
}
