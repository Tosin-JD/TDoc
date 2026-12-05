package com.tosin.docprocessor.ui.editor.selection

import androidx.compose.ui.input.key.Key
import com.tosin.docprocessor.domain.editor.CrossSelectionPolicy
import com.tosin.docprocessor.domain.editor.DocumentSelection

/**
 * TODO10B B.8 — document-level caret navigation across block boundaries.
 *
 * Pure decision logic: given the active field's caret state and a key
 * event, returns what should happen. The caller (`ThumbTextField` hook in
 * `MobileCanvasLayout`) executes the action through `EditorViewModel`.
 * Returning null means "not a boundary case" → the field handles natively.
 *
 * Boundary rules:
 * - ArrowLeft at content start / ArrowRight at content end → adjacent block.
 * - ArrowUp on the first visual line / ArrowDown on the last → adjacent block.
 * - Home/End stay native (line-level); Ctrl/Cmd+Home/End jump to document
 *   start/end.
 * - Shift+<nav key> at a boundary extends the document selection instead of
 *   moving the caret.
 */
object DocumentCaretNavigator {

    /** Result of a navigation decision. */
    sealed interface Action {
        /** Collapsed caret placement in [elementId] at content [offset]. */
        data class PlaceCaret(
            val elementId: String,
            val offset: Int,
            val kind: DocumentSelection.Kind
        ) : Action

        /** Cross-block selection extension between two content anchors. */
        data class Extend(
            val anchor: CrossSelectionPolicy.Anchor,
            val focus: CrossSelectionPolicy.Anchor
        ) : Action
    }

    private val NAVIGATION_KEYS = setOf(
        Key.DirectionLeft,
        Key.DirectionRight,
        Key.DirectionUp,
        Key.DirectionDown,
        Key.MoveHome,
        Key.MoveEnd
    )

    fun isNavigationKey(key: Key): Boolean = key in NAVIGATION_KEYS

    /**
     * @param key the pressed navigation key.
     * @param shiftPressed Shift modifier state.
     * @param ctrlOrMetaPressed Ctrl or Cmd modifier state.
     * @param elementId active editing element.
     * @param contentOffset caret offset in content coordinates (label excluded).
     * @param contentLength content length of the active element.
     * @param kind selection kind of the active element.
     * @param isFirstLine caret sits on the first visual line of the field.
     * @param isLastLine caret sits on the last visual line of the field.
     * @param fieldSelectionCollapsed the field's own selection is collapsed
     *   (non-collapsed + no Shift → let the field collapse natively).
     * @param selection current document selection (for Shift anchor).
     * @param blocks selectable text blocks in document order.
     */
    fun actionFor(
        key: Key,
        shiftPressed: Boolean,
        ctrlOrMetaPressed: Boolean,
        elementId: String,
        contentOffset: Int,
        contentLength: Int,
        kind: DocumentSelection.Kind,
        isFirstLine: Boolean,
        isLastLine: Boolean,
        fieldSelectionCollapsed: Boolean,
        selection: DocumentSelection?,
        blocks: List<CrossSelectionPolicy.TextBlock>
    ): Action? {
        if (blocks.isEmpty()) return null
        if (!fieldSelectionCollapsed && !shiftPressed) return null

        val index = blocks.indexOfFirst { it.elementId == elementId }
        if (index < 0) return null

        // Ctrl/Cmd+Home/End: document boundaries (line-level Home/End stay native).
        if (ctrlOrMetaPressed && (key == Key.MoveHome || key == Key.MoveEnd)) {
            val target = if (key == Key.MoveHome) {
                blocks.first() to 0
            } else {
                blocks.last() to blocks.last().length
            }
            return boundaryAction(
                target.first.elementId, target.second, target.first.kind,
                shiftPressed, elementId, contentOffset, selection, blocks, index, forward = key == Key.MoveEnd
            )
        }
        if (ctrlOrMetaPressed) return null

        val forward = when (key) {
            Key.DirectionRight, Key.DirectionDown -> true
            Key.DirectionLeft, Key.DirectionUp -> false
            else -> return null
        }

        val atBoundary = when (key) {
            Key.DirectionLeft -> contentOffset <= 0
            Key.DirectionRight -> contentOffset >= contentLength
            Key.DirectionUp -> isFirstLine
            Key.DirectionDown -> isLastLine
            else -> false
        }
        if (!atBoundary) return null

        val adjacentIndex = if (forward) index + 1 else index - 1
        if (adjacentIndex !in blocks.indices) return null
        val adjacent = blocks[adjacentIndex]
        val targetOffset = if (forward) 0 else adjacent.length
        return boundaryAction(
            adjacent.elementId, targetOffset, adjacent.kind,
            shiftPressed, elementId, contentOffset, selection, blocks, index, forward
        )
    }

    private fun boundaryAction(
        targetElementId: String,
        targetOffset: Int,
        targetKind: DocumentSelection.Kind,
        shiftPressed: Boolean,
        elementId: String,
        contentOffset: Int,
        selection: DocumentSelection?,
        blocks: List<CrossSelectionPolicy.TextBlock>,
        currentIndex: Int,
        forward: Boolean
    ): Action {
        if (!shiftPressed) {
            return Action.PlaceCaret(targetElementId, targetOffset, targetKind)
        }
        // Shift+nav: keep the selection anchor fixed at the end opposite the
        // direction of travel; the focus moves to the boundary target.
        val anchor = selectionAnchor(selection, blocks, currentIndex, forward)
            ?: CrossSelectionPolicy.Anchor(elementId, contentOffset)
        return Action.Extend(
            anchor = anchor,
            focus = CrossSelectionPolicy.Anchor(targetElementId, targetOffset)
        )
    }

    /**
     * Document-order anchor of an existing selection: the start for forward
     * extension, the end for backward extension. Null for collapsed/none.
     * Internal so platform adapters (print fragments, TODO10C C.7) can keep
     * the same Shift+nav anchor semantics.
     */
    internal fun selectionAnchor(
        selection: DocumentSelection?,
        blocks: List<CrossSelectionPolicy.TextBlock>,
        currentIndex: Int,
        forward: Boolean
    ): CrossSelectionPolicy.Anchor? {
        if (selection == null || selection.collapsed) return null
        val order = blocks.withIndex().associate { it.value.elementId to it.index }
        val ranges = when (selection) {
            is DocumentSelection.Range -> listOf(selection)
            is DocumentSelection.Parts -> selection.parts
        }
        val sorted = ranges.sortedBy { order[it.elementId] ?: Int.MAX_VALUE }
        val anchorRange = (if (forward) sorted.firstOrNull() else sorted.lastOrNull())
            ?: return null
        return if (forward) {
            CrossSelectionPolicy.Anchor(anchorRange.elementId, anchorRange.min)
        } else {
            CrossSelectionPolicy.Anchor(anchorRange.elementId, anchorRange.max)
        }
    }
}
