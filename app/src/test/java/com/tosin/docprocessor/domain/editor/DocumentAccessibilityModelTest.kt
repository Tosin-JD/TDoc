package com.tosin.docprocessor.domain.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P5-T08: the accessibility hierarchy must expose every block as its own node
 * with stable parent/child links, and table cells must expand lazily.
 */
class DocumentAccessibilityModelTest {

    private fun block(text: String, cells: List<DocumentAccessibilityModel.CellDescriptor> = emptyList()) =
        DocumentAccessibilityModel.BlockDescriptor(description = text, cells = cells)

    @Test
    fun `root lists every block as a child in document order`() {
        val nodes = DocumentAccessibilityModel.build(
            listOf(block("First"), block("Second"), block("Third"))
        )
        val root = nodes.first { it.id == DocumentAccessibilityModel.ROOT_ID }

        assertEquals(DocumentAccessibilityModel.NodeKind.ROOT, root.kind)
        assertNull(root.parentId)
        assertEquals(
            listOf(
                DocumentAccessibilityModel.FIRST_BLOCK_ID,
                DocumentAccessibilityModel.FIRST_BLOCK_ID + 1,
                DocumentAccessibilityModel.FIRST_BLOCK_ID + 2
            ),
            root.children
        )
        assertEquals(4, nodes.size)
    }

    @Test
    fun `block nodes point at the root and keep their description`() {
        val nodes = DocumentAccessibilityModel.build(listOf(block("Hello"), block("World")))
        val second = nodes.first { it.id == DocumentAccessibilityModel.FIRST_BLOCK_ID + 1 }

        assertEquals(DocumentAccessibilityModel.NodeKind.BLOCK, second.kind)
        assertEquals(DocumentAccessibilityModel.ROOT_ID, second.parentId)
        assertEquals("World", second.contentDescription)
        assertTrue(second.editable)
        assertTrue(second.children.isEmpty())
    }

    @Test
    fun `a block with cells is reported as a table node`() {
        val nodes = DocumentAccessibilityModel.build(
            listOf(block("Table 1", cells = listOf(DocumentAccessibilityModel.CellDescriptor("a"))))
        )
        val table = nodes.first { it.id == DocumentAccessibilityModel.FIRST_BLOCK_ID }

        assertEquals(DocumentAccessibilityModel.NodeKind.TABLE, table.kind)
    }

    @Test
    fun `table cells expand under their table with row and column indices`() {
        val tableNodeId = DocumentAccessibilityModel.FIRST_BLOCK_ID
        val rows = listOf(
            listOf(
                DocumentAccessibilityModel.CellDescriptor("A1"),
                DocumentAccessibilityModel.CellDescriptor("B1")
            ),
            listOf(
                DocumentAccessibilityModel.CellDescriptor("A2"),
                DocumentAccessibilityModel.CellDescriptor("B2")
            )
        )
        val cells = DocumentAccessibilityModel.tableCells(
            tableNodeId = tableNodeId,
            firstCellId = 1000,
            rows = rows
        )

        assertEquals(4, cells.size)
        assertEquals(1000, cells[0].id)
        assertEquals(1003, cells[3].id)
        cells.forEach { cell ->
            assertEquals(DocumentAccessibilityModel.NodeKind.TABLE_CELL, cell.kind)
            assertEquals(tableNodeId, cell.parentId)
            assertTrue(cell.children.isEmpty())
            assertTrue(cell.contentDescription.startsWith("Row "))
        }
        assertEquals(0 to 0, cells[0].rowIndex to cells[0].columnIndex)
        assertEquals(1 to 1, cells[3].rowIndex to cells[3].columnIndex)
        assertTrue(cells[0].contentDescription.contains("A1"))
    }

    @Test
    fun `spanned cells announce their span and empty cells say so`() {
        val cells = DocumentAccessibilityModel.tableCells(
            tableNodeId = DocumentAccessibilityModel.FIRST_BLOCK_ID,
            firstCellId = 100,
            rows = listOf(
                listOf(
                    DocumentAccessibilityModel.CellDescriptor(
                        text = "Merged",
                        rowSpan = 2,
                        columnSpan = 3
                    )
                ),
                listOf(DocumentAccessibilityModel.CellDescriptor(""))
            )
        )

        assertTrue(cells[0].contentDescription.contains("spans 2 rows"))
        assertTrue(cells[0].contentDescription.contains("spans 3 columns"))
        assertTrue(cells[1].contentDescription.contains("Empty cell"))
    }

    @Test
    fun `cell editability is forwarded from the descriptor`() {
        val cells = DocumentAccessibilityModel.tableCells(
            tableNodeId = DocumentAccessibilityModel.FIRST_BLOCK_ID,
            firstCellId = 10,
            rows = listOf(
                listOf(
                    DocumentAccessibilityModel.CellDescriptor("editable"),
                    DocumentAccessibilityModel.CellDescriptor("locked", editable = false)
                )
            )
        )
        assertTrue(cells[0].editable)
        assertFalse(cells[1].editable)
    }

    @Test
    fun `an empty document still produces a navigable root`() {
        val nodes = DocumentAccessibilityModel.build(emptyList())
        assertEquals(1, nodes.size)
        val root = nodes.single()
        assertEquals(DocumentAccessibilityModel.ROOT_ID, root.id)
        assertTrue(root.children.isEmpty())
        assertTrue(root.contentDescription.contains("Document"))
    }

    @Test
    fun `ids stay unique across blocks and cells`() {
        val nodes = DocumentAccessibilityModel.build(
            listOf(
                block("p1"),
                block("table", cells = listOf(DocumentAccessibilityModel.CellDescriptor("c")))
            )
        )
        val cells = DocumentAccessibilityModel.tableCells(
            tableNodeId = DocumentAccessibilityModel.FIRST_BLOCK_ID + 1,
            firstCellId = 5000,
            rows = listOf(listOf(DocumentAccessibilityModel.CellDescriptor("c")))
        )
        val ids = (nodes + cells).map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }
}
