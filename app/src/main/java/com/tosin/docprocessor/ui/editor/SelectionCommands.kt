package com.tosin.docprocessor.ui.editor

import com.tosin.docprocessor.domain.editor.DocumentEditCommands
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.editor.SelectionDeletePolicy
import com.tosin.docprocessor.domain.editor.SelectionGranularityPolicy
import com.tosin.docprocessor.domain.editor.SelectionSerializer
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.EditorMode
import com.tosin.docprocessor.domain.model.layout.PageModel

/**
 * Manages text selection, clipboard copy/cut, and caret placement.
 */
class SelectionCommands(
    private val session: EditorSession,
    private val currentPageModel: () -> PageModel?
) {
    /** Plain text covered by [EditorUiState.activeSelection], or null. */
    fun selectedPlainText(): String? =
        SelectionSerializer.serialize(session.documentElements, session.uiState.value.activeSelection)
            ?.plainText
            ?.ifEmpty { null }

    /**
     * Copies the active selection to the clipboard with formatting (WF-C14):
     * plain text plus an HTML representation via [ClipboardGateway].
     */
    fun copySelection() {
        val payload = SelectionSerializer.serialize(
            session.documentElements, session.uiState.value.activeSelection
        ) ?: return
        session.clipboardGateway.setSelection(payload)
    }

    /**
     * Cuts the active selection (WF-C15): rich copy followed by deletion
     * through [SelectionDeletePolicy]. Disabled in read-only mode.
     */
    fun cutSelection() {
        if (!session.canEditBlocks()) return
        copySelection()
        deleteActiveSelection()
    }

    /**
     * Expands the caret/selection to a granularity (WF-C12): word, sentence,
     * paragraph, current print page, or the whole document body.
     */
    fun expandSelectionTo(granularity: SelectionGranularityPolicy.Granularity) {
        if (session.uiState.value.editorMode != EditorMode.EDIT || session.uiState.value.isReadOnly) return
        val selection = SelectionGranularityPolicy.expand(
            elements = session.documentElements,
            selection = session.uiState.value.activeSelection,
            fallbackElementId = session.uiState.value.activeEditingElementId,
            granularity = granularity,
            page = if (granularity == SelectionGranularityPolicy.Granularity.PAGE) {
                currentPageModel()
            } else {
                null
            }
        ) ?: return
        setActiveSelection(selection)
    }

    /** Removes the active selection and places the caret at the junction. */
    fun deleteActiveSelection() {
        if (!session.canEditBlocks()) return
        val selection = session.uiState.value.activeSelection?.takeUnless { it.collapsed }
            ?: return
        when (val result = SelectionDeletePolicy.delete(session.documentElements, selection)) {
            is SelectionDeletePolicy.DeleteResult.Success -> {
                val kind = result.elements.firstOrNull { it.id == result.caretElementId }
                    .let { element ->
                        if (element is DocumentElement.SectionHeader) {
                            DocumentSelection.Kind.HEADING_TEXT
                        } else {
                            DocumentSelection.Kind.PARAGRAPH_TEXT
                        }
                    }
                focusCaretAt(result.caretElementId, result.caretOffset, kind)
                session.commitProjectedTransform("delete selection", result.elements, refreshOutline = true)
            }

            SelectionDeletePolicy.DeleteResult.EmptySelection,
            SelectionDeletePolicy.DeleteResult.Blocked -> {
                collapseSelection(selection.elementId, selection.min, selection.kind)
            }
        }
    }

    /**
     * Selects the whole document body (WF-C12 "Select all"): every
     * text-bearing element becomes a [DocumentSelection.Parts] (or a single
     * [DocumentSelection.Range] for one-block documents).
     */
    fun requestSelectAll() {
        if (session.uiState.value.editorMode != EditorMode.EDIT || session.uiState.value.isReadOnly) return
        val selection = SelectionGranularityPolicy.all(session.documentElements) ?: return
        setActiveSelection(selection)
    }

    fun consumeSelectAllRequest() {
        if (session.uiState.value.pendingSelectAllElementId != null) {
            session._uiState.value = session._uiState.value.copy(pendingSelectAllElementId = null)
        }
    }

    fun consumePendingFocus() {
        if (session.uiState.value.pendingFocusElementId != null) {
            session._uiState.value = session._uiState.value.copy(
                pendingFocusElementId = null,
                pendingFocusOffset = 0
            )
        }
    }

    fun setActiveEditingElement(elementId: String?) {
        if (session.uiState.value.activeEditingElementId != elementId) {
            session.clearPendingCharacterFormat()
            session._uiState.value = session._uiState.value.copy(
                activeEditingElementId = elementId,
                activeSelection = null
            )
            session.refreshCharacterFormatState()
            session.refreshListFormatState()
            session.refreshParagraphFormatState()
        }
    }

    fun setActiveSelection(selection: DocumentSelection?) {
        if (session.uiState.value.activeSelection != selection) {
            // Caret/selection movement disarms pending collapsed-caret format (TODO6).
            session.clearPendingCharacterFormat()
            session._uiState.value = session._uiState.value.copy(
                activeSelection = selection,
                // Format commands follow the first covered block without
                // clearing the selection the way setActiveEditingElement does.
                activeEditingElementId = selection?.elementId
                    ?: session.uiState.value.activeEditingElementId
            )
            session.refreshCharacterFormatState()
            session.refreshListFormatState()
            session.refreshParagraphFormatState()
        }
    }

    fun collapseSelection(elementId: String, offset: Int, kind: DocumentSelection.Kind) {
        session.clearPendingCharacterFormat()
        session._uiState.value = session._uiState.value.copy(
            activeSelection = DocumentSelection(elementId, offset, offset, kind)
        )
    }

    /** Places the caret at [contentOffset] inside [elementId] and focuses it. */
    fun focusCaretAt(elementId: String, contentOffset: Int, kind: DocumentSelection.Kind) {
        session.clearPendingCharacterFormat()
        session._uiState.value = session._uiState.value.copy(
            activeEditingElementId = elementId,
            activeSelection = DocumentSelection(elementId, contentOffset, contentOffset, kind),
            pendingFocusElementId = elementId,
            pendingFocusOffset = contentOffset
        )
    }
}
