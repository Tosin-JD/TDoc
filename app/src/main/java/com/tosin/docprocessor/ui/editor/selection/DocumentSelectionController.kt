package com.tosin.docprocessor.ui.editor.selection

import com.tosin.docprocessor.domain.editor.CrossSelectionPolicy
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.editor.SelectionGranularityPolicy
import com.tosin.docprocessor.domain.editor.WordBoundaryPolicy
import com.tosin.docprocessor.domain.model.DocumentElement

/**
 * TODO10B B.3 — converts surface hit-tests into [DocumentSelection]s.
 *
 * Owns only transient gesture state (anchor/focus + last selection). All
 * document-order math delegates to [CrossSelectionPolicy]; all output flows
 * through `EditorViewModel.setActiveSelection` — the controller never
 * mutates the document.
 *
 * Offsets are content offsets (list label excluded), matching
 * [DocumentSelection.Range]. Surface hits arrive already converted by
 * [SelectionSurfaceRegistry.Hit.contentOffset].
 */
class DocumentSelectionController {

    private var anchor: CrossSelectionPolicy.Anchor? = null
    private var focus: CrossSelectionPolicy.Anchor? = null

    /** Last selection produced by [begin]/[update]; null before [begin]. */
    var lastSelection: DocumentSelection? = null
        private set

    /** True while a long-press/drag gesture is in progress. */
    val isActive: Boolean get() = anchor != null

    /**
     * Begins a gesture at [hit]. Long-press semantics: the word under the
     * pointer is selected immediately (matching print-mode
     * `PrintSelectionEngine.begin`); subsequent [update] calls extend from
     * the word start so small drags keep the word highlighted.
     *
     * @return the initial selection (word range, or collapsed caret).
     */
    fun begin(elements: List<DocumentElement>, hit: SelectionAnchor): DocumentSelection? {
        val element = elements.firstOrNull { it.id == hit.elementId }
            ?: return null
        val text = SelectionGranularityPolicy.contentText(element)
        val snapped = WordBoundaryPolicy.wordRangeAt(text, hit.contentOffset)
        val start = snapped?.first ?: hit.contentOffset
        val end = snapped?.let { it.last + 1 } ?: hit.contentOffset
        anchor = CrossSelectionPolicy.Anchor(hit.elementId, start)
        focus = CrossSelectionPolicy.Anchor(hit.elementId, end)
        lastSelection = CrossSelectionPolicy.selectionBetweenBlocks(
            CrossSelectionPolicy.textBlocks(elements),
            anchor!!,
            focus!!
        )
        return lastSelection
    }

    /**
     * Extends the gesture to [hit]. Reversed drags normalize correctly via
     * [CrossSelectionPolicy.selectionBetweenBlocks].
     *
     * @return the current selection, or null when the gesture is inactive.
     */
    fun update(elements: List<DocumentElement>, hit: SelectionAnchor): DocumentSelection? {
        val a = anchor ?: return null
        focus = CrossSelectionPolicy.Anchor(hit.elementId, hit.contentOffset)
        lastSelection = CrossSelectionPolicy.selectionBetweenBlocks(
            CrossSelectionPolicy.textBlocks(elements),
            a,
            focus!!
        )
        return lastSelection
    }

    /** Drops transient state without emitting. */
    fun cancel() {
        anchor = null
        focus = null
        lastSelection = null
    }
}
