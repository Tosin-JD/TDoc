package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentRevision
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.StableNodeId
import com.tosin.docprocessor.domain.document.model.style.VerticalMerge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P4-T01 / P4-T11: table cell merge, split and header-row operations run as
 * rich transactions and keep grid positions resolvable.
 */
class RichTableEditingTest {

    private fun cell(text: String) = BlockNode.TableCell(
        blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text(text))))
    )

    private fun tableOf(rows: List<List<String>>) = BlockNode.Table(
        rows = rows.map { values ->
            BlockNode.TableRow(cells = values.map(::cell))
        }
    )

    private fun storeFor(rows: List<List<String>>): Pair<RichDocumentStore, StableNodeId> {
        val store = RichDocumentStore(ParsedDocument(blocks = listOf(tableOf(rows))))
        val tableId = RichDocumentTraversal.allBlocks(store.document)
            .first { it.block is BlockNode.Table }.id
        return store to tableId
    }

    private fun transaction(
        store: RichDocumentStore,
        id: String,
        operation: DocumentOperation
    ) = DocumentTransaction(
        id = TransactionId(id),
        revisionBefore = DocumentRevision(store.revision.value),
        operations = listOf(operation),
        label = id
    )

    private fun table(store: RichDocumentStore): BlockNode.Table =
        store.document.blocks.single() as BlockNode.Table

    private fun cellText(table: BlockNode.Table, row: Int, column: Int): String {
        val block = table.rows[row].cells[column].blocks.first() as BlockNode.Paragraph
        return (block.inlines.single() as InlineNode.Text).text
    }

    @Test
    fun `merge a horizontal run keeps cell content and sets grid span`() {
        val (store, tableId) = storeFor(listOf(listOf("left", "middle", "right")))

        val result = store.commit(
            transaction(store, "merge-h", MergeRichTableCells(tableId, 0, 0, 0, 1))
        )

        assertTrue(result is DocumentEditResult.Success)
        val merged = table(store)
        assertEquals(2, merged.rows.single().cells.size)
        assertEquals(2, merged.rows.single().cells[0].style.gridSpan)
        assertEquals(VerticalMerge.NONE, merged.rows.single().cells[0].style.verticalMerge)
        assertEquals("left", cellText(merged, 0, 0))
        assertEquals("right", cellText(merged, 0, 1))
        assertEquals("middle", ((merged.rows.single().cells[0].blocks[1] as BlockNode.Paragraph)
            .inlines.single() as InlineNode.Text).text)
    }

    @Test
    fun `merge a vertical run writes restart and continue cells`() {
        val (store, tableId) = storeFor(listOf(listOf("top"), listOf("bottom")))

        val result = store.commit(
            transaction(store, "merge-v", MergeRichTableCells(tableId, 0, 0, 1, 0))
        )

        assertTrue(result is DocumentEditResult.Success)
        val merged = table(store)
        assertEquals(VerticalMerge.RESTART, merged.rows[0].cells[0].style.verticalMerge)
        assertEquals(VerticalMerge.CONTINUE, merged.rows[1].cells[0].style.verticalMerge)
        assertEquals("top", cellText(merged, 0, 0))
        assertEquals("bottom", ((merged.rows[0].cells[0].blocks[1] as BlockNode.Paragraph)
            .inlines.single() as InlineNode.Text).text)
        assertEquals("", cellText(merged, 1, 0))
    }

    @Test
    fun `merge a rectangle sets both spans and keeps every content block`() {
        val (store, tableId) = storeFor(
            listOf(listOf("a", "b"), listOf("c", "d"))
        )

        val result = store.commit(
            transaction(store, "merge-rect", MergeRichTableCells(tableId, 0, 0, 1, 1))
        )

        assertTrue(result is DocumentEditResult.Success)
        val merged = table(store)
        assertEquals(1, merged.rows[0].cells.size)
        assertEquals(2, merged.rows[1].cells.size)
        assertEquals(2, merged.rows[0].cells[0].style.gridSpan)
        assertEquals(VerticalMerge.RESTART, merged.rows[0].cells[0].style.verticalMerge)
        assertEquals(VerticalMerge.CONTINUE, merged.rows[1].cells[0].style.verticalMerge)
        assertEquals(VerticalMerge.CONTINUE, merged.rows[1].cells[1].style.verticalMerge)
        assertEquals(listOf("a", "b", "c", "d"), merged.rows[0].cells[0].blocks
            .map { ((it as BlockNode.Paragraph).inlines.single() as InlineNode.Text).text })
    }

    @Test
    fun `split a horizontally merged cell restores separate cells`() {
        val (store, tableId) = storeFor(listOf(listOf("left", "right")))
        store.commit(transaction(store, "merge", MergeRichTableCells(tableId, 0, 0, 0, 1)))

        val result = store.commit(
            transaction(store, "split-h", SplitRichTableCell(tableId, 0, 0))
        )

        assertTrue(result is DocumentEditResult.Success)
        val split = table(store)
        assertEquals(2, split.rows.single().cells.size)
        assertEquals(1, split.rows.single().cells[0].style.gridSpan)
        assertEquals(1, split.rows.single().cells[1].style.gridSpan)
        // The merged content is retained in the first cell; the new cell starts empty.
        assertEquals(
            listOf("left", "right"),
            split.rows.single().cells[0].blocks.map {
                ((it as BlockNode.Paragraph).inlines.single() as InlineNode.Text).text
            }
        )
        assertEquals("", cellText(split, 0, 1))
    }

    @Test
    fun `split a vertically merged cell clears covered placeholders`() {
        val (store, tableId) = storeFor(listOf(listOf("top"), listOf("bottom")))
        store.commit(transaction(store, "merge", MergeRichTableCells(tableId, 0, 0, 1, 0)))

        val result = store.commit(
            transaction(store, "split-v", SplitRichTableCell(tableId, 0, 0))
        )

        assertTrue(result is DocumentEditResult.Success)
        val split = table(store)
        assertEquals(VerticalMerge.NONE, split.rows[0].cells[0].style.verticalMerge)
        assertEquals(VerticalMerge.NONE, split.rows[1].cells[0].style.verticalMerge)
        assertEquals("top", cellText(split, 0, 0))
        assertEquals("", cellText(split, 1, 0))
    }

    @Test
    fun `header rows can be toggled for repeat`() {
        val (store, tableId) = storeFor(listOf(listOf("head"), listOf("body")))

        val result = store.commit(
            transaction(store, "header", SetRichTableRowHeader(tableId, 0, true))
        )

        assertTrue(result is DocumentEditResult.Success)
        assertTrue(table(store).rows[0].isHeader)
        assertFalse(table(store).rows[1].isHeader)
    }

    @Test
    fun `merged cells still resolve for every grid position`() {
        val (store, tableId) = storeFor(listOf(listOf("a", "b"), listOf("c", "d")))
        store.commit(transaction(store, "merge", MergeRichTableCells(tableId, 0, 0, 1, 1)))

        val anchor = TableCellCursor(tableId, 0, 0)
        val covered = TableCellCursor(tableId, 1, 1)

        assertNotNull(NestedTableSelection.resolve(store.document, anchor))
        assertNotNull(NestedTableSelection.resolve(store.document, covered))
        assertEquals("a", ((NestedTableSelection.resolve(store.document, anchor)
            ?.contentBlock as BlockNode.Paragraph).inlines.single() as InlineNode.Text).text)
    }

    @Test
    fun `range across two tables is rejected`() {
        val first = tableOf(listOf(listOf("a")))
        val second = tableOf(listOf(listOf("b")))
        val document = ParsedDocument(blocks = listOf(first, second))
        val ids = RichDocumentTraversal.allBlocks(document).map { it.id }
        assertNotEquals(ids[0], ids[1])

        val range = TableCellRange(
            TableCellCursor(ids[0], 0, 0),
            TableCellCursor(ids[1], 0, 0)
        )
        assertFalse(NestedTableSelection.validate(document, range))
    }

    @Test
    fun `an invalid merge leaves the document unchanged`() {
        val (store, tableId) = storeFor(listOf(listOf("a", "b")))
        val before = store.document

        val result = store.commit(
            transaction(store, "bad-merge", MergeRichTableCells(tableId, 0, 0, 5, 5))
        )

        assertTrue(result is DocumentEditResult.Failure)
        assertEquals(before, store.document)
        assertEquals(1, table(store).rows[0].cells[0].style.gridSpan)
    }
}
