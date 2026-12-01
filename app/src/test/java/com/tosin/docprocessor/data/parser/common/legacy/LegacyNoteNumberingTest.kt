package com.tosin.docprocessor.data.parser.common.legacy

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.NoteKind
import com.tosin.docprocessor.domain.document.model.RevisionKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Pins first-appearance note numbering and the exact visitor coverage. */
class LegacyNoteNumberingTest {

    private fun ref(kind: NoteKind, id: String) = InlineNode.NoteReference(kind, id)

    private fun para(vararg inlines: InlineNode) = BlockNode.Paragraph(inlines.toList())

    @Test
    fun `footnotes and endnotes restart independently in first appearance order`() {
        val blocks = listOf(
            para(ref(NoteKind.FOOTNOTE, "f2"), ref(NoteKind.ENDNOTE, "e1")),
            para(ref(NoteKind.FOOTNOTE, "f1"), ref(NoteKind.FOOTNOTE, "f2"))
        )

        val numbers = LegacyNoteNumbering.assign(blocks)

        assertEquals("1", numbers[NoteKind.FOOTNOTE to "f2"])
        assertEquals("2", numbers[NoteKind.FOOTNOTE to "f1"])
        assertEquals("1", numbers[NoteKind.ENDNOTE to "e1"])
    }

    @Test
    fun `duplicate references reuse the first number within a kind`() {
        val numbers = LegacyNoteNumbering.assign(
            listOf(para(ref(NoteKind.FOOTNOTE, "a"), ref(NoteKind.FOOTNOTE, "b"), ref(NoteKind.FOOTNOTE, "a")))
        )

        assertEquals("1", numbers[NoteKind.FOOTNOTE to "a"])
        assertEquals("2", numbers[NoteKind.FOOTNOTE to "b"])
        assertEquals(2, numbers.size)
    }

    @Test
    fun `inline text boxes are not visited but block text boxes are`() {
        val inlineBox = InlineNode.TextBox(blocks = listOf(para(ref(NoteKind.FOOTNOTE, "inline"))))
        val blockBox = BlockNode.TextBox(blocks = listOf(para(ref(NoteKind.FOOTNOTE, "block"))))

        val numbers = LegacyNoteNumbering.assign(listOf(para(inlineBox), blockBox))

        assertFalse(numbers.containsKey(NoteKind.FOOTNOTE to "inline"))
        assertEquals("1", numbers[NoteKind.FOOTNOTE to "block"])
    }

    @Test
    fun `nested inline containers and field results are visited in source order`() {
        val nested = listOf(
            InlineNode.Span(listOf(ref(NoteKind.FOOTNOTE, "span"))),
            InlineNode.Hyperlink(listOf(ref(NoteKind.FOOTNOTE, "link"))),
            InlineNode.Revision(
                RevisionKind.INSERTION,
                children = listOf(ref(NoteKind.FOOTNOTE, "revision"))
            ),
            InlineNode.ContentControl(children = listOf(ref(NoteKind.FOOTNOTE, "content"))),
            InlineNode.Ruby(
                base = listOf(ref(NoteKind.FOOTNOTE, "base")),
                rubyText = listOf(ref(NoteKind.FOOTNOTE, "ruby"))
            ),
            InlineNode.Field(
                kind = "PAGE",
                instruction = "PAGE",
                result = listOf(ref(NoteKind.FOOTNOTE, "field"))
            )
        )

        val numbers = LegacyNoteNumbering.assign(listOf(para(*nested.toTypedArray())))

        assertEquals("1", numbers[NoteKind.FOOTNOTE to "span"])
        assertEquals("2", numbers[NoteKind.FOOTNOTE to "link"])
        assertEquals("3", numbers[NoteKind.FOOTNOTE to "revision"])
        assertEquals("4", numbers[NoteKind.FOOTNOTE to "content"])
        assertEquals("5", numbers[NoteKind.FOOTNOTE to "base"])
        assertEquals("6", numbers[NoteKind.FOOTNOTE to "ruby"])
        assertEquals("7", numbers[NoteKind.FOOTNOTE to "field"])
    }
}
