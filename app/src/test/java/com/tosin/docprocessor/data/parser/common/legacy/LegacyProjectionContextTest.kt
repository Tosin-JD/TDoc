package com.tosin.docprocessor.data.parser.common.legacy

import com.tosin.docprocessor.data.parser.common.LegacyElementAdapter
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.NoteKind
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins the shared context's lifetime and the flag asymmetry of the façade. */
class LegacyProjectionContextTest {

    private fun paragraph(vararg inlines: InlineNode) = BlockNode.Paragraph(inlines.toList())

    private fun field(instruction: String) = InlineNode.Field(
        kind = "CUSTOM",
        instruction = instruction,
        result = listOf(InlineNode.Text("cached"))
    )

    private fun fieldView(blocks: List<DocumentElement>): String =
        blocks.filterIsInstance<DocumentElement.Paragraph>()
            .single().spans.joinToString("") { it.text }

    @Test
    fun `context starts with no numbers and field codes hidden`() {
        val context = LegacyProjectionContext()

        assertFalse(context.showFieldCodes)
        assertTrue(context.noteDisplayNumbers.isEmpty())
    }

    @Test
    fun `only adapt writes the flag and it persists into adaptBlocks`() {
        val adapter = LegacyElementAdapter()
        val blocks = listOf(paragraph(field("SHOW")))
        val document = ParsedDocument(blocks = blocks)

        assertEquals("cached", fieldView(adapter.adapt(document)))
        assertEquals(
            "{ SHOW }",
            fieldView(adapter.adapt(document, showFieldCodes = true))
        )
        assertEquals("{ SHOW }", fieldView(adapter.adaptBlocks(blocks)))
    }

    @Test
    fun `field code flag persists into storySpans for fields that survive caching`() {
        val adapter = LegacyElementAdapter()
        adapter.adapt(ParsedDocument(blocks = emptyList()), showFieldCodes = true)
        // withCachedFields leaves rubyText untouched, so this field survives.
        val ruby = InlineNode.Ruby(
            base = emptyList(),
            rubyText = listOf(field("SHOW"))
        )

        val spans = adapter.storySpans(listOf(paragraph(ruby)))

        assertEquals("({ SHOW })", spans.joinToString("") { it.text })
    }

    @Test
    fun `note numbers are recomputed by every entry point`() {
        val adapter = LegacyElementAdapter()
        fun noteBlock(id: String) = listOf(
            paragraph(InlineNode.NoteReference(NoteKind.FOOTNOTE, id))
        )

        assertEquals("1", fieldView(adapter.adaptBlocks(noteBlock("a"))))
        assertEquals("1", fieldView(adapter.adaptBlocks(noteBlock("b"))))
        assertEquals("1", adapter.storySpans(noteBlock("c")).single().text)
        assertEquals(
            "1",
            fieldView(adapter.adapt(ParsedDocument(blocks = noteBlock("d"))))
        )
    }
}
