package com.tosin.docprocessor.ui.editor

import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.editor.SelectionDeletePolicy
import com.tosin.docprocessor.domain.editor.SelectionGranularityPolicy
import com.tosin.docprocessor.domain.editor.SelectionSerializer
import com.tosin.docprocessor.domain.editor.TableCellEditPolicy
import com.tosin.docprocessor.domain.editor.TableCellRange
import com.tosin.docprocessor.domain.editor.TableCellSelectionPolicy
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
    // --- TODO10D D.1/D.3: cell-scoped selection -------------------------
    //
    // Arbitration (decision record in `NestedTableSelection` KDoc):
    // `activeSelection` (document text) and `tableCellSelection` (table cell
    // text) are stored independently but only one is "live". Cell commands
    // win whenever a `tableCellSelection` resolves to an existing table;
    // a document gesture that produces a non-null `activeSelection` clears
    // the cell selection, and leaving the table (`setActiveEditingElement`,
    // `focusCaretAt`, `clearActiveTableCell`) clears it too. Document
    // Select-All intentionally excludes cell text (Phase 3 limitation).

    /**
     * The live cell selection plus its owning table, or null. A selection is
     * live only while both endpoint cells still resolve to editable grid
     * cells of an existing [DocumentElement.Table] — stale selections die
     * with their table or after structural edits.
     */
    private fun liveCellSelection(): Pair<DocumentElement.Table, TableCellRange>? {
        val range = session.uiState.value.tableCellSelection ?: return null
        val (_, table) = TableCellSelectionPolicy.tableFor(
            session.documentElements, range.anchor.tableId.value
        ) ?: return null
        val editable = TableCellEditPolicy.editableGridCells(table).toSet()
        val normalized = range.normalized()
        if ((normalized.anchor.rowIndex to normalized.anchor.columnIndex) !in editable ||
            (normalized.focus.rowIndex to normalized.focus.columnIndex) !in editable
        ) {
            return null
        }
        return table to range
    }

    /** Reports the active cell field's selection (anchor/focus cursors). */
    fun setTableCellSelection(range: TableCellRange?) {
        if (session.uiState.value.tableCellSelection != range) {
            session.clearPendingCharacterFormat()
            session._uiState.value = session._uiState.value.copy(tableCellSelection = range)
        }
    }

    fun clearTableCellSelection() {
        if (session.uiState.value.tableCellSelection != null) {
            session._uiState.value = session._uiState.value.copy(tableCellSelection = null)
        }
    }

    /** Deletes the live cell selection's text and collapses its caret. */
    private fun deleteLiveCellSelection() {
        val (table, range) = liveCellSelection() ?: return
        val index = session.documentElements.indexOfFirst { it.id == table.id }
        if (index < 0) return
        val updated = TableCellSelectionPolicy.delete(table, range) ?: run {
            collapseCellSelection(range)
            return
        }
        collapseCellSelection(range)
        session.commitProjectedTransform(
            "delete cell selection",
            session.documentElements.toMutableList().also { it[index] = updated },
            refreshOutline = true
        )
    }

    private fun collapseCellSelection(range: TableCellRange) {
        val caret = TableCellSelectionPolicy.caretAfterDelete(range)
        setTableCellSelection(TableCellRange(caret, caret))
    }

    /**
     * Plain text covered by the live selection, or null. A non-collapsed
     * cell selection (TODO10D) wins over [EditorUiState.activeSelection].
     */
    fun selectedPlainText(): String? {
        val cell = liveCellSelection()
        if (cell != null && !TableCellSelectionPolicy.isCollapsed(cell.second)) {
            return TableCellSelectionPolicy.serialize(cell.first, cell.second)
                ?.plainText?.ifEmpty { null }
        }
        return SelectionSerializer.serialize(
            session.documentElements, session.uiState.value.activeSelection
        )?.plainText?.ifEmpty { null }
    }

    /**
     * Copies the active selection to the clipboard with formatting (WF-C14):
     * plain text plus an HTML representation via [ClipboardGateway].
     * Cell-scoped selections (TODO10D) serialize through
     * [TableCellSelectionPolicy] and take precedence over document text.
     */
    fun copySelection() {
        val cell = liveCellSelection()
        if (cell != null && !TableCellSelectionPolicy.isCollapsed(cell.second)) {
            TableCellSelectionPolicy.serialize(cell.first, cell.second)
                ?.let { session.clipboardGateway.setSelection(it) }
            return
        }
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
     * Removes the live selection and places the caret at the junction.
     * A non-collapsed cell selection (TODO10D) deletes through
     * [TableCellSelectionPolicy] and wins over document text.
     */
    fun deleteActiveSelection() {
        if (!session.canEditBlocks()) return
        val cell = liveCellSelection()
        if (cell != null && !TableCellSelectionPolicy.isCollapsed(cell.second)) {
            deleteLiveCellSelection()
            return
        }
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

    /**
     * Selects the whole document body (WF-C12 "Select all"): every
     * text-bearing element becomes a [DocumentSelection.Parts] (or a single
     * [DocumentSelection.Range] for one-block documents). TODO10D: cell
     * text is intentionally excluded (documented Phase-3 limitation).
     */
    fun requestSelectAll() {
        if (session.uiState.value.editorMode != EditorMode.EDIT || session.uiState.value.isReadOnly) return
        val selection = SelectionGranularityPolicy.all(session.documentElements) ?: return
        setActiveSelection(selection)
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
                activeSelection = null,
                // Leaving the editing scope also leaves any cell selection.
                tableCellSelection = null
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
                // TODO10D arbitration: a document-level selection gesture
                // ends the cell-scoped selection's "live" status.
                tableCellSelection = if (selection != null) null
                else session.uiState.value.tableCellSelection,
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
            activeSelection = DocumentSelection(elementId, offset, offset, kind),
            tableCellSelection = null
        )
    }

    /** Places the caret at [contentOffset] inside [elementId] and focuses it. */
    fun focusCaretAt(elementId: String, contentOffset: Int, kind: DocumentSelection.Kind) {
        session.clearPendingCharacterFormat()
        session._uiState.value = session._uiState.value.copy(
            activeEditingElementId = elementId,
            activeSelection = DocumentSelection(elementId, contentOffset, contentOffset, kind),
            tableCellSelection = null,
            pendingFocusElementId = elementId,
            pendingFocusOffset = contentOffset
        )
    }
}
