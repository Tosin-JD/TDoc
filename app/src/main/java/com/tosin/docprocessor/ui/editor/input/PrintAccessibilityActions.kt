package com.tosin.docprocessor.ui.editor.input

import com.tosin.docprocessor.domain.editor.DocumentAccessibilityModel
import com.tosin.docprocessor.domain.editor.DocumentAccessibilityPolicy
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.editor.TextSpanPolicy
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.EditorMode
import com.tosin.docprocessor.ui.editor.EditorViewModel

/**
 * P5-T08: routes accessibility actions from the virtual document hierarchy to
 * the editor's command layer for canvas-painted (print) pages.
 *
 * The adapter reads the live element projection on demand (never caches it), so
 * TalkBack always acts on the current document revision. Blocks appear in
 * document order and table blocks expose their cells as virtual children.
 */
class PrintAccessibilityActions(
    private val viewModel: EditorViewModel
) : DocumentAccessibilityDelegate.Actions {

    private fun elements(): List<DocumentElement> = viewModel.documentElements

    /** Blocks exposed to accessibility: text surfaces and tables, in order. */
    private fun accessible(): List<DocumentElement> = elements().filter {
        it is DocumentElement.Paragraph ||
            it is DocumentElement.SectionHeader ||
            it is DocumentElement.Table
    }

    override fun blocks(): List<DocumentAccessibilityModel.BlockDescriptor> {
        val all = accessible()
        return all.mapIndexed { index, element ->
            val text = textOf(element)
            DocumentAccessibilityModel.BlockDescriptor(
                description = if (element is DocumentElement.Table) {
                    DocumentAccessibilityPolicy.tableDescription(
                        rowCount = element.rows.size,
                        columnCount = element.rows.maxOfOrNull { it.size } ?: 0
                    )
                } else {
                    DocumentAccessibilityPolicy.blockDescription(
                        text = text,
                        blockIndex = index,
                        blockCount = all.size
                    )
                },
                editable = element is DocumentElement.Paragraph ||
                    element is DocumentElement.SectionHeader,
                cells = cellsOf(element),
                columnCount = (element as? DocumentElement.Table)
                    ?.rows?.maxOfOrNull { it.size } ?: 0
            )
        }
    }

    override fun moveToBlock(blockIndex: Int): Boolean {
        val element = accessible().getOrNull(blockIndex) ?: return false
        if (element is DocumentElement.Table) {
            // A table has no IME target of its own: focus its first editable
            // block so the native surface can service cell text.
            viewModel.setActiveTableCell(0, 0)
            return true
        }
        val kind = if (element is DocumentElement.SectionHeader) {
            DocumentSelection.Kind.HEADING_TEXT
        } else {
            DocumentSelection.Kind.PARAGRAPH_TEXT
        }
        viewModel.setActiveEditingElement(element.id)
        viewModel.focusCaretAt(element.id, 0, kind)
        return true
    }

    override fun moveToCell(blockIndex: Int, row: Int, column: Int): Boolean {
        val table = accessible().getOrNull(blockIndex) as? DocumentElement.Table ?: return false
        if (row !in table.rows.indices) return false
        if (column !in table.rows[row].indices) return false
        viewModel.setActiveTableCell(row, column)
        return true
    }

    override fun copySelection(): Boolean {
        if (viewModel.uiState.value.activeSelection == null) return false
        viewModel.copySelection()
        return true
    }

    override fun cutSelection(): Boolean {
        if (viewModel.uiState.value.activeSelection == null) return false
        if (!viewModel.uiState.value.editorMode.isEditing()) return false
        viewModel.cutSelection()
        return true
    }

    override fun paste(): Boolean {
        if (!viewModel.uiState.value.editorMode.isEditing()) return false
        viewModel.paste()
        return true
    }

    override fun selectAll(): Boolean {
        viewModel.requestSelectAll()
        return true
    }

    override fun scrollPages(delta: Int): Boolean {
        val state = viewModel.uiState.value.pageLayout
        val target = state.currentPage + delta
        if (target < 1 || target > state.pageCount) return false
        viewModel.scrollByPages(delta)
        return true
    }

    override fun scrollToDocumentEdge(last: Boolean): Boolean {
        viewModel.scrollToDocumentEdge(last)
        return true
    }

    private fun textOf(element: DocumentElement): String = when (element) {
        is DocumentElement.Paragraph -> TextSpanPolicy.text(element.spans)
        is DocumentElement.SectionHeader -> TextSpanPolicy.text(element.contentSpans())
        is DocumentElement.Table -> element.rows.joinToString(" ") { it.joinToString(" ") }
        else -> ""
    }

    private fun cellsOf(element: DocumentElement): List<DocumentAccessibilityModel.CellDescriptor> {
        val table = element as? DocumentElement.Table ?: return emptyList()
        return table.rows.flatMap { row ->
            row.map { cellText ->
                DocumentAccessibilityModel.CellDescriptor(text = cellText)
            }
        }
    }

    private fun EditorMode.isEditing(): Boolean = this == EditorMode.EDIT
}
