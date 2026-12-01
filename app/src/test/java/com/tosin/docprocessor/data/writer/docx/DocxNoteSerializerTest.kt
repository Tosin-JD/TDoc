package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.NoteKind
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DocxNoteSerializerTest {

    @Test
    fun `note ids start at two per kind in first appearance order`() {
        val document = noteReferenceDocument(
            NoteKind.FOOTNOTE to "f2",
            NoteKind.ENDNOTE to "e1",
            NoteKind.FOOTNOTE to "f1",
            NoteKind.FOOTNOTE to "f2"
        )

        val ids = DocxNoteSerializer().noteReferenceIds(document)

        assertEquals(2, ids[NoteKind.FOOTNOTE to "f2"])
        assertEquals(3, ids[NoteKind.FOOTNOTE to "f1"])
        assertEquals(2, ids[NoteKind.ENDNOTE to "e1"])
    }

    @Test
    fun `three system notes precede referenced notes`() {
        val document = noteReferenceDocument(NoteKind.FOOTNOTE to "f1")
        val ids = DocxNoteSerializer().noteReferenceIds(document)

        val part = DocxXmlSerializer().notesPart(document, NoteKind.FOOTNOTE, emptyMap(), ids)!!

        assertTrue(part.contains("""<w:footnote w:type="separator" w:id="-1">"""))
        assertTrue(part.contains("""<w:footnote w:type="continuationSeparator" w:id="0">"""))
        assertTrue(part.contains("""<w:footnote w:type="continuationNotice" w:id="1">"""))
        assertTrue(part.contains("""<w:footnote w:id="2">"""))
        assertTrue(part.indexOf("w:id=\"-1\"") < part.indexOf("w:id=\"0\""))
        assertTrue(part.indexOf("w:id=\"0\"") < part.indexOf("w:id=\"1\""))
    }

    @Test
    fun `nested note references resolve through the supplied id map`() {
        val document = ParsedDocument(
            blocks = listOf(paragraph(noteRef(NoteKind.FOOTNOTE, "f1"))),
            notes = mapOf(
                "f1" to BlockNode.NoteBody(
                    NoteKind.FOOTNOTE, "f1",
                    listOf(paragraph(noteRef(NoteKind.FOOTNOTE, "f2")))
                ),
                "f2" to BlockNode.NoteBody(
                    NoteKind.FOOTNOTE, "f2",
                    listOf(paragraph(InlineNode.Text("second")))
                )
            )
        )
        val ids = mapOf(
            NoteKind.FOOTNOTE to "f1" to 2,
            NoteKind.FOOTNOTE to "f2" to 3
        )

        val part = DocxXmlSerializer().notesPart(document, NoteKind.FOOTNOTE, emptyMap(), ids)!!

        assertTrue(part.contains("""<w:footnoteReference w:id="3"/>"""))
        assertTrue(part.contains("""<w:footnote w:id="3">"""))
    }

    private fun noteReferenceDocument(vararg references: Pair<NoteKind, String>) = ParsedDocument(
        blocks = listOf(paragraph(*references.map { noteRef(it.first, it.second) }.toTypedArray()))
    )

    private fun noteRef(kind: NoteKind, id: String) = InlineNode.NoteReference(kind, id)

    private fun paragraph(vararg inlines: InlineNode) = BlockNode.Paragraph(inlines.toList())
}
