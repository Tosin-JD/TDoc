package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentPosition
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.PageNumberFormat
import com.tosin.docprocessor.domain.document.model.style.SectionStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RichBreakPolicyTest {

    private fun paragraph(text: String) =
        BlockNode.Paragraph(inlines = listOf(InlineNode.Text(text)))

    private fun storeWithBlocks(vararg blocks: BlockNode) =
        RichDocumentStore(ParsedDocument(blocks = blocks.toList()))

    @Test
    fun `insert page break appends break block and bumps revision`() {
        val store = storeWithBlocks(paragraph("one"), paragraph("two"))
        val before = store.revision

        val result = RichBreakPolicy.insertPageBreak(store, afterBlockId = null)

        assertTrue(result is DocumentEditResult.Success)
        assertTrue(store.revision != before)
        assertTrue(store.document.blocks.any { it is BlockNode.PageBreak })
        assertEquals(3, store.document.blocks.size)
    }

    @Test
    fun `insert section break after block preserves order`() {
        val store = storeWithBlocks(paragraph("one"), paragraph("two"))
        val firstId = store.traverseBlocks().first { it.block is BlockNode.Paragraph }.id

        val result = RichBreakPolicy.insertSectionBreak(
            store,
            sectionStyle = SectionStyle(index = 1, type = "continuous", pageNumberStart = 5),
            afterBlockId = firstId
        )

        assertTrue(result is DocumentEditResult.Success)
        val blocks = store.document.blocks
        assertTrue(blocks[1] is BlockNode.SectionBreak)
        assertEquals("continuous", (blocks[1] as BlockNode.SectionBreak).style.type)
        assertEquals(5, (blocks[1] as BlockNode.SectionBreak).style.pageNumberStart)
    }

    @Test
    fun `update section break changes type and page number start`() {
        val store = storeWithBlocks(
            paragraph("one"),
            BlockNode.SectionBreak(style = SectionStyle(index = 1, type = "nextPage")),
            paragraph("two")
        )
        val breakId = store.traverseBlocks()
            .first { it.block is BlockNode.SectionBreak }.id

        val result = RichBreakPolicy.updateSectionBreak(
            store,
            breakId,
            SectionStyle(
                index = 1,
                type = "oddPage",
                pageNumberStart = 10,
                pageNumberFormat = PageNumberFormat.UPPER_ROMAN,
                hasDifferentFirstPage = true
            )
        )

        assertTrue(result is DocumentEditResult.Success)
        val breakBlock = store.document.blocks[1] as BlockNode.SectionBreak
        assertEquals("oddPage", breakBlock.style.type)
        assertEquals(10, breakBlock.style.pageNumberStart)
        assertEquals(PageNumberFormat.UPPER_ROMAN, breakBlock.style.pageNumberFormat)
        assertTrue(breakBlock.style.hasDifferentFirstPage)
    }

    @Test
    fun `update section break fails on non-break block`() {
        val store = storeWithBlocks(paragraph("one"))
        val paraId = store.traverseBlocks().single().id

        val result = RichBreakPolicy.updateSectionBreak(
            store,
            paraId,
            SectionStyle(index = 1)
        )

        assertTrue(result is DocumentEditResult.Failure)
        assertTrue(store.document.blocks.single() is BlockNode.Paragraph)
    }

    @Test
    fun `convert page break to section break keeps stable block id`() {
        val store = storeWithBlocks(
            paragraph("one"),
            BlockNode.PageBreak(),
            paragraph("two")
        )
        val breakId = store.traverseBlocks()
            .first { it.block is BlockNode.PageBreak }.id

        val result = RichBreakPolicy.convertToSectionBreak(
            store,
            breakId,
            SectionStyle(index = 1, type = "evenPage", pageNumberStart = 3)
        )

        assertTrue(result is DocumentEditResult.Success)
        val breakBlock = store.document.blocks[1] as BlockNode.SectionBreak
        assertEquals("evenPage", breakBlock.style.type)
        assertEquals(3, breakBlock.style.pageNumberStart)
        // Stable identity: the break still resolves under the same block id.
        val location = RichDocumentTraversal.find(store.document, breakId)
        assertNotNull(location)
        assertTrue(location!!.block is BlockNode.SectionBreak)
    }

    @Test
    fun `convert section break to page break discards section style`() {
        val store = storeWithBlocks(
            paragraph("one"),
            BlockNode.SectionBreak(style = SectionStyle(index = 1, type = "nextPage")),
            paragraph("two")
        )
        val breakId = store.traverseBlocks()
            .first { it.block is BlockNode.SectionBreak }.id

        val result = RichBreakPolicy.convertToPageBreak(store, breakId)

        assertTrue(result is DocumentEditResult.Success)
        assertTrue(store.document.blocks[1] is BlockNode.PageBreak)
        assertNotNull(RichDocumentTraversal.find(store.document, breakId))
    }

    @Test
    fun `update break rejects non-break replacement`() {
        val store = storeWithBlocks(
            paragraph("one"),
            BlockNode.PageBreak(),
            paragraph("two")
        )
        val breakId = store.traverseBlocks()
            .first { it.block is BlockNode.PageBreak }.id

        val result = store.commit(
            DocumentTransaction(
                id = TransactionId("bad-break"),
                revisionBefore = store.revision,
                label = "bad",
                operations = listOf(
                    UpdateRichBreak(blockId = breakId, replacement = paragraph("x"))
                )
            )
        )

        assertTrue(result is DocumentEditResult.Failure)
        assertTrue(store.document.blocks[1] is BlockNode.PageBreak)
    }

    @Test
    fun `delete break removes it from rich document`() {
        val store = storeWithBlocks(
            paragraph("one"),
            BlockNode.PageBreak(),
            paragraph("two")
        )
        val breakId = store.traverseBlocks()
            .first { it.block is BlockNode.PageBreak }.id

        val result = RichBreakPolicy.deleteBreak(store, breakId)

        assertTrue(result is DocumentEditResult.Success)
        assertEquals(2, store.document.blocks.size)
        // Unanchored ids are path-derived, so the vacated path now resolves to the
        // following paragraph; the break itself is gone from the block list.
        assertTrue(store.document.blocks.none { it is BlockNode.PageBreak })
        assertTrue(store.document.blocks.all { it is BlockNode.Paragraph })
    }

    @Test
    fun `break operations compose in one transaction`() {
        val store = storeWithBlocks(paragraph("one"), paragraph("two"))
        val result = store.commit(
            DocumentTransaction(
                id = TransactionId("break-compose"),
                revisionBefore = store.revision,
                label = "compose",
                operations = listOf(
                    InsertRichBlock(block = BlockNode.PageBreak(), afterBlockId = null),
                    InsertRichBlock(
                        block = BlockNode.SectionBreak(style = SectionStyle(index = 1, type = "continuous")),
                        afterBlockId = null
                    )
                )
            )
        )

        assertTrue(result is DocumentEditResult.Success)
        assertEquals(4, store.document.blocks.size)
        assertTrue(store.document.blocks.count { it is BlockNode.PageBreak } == 1)
        assertTrue(store.document.blocks.count { it is BlockNode.SectionBreak } == 1)
    }

    @Test
    fun `stable id of untouched break survives sibling edits`() {
        val store = storeWithBlocks(
            paragraph("one"),
            BlockNode.SectionBreak(style = SectionStyle(index = 1)),
            paragraph("two")
        )
        val breakId = store.traverseBlocks()
            .first { it.block is BlockNode.SectionBreak }.id

        store.commit(
            DocumentTransaction(
                id = TransactionId("edit-before"),
                revisionBefore = store.revision,
                label = "edit",
                operations = listOf(
                    InsertRichText(
                        position = DocumentPosition(
                            store.traverseBlocks().first { it.block is BlockNode.Paragraph }.id,
                            utf16Offset = 3
                        ),
                        text = "!"
                    )
                )
            )
        )

        val location = RichDocumentTraversal.find(store.document, breakId)
        assertNotNull(location)
        assertTrue(location!!.block is BlockNode.SectionBreak)
    }
}
