package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentRevision
import com.tosin.docprocessor.domain.document.model.HeaderFooterKind
import com.tosin.docprocessor.domain.document.model.HeaderFooterStory
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.HeaderFooterVariant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P4-T09: rich header/footer story engine — stable story ids, linked vs
 * unlinked scope, whole-story block transactions, and field code/result
 * separation.
 */
class RichStoryEditEngineTest {

    private fun para(text: String) =
        BlockNode.Paragraph(inlines = listOf(InlineNode.Text(text)))

    private fun headerStory(
        variant: HeaderFooterVariant = HeaderFooterVariant.DEFAULT,
        sections: Set<Int> = emptySet(),
        text: String = "head"
    ) = HeaderFooterStory(
        kind = HeaderFooterKind.HEADER,
        variant = variant,
        sectionIndices = sections,
        blocks = listOf(para(text))
    )

    private fun transaction(
        store: RichDocumentStore,
        operation: DocumentOperation
    ) = DocumentTransaction(
        id = TransactionId("t-${System.nanoTime()}"),
        revisionBefore = DocumentRevision(store.revision.value),
        operations = listOf(operation),
        label = "test"
    )

    @Test
    fun `story id captures kind variant and scope`() {
        val story = headerStory(sections = setOf(1, 0))
        val id = RichStoryEditEngine.storyId(story)
        assertEquals(HeaderFooterKind.HEADER, id.kind)
        assertEquals(HeaderFooterVariant.DEFAULT, id.variant)
        assertEquals(setOf(0, 1), id.sectionIndices)
        assertTrue(!id.linkedToPrevious)
        assertTrue(RichStoryEditEngine.storyId(headerStory()).linkedToPrevious)
    }

    @Test
    fun `resolve finds exact scope only`() {
        val doc = ParsedDocument(
            headerFooters = listOf(
                headerStory(sections = emptySet(), text = "linked"),
                headerStory(sections = setOf(2), text = "unlinked")
            )
        )
        val linked = RichStoryEditEngine.resolve(
            doc, RichStoryEditEngine.storyId(HeaderFooterKind.HEADER, HeaderFooterVariant.DEFAULT)
        )
        assertEquals("linked", storyText(linked!!))
        assertNull(
            RichStoryEditEngine.resolve(
                doc,
                RichStoryId(HeaderFooterKind.HEADER, HeaderFooterVariant.DEFAULT, setOf(1))
            )
        )
    }

    @Test
    fun `resolveForSection walks link-to-previous chain`() {
        val doc = ParsedDocument(
            headerFooters = listOf(
                headerStory(sections = setOf(0), text = "sec0"),
                headerStory(sections = emptySet(), text = "default")
            )
        )
        val at1 = RichStoryEditEngine.resolveForSection(
            doc, HeaderFooterKind.HEADER, HeaderFooterVariant.DEFAULT, sectionIndex = 1
        )
        // Section 1 has no own story -> link-to-previous resolves section 0's.
        assertEquals("sec0", storyText(at1!!))
        val at0 = RichStoryEditEngine.resolveForSection(
            doc, HeaderFooterKind.HEADER, HeaderFooterVariant.DEFAULT, sectionIndex = 0
        )
        assertEquals("sec0", storyText(at0!!))
    }

    @Test
    fun `editStory replaces the whole block list in one transaction`() {
        val store = RichDocumentStore(
            ParsedDocument(headerFooters = listOf(headerStory(text = "old")))
        )
        val id = RichStoryEditEngine.storyId(store.document.headerFooters.single())
        val result = RichStoryEditEngine.editStory(store, id, "rewrite") {
            listOf(para("new one"), para("new two"))
        }
        assertTrue(result is DocumentEditResult.Success)
        val story = RichStoryEditEngine.resolve(store.document, id)!!
        assertEquals(2, story.blocks.size)
        assertEquals("new two", storyText(story.copy(blocks = listOf(story.blocks[1]))))
        // Undo restores the previous story content.
        assertTrue(store.undo() is DocumentEditResult.Success)
        assertEquals("old", storyText(RichStoryEditEngine.resolve(store.document, id)!!))
    }

    @Test
    fun `editOrCreateStory authors a missing variant`() {
        val store = RichDocumentStore(ParsedDocument())
        val id = RichStoryId(
            HeaderFooterKind.FOOTER, HeaderFooterVariant.EVEN, emptySet()
        )
        val result = RichStoryEditEngine.editOrCreateStory(store, id, "create") {
            listOf(para("even footer"))
        }
        assertTrue(result is DocumentEditResult.Success)
        val story = RichStoryEditEngine.resolve(store.document, id)
        assertNotNull(story)
        assertEquals("even footer", storyText(story!!))
    }

    @Test
    fun `updateFieldCode preserves cached result`() {
        val store = RichDocumentStore()
        store.commit(
            transaction(
                store,
                SetHeaderFooterStoryText(HeaderFooterKind.HEADER, HeaderFooterVariant.DEFAULT, "Page ")
            )
        )
        val block = RichDocumentTraversal.allBlocks(store.document)
            .first { it.block is BlockNode.Paragraph }
        store.commit(
            transaction(
                store,
                InsertRichField(
                    block.id,
                    1,
                    InlineNode.Field("PAGE", "PAGE", listOf(InlineNode.Text("1")))
                )
            )
        )

        val result = RichStoryEditEngine.updateFieldCode(
            store, block.id, fieldIndex = 0, instruction = "NUMPAGES", kind = "NUMPAGES"
        )
        assertTrue(result is DocumentEditResult.Success)
        val updated = RichDocumentTraversal.find(store.document, block.id)!!.block
                as BlockNode.Paragraph
        val field = updated.inlines.filterIsInstance<InlineNode.Field>().single()
        assertEquals("NUMPAGES", field.instruction)
        // Cached result untouched: still the original "1", not re-evaluated.
        assertEquals("1", (field.result.single() as InlineNode.Text).text)
    }

    @Test
    fun `refreshFieldResult preserves instruction`() {
        val store = RichDocumentStore()
        store.commit(
            transaction(
                store,
                SetHeaderFooterStoryText(HeaderFooterKind.HEADER, HeaderFooterVariant.DEFAULT, "x")
            )
        )
        val block = RichDocumentTraversal.allBlocks(store.document)
            .first { it.block is BlockNode.Paragraph }
        store.commit(
            transaction(
                store,
                InsertRichField(
                    block.id,
                    1,
                    InlineNode.Field("PAGE", "PAGE", listOf(InlineNode.Text("1")))
                )
            )
        )
        val result = RichStoryEditEngine.refreshFieldResult(
            store, block.id, fieldIndex = 0, result = listOf(InlineNode.Text("7"))
        )
        assertTrue(result is DocumentEditResult.Success)
        val updated = RichDocumentTraversal.find(store.document, block.id)!!.block
                as BlockNode.Paragraph
        val field = updated.inlines.filterIsInstance<InlineNode.Field>().single()
        assertEquals("PAGE", field.instruction)
        assertEquals("7", (field.result.single() as InlineNode.Text).text)
    }

    private fun storyText(story: HeaderFooterStory): String {
        val paragraph = story.blocks.filterIsInstance<BlockNode.Paragraph>().firstOrNull()
            ?: return ""
        return paragraph.inlines.joinToString("") { (it as? InlineNode.Text)?.text.orEmpty() }
    }
}
