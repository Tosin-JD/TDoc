package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.NoteKind
import org.junit.Assert.assertEquals
import org.junit.Test

/** First-appearance note numbering, independent per note kind. */
class OdtNoteNumberAssignerTest {

    private fun paragraph(vararg inlines: InlineNode) = BlockNode.Paragraph(inlines.toList())

    private fun note(kind: NoteKind, id: String) = InlineNode.NoteReference(kind, id)

    @Test
    fun `footnotes and endnotes restart independently in first appearance order`() {
        val numbers = OdtNoteNumberAssigner.assign(
            listOf(
                paragraph(note(NoteKind.FOOTNOTE, "f2"), note(NoteKind.ENDNOTE, "e1")),
                paragraph(note(NoteKind.FOOTNOTE, "f1"), note(NoteKind.FOOTNOTE, "f2"))
            )
        )

        assertEquals("1", numbers[NoteKind.FOOTNOTE to "f2"])
        assertEquals("2", numbers[NoteKind.FOOTNOTE to "f1"])
        assertEquals("1", numbers[NoteKind.ENDNOTE to "e1"])
    }

    @Test
    fun `nested notes are visited in document order`() {
        val numbers = OdtNoteNumberAssigner.assign(
            listOf(
                paragraph(
                    note(NoteKind.FOOTNOTE, "outer"),
                    InlineNode.TextBox(listOf(paragraph(note(NoteKind.FOOTNOTE, "inner"))))
                )
            )
        )

        assertEquals("1", numbers[NoteKind.FOOTNOTE to "outer"])
        assertEquals("2", numbers[NoteKind.FOOTNOTE to "inner"])
    }
}
