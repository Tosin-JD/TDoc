package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentSettings
import com.tosin.docprocessor.domain.document.model.HeaderFooterKind
import com.tosin.docprocessor.domain.document.model.HeaderFooterStory
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.NoteKind
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.HeaderFooterVariant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DocxSerializationContractTest {

    @Test
    fun `document envelope keeps declaration namespaces and indentation byte for byte`() {
        val xml = DocxXmlSerializer().document(ParsedDocument(), emptyMap())

        assertEquals(
            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n" +
                    "            <w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"\n" +
                    "                xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"\n" +
                    "                xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\"\n" +
                    "                xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\"\n" +
                    "                xmlns:pic=\"http://schemas.openxmlformats.org/drawingml/2006/picture\"\n" +
                    "                xmlns:wps=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\">\n" +
                    "              <w:body><w:sectPr/></w:body>\n" +
                    "            </w:document>",
            xml
        )
    }

    @Test
    fun `settings returns null for defaults and emits persisted values otherwise`() {
        val serializer = DocxXmlSerializer()
        assertNull(serializer.settings(ParsedDocument()))

        val xml = serializer.settings(
            ParsedDocument(settings = DocumentSettings(defaultTabStopPoints = 0.5))
        )
        assertNotNull(xml)
        assertTrue(xml!!.contains("<w:settings xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">"))
        assertTrue(xml.contains("<w:defaultTabStop w:val=\"10\"/>"))
    }

    @Test
    fun `document and notesPart reassign the shared state`() {
        val state = DocxSerializationState()
        val serializer = DocxXmlSerializer(state = state)
        val refs = mapOf(
            0 to listOf(
                DocxHeaderFooterRef(
                    HeaderFooterKind.HEADER,
                    HeaderFooterVariant.DEFAULT,
                    "rId9"
                )
            )
        )
        val noteIds = mapOf(NoteKind.FOOTNOTE to "n1" to 7)

        serializer.document(ParsedDocument(), emptyMap(), refs, noteIds)

        assertEquals(refs, state.sectionRefs)
        assertEquals(noteIds, state.noteIds)

        val laterIds = mapOf(NoteKind.ENDNOTE to "e1" to 4)
        serializer.notesPart(
            ParsedDocument(
                blocks = listOf(
                    BlockNode.Paragraph(
                        listOf(InlineNode.NoteReference(NoteKind.ENDNOTE, "e1"))
                    )
                ),
                notes = mapOf(
                    "e1" to BlockNode.NoteBody(
                        NoteKind.ENDNOTE, "e1",
                        listOf(BlockNode.Paragraph(listOf(InlineNode.Text("body"))))
                    )
                )
            ),
            NoteKind.ENDNOTE,
            emptyMap(),
            laterIds
        )

        assertEquals(laterIds, state.noteIds)
    }

    @Test
    fun `styles delegate to the style serializer`() {
        val document = ParsedDocument()
        assertEquals(
            DocxStyleSerializer.serializeStyles(document.styles),
            DocxXmlSerializer().styles(document)
        )
    }

    @Test
    fun `headerFooter selects hdr or ftr from the story kind`() {
        val serializer = DocxXmlSerializer()
        val header = serializer.headerFooter(
            HeaderFooterStory(HeaderFooterKind.HEADER, HeaderFooterVariant.DEFAULT, emptyList()),
            emptyMap()
        )
        val footer = serializer.headerFooter(
            HeaderFooterStory(HeaderFooterKind.FOOTER, HeaderFooterVariant.DEFAULT, emptyList()),
            emptyMap()
        )

        assertTrue(header.startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n            <w:hdr xmlns:w=\""))
        assertTrue(header.endsWith("</w:hdr>"))
        assertTrue(footer.startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n            <w:ftr xmlns:w=\""))
        assertTrue(footer.endsWith("</w:ftr>"))
    }

    @Test
    fun `authored omml wins over generated math`() {
        val omml = "<m:oMath><m:r><m:t>x</m:t></m:r></m:oMath>"
        val document = ParsedDocument(
            blocks = listOf(BlockNode.Equation(omml = omml, linear = "x+1"))
        )

        val xml = DocxXmlSerializer().document(document, emptyMap())

        assertTrue(xml.contains("<w:p>$omml</w:p>"))
        assertFalse(xml.contains("xmlns:m="))
    }

    @Test
    fun `drawing ids are shared across document and header parts`() {
        val serializer = DocxXmlSerializer()
        val relationships = mapOf("a" to "rId1", "b" to "rId2", "c" to "rId3")
        val document = ParsedDocument(
            blocks = listOf(
                BlockNode.Figure(resourceId = "a"),
                BlockNode.Figure(resourceId = "b")
            )
        )

        val xml = serializer.document(document, relationships)
        val header = serializer.headerFooter(
            HeaderFooterStory(
                kind = HeaderFooterKind.HEADER,
                variant = HeaderFooterVariant.DEFAULT,
                blocks = listOf(
                    BlockNode.Paragraph(listOf(InlineNode.Drawing(resourceId = "c")))
                )
            ),
            relationships
        )

        assertTrue(xml.contains("""<wp:docPr id="1" name="Image""""))
        assertTrue(xml.contains("""<wp:docPr id="2" name="Image""""))
        assertTrue(header.contains("""<wp:docPr id="3" name="Image""""))
    }
}
