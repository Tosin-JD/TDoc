package com.tosin.docprocessor.data.parser

import com.tosin.docprocessor.data.parser.docx.DocxDocumentParser
import com.tosin.docprocessor.data.parser.odt.OdtDocumentParser
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.style.ShapeType
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WF-I15–I23 import coverage: preset shapes, VML shapes, OMML equations,
 * ODT draw shapes and OLE objects must reach the editable domain model
 * instead of collapsing into opaque placeholders.
 */
class ObjectImportTest {

    // --- DOCX -----------------------------------------------------------------

    private fun docxEntries(body: String): Map<String, ByteArray> = mapOf(
        "[Content_Types].xml" to """
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
              <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
              <Default Extension="xml" ContentType="application/xml"/>
              <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
            </Types>
        """.trimIndent().toByteArray(),
        "_rels/.rels" to """
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
            </Relationships>
        """.trimIndent().toByteArray(),
        "word/document.xml" to """
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
                xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
                xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
                xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture"
                xmlns:wps="http://schemas.microsoft.com/office/word/2010/wordprocessingShape"
                xmlns:m="http://schemas.openxmlformats.org/officeDocument/2006/math">
              <w:body>$body</w:body>
            </w:document>
        """.trimIndent().toByteArray()
    )

    private fun drawingWith(prst: String, extra: String = "") = """
        <w:p><w:r><w:drawing>
          <wp:inline><wp:extent cx="1828800" cy="914400"/></wp:inline>
          <a:graphic><a:graphicData>
            <wps:wsp><wps:spPr><a:xfrm/><a:prstGeom prst="$prst"><a:avLst/></a:prstGeom>$extra</wps:spPr></wps:wsp>
          </a:graphicData></a:graphic>
        </w:drawing></w:r></w:p>
    """.trimIndent()

    @Test
    fun `docx preset shape maps to editable Shape node`() {
        val result = DocxDocumentParser(docxEntries(drawingWith("ellipse"))).parseEntries(
            docxEntries(drawingWith("ellipse"))
        )
        val inlines = result.document.blocks.filterIsInstance<BlockNode.Paragraph>()
            .flatMap { it.inlines }
        val shape = inlines.filterIsInstance<InlineNode.Shape>().single()
        assertEquals(ShapeType.ELLIPSE, shape.shapeType)
        assertTrue(result.content.any { it is DocumentElement.Shape })
    }

    @Test
    fun `docx shape text payload is preserved as plain text`() {
        val txbx = """
            <wps:txbx><w:txbxContent xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:p><w:r><w:t>Label</w:t></w:r></w:p>
            </w:txbxContent></wps:txbx>
        """
        val result = DocxDocumentParser(docxEntries(drawingWith("rect", txbx))).parseEntries(
            docxEntries(drawingWith("rect", txbx))
        )
        val shape = result.document.blocks.filterIsInstance<BlockNode.Paragraph>()
            .flatMap { it.inlines }.filterIsInstance<InlineNode.Shape>().single()
        assertEquals(ShapeType.RECTANGLE, shape.shapeType)
        assertEquals("Label", shape.text)
    }

    @Test
    fun `docx OMML equation is preserved instead of dropped`() {
        val result = DocxDocumentParser(
            docxEntries(
                "<w:p><w:r><w:t>before</w:t></w:r><m:oMath><m:r><m:t>x</m:t></m:r></m:oMath><w:r><w:t>after</w:t></w:r></w:p>"
            )
        ).parseEntries(
            docxEntries(
                "<w:p><w:r><w:t>before</w:t></w:r><m:oMath><m:r><m:t>x</m:t></m:r></m:oMath><w:r><w:t>after</w:t></w:r></w:p>"
            )
        )
        val inlines = result.document.blocks.filterIsInstance<BlockNode.Paragraph>()
            .flatMap { it.inlines }
        assertTrue(inlines.any { it is InlineNode.Opaque && it.node.localName == "oMath" })
        // The opaque fragment becomes an EmbeddedObject in the legacy projection.
        assertTrue(result.content.any { it is DocumentElement.EmbeddedObject })
    }

    // --- ODT ------------------------------------------------------------------

    private fun odtEntries(body: String): Map<String, ByteArray> {
        val ns = """
            xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
            xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"
            xmlns:draw="urn:oasis:names:tc:opendocument:xmlns:drawing:1.0"
            xmlns:svg="urn:oasis:names:tc:opendocument:xmlns:svg-compatible:1.0"
            xmlns:style="urn:oasis:names:tc:opendocument:xmlns:style:1.0"
        """.trimIndent()
        return mapOf(
            "mimetype" to "application/vnd.oasis.opendocument.text".toByteArray(),
            "content.xml" to """
                <office:document-content $ns>
                  <office:body><office:text>$body</office:text></office:body>
                </office:document-content>
            """.trimIndent().toByteArray(),
            "styles.xml" to "<office:document-styles $ns><office:styles/></office:document-styles>".toByteArray()
        )
    }

    @Test
    fun `odt draw ellipse maps to editable Shape node`() {
        val entries = odtEntries(
            """<text:p><draw:ellipse svg:width="2cm" svg:height="2cm"/></text:p>"""
        )
        val result = OdtDocumentParser(entries).parseEntries(entries)
        val shape = result.document.blocks.filterIsInstance<BlockNode.Paragraph>()
            .flatMap { it.inlines }.filterIsInstance<InlineNode.Shape>().single()
        assertEquals(ShapeType.ELLIPSE, shape.shapeType)
    }

    @Test
    fun `odt block frame object-ole maps to OleObject`() {
        val entries = odtEntries(
            """<draw:frame draw:name="obj1" svg:width="2cm" svg:height="2cm"><draw:object-ole draw:class-id="com.sun.star.sheet"/></draw:frame>"""
        )
        val result = OdtDocumentParser(entries).parseEntries(entries)
        val ole = result.document.blocks.filterIsInstance<BlockNode.OleObject>().single()
        assertEquals("oleObject", ole.info.kind)
        assertEquals("com.sun.star.sheet", ole.info.programId)
        assertTrue(result.content.any { it is DocumentElement.EmbeddedObject })
    }
}
