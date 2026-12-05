package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.StableNodeId
import com.tosin.docprocessor.domain.model.DocumentElement

/**
 * TODO10D D.3/D.5 — copy/cut/delete operations over [TableCellRange]s.
 *
 * Cell selection offsets ([TableCellCursor.utf16Offset]) are UTF-16 offsets
 * into the cell's *rendered* text — `TextSpanPolicy.text(spans)` of the
 * cell's spans. Table cells always render hidden runs (the painted `CellText`
 * and the editing field share that projection), so offsets map 1:1 onto the
 * full span text and no [VisibleSpanOffsets] translation is needed.
 *
 * Cross-cell *text* selection is deferred (see `NestedTableSelection` KDoc);
 * the multi-cell paths below exist so the model stays honest if a
 * `TableCellRange` spanning cells is ever produced — they degrade to
 * row-major plain-text joins rather than lossy span slices.
 */
object TableCellSelectionPolicy {

    /** The [DocumentElement.Table] addressed by [tableId], with its index. */
    fun tableFor(
        elements: List<DocumentElement>,
        tableId: String
    ): Pair<Int, DocumentElement.Table>? {
        val index = elements.indexOfFirst { it.id == tableId }
        val table = elements.getOrNull(index) as? DocumentElement.Table ?: return null
        return index to table
    }

    fun isCollapsed(range: TableCellRange): Boolean = range.anchor == range.focus

    private fun cursor(tableId: String, row: Int, column: Int, offset: Int) =
        TableCellCursor(StableNodeId(tableId), row, column, utf16Offset = offset)

    /**
     * Editable grid cells covered by [range], in row-major order. Compares
     * `(rowIndex, columnIndex)` only — `TableCellCursor.utf16Offset` is a
     * text offset inside the endpoint cells, not a cell-granularity key.
     */
    fun coveredCells(
        table: DocumentElement.Table,
        range: TableCellRange
    ): List<TableCellCursor> {
        val normalized = range.normalized()
        val anchor = normalized.anchor
        val focus = normalized.focus
        val tableId = table.id
        return TableCellEditPolicy.editableGridCells(table).mapNotNull { (row, column) ->
            val afterAnchor = row > anchor.rowIndex ||
                    (row == anchor.rowIndex && column >= anchor.columnIndex)
            val beforeFocus = row < focus.rowIndex ||
                    (row == focus.rowIndex && column <= focus.columnIndex)
            if (afterAnchor && beforeFocus) {
                cursor(tableId, row, column, 0)
            } else {
                null
            }
        }
    }

    /**
     * Span slice of the cell at [row]/[column] covering [start, end) content
     * offsets, or null when the cell is not editable.
     */
    fun sliceCellSpans(
        table: DocumentElement.Table,
        row: Int,
        column: Int,
        start: Int,
        end: Int
    ): List<TextSpan>? {
        val spans = TableCellEditPolicy.spansForGridCell(table, row, column) ?: return null
        val from = start.coerceIn(0, TextSpanPolicy.length(spans))
        val to = end.coerceIn(from, TextSpanPolicy.length(spans))
        if (from == to) return emptyList()
        val (_, afterStart) = TextSpanPolicy.splitSpans(spans, from)
        val (slice, _) = TextSpanPolicy.splitSpans(afterStart, to - from)
        return slice
    }

    /**
     * Serializes [range] against [table] into a clipboard payload.
     *
     * Same-cell ranges keep styled spans; multi-cell ranges degrade to
     * row-major plain text (cells joined by `\t` within a row, `\n` between
     * rows) — the documented interim until cross-cell selection lands.
     */
    fun serialize(
        table: DocumentElement.Table,
        range: TableCellRange
    ): SelectionSerializer.ClipboardPayload? {
        if (isCollapsed(range)) return null
        val normalized = range.normalized()
        val anchorCell = normalized.anchor
        val focusCell = normalized.focus
        val sameCell = anchorCell.rowIndex == focusCell.rowIndex &&
                anchorCell.columnIndex == focusCell.columnIndex

        if (sameCell) {
            val spans = sliceCellSpans(
                table, anchorCell.rowIndex, anchorCell.columnIndex,
                minOf(anchorCell.utf16Offset, focusCell.utf16Offset),
                maxOf(anchorCell.utf16Offset, focusCell.utf16Offset)
            ) ?: return null
            val plain = TextSpanPolicy.text(spans)
            if (plain.isEmpty()) return null
            val html = HtmlSpanSerializer.blockToHtml(HtmlSpanSerializer.spansToHtml(spans), 0)
            return SelectionSerializer.ClipboardPayload(
                plainText = plain,
                html = "<!DOCTYPE html><html><head><meta charset=\"utf-8\"></head><body>$html</body></html>",
                blocks = listOf(
                    SelectionSerializer.Block(
                        elementId = table.id,
                        kind = DocumentSelection.Kind.TABLE,
                        spans = spans,
                        text = ""
                    )
                )
            )
        }

        // Multi-cell interim: row-major plain-text join.
        val byRow = coveredCells(table, normalized).groupBy { it.rowIndex }
        if (byRow.isEmpty()) return null
        val rows = byRow.toSortedMap().map { (row, cells) ->
            cells.sortedBy { it.columnIndex }.joinToString("\t") { cell ->
                val spans = TableCellEditPolicy.spansForGridCell(table, row, cell.columnIndex)
                    ?: return@joinToString ""
                val full = TextSpanPolicy.text(spans)
                val isAnchor = row == anchorCell.rowIndex &&
                        cell.columnIndex == anchorCell.columnIndex
                val isFocus = row == focusCell.rowIndex &&
                        cell.columnIndex == focusCell.columnIndex
                full.substring(
                    if (isAnchor) minOf(anchorCell.utf16Offset, full.length).coerceAtLeast(0) else 0,
                    if (isFocus) maxOf(focusCell.utf16Offset, 0).coerceAtMost(full.length)
                    else full.length
                )
            }
        }
        val plain = rows.joinToString("\n")
        if (plain.isBlank()) return null
        val html = "<!DOCTYPE html><html><head><meta charset=\"utf-8\"></head><body>" +
                HtmlSpanSerializer.blockToHtml(HtmlSpanSerializer.escape(plain), 0) +
                "</body></html>"
        return SelectionSerializer.ClipboardPayload(
            plainText = plain,
            html = html,
            blocks = listOf(
                SelectionSerializer.Block(
                    elementId = table.id,
                    kind = DocumentSelection.Kind.TABLE,
                    spans = null,
                    text = plain
                )
            )
        )
    }

    /**
     * Removes the text covered by [range] from [table]'s cells. Returns the
     * updated table, or null when nothing changed / cells are not editable.
     * The caret should collapse to the range start afterwards.
     */
    fun delete(
        table: DocumentElement.Table,
        range: TableCellRange
    ): DocumentElement.Table? {
        if (isCollapsed(range)) return null
        val normalized = range.normalized()
        val anchorCell = normalized.anchor
        val focusCell = normalized.focus
        var updated = table
        var changed = false

        coveredCells(table, normalized).forEach { cell ->
            val spans = TableCellEditPolicy.spansForGridCell(updated, cell.rowIndex, cell.columnIndex)
                ?: return@forEach
            val fullLength = TextSpanPolicy.length(spans)
            val isAnchor = cell.rowIndex == anchorCell.rowIndex &&
                    cell.columnIndex == anchorCell.columnIndex
            val isFocus = cell.rowIndex == focusCell.rowIndex &&
                    cell.columnIndex == focusCell.columnIndex
            val start = if (isAnchor) minOf(anchorCell.utf16Offset, fullLength) else 0
            val end = if (isFocus) minOf(focusCell.utf16Offset, fullLength) else fullLength
            if (start >= end) return@forEach
            val remaining = TextSpanPolicy.removeRange(spans, start, end)
            val next = TableCellEditPolicy.updateGridCellSpans(
                updated, cell.rowIndex, cell.columnIndex, remaining
            ) ?: return@forEach
            if (next != updated) {
                updated = next
                changed = true
            }
        }
        return updated.takeIf { changed }
    }

    /** Collapsed caret cursor at the start of [range] (post-delete position). */
    fun caretAfterDelete(range: TableCellRange): TableCellCursor {
        val normalized = range.normalized()
        return cursor(
            normalized.anchor.tableId.value,
            normalized.anchor.rowIndex,
            normalized.anchor.columnIndex,
            normalized.anchor.utf16Offset.coerceAtLeast(0)
        )
    }
}
