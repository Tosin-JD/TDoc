package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentRevision
import com.tosin.docprocessor.domain.document.model.HeaderFooterKind
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.HeaderFooterVariant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P4-T03: header/footer stories are edited as rich blocks, with independent
 * bindings per variant and section scope (linked vs unlinked), and with fields
 * updated through the story's own paragraph.
 */
class RichStoryEditingTest {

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

    private fun storyText(store: RichDocumentStore, kind: HeaderFooterKind, variant: HeaderFooterVariant): String {
        val story = store.document.headerFooters.single {
            it.kind == kind && it.variant == variant && it.sectionIndices.isEmpty()
        }
        val paragraph = story.blocks.first() as BlockNode.Paragraph
        return paragraph.inlines.joinToString("") { (it as InlineNode.Text).text }
    }

    @Test
    fun `default first and even header variants stay independent`() {
        val store = RichDocumentStore()
        listOf(
            HeaderFooterVariant.DEFAULT to "default",
            HeaderFooterVariant.FIRST to "first",
            HeaderFooterVariant.EVEN to "even"
        ).forEach { (variant, text) ->
            val result = store.commit(transaction(
                store,
                "header-$variant",
                SetHeaderFooterStoryText(HeaderFooterKind.HEADER, variant, text)
            ))
            assertTrue(result is DocumentEditResult.Success)
        }

        assertEquals(3, store.document.headerFooters.size)
        assertEquals("default", storyText(store, HeaderFooterKind.HEADER, HeaderFooterVariant.DEFAULT))
        assertEquals("first", storyText(store, HeaderFooterKind.HEADER, HeaderFooterVariant.FIRST))
        assertEquals("even", storyText(store, HeaderFooterKind.HEADER, HeaderFooterVariant.EVEN))
    }

    @Test
    fun `section scoped stories model unlinked headers separately`() {
        val store = RichDocumentStore()
        store.commit(transaction(
            store,
            "section-0",
            SetHeaderFooterStoryText(
                HeaderFooterKind.HEADER,
                HeaderFooterVariant.DEFAULT,
                "section zero",
                sectionIndices = setOf(0)
            )
        ))
        store.commit(transaction(
            store,
            "section-1",
            SetHeaderFooterStoryText(
                HeaderFooterKind.HEADER,
                HeaderFooterVariant.DEFAULT,
                "section one",
                sectionIndices = setOf(1)
            )
        ))

        val scoped = store.document.headerFooters.filter {
            it.kind == HeaderFooterKind.HEADER && it.variant == HeaderFooterVariant.DEFAULT
        }
        assertEquals(2, scoped.size)
        assertEquals(setOf(0), scoped[0].sectionIndices)
        assertEquals(setOf(1), scoped[1].sectionIndices)
        assertEquals(
            "section zero",
            ((scoped[0].blocks.first() as BlockNode.Paragraph).inlines.single() as InlineNode.Text).text
        )
        assertEquals(
            "section one",
            ((scoped[1].blocks.first() as BlockNode.Paragraph).inlines.single() as InlineNode.Text).text
        )
    }

    @Test
    fun `updating an unlinked story leaves the linked story untouched`() {
        val store = RichDocumentStore()
        store.commit(transaction(
            store,
            "linked",
            SetHeaderFooterStoryText(HeaderFooterKind.HEADER, HeaderFooterVariant.DEFAULT, "linked")
        ))
        store.commit(transaction(
            store,
            "unlinked",
            SetHeaderFooterStoryText(
                HeaderFooterKind.HEADER,
                HeaderFooterVariant.DEFAULT,
                "unlinked",
                sectionIndices = setOf(2)
            )
        ))

        store.commit(transaction(
            store,
            "unlinked-update",
            SetHeaderFooterStoryText(
                HeaderFooterKind.HEADER,
                HeaderFooterVariant.DEFAULT,
                "unlinked updated",
                sectionIndices = setOf(2)
            )
        ))

        assertEquals("linked", storyText(store, HeaderFooterKind.HEADER, HeaderFooterVariant.DEFAULT))
        val scoped = store.document.headerFooters.single { it.sectionIndices == setOf(2) }
        assertEquals(
            "unlinked updated",
            ((scoped.blocks.first() as BlockNode.Paragraph).inlines.single() as InlineNode.Text).text
        )
    }

    @Test
    fun `fields inserted into a header story update in place`() {
        val store = RichDocumentStore()
        store.commit(transaction(
            store,
            "header",
            SetHeaderFooterStoryText(HeaderFooterKind.HEADER, HeaderFooterVariant.DEFAULT, "Page ")
        ))
        val storyParagraph = RichDocumentTraversal.allBlocks(store.document)
            .first { it.block is BlockNode.Paragraph }
        val field = InlineNode.Field("PAGE", "PAGE", listOf(InlineNode.Text("1")))
        assertTrue(store.commit(transaction(
            store,
            "field",
            InsertRichField(storyParagraph.id, 1, field)
        )) is DocumentEditResult.Success)

        assertTrue(store.commit(transaction(
            store,
            "field-update",
            UpdateRichField(storyParagraph.id, 0, "NUMPAGES", listOf(InlineNode.Text("5")))
        )) is DocumentEditResult.Success)

        val updated = RichDocumentTraversal.find(store.document, storyParagraph.id)?.block
            as BlockNode.Paragraph
        val storedField = updated.inlines.filterIsInstance<InlineNode.Field>().single()
        assertEquals("NUMPAGES", storedField.instruction)
        assertEquals("5", (storedField.result.single() as InlineNode.Text).text)
        assertNotNull(store.document.headerFooters.firstOrNull())
    }

    @Test
    fun `header and footer stories do not overwrite each other`() {
        val store = RichDocumentStore()
        store.commit(transaction(
            store,
            "header",
            SetHeaderFooterStoryText(HeaderFooterKind.HEADER, HeaderFooterVariant.DEFAULT, "head")
        ))
        store.commit(transaction(
            store,
            "footer",
            SetHeaderFooterStoryText(HeaderFooterKind.FOOTER, HeaderFooterVariant.DEFAULT, "foot")
        ))

        assertEquals(2, store.document.headerFooters.size)
        assertEquals("head", storyText(store, HeaderFooterKind.HEADER, HeaderFooterVariant.DEFAULT))
        assertEquals("foot", storyText(store, HeaderFooterKind.FOOTER, HeaderFooterVariant.DEFAULT))
    }
}
