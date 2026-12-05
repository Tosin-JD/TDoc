package com.tosin.docprocessor.ui.editor.layouts.print

import androidx.compose.ui.input.key.Key
import com.tosin.docprocessor.domain.editor.CrossSelectionPolicy
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.ui.editor.selection.DocumentCaretNavigator

/**
 * TODO10C C.7 — invoked by the active print field for arrow/Home/End keys.
 * [caretOffset] is the field-local caret offset; the implementation in
 * `PrintLayout` converts it into logical coordinates (it owns the fragment's
 * `selectionOffsetBase` and logical range).
 */
fun interface PrintNavigationKeyHandler {
    fun onNavigationKey(
        key: Key,
        shiftPressed: Boolean,
        ctrlOrMetaPressed: Boolean,
        caretOffset: Int,
        selectionCollapsed: Boolean,
        isFirstLine: Boolean,
        isLastLine: Boolean
    ): Boolean
}

/**
 * TODO10C C.7 — fragment-aware caret navigation for print editing.
 *
 * The active print field covers exactly one positioned fragment of a
 * logical element. Arrow keys therefore have three regimes:
 *
 * 1. **Fragment-internal** — the caret stays inside the fragment's field
 *    and the field handles the key natively (this navigator returns null).
 * 2. **Fragment boundary, same element** — at a fragment edge with more of
 *    the *same* element on another fragment/page, the caret moves to the
 *    neighbouring fragment by placing it at the shared logical boundary
 *    offset (`fragmentEnd` forward / `fragmentStart - 1` backward — see
 *    below). `PrintFragmentResolver.resolve` then mounts the correct
 *    fragment's editor.
 * 3. **Element boundary** — delegated to [DocumentCaretNavigator] with
 *    element-granularity offsets, identical to mobile.
 *
 * Boundary-offset note: `resolve` assigns `offset == fragmentEnd` to the
 * *later* fragment (except at the element end). A caret placed at
 * `fragmentStart` of fragment N therefore always lands at the start of N,
 * never at the end of N-1; backward fragment steps target
 * `fragmentStart - 1`, which sits inside the previous fragment one char
 * before its end — the closest addressable position (TODO10A A.1 rule).
 */
object PrintCaretNavigator {

    /**
     * @param fragmentStart logical offset where the active fragment's
     *   content begins (`PrintFragmentResolver.logicalContentStart`).
     * @param fragmentEnd logical offset where it ends (exclusive;
     *   `PrintFragmentResolver.logicalEnd`).
     * @param contentOffset caret offset in logical coordinates.
     * @param contentLength logical content length of the element.
     * @param blocks selectable text blocks in document order
     *   (`CrossSelectionPolicy.textBlocks`).
     * @return the navigation action, or null when the field should handle
     *   the key natively.
     */
    @Suppress("LongParameterList")
    fun actionFor(
        key: Key,
        shiftPressed: Boolean,
        ctrlOrMetaPressed: Boolean,
        elementId: String,
        fragmentStart: Int,
        fragmentEnd: Int,
        contentOffset: Int,
        contentLength: Int,
        kind: DocumentSelection.Kind,
        isFirstLine: Boolean,
        isLastLine: Boolean,
        fieldSelectionCollapsed: Boolean,
        selection: DocumentSelection?,
        blocks: List<CrossSelectionPolicy.TextBlock>
    ): DocumentCaretNavigator.Action? {
        if (blocks.isEmpty()) return null
        if (!fieldSelectionCollapsed && !shiftPressed) return null

        val caret = contentOffset.coerceIn(fragmentStart, fragmentEnd)
        val forward = when (key) {
            Key.DirectionRight, Key.DirectionDown -> true
            Key.DirectionLeft, Key.DirectionUp -> false
            else -> null
        }

        // Ctrl/Cmd and Home/End have no fragment-internal meaning: delegate.
        val fragmentTarget = if (forward != null && !ctrlOrMetaPressed &&
            key != Key.MoveHome && key != Key.MoveEnd
        ) {
            when {
                // Horizontal step across a fragment boundary of the same
                // element. Vertical steps only trigger on the fragment's
                // first/last visual line.
                forward && key == Key.DirectionRight && caret >= fragmentEnd &&
                        fragmentEnd < contentLength -> fragmentEnd

                !forward && key == Key.DirectionLeft && caret <= fragmentStart &&
                        fragmentStart > 0 -> fragmentStart - 1

                forward && key == Key.DirectionDown && isLastLine &&
                        fragmentEnd < contentLength -> fragmentEnd

                !forward && key == Key.DirectionUp && isFirstLine &&
                        fragmentStart > 0 -> fragmentStart - 1

                else -> null
            }
        } else {
            null
        }

        if (fragmentTarget != null) {
            if (!shiftPressed) {
                return DocumentCaretNavigator.Action.PlaceCaret(
                    elementId, fragmentTarget, kind
                )
            }
            val blockIndex = blocks.indexOfFirst { it.elementId == elementId }
            val anchor = (if (blockIndex >= 0) {
                DocumentCaretNavigator.selectionAnchor(selection, blocks, blockIndex, forward == true)
            } else {
                null
            }) ?: CrossSelectionPolicy.Anchor(elementId, caret)
            return DocumentCaretNavigator.Action.Extend(
                anchor = anchor,
                focus = CrossSelectionPolicy.Anchor(elementId, fragmentTarget)
            )
        }

        // Element-granularity navigation (cross-element boundaries,
        // document start/end, non-collapsed-field collapse refusal).
        return DocumentCaretNavigator.actionFor(
            key = key,
            shiftPressed = shiftPressed,
            ctrlOrMetaPressed = ctrlOrMetaPressed,
            elementId = elementId,
            contentOffset = caret,
            contentLength = contentLength,
            kind = kind,
            isFirstLine = isFirstLine,
            isLastLine = isLastLine,
            fieldSelectionCollapsed = fieldSelectionCollapsed,
            selection = selection,
            blocks = blocks
        )
    }
}
