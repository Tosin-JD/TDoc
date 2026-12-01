package com.tosin.docprocessor.data.parser.docx

import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** DrawingML/VML coverage: text boxes, inline drawings, charts and OLE objects. */
class DocxDrawingMapperTest {

    private val w = DOCX_W_NS

    @Test
    fun `drawing text box becomes an inline text box with position wrap and z-order`() {
        val xml = """
            <w:document $w
                xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
                xmlns:wps="http://schemas.microsoft.com/office/word/2010/wordprocessingShape">
              <w:body>
                <w:p>
                  <w:r>
                    <w:drawing>
                      <wp:anchor relativeHeight="251658240">
                        <wp:positionH relativeFrom="margin"><wp:posOffset>914400</wp:posOffset></wp:positionH>
                        <wp:positionV relativeFrom="paragraph"><wp:posOffset>457200</wp:posOffset></wp:positionV>
                        <wp:extent cx="1828800" cy="914400"/>
                        <wp:wrapSquare/>
                        <wp:docPr id="1" name="TextBox 1"/>
                        <wps:txbx>
                          <w:txbxContent>
                            <w:p><w:r><w:t>Box text</w:t></w:r></w:p>
                          </w:txbxContent>
                        </wps:txbx>
                      </wp:anchor>
                    </w:drawing>
                  </w:r>
                </w:p>
              </w:body>
            </w:document>
        """.trimIndent()

        val result = DocxDocumentParser(docxPackageEntries(xml)).parseEntries(docxPackageEntries(xml))

        val paragraph = result.document.blocks.single() as BlockNode.Paragraph
        val box = paragraph.inlines.filterIsInstance<InlineNode.TextBox>().single()
        val inner = box.blocks.single() as BlockNode.Paragraph
        assertEquals("Box text", inner.inlines.filterIsInstance<InlineNode.Text>().single().text)
        assertEquals(72.0, box.frameStyle.positionXPoints!!, 0.01)
        assertEquals(36.0, box.frameStyle.positionYPoints!!, 0.01)
        assertEquals("square", box.frameStyle.wrapStyle)
        assertEquals(251658240, box.frameStyle.zOrder)
    }

    @Test
    fun `inline drawing without anchor keeps inline semantics and no position`() {
        val xml = """
            <w:document $w
                xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
                xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
                xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">
              <w:body>
                <w:p>
                  <w:r>
                    <w:drawing>
                      <wp:inline>
                        <wp:extent cx="914400" cy="914400"/>
                        <wp:docPr id="2" name="Picture"/>
                        <a:graphic><a:graphicData><pic:pic><pic:blipFill>
                          <a:blip r:embed="rId99" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"/>
                        </pic:blipFill></pic:pic></a:graphicData></a:graphic>
                      </wp:inline>
                    </w:drawing>
                  </w:r>
                </w:p>
              </w:body>
            </w:document>
        """.trimIndent()

        val result = DocxDocumentParser(docxPackageEntries(xml)).parseEntries(docxPackageEntries(xml))

        val paragraph = result.document.blocks.single() as BlockNode.Paragraph
        val drawing = paragraph.inlines.filterIsInstance<InlineNode.Drawing>().single()
        assertNull(drawing.frameStyle.positionXPoints)
        assertNull(drawing.frameStyle.wrapStyle)
        assertEquals(72.0, drawing.frameStyle.widthPoints!!, 0.01)
    }

    @Test
    fun `vml text box becomes an anchored text box with geometry`() {
        val xml = """
            <w:document $w
                xmlns:v="urn:schemas-microsoft-com:vml">
              <w:body>
                <w:p>
                  <w:r>
                    <w:pict>
                      <v:shape style="width:90pt;height:36pt">
                        <v:textbox>
                          <w:txbxContent>
                            <w:p><w:r><w:t>VML box</w:t></w:r></w:p>
                          </w:txbxContent>
                        </v:textbox>
                      </v:shape>
                    </w:pict>
                  </w:r>
                </w:p>
              </w:body>
            </w:document>
        """.trimIndent()

        val result = DocxDocumentParser(docxPackageEntries(xml)).parseEntries(docxPackageEntries(xml))

        val paragraph = result.document.blocks.single() as BlockNode.Paragraph
        val box = paragraph.inlines.filterIsInstance<InlineNode.TextBox>().single()
        val inner = box.blocks.single() as BlockNode.Paragraph
        assertEquals("VML box", inner.inlines.filterIsInstance<InlineNode.Text>().single().text)
        assertEquals(90.0, box.frameStyle.widthPoints!!, 0.01)
        assertEquals(36.0, box.frameStyle.heightPoints!!, 0.01)
    }

    @Test
    fun `drawing text box keeps styled paragraphs and a nested table`() {
        val xml = """
            <w:document $w
                xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
                xmlns:wps="http://schemas.microsoft.com/office/word/2010/wordprocessingShape">
              <w:body>
                <w:p>
                  <w:r>
                    <w:drawing>
                      <wp:inline>
                        <wp:extent cx="1828800" cy="914400"/>
                        <wps:txbx>
                          <w:txbxContent>
                            <w:p><w:r><w:t>first</w:t></w:r></w:p>
                            <w:p><w:r><w:t>second</w:t></w:r></w:p>
                            <w:tbl>
                              <w:tr><w:tc><w:p><w:r><w:t>nested cell</w:t></w:r></w:p></w:tc></w:tr>
                            </w:tbl>
                          </w:txbxContent>
                        </wps:txbx>
                      </wp:inline>
                    </w:drawing>
                  </w:r>
                </w:p>
              </w:body>
            </w:document>
        """.trimIndent()

        val result = DocxDocumentParser(docxPackageEntries(xml)).parseEntries(docxPackageEntries(xml))

        val paragraph = result.document.blocks.single() as BlockNode.Paragraph
        val box = paragraph.inlines.filterIsInstance<InlineNode.TextBox>().single()
        assertEquals(3, box.blocks.size)
        assertTrue(box.blocks[0] is BlockNode.Paragraph)
        assertTrue(box.blocks[1] is BlockNode.Paragraph)
        val table = box.blocks[2] as BlockNode.Table
        val cellText = table.rows.single().cells.single().blocks
            .filterIsInstance<BlockNode.Paragraph>()
            .flatMap { it.inlines }
            .filterIsInstance<InlineNode.Text>()
            .joinToString("") { it.text }
        assertEquals("nested cell", cellText)
    }

    @Test
    fun `deeply nested text boxes are capped with a preserve diagnostic`() {
        val nesting = 12
        val open = "<w:p><w:r><w:drawing><wp:inline><wp:extent cx=\"914400\" cy=\"914400\"/>" +
                "<wps:txbx><w:txbxContent>"
        val close = "</w:txbxContent></wps:txbx></wp:inline></w:drawing></w:r></w:p>"
        val body = StringBuilder().append("<w:body>")
        for (i in 0 until nesting) body.append(open)
        body.append("<w:p><w:r><w:t>deep</w:t></w:r></w:p>")
        for (i in 0 until nesting) body.append(close)
        body.append("</w:body>")
        val xml = """
            <w:document $w
                xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
                xmlns:wps="http://schemas.microsoft.com/office/word/2010/wordprocessingShape">
              $body
            </w:document>
        """.trimIndent()

        val result = DocxDocumentParser(docxPackageEntries(xml)).parseEntries(docxPackageEntries(xml))

        assertTrue(
            result.diagnostics.any {
                it.construct == "w:txbxContent" && it.severity == ParseDiagnostic.Severity.WARNING
            }
        )
        // The parse still completes with the outer box intact.
        val outer = (result.document.blocks.single() as BlockNode.Paragraph)
            .inlines.filterIsInstance<InlineNode.TextBox>().single()
        assertTrue(outer.blocks.isNotEmpty())
    }

    @Test
    fun `chart title and embedded object ProgID are preserved in opaque metadata`() {
        val xml = """
            <w:document $w xmlns:o="urn:schemas-microsoft-com:office:office"
                xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
                xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
                xmlns:c="http://schemas.openxmlformats.org/drawingml/2006/chart"
                xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
              <w:body><w:p>
                <w:r><w:drawing><wp:inline><a:graphic><a:graphicData><c:chart r:id="chart1"/></a:graphicData></a:graphic></wp:inline></w:drawing></w:r>
                <w:r><w:object><o:OLEObject ProgID="Excel.Sheet.12" ShapeID="SheetObject"/></w:object></w:r>
              </w:p></w:body>
            </w:document>
        """.trimIndent()
        val packageEntries = docxPackageEntries(xml).toMutableMap()
        packageEntries["word/_rels/document.xml.rels"] = """
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="chart1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/chart" Target="charts/chart1.xml"/>
            </Relationships>
        """.trimIndent().toByteArray()
        packageEntries["word/charts/chart1.xml"] = """
            <c:chartSpace xmlns:c="http://schemas.openxmlformats.org/drawingml/2006/chart"
                xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
              <c:chart><c:title><c:tx><c:rich><a:p><a:r><a:t>Revenue</a:t></a:r></a:p></c:rich></c:tx></c:title></c:chart>
            </c:chartSpace>
        """.trimIndent().toByteArray()

        val result = DocxDocumentParser(packageEntries).parseEntries(packageEntries)
        val inlines = (result.document.blocks.single() as BlockNode.Paragraph).inlines
        val chart = inlines.filterIsInstance<InlineNode.Opaque>().first()
        val ole = inlines.filterIsInstance<InlineNode.Opaque>().last()
        assertTrue(chart.node.reason.orEmpty().contains("Revenue"))
        assertTrue(ole.node.reason.orEmpty().contains("ProgID=Excel.Sheet.12"))
    }

    @Test
    fun `vml imagedata drawing carries frame style from shape style`() {
        val xml = """
            <w:document $w
                xmlns:v="urn:schemas-microsoft-com:vml"
                xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
              <w:body><w:p><w:r>
                <w:pict>
                  <v:shape id="Picture" style="width:120pt;height:80pt" o:spid="_x0000_i1025"
                      xmlns:o="urn:schemas-microsoft-com:office:office">
                    <v:imagedata r:id="img1" o:title=""/>
                  </v:shape>
                </w:pict>
              </w:r></w:p></w:body>
            </w:document>
        """.trimIndent()
        val entries = docxPackageEntries(xml).toMutableMap()
        entries["word/_rels/document.xml.rels"] = """
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="img1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/image1.png"/>
            </Relationships>
        """.trimIndent().toByteArray()
        entries["word/media/image1.png"] = byteArrayOf(1, 2, 3)

        val result = DocxDocumentParser(entries).parseEntries(entries)
        val paragraph = result.document.blocks.single() as BlockNode.Paragraph
        val drawing = paragraph.inlines.filterIsInstance<InlineNode.Drawing>().single()
        assertEquals(120.0, drawing.frameStyle.widthPoints!!, 0.01)
        assertEquals(80.0, drawing.frameStyle.heightPoints!!, 0.01)
    }

    @Test
    fun `mc AlternateContent prefers Choice drawing over Fallback pict`() {
        val xml = """
            <w:document $w
                xmlns:mc="http://schemas.openxmlformats.org/markup-compatibility/2006"
                xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
                xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
                xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture"
                xmlns:v="urn:schemas-microsoft-com:vml"
                xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
              <w:body><w:p><w:r>
                <mc:AlternateContent>
                  <mc:Choice Requires="wps">
                    <w:drawing>
                      <wp:inline><wp:extent cx="914400" cy="914400"/>
                        <a:graphic><a:graphicData><pic:pic><pic:blipFill>
                          <a:blip r:embed="img1"/>
                        </pic:blipFill></pic:pic></a:graphicData></a:graphic>
                      </wp:inline>
                    </w:drawing>
                  </mc:Choice>
                  <mc:Fallback>
                    <w:pict><v:shape style="width:10pt;height:10pt"/></w:pict>
                  </mc:Fallback>
                </mc:AlternateContent>
              </w:r></w:p></w:body>
            </w:document>
        """.trimIndent()
        val entries = docxPackageEntries(xml).toMutableMap()
        entries["word/_rels/document.xml.rels"] = """
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="img1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/image1.png"/>
            </Relationships>
        """.trimIndent().toByteArray()
        entries["word/media/image1.png"] = byteArrayOf(1, 2, 3)

        val result = DocxDocumentParser(entries).parseEntries(entries)
        val paragraph = result.document.blocks.single() as BlockNode.Paragraph
        val drawing = paragraph.inlines.filterIsInstance<InlineNode.Drawing>().single()
        assertEquals(72.0, drawing.frameStyle.widthPoints!!, 0.01)
    }

    @Test
    fun `mc AlternateContent falls back to VML pict when Choice missing`() {
        val xml = """
            <w:document $w
                xmlns:mc="http://schemas.openxmlformats.org/markup-compatibility/2006"
                xmlns:v="urn:schemas-microsoft-com:vml">
              <w:body><w:p><w:r>
                <mc:AlternateContent>
                  <mc:Fallback>
                    <w:pict><v:shape style="width:50pt;height:30pt"/></w:pict>
                  </mc:Fallback>
                </mc:AlternateContent>
              </w:r></w:p></w:body>
            </w:document>
        """.trimIndent()

        val result = DocxDocumentParser(docxPackageEntries(xml)).parseEntries(docxPackageEntries(xml))
        val paragraph = result.document.blocks.single() as BlockNode.Paragraph
        val shape = paragraph.inlines.filterIsInstance<InlineNode.Shape>().single()
        assertEquals(50.0, shape.frameStyle.widthPoints!!, 0.01)
    }

    @Test
    fun `wp anchor wrap distances behindDoc and allowOverlap are preserved`() {
        val xml = """
            <w:document $w
                xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
                xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
                xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">
              <w:body><w:p><w:r>
                <w:drawing>
                  <wp:anchor distT="91440" distB="91440" distL="45720" distR="45720"
                      relativeHeight="5" behindDoc="1" allowOverlap="1">
                    <wp:positionH relativeFrom="column"><wp:posOffset>0</wp:posOffset></wp:positionH>
                    <wp:positionV relativeFrom="paragraph"><wp:posOffset>0</wp:posOffset></wp:positionV>
                    <wp:extent cx="914400" cy="914400"/>
                    <wp:wrapSquare wrapText="bothSides"/>
                    <wp:docPr id="1" name="Floating"/>
                    <a:graphic><a:graphicData><pic:pic><pic:blipFill>
                      <a:blip/>
                    </pic:blipFill></pic:pic></a:graphicData></a:graphic>
                  </wp:anchor>
                </w:drawing>
              </w:r></w:p></w:body>
            </w:document>
        """.trimIndent()

        val result = DocxDocumentParser(docxPackageEntries(xml)).parseEntries(docxPackageEntries(xml))
        val paragraph = result.document.blocks.single() as BlockNode.Paragraph
        val drawing = paragraph.inlines.filterIsInstance<InlineNode.Drawing>().single()
        val frame = drawing.frameStyle
        assertEquals(true, frame.behindDoc)
        assertEquals(true, frame.allowOverlap)
        assertEquals(7.2, frame.wrapDistanceTopPoints!!, 0.01)
        assertEquals(7.2, frame.wrapDistanceBottomPoints!!, 0.01)
        assertEquals(3.6, frame.wrapDistanceLeftPoints!!, 0.01)
        assertEquals(3.6, frame.wrapDistanceRightPoints!!, 0.01)
        assertEquals("square", frame.wrapStyle)
    }
}
