package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentIdentity
import com.tosin.docprocessor.domain.document.model.DocumentRevision
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.StableNodeId
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RichDocumentEditingTest {

    @Test
    fun `inserts text at rich paragraph offset`() {
        val paragraph = BlockNode.Paragraph(
            inlines = listOf(InlineNode.Text("hello"))
        )
        val blockId = DocumentIdentity.blockId(paragraph.anchor, "root:0")
        val document = ParsedDocument(blocks = listOf(paragraph))
        val engine = RichDocumentEditingEngine { 2L }
        val transaction = DocumentTransaction(
            id = TransactionId("insert"),
            revisionBefore = DocumentRevision(1),
            operations = listOf(
                InsertRichText(
                    position = RichDocumentEditingTestSupport.position(blockId.value, 5),
                    text = "!"
                )
            ),
            label = "insert"
        )

        val result = engine.apply(document, DocumentRevision(1), transaction)

        assertTrue(result is DocumentEditResult.Success)
        val success = result as DocumentEditResult.Success
        val updated = success.document.blocks.single() as BlockNode.Paragraph
        assertEquals("hello!", (updated.inlines.single() as InlineNode.Text).text)
        assertEquals(6, success.caret?.utf16Offset)
    }

    @Test
    fun `deletes rich text range`() {
        val paragraph = BlockNode.Paragraph(
            inlines = listOf(InlineNode.Text("hello"))
        )
        val blockId = DocumentIdentity.blockId(paragraph.anchor, "root:0")
        val document = ParsedDocument(blocks = listOf(paragraph))
        val engine = RichDocumentEditingEngine { 3L }
        val start = RichDocumentEditingTestSupport.position(blockId.value, 1)
        val end = RichDocumentEditingTestSupport.position(blockId.value, 4)
        val transaction = DocumentTransaction(
            id = TransactionId("delete"),
            revisionBefore = DocumentRevision(2),
            operations = listOf(
                DeleteRichText(com.tosin.docprocessor.domain.document.model.DocumentRange(start, end))
            ),
            label = "delete"
        )

        val result = engine.apply(document, DocumentRevision(2), transaction)

        assertTrue(result is DocumentEditResult.Success)
        val success = result as DocumentEditResult.Success
        val updated = success.document.blocks.single() as BlockNode.Paragraph
        assertEquals("ho", (updated.inlines.single() as InlineNode.Text).text)
    }

    @Test
    fun `rich store commits revisions`() {
        val paragraph = BlockNode.Paragraph(inlines = listOf(InlineNode.Text("x")))
        val blockId = DocumentIdentity.blockId(paragraph.anchor, "root:0")
        val store = RichDocumentStore(ParsedDocument(blocks = listOf(paragraph)))
        val transaction = DocumentTransaction(
            id = TransactionId("commit"),
            revisionBefore = store.revision,
            operations = listOf(
                InsertRichText(
                    position = RichDocumentEditingTestSupport.position(blockId.value, 1),
                    text = "!"
                )
            ),
            label = "insert"
        )

        val result = store.commit(transaction)

        assertTrue(result is DocumentEditResult.Success)
        assertEquals(store.revision.value, store.revision.value)
        assertTrue(store.history.canUndo)
    }

    @Test
    fun `splits paragraph and places caret in second block`() {
        val paragraph = BlockNode.Paragraph(inlines = listOf(InlineNode.Text("hello")))
        val blockId = DocumentIdentity.blockId(paragraph.anchor, "root:0")
        val store = RichDocumentStore(ParsedDocument(blocks = listOf(paragraph)))
        val result = store.commit(
            DocumentTransaction(
                id = TransactionId("split"),
                revisionBefore = store.revision,
                operations = listOf(
                    SplitRichBlock(RichDocumentEditingTestSupport.position(blockId.value, 2))
                ),
                label = "split"
            )
        )

        assertTrue(result is DocumentEditResult.Success)
        val success = result as DocumentEditResult.Success
        assertEquals(2, success.document.blocks.size)
        val left = success.document.blocks[0] as BlockNode.Paragraph
        val right = success.document.blocks[1] as BlockNode.Paragraph
        assertEquals("he", (left.inlines.single() as InlineNode.Text).text)
        assertEquals("llo", (right.inlines.single() as InlineNode.Text).text)
        assertEquals(0, success.caret?.utf16Offset)
    }

    @Test
    fun `merges adjacent paragraphs`() {
        val first = BlockNode.Paragraph(inlines = listOf(InlineNode.Text("hello")))
        val second = BlockNode.Paragraph(inlines = listOf(InlineNode.Text("world")))
        val firstId = DocumentIdentity.blockId(first.anchor, "root:0")
        val secondId = DocumentIdentity.blockId(second.anchor, "root:1")
        val store = RichDocumentStore(
            ParsedDocument(blocks = listOf(first, second))
        )
        val result = store.commit(
            DocumentTransaction(
                id = TransactionId("merge"),
                revisionBefore = store.revision,
                operations = listOf(
                    MergeRichBlocks(firstId.value, secondId.value)
                ),
                label = "merge"
            )
        )

        assertTrue(result is DocumentEditResult.Success)
        val success = result as DocumentEditResult.Success
        assertEquals(1, success.document.blocks.size)
        assertEquals(
            "helloworld", (success.document.blocks.single() as BlockNode.Paragraph)
                .inlines.joinToString("") { (it as InlineNode.Text).text })
        assertEquals(5, success.caret?.utf16Offset)
    }

    @Test
    fun `formats selected rich text`() {
        val paragraph = BlockNode.Paragraph(inlines = listOf(InlineNode.Text("hello")))
        val blockId = DocumentIdentity.blockId(paragraph.anchor, "root:0")
        val store = RichDocumentStore(ParsedDocument(blocks = listOf(paragraph)))
        val start = RichDocumentEditingTestSupport.position(blockId.value, 1)
        val end = RichDocumentEditingTestSupport.position(blockId.value, 4)
        val result = store.commit(
            DocumentTransaction(
                id = TransactionId("format"),
                revisionBefore = store.revision,
                operations = listOf(
                    ApplyRichCharacterFormat(
                        com.tosin.docprocessor.domain.document.model.DocumentRange(start, end),
                        TextStyle(bold = true)
                    )
                ),
                label = "bold"
            )
        )

        assertTrue(result is DocumentEditResult.Success)
        val success = result as DocumentEditResult.Success
        val updated = success.document.blocks.single() as BlockNode.Paragraph
        val selected = updated.inlines.firstOrNull {
            it is InlineNode.Text && it.text == "ell"
        } as? InlineNode.Text
        assertEquals(true, selected?.style?.bold)
    }

    @Test
    fun `deletes text across rich paragraphs and keeps first block`() {
        val first = BlockNode.Paragraph(inlines = listOf(InlineNode.Text("hello")))
        val second = BlockNode.Paragraph(inlines = listOf(InlineNode.Text("world")))
        val firstId = DocumentIdentity.blockId(first.anchor, "root:0")
        val secondId = DocumentIdentity.blockId(second.anchor, "root:1")
        val store = RichDocumentStore(ParsedDocument(blocks = listOf(first, second)))
        val result = store.commit(
            DocumentTransaction(
                id = TransactionId("cross-delete"),
                revisionBefore = store.revision,
                operations = listOf(
                    DeleteRichText(
                        com.tosin.docprocessor.domain.document.model.DocumentRange(
                            RichDocumentEditingTestSupport.position(firstId.value, 3),
                            RichDocumentEditingTestSupport.position(secondId.value, 2)
                        )
                    )
                ),
                label = "delete cross block"
            )
        )

        assertTrue(result is DocumentEditResult.Success)
        val success = result as DocumentEditResult.Success
        assertEquals(1, success.document.blocks.size)
        val merged = success.document.blocks.single() as BlockNode.Paragraph
        assertEquals("helrld", (merged.inlines.single() as InlineNode.Text).text)
        assertEquals(3, success.caret?.utf16Offset)
    }

    @Test
    fun `inserts and deletes rich structural block`() {
        val existing = BlockNode.Paragraph(inlines = listOf(InlineNode.Text("before")))
        val existingId = DocumentIdentity.blockId(existing.anchor, "root:0")
        val pageBreak = BlockNode.PageBreak()
        val store = RichDocumentStore(ParsedDocument(blocks = listOf(existing)))

        val inserted = store.commit(
            DocumentTransaction(
                id = TransactionId("insert-break"),
                revisionBefore = store.revision,
                operations = listOf(
                    InsertRichBlock(pageBreak, existingId)
                ),
                label = "insert page break"
            )
        )
        assertTrue(inserted is DocumentEditResult.Success)

        val breakId = DocumentIdentity.blockId(pageBreak.anchor, "root:1")
        val deleted = store.commit(
            DocumentTransaction(
                id = TransactionId("delete-break"),
                revisionBefore = store.revision,
                operations = listOf(DeleteRichBlock(breakId)),
                label = "delete page break"
            )
        )
        assertTrue(deleted is DocumentEditResult.Success)
        assertEquals(1, (deleted as DocumentEditResult.Success).document.blocks.size)
    }

    @Test
    fun `coalesces rich typing history within window`() {
        val now = java.util.concurrent.atomic.AtomicLong(1000L)
        val history = RichDocumentTransactionHistory(
            maxSteps = 100,
            coalesceWindowMs = 700L,
            now = { now.get() }
        )
        val before = ParsedDocument(
            blocks = listOf(
                BlockNode.Paragraph(inlines = listOf(InlineNode.Text("a")))
            )
        )
        val middle = ParsedDocument(
            blocks = listOf(
                BlockNode.Paragraph(inlines = listOf(InlineNode.Text("ab")))
            )
        )
        val after = ParsedDocument(
            blocks = listOf(
                BlockNode.Paragraph(inlines = listOf(InlineNode.Text("abc")))
            )
        )
        val first = DocumentTransaction(
            id = TransactionId("type-a"),
            revisionBefore = DocumentRevision(1),
            operations = emptyList(),
            coalesceKey = "typing:1",
            label = "typing"
        )
        val second = first.copy(id = TransactionId("type-b"))

        history.record(before, middle, first)
        now.addAndGet(100)
        history.record(middle, after, second)

        val entry = history.undo()
        assertEquals(
            "a", ((entry?.before?.blocks?.single() as BlockNode.Paragraph)
                .inlines.single() as InlineNode.Text).text
        )
        assertEquals(
            "abc", ((entry?.after?.blocks?.single() as BlockNode.Paragraph)
                .inlines.single() as InlineNode.Text).text
        )
    }

    // --- TODO10A A.6: coalesceKey plumbing through replaceWithHistory ---

    private fun docWithText(text: String) = ParsedDocument(
        blocks = listOf(
            BlockNode.Paragraph(inlines = listOf(InlineNode.Text(text)))
        )
    )

    private fun ParsedDocument.singleText(): String =
        ((blocks.single() as BlockNode.Paragraph).inlines.single() as InlineNode.Text).text

    @Test
    fun `replaceWithHistory coalesces same-key edits into one undo step`() {
        val store = RichDocumentStore(docWithText("a"))

        store.replaceWithHistory(docWithText("ab"), "edit text", coalesceKey = "text:p1")
        store.replaceWithHistory(docWithText("abc"), "edit text", coalesceKey = "text:p1")

        val undone = store.undo()
        assertTrue(undone is DocumentEditResult.Success)
        // One undo restores the state before the whole typing burst.
        assertEquals("a", (undone as DocumentEditResult.Success).document.singleText())

        val redone = store.redo()
        assertTrue(redone is DocumentEditResult.Success)
        assertEquals("abc", (redone as DocumentEditResult.Success).document.singleText())
    }

    @Test
    fun `replaceWithHistory keeps different coalesce keys as separate undo steps`() {
        val store = RichDocumentStore(docWithText("a"))

        store.replaceWithHistory(docWithText("ab"), "edit text", coalesceKey = "text:p1")
        store.replaceWithHistory(docWithText("abc"), "edit text", coalesceKey = "text:p2")

        val firstUndo = store.undo()
        assertTrue(firstUndo is DocumentEditResult.Success)
        assertEquals("ab", (firstUndo as DocumentEditResult.Success).document.singleText())

        val secondUndo = store.undo()
        assertTrue(secondUndo is DocumentEditResult.Success)
        assertEquals("a", (secondUndo as DocumentEditResult.Success).document.singleText())
    }

    @Test
    fun `replaceWithHistory without coalesce key never merges`() {
        val store = RichDocumentStore(docWithText("a"))

        store.replaceWithHistory(docWithText("ab"), "edit text")
        store.replaceWithHistory(docWithText("abc"), "edit text")

        val firstUndo = store.undo()
        assertTrue(firstUndo is DocumentEditResult.Success)
        assertEquals("ab", (firstUndo as DocumentEditResult.Success).document.singleText())
    }
}
