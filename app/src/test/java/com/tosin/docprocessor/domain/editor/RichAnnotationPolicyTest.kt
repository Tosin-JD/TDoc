package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.CommentDefinition
import com.tosin.docprocessor.domain.document.model.CommentStatus
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RichAnnotationPolicyTest {

    private fun paragraph(text: String) =
        BlockNode.Paragraph(inlines = listOf(InlineNode.Text(text)))

    @Test
    fun `add update and resolve comment round-trips through store`() {
        val store = RichDocumentStore(ParsedDocument(blocks = listOf(paragraph("body"))))
        val comment = CommentDefinition(id = "c1", author = "Ada", text = "note")

        assertTrue(RichAnnotationPolicy.addComment(store, comment) is DocumentEditResult.Success)
        assertEquals("note", store.document.comments["c1"]?.text)

        val edited = comment.copy(text = "edited", status = CommentStatus.OPEN)
        assertTrue(RichAnnotationPolicy.updateComment(store, edited) is DocumentEditResult.Success)
        assertEquals("edited", store.document.comments["c1"]?.text)

        assertTrue(RichAnnotationPolicy.resolveComment(store, "c1") is DocumentEditResult.Success)
        assertEquals(CommentStatus.RESOLVED, store.document.comments["c1"]?.status)
    }

    @Test
    fun `remove comment deletes definition only`() {
        val store = RichDocumentStore(
            ParsedDocument(
                blocks = listOf(paragraph("body")),
                comments = mapOf("c1" to CommentDefinition(id = "c1", text = "x"))
            )
        )

        assertTrue(RichAnnotationPolicy.removeComment(store, "c1") is DocumentEditResult.Success)
        assertNull(store.document.comments["c1"])
        // Body blocks (and any range markers inside them) are preserved.
        assertEquals(1, store.document.blocks.size)
    }

    @Test
    fun `remove missing comment fails`() {
        val store = RichDocumentStore(ParsedDocument(blocks = emptyList()))
        assertTrue(RichAnnotationPolicy.removeComment(store, "nope") is DocumentEditResult.Failure)
    }

    @Test
    fun `update note body replaces stored block`() {
        val store = RichDocumentStore(
            ParsedDocument(
                blocks = listOf(paragraph("body")),
                notes = mapOf("n1" to paragraph("old note"))
            )
        )

        val result = RichAnnotationPolicy.updateNoteBody(store, "n1", paragraph("new note"))

        assertTrue(result is DocumentEditResult.Success)
        val note = store.document.notes["n1"] as BlockNode.Paragraph
        assertEquals("new note", (note.inlines.single() as InlineNode.Text).text)
    }

    @Test
    fun `update missing note fails`() {
        val store = RichDocumentStore(ParsedDocument(blocks = emptyList()))
        assertTrue(
            RichAnnotationPolicy.updateNoteBody(store, "ghost", paragraph("x"))
                    is DocumentEditResult.Failure
        )
    }

    @Test
    fun `note body supports nested rich blocks`() {
        val store = RichDocumentStore(
            ParsedDocument(
                blocks = listOf(paragraph("body")),
                notes = mapOf("n1" to paragraph("note"))
            )
        )
        val richNote = BlockNode.TextBox(
            blocks = listOf(paragraph("boxed note text"))
        )

        assertTrue(
            RichAnnotationPolicy.updateNoteBody(store, "n1", richNote)
                    is DocumentEditResult.Success
        )
        assertTrue(store.document.notes["n1"] is BlockNode.TextBox)
    }
}
