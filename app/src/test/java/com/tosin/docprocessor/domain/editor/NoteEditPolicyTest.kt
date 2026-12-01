package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.NoteKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteEditPolicyTest {

    private fun blocksWithNote(kind: NoteKind = NoteKind.FOOTNOTE): List<BlockNode> {
        val inserted = NoteEditPolicy.insert(kind, "note text")
        return listOf(
            BlockNode.Paragraph(listOf(InlineNode.Text("body"))),
            inserted.body
        )
    }

    @Test
    fun `insert produces reference whose id matches the body noteId`() {
        val inserted = NoteEditPolicy.insert(NoteKind.FOOTNOTE)
        assertEquals(NoteKind.FOOTNOTE, inserted.reference.kind)
        assertEquals(inserted.noteId, inserted.reference.referenceId)
        assertEquals(inserted.noteId, inserted.body.noteId)
        assertTrue(inserted.body.blocks.isNotEmpty())
    }

    @Test
    fun `endnote insert uses endnote kind`() {
        val inserted = NoteEditPolicy.insert(NoteKind.ENDNOTE)
        assertEquals(NoteKind.ENDNOTE, inserted.reference.kind)
        assertEquals(NoteKind.ENDNOTE, inserted.body.kind)
    }

    @Test
    fun `updateBody replaces only the targeted note`() {
        val first = NoteEditPolicy.insert(NoteKind.FOOTNOTE)
        val second = NoteEditPolicy.insert(NoteKind.FOOTNOTE)
        val blocks = listOf(first.body, second.body)
        val updated = NoteEditPolicy.updateBody(blocks, first.noteId, "new text")
        assertEquals("new text", NoteEditPolicy.bodyText(NoteEditPolicy.bodyOf(updated, first.noteId)!!))
        assertEquals(" ", NoteEditPolicy.bodyText(NoteEditPolicy.bodyOf(updated, second.noteId)!!))
    }

    @Test
    fun `updateBody is a no-op for unknown id`() {
        val blocks = blocksWithNote()
        val updated = NoteEditPolicy.updateBody(blocks, "missing", "x")
        assertEquals(blocks, updated)
    }

    @Test
    fun `removeBody removes only the targeted note`() {
        val first = NoteEditPolicy.insert(NoteKind.FOOTNOTE)
        val second = NoteEditPolicy.insert(NoteKind.ENDNOTE)
        val blocks = listOf(first.body, second.body)
        val updated = NoteEditPolicy.removeBody(blocks, first.noteId)
        assertNull(NoteEditPolicy.bodyOf(updated, first.noteId))
        assertNotNull(NoteEditPolicy.bodyOf(updated, second.noteId))
    }

    @Test
    fun `bodyOf finds by id and returns null for unknown`() {
        val blocks = blocksWithNote()
        val id = (blocks[1] as BlockNode.NoteBody).noteId
        assertNotNull(NoteEditPolicy.bodyOf(blocks, id))
        assertNull(NoteEditPolicy.bodyOf(blocks, "nope"))
    }
}
