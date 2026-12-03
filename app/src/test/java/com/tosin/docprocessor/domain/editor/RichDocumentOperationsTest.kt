package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentRevision
import com.tosin.docprocessor.domain.document.model.DocumentRange
import com.tosin.docprocessor.domain.document.model.HeaderFooterKind
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.StableNodeId
import com.tosin.docprocessor.domain.document.model.style.HeaderFooterVariant
import com.tosin.docprocessor.domain.layout.LayoutFragment
import com.tosin.docprocessor.domain.layout.SelectionRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RichDocumentOperationsTest {
    @Test
    fun `object operations find and edit objects in nested containers`() {
        val nestedTextBox = BlockNode.TextBox(
            blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("inside"))))
        )
        val store = RichDocumentStore(ParsedDocument(blocks = listOf(nestedTextBox)))
        val objectBlock = BlockNode.Shape(com.tosin.docprocessor.domain.document.model.style.ShapeType.RECTANGLE)
        val inserted = store.commit(transaction(store, "add", InsertRichObject(objectBlock)))
        assertTrue(inserted is DocumentEditResult.Success)

        val objectId = RichDocumentTraversal.allBlocks(store.document).first {
            it.block is BlockNode.Shape
        }.id
        val replacement = (objectBlock as BlockNode.Shape).copy(text = "label")
        val updated = store.commit(transaction(
            store,
            "update",
            UpdateRichObject(objectId, replacement)
        ))
        assertTrue(updated is DocumentEditResult.Success)
        assertEquals("label", (RichDocumentTraversal.find(store.document, objectId)?.block as BlockNode.Shape).text)

        val deleted = store.commit(transaction(store, "delete", DeleteRichObject(objectId)))
        assertTrue(deleted is DocumentEditResult.Success)
        assertFalse(RichDocumentTraversal.allBlocks(store.document).any { it.block is BlockNode.Shape })
    }

    @Test
    fun `inline object and field operations preserve their surrounding inlines`() {
        val paragraph = BlockNode.Paragraph(listOf(
            InlineNode.Text("before"),
            InlineNode.Text("after")
        ))
        val store = RichDocumentStore(ParsedDocument(blocks = listOf(paragraph)))
        val paragraphId = RichDocumentTraversal.allBlocks(store.document).first().id
        val drawing = InlineNode.Drawing(altText = "diagram")
        val inserted = store.commit(transaction(
            store,
            "inline-object",
            InsertRichInlineObject(paragraphId, 1, drawing)
        ))
        assertTrue(inserted is DocumentEditResult.Success)
        assertEquals(drawing, (store.document.blocks.single() as BlockNode.Paragraph).inlines[1])

        val updatedObject = store.commit(transaction(
            store,
            "update-inline-object",
            UpdateRichInlineObject(paragraphId, 1, drawing.copy(title = "updated"))
        ))
        assertTrue(updatedObject is DocumentEditResult.Success)
        assertEquals("updated", ((store.document.blocks.single() as BlockNode.Paragraph)
            .inlines[1] as InlineNode.Drawing).title)
        assertTrue(store.commit(transaction(
            store,
            "delete-inline-object",
            DeleteRichInlineObject(paragraphId, 1)
        )) is DocumentEditResult.Success)

        val field = InlineNode.Field("PAGE", "PAGE", listOf(InlineNode.Text("1")))
        assertTrue(store.commit(transaction(
            store,
            "insert-field",
            InsertRichField(paragraphId, 1, field)
        )) is DocumentEditResult.Success)
        assertTrue(store.commit(transaction(
            store,
            "delete-field",
            DeleteRichField(paragraphId, 0)
        )) is DocumentEditResult.Success)
        assertFalse((store.document.blocks.single() as BlockNode.Paragraph)
            .inlines.any { it is InlineNode.Field })
    }

    @Test
    fun `header footer story text is created and updated independently`() {
        val store = RichDocumentStore()
        val first = store.commit(transaction(
            store,
            "header",
            SetHeaderFooterStoryText(HeaderFooterKind.HEADER, HeaderFooterVariant.DEFAULT, "Initial")
        ))
        assertTrue(first is DocumentEditResult.Success)
        val second = store.commit(transaction(
            store,
            "header-update",
            SetHeaderFooterStoryText(HeaderFooterKind.HEADER, HeaderFooterVariant.DEFAULT, "Updated")
        ))
        assertTrue(second is DocumentEditResult.Success)
        val story = store.document.headerFooters.single()
        assertEquals("Updated", (story.blocks.single() as BlockNode.Paragraph)
            .inlines.single().let { (it as InlineNode.Text).text })
    }

    @Test
    fun `fields and bookmark boundaries are updated through rich transactions`() {
        val paragraph = BlockNode.Paragraph(listOf(
            InlineNode.Text("text "),
            InlineNode.Field("PAGE", "PAGE", listOf(InlineNode.Text("1")))
        ))
        val store = RichDocumentStore(ParsedDocument(blocks = listOf(paragraph)))
        val blockId = RichDocumentTraversal.allBlocks(store.document).first().id
        val fieldUpdate = store.commit(transaction(
            store,
            "field",
            UpdateRichField(blockId, 0, "NUMPAGES", listOf(InlineNode.Text("4")))
        ))
        assertTrue(fieldUpdate is DocumentEditResult.Success)
        val field = ((store.document.blocks.single() as BlockNode.Paragraph).inlines[1] as InlineNode.Field)
        assertEquals("NUMPAGES", field.instruction)
        assertEquals("4", (field.result.single() as InlineNode.Text).text)

        val bookmark = store.commit(transaction(
            store,
            "bookmark",
            AddRichBookmark(
                "bookmark-1",
                "sample",
                com.tosin.docprocessor.domain.document.model.DocumentRange(
                    RichDocumentEditingTestSupport.position(blockId.value, 1),
                    RichDocumentEditingTestSupport.position(blockId.value, 3)
                )
            )
        ))
        assertTrue(bookmark is DocumentEditResult.Success)
        assertEquals("sample", store.document.bookmarks["bookmark-1"]?.name)
        val boundaries = (store.document.blocks.single() as BlockNode.Paragraph).inlines
            .filterIsInstance<InlineNode.BookmarkBoundary>()
        assertEquals(2, boundaries.size)

        val removed = store.commit(transaction(store, "unbookmark", RemoveRichBookmark("bookmark-1")))
        assertTrue(removed is DocumentEditResult.Success)
        assertFalse(store.document.bookmarks.containsKey("bookmark-1"))
    }

    @Test
    fun `nested table traversal resolves cells and supports structural edits`() {
        val innerTable = BlockNode.Table(rows = listOf(
            BlockNode.TableRow(cells = listOf(
                BlockNode.TableCell(listOf(BlockNode.Paragraph(listOf(InlineNode.Text("cell")))))
            ))
        ))
        val outer = BlockNode.Table(rows = listOf(
            BlockNode.TableRow(cells = listOf(BlockNode.TableCell(listOf(innerTable))))
        ))
        val store = RichDocumentStore(ParsedDocument(blocks = listOf(outer)))
        val nestedId = RichDocumentTraversal.allBlocks(store.document).first {
            it.block === innerTable || it.block == innerTable
        }.id
        val cursor = TableCellCursor(nestedId, 0, 0)
        val resolved = NestedTableSelection.resolve(store.document, cursor)
        assertNotNull(resolved)
        assertEquals("cell", (((resolved?.contentBlock as BlockNode.Paragraph).inlines.single()) as InlineNode.Text).text)
        assertTrue(NestedTableSelection.validate(store.document, TableCellRange(cursor, cursor)))

        assertTrue(store.commit(transaction(
            store,
            "cell-text",
            InsertRichTableCellText(cursor.copy(utf16Offset = 4), "!")
        )) is DocumentEditResult.Success)
        val afterInsert = NestedTableSelection.resolve(store.document, cursor)?.contentBlock as BlockNode.Paragraph
        assertEquals("cell!", (afterInsert.inlines.single() as InlineNode.Text).text)
        assertTrue(store.commit(transaction(
            store,
            "clear-cell",
            ClearRichTableRange(TableCellRange(cursor, cursor))
        )) is DocumentEditResult.Success)
        val cleared = NestedTableSelection.resolve(store.document, cursor)?.contentBlock as BlockNode.Paragraph
        assertEquals("", (cleared.inlines.single() as InlineNode.Text).text)

        val inserted = store.commit(transaction(store, "row", InsertRichTableRow(nestedId, 1)))
        assertTrue(inserted is DocumentEditResult.Success)
        val changedTable = RichDocumentTraversal.find(store.document, nestedId)?.block as BlockNode.Table
        assertEquals(2, changedTable.rows.size)
    }

    @Test
    fun `traversal reaches blocks nested in inline text boxes`() {
        val textBoxBlock = BlockNode.Paragraph(listOf(InlineNode.Text("nested")))
        val document = ParsedDocument(blocks = listOf(BlockNode.Paragraph(listOf(
            InlineNode.Text("outer"),
            InlineNode.TextBox(listOf(textBoxBlock))
        ))))
        val locations = RichDocumentTraversal.allBlocks(document)
        val nestedLocation = locations.firstOrNull { it.block == textBoxBlock }
        assertNotNull(nestedLocation)
        val updated = RichDocumentTraversal.update(document, nestedLocation!!.id) { block ->
            (block as? BlockNode.Paragraph)?.copy(inlines = listOf(InlineNode.Text("changed")))
        }
        assertEquals(
            "changed",
            (((((updated!!.blocks.single() as BlockNode.Paragraph).inlines[1] as InlineNode.TextBox)
                .blocks.single()) as BlockNode.Paragraph).inlines.single() as InlineNode.Text).text
        )
    }

    @Test
    fun `layout fragments retain model positions for selection authority`() {
        val start = RichDocumentEditingTestSupport.position("block", 2)
        val end = RichDocumentEditingTestSupport.position("block", 5)
        val fragment = LayoutFragment(
            pageIndex = 0,
            blockId = "block",
            charStart = 2,
            charEnd = 5,
            bounds = SelectionRect(0f, 0f, 20f, 10f),
            modelStart = start,
            modelEnd = end
        )
        assertTrue(fragment.contains(RichDocumentEditingTestSupport.position("block", 3)))
        assertFalse(fragment.contains(RichDocumentEditingTestSupport.position("block", 6)))
        assertEquals(start, fragment.modelRange.anchor)
    }

    @Test
    fun `store validates and restores model selections across undo and redo`() {
        val paragraph = BlockNode.Paragraph(listOf(InlineNode.Text("abc")))
        val store = RichDocumentStore(ParsedDocument(blocks = listOf(paragraph)))
        val blockId = store.traverseBlocks().single().id
        val selection = DocumentRange(
            RichDocumentEditingTestSupport.position(blockId.value, 1),
            RichDocumentEditingTestSupport.position(blockId.value, 2)
        )
        assertTrue(store.setSelection(selection))
        assertFalse(store.setSelection(DocumentRange(
            RichDocumentEditingTestSupport.position("missing", 0),
            RichDocumentEditingTestSupport.position("missing", 1)
        )))
        assertTrue(store.commit(transaction(
            store,
            "type",
            InsertRichText(RichDocumentEditingTestSupport.position(blockId.value, 2), "!")
        )) is DocumentEditResult.Success)
        assertEquals(3, store.selectionState.range?.focus?.utf16Offset)
        assertNotNull(store.undo())
        assertEquals(selection, store.selectionState.range)
        assertNotNull(store.redo())
        assertEquals(3, store.selectionState.range?.focus?.utf16Offset)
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
}
