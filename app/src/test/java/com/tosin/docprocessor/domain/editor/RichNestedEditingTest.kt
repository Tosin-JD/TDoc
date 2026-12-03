package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentPosition
import com.tosin.docprocessor.domain.document.model.DocumentRange
import com.tosin.docprocessor.domain.document.model.DocumentRevision
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.StableNodeId
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P4-T10: text, split, merge and format operations must work inside nested
 * containers (text boxes, table cells) instead of flattening them into
 * top-level paragraphs.
 */
class RichNestedEditingTest {

    private val engine = RichDocumentEditingEngine { 7L }

    private fun paragraph(text: String) =
        BlockNode.Paragraph(inlines = listOf(InlineNode.Text(text)))

    private fun commit(document: ParsedDocument, vararg operations: DocumentOperation): ParsedDocument {
        val result = engine.apply(
            document,
            DocumentRevision(0L),
            DocumentTransaction(
                id = TransactionId("nested-${System.nanoTime()}"),
                revisionBefore = DocumentRevision(0L),
                label = "nested",
                operations = operations.toList()
            )
        )
        assertTrue(result is DocumentEditResult.Success)
        return (result as DocumentEditResult.Success).document
    }

    private fun textAt(document: ParsedDocument, id: StableNodeId): String {
        val block = RichDocumentTraversal.find(document, id)?.block as BlockNode.Paragraph
        return (block.inlines.single() as InlineNode.Text).text
    }

    @Test
    fun `split inside a text box keeps both halves inside the same container`() {
        val inner = paragraph("helloworld")
        val textBox = InlineNode.TextBox(listOf(inner))
        val outer = BlockNode.Paragraph(listOf(InlineNode.Text("outer"), textBox))
        val document = ParsedDocument(blocks = listOf(outer))

        val innerLocation = RichDocumentTraversal.allBlocks(document)
            .first { it.block is BlockNode.Paragraph && it.depth > 0 }

        val updated = commit(
            document,
            SplitRichBlock(DocumentPosition(innerLocation.id, utf16Offset = 5))
        )

        val container = (updated.blocks.single() as BlockNode.Paragraph).inlines[1] as InlineNode.TextBox
        assertEquals(2, container.blocks.size)
        assertEquals("hello", ((container.blocks[0] as BlockNode.Paragraph).inlines.single() as InlineNode.Text).text)
        assertEquals("world", ((container.blocks[1] as BlockNode.Paragraph).inlines.single() as InlineNode.Text).text)
    }

    @Test
    fun `split inside a table cell keeps both halves inside the cell`() {
        val table = BlockNode.Table(
            rows = listOf(
                BlockNode.TableRow(
                    cells = listOf(BlockNode.TableCell(listOf(paragraph("abcd"))))
                )
            )
        )
        val document = ParsedDocument(blocks = listOf(table))
        val cellParagraph = RichDocumentTraversal.allBlocks(document)
            .first { it.block is BlockNode.Paragraph }

        val updated = commit(
            document,
            SplitRichBlock(DocumentPosition(cellParagraph.id, utf16Offset = 2))
        )

        val cell = (updated.blocks.single() as BlockNode.Table).rows.single().cells.single()
        assertEquals(2, cell.blocks.size)
        assertEquals("ab", ((cell.blocks[0] as BlockNode.Paragraph).inlines.single() as InlineNode.Text).text)
        assertEquals("cd", ((cell.blocks[1] as BlockNode.Paragraph).inlines.single() as InlineNode.Text).text)
    }

    @Test
    fun `merge inside a table cell joins adjacent cell paragraphs`() {
        val table = BlockNode.Table(
            rows = listOf(
                BlockNode.TableRow(
                    cells = listOf(
                        BlockNode.TableCell(listOf(paragraph("alpha"), paragraph("beta")))
                    )
                )
            )
        )
        val document = ParsedDocument(blocks = listOf(table))
        val paragraphs = RichDocumentTraversal.allBlocks(document)
            .filter { it.block is BlockNode.Paragraph }
        val first = paragraphs[0].id
        val second = paragraphs[1].id

        val updated = commit(document, MergeRichBlocks(first.value, second.value))

        val cell = ((updated.blocks.single() as BlockNode.Table).rows.single().cells.single())
        assertEquals(1, cell.blocks.size)
        assertEquals("alphabeta", ((cell.blocks.single() as BlockNode.Paragraph).inlines.single() as InlineNode.Text).text)
    }

    @Test
    fun `character format spans nested table cell paragraphs`() {
        val table = BlockNode.Table(
            rows = listOf(
                BlockNode.TableRow(
                    cells = listOf(
                        BlockNode.TableCell(listOf(paragraph("aa"), paragraph("bb")))
                    )
                )
            )
        )
        val document = ParsedDocument(blocks = listOf(table))
        val paragraphs = RichDocumentTraversal.allBlocks(document)
            .filter { it.block is BlockNode.Paragraph }
        val firstId = paragraphs[0].id
        val secondId = paragraphs[1].id

        val updated = commit(
            document,
            ApplyRichCharacterFormat(
                DocumentRange(
                    DocumentPosition(firstId, utf16Offset = 1),
                    DocumentPosition(secondId, utf16Offset = 1)
                ),
                TextStyle(bold = true)
            )
        )

        val locations = RichDocumentTraversal.allBlocks(updated)
            .filter { it.block is BlockNode.Paragraph }
        val firstText = (locations[0].block as BlockNode.Paragraph).inlines
        val secondText = (locations[1].block as BlockNode.Paragraph).inlines
        assertTrue(firstText.any { (it as? InlineNode.Text)?.style?.bold == true })
        assertTrue(secondText.any { (it as? InlineNode.Text)?.style?.bold == true })
    }

    @Test
    fun `insert text inside a revision keeps the revision wrapper`() {
        val revision = InlineNode.Revision(
            kind = com.tosin.docprocessor.domain.document.model.RevisionKind.INSERTION,
            author = "Ada",
            children = listOf(InlineNode.Text("draft"))
        )
        val document = ParsedDocument(blocks = listOf(BlockNode.Paragraph(listOf(revision))))
        val target = RichDocumentTraversal.allBlocks(document).single().id

        val updated = commit(
            document,
            InsertRichText(DocumentPosition(target, utf16Offset = 2), "X")
        )

        val wrapper = (
            (updated.blocks.single() as BlockNode.Paragraph).inlines.single() as InlineNode.Revision
            )
        assertEquals("Ada", wrapper.author)
        assertEquals(
            "drXaft",
            wrapper.children.filterIsInstance<InlineNode.Text>().joinToString("") { it.text }
        )
    }

    @Test
    fun `delete text inside a content control keeps the control wrapper`() {
        val control = InlineNode.ContentControl(
            tag = "customer",
            children = listOf(InlineNode.Text("hello"))
        )
        val document = ParsedDocument(blocks = listOf(BlockNode.Paragraph(listOf(control))))
        val target = RichDocumentTraversal.allBlocks(document).single().id

        val updated = commit(
            document,
            DeleteRichText(
                DocumentRange(
                    DocumentPosition(target, utf16Offset = 1),
                    DocumentPosition(target, utf16Offset = 3)
                )
            )
        )

        val wrapper = (
            (updated.blocks.single() as BlockNode.Paragraph).inlines.single() as InlineNode.ContentControl
            )
        assertEquals("customer", wrapper.tag)
        assertEquals("hlo", (wrapper.children.single() as InlineNode.Text).text)
    }

    @Test
    fun `list items keep distinct block identities when edited`() {
        val list = BlockNode.ListBlock(
            kind = com.tosin.docprocessor.domain.document.model.style.ListKind.UNORDERED,
            items = listOf(
                BlockNode.ListItem(listOf(paragraph("first"))),
                BlockNode.ListItem(listOf(paragraph("second")))
            )
        )
        val document = ParsedDocument(blocks = listOf(list))
        val items = RichDocumentTraversal.allBlocks(document)
            .filter { it.block is BlockNode.Paragraph }
        assertEquals(2, items.size)
        assertTrue(items[0].id != items[1].id)

        val updated = commit(
            document,
            InsertRichText(DocumentPosition(items[1].id, utf16Offset = 6), "!")
        )

        val paragraphs = RichDocumentTraversal.allBlocks(updated)
            .filter { it.block is BlockNode.Paragraph }
            .map { ((it.block as BlockNode.Paragraph).inlines.single() as InlineNode.Text).text }
        assertEquals(listOf("first", "second!"), paragraphs)
    }

    @Test
    fun `note body text edits stay inside the note`() {
        val note = BlockNode.NoteBody(
            kind = com.tosin.docprocessor.domain.document.model.NoteKind.FOOTNOTE,
            noteId = "fn1",
            blocks = listOf(paragraph("note"))
        )
        val document = ParsedDocument(
            blocks = listOf(paragraph("body")),
            notes = mapOf("fn1" to note)
        )
        val noteParagraph = RichDocumentTraversal.allBlocks(document)
            .first { it.block is BlockNode.Paragraph && it.depth > 0 }

        val updated = commit(
            document,
            InsertRichText(DocumentPosition(noteParagraph.id, utf16Offset = 4), "d")
        )

        val noteNode = updated.notes.getValue("fn1") as BlockNode.NoteBody
        val noteText = ((noteNode.blocks.single() as BlockNode.Paragraph).inlines.single() as InlineNode.Text).text
        assertEquals("noted", noteText)
        val bodyText = (updated.blocks.single() as BlockNode.Paragraph).inlines.single() as InlineNode.Text
        assertEquals("body", bodyText.text)
    }

    @Test
    fun `insert text targets a nested paragraph without flattening`() {
        val table = BlockNode.Table(
            rows = listOf(
                BlockNode.TableRow(
                    cells = listOf(BlockNode.TableCell(listOf(paragraph("ab"))))
                )
            )
        )
        val document = ParsedDocument(blocks = listOf(table))
        val target = RichDocumentTraversal.allBlocks(document)
            .first { it.block is BlockNode.Paragraph }

        val updated = commit(
            document,
            InsertRichText(DocumentPosition(target.id, utf16Offset = 1), "XY")
        )

        assertEquals("aXYb", textAt(updated, target.id))
        assertTrue(updated.blocks.single() is BlockNode.Table)
    }
}
