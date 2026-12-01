package com.tosin.docprocessor.data.parser.docx

import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.RevisionKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DocxRevisionParsingTest {

    private val w = """xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main""""

    private fun entries(documentXml: String): Map<String, ByteArray> = linkedMapOf(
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
        "word/document.xml" to documentXml.toByteArray()
    )

    private fun parse(documentXml: String) =
        DocxDocumentParser(entries(documentXml)).parseEntries(entries(documentXml))

    private fun paragraphInlines(result: com.tosin.docprocessor.domain.document.ParseResult) =
        (result.document.blocks.filterIsInstance<BlockNode.Paragraph>().first().inlines)

    @Test
    fun `inline insertion and deletion keep kind author date and stable ids`() {
        val result = parse(
            """
            <w:document $w><w:body><w:p>
              <w:ins w:id="11" w:author="Ada" w:date="2024-01-01T00:00:00Z" w:rsid="R1">
                <w:r><w:t>new</w:t></w:r>
              </w:ins>
              <w:del w:id="12" w:author="Bob" w:date="2024-01-02T00:00:00Z">
                <w:r><w:delText>old</w:delText></w:r>
              </w:del>
            </w:p></w:body></w:document>
        """.trimIndent()
        )

        val revisions = paragraphInlines(result).filterIsInstance<InlineNode.Revision>()
        assertEquals(2, revisions.size)
        val ins = revisions[0]
        assertEquals(RevisionKind.INSERTION, ins.kind)
        assertEquals("Ada", ins.author)
        assertEquals("11", ins.details?.changeId)
        assertEquals("R1", ins.details?.rsid)
        assertEquals("11", ins.anchor?.nativeId)
        val del = revisions[1]
        assertEquals(RevisionKind.DELETION, del.kind)
        assertEquals("Bob", del.author)
        assertEquals("12", del.details?.changeId)
    }

    @Test
    fun `deleted and moved-from text is marked as revision in the flat projection`() {
        val result = parse(
            """
            <w:document $w><w:body><w:p>
              <w:r><w:t>keep </w:t></w:r>
              <w:del w:id="13" w:author="Bob" w:date="2024-01-03T00:00:00Z">
                <w:r><w:delText>deleted</w:delText></w:r>
              </w:del>
              <w:moveFrom w:id="14" w:author="Ada">
                <w:r><w:delText>moved</w:delText></w:r>
              </w:moveFrom>
              <w:ins w:id="15" w:author="Ada">
                <w:r><w:t>added</w:t></w:r>
              </w:ins>
            </w:p></w:body></w:document>
        """.trimIndent()
        )

        val paragraph = result.content.filterIsInstance<
                com.tosin.docprocessor.domain.model.DocumentElement.Paragraph
                >().single()
        val byText = paragraph.spans.associateBy { it.text }

        // Deleted/moved-from content must not project as plain body text:
        // every span carries revision markup the renderer strikes through.
        assertEquals(
            com.tosin.docprocessor.data.parser.internal.models.TextRevision.Kind.DELETION,
            byText["deleted"]?.revision?.kind
        )
        assertEquals("Bob", byText["deleted"]?.revision?.author)
        assertEquals(
            com.tosin.docprocessor.data.parser.internal.models.TextRevision.Kind.MOVE_FROM,
            byText["moved"]?.revision?.kind
        )
        assertEquals(
            com.tosin.docprocessor.data.parser.internal.models.TextRevision.Kind.INSERTION,
            byText["added"]?.revision?.kind
        )
        assertNull(byText["keep "]?.revision)
    }

    @Test
    fun `move from and move to retain author and date`() {
        val result = parse(
            """
            <w:document $w><w:body><w:p>
              <w:moveFrom w:id="20" w:author="Ada" w:date="2024-03-01T00:00:00Z">
                <w:r><w:delText>gone</w:delText></w:r>
              </w:moveFrom>
              <w:moveTo w:id="21" w:author="Ada" w:date="2024-03-01T00:00:01Z">
                <w:r><w:t>here</w:t></w:r>
              </w:moveTo>
            </w:p></w:body></w:document>
        """.trimIndent()
        )

        val revisions = paragraphInlines(result).filterIsInstance<InlineNode.Revision>()
        assertEquals(2, revisions.size)
        assertEquals(RevisionKind.MOVE_FROM, revisions[0].kind)
        assertEquals("Ada", revisions[0].author)
        assertEquals("2024-03-01T00:00:00Z", revisions[0].date)
        assertEquals(RevisionKind.MOVE_TO, revisions[1].kind)
        assertEquals("here", (revisions[1].children.first() as InlineNode.Text).text)
    }

    @Test
    fun `property changes keep old snapshots in revision details`() {
        val result = parse(
            """
            <w:document $w><w:body><w:p>
              <w:pPr>
                <w:jc w:val="center"/>
                <w:pPrChange w:id="30" w:author="Ada" w:date="2024-02-01T00:00:00Z">
                  <w:pPr><w:jc w:val="left"/></w:pPr>
                </w:pPrChange>
              </w:pPr>
              <w:r>
                <w:rPr>
                  <w:b/>
                  <w:rPrChange w:id="31" w:author="Bob" w:date="2024-02-02T00:00:00Z">
                    <w:rPr><w:i/></w:rPr>
                  </w:rPrChange>
                </w:rPr>
                <w:t>styled</w:t>
              </w:r>
            </w:p></w:body></w:document>
        """.trimIndent()
        )

        val inlines = paragraphInlines(result)
        fun allRevisions(nodes: List<InlineNode>): List<InlineNode.Revision> = nodes.flatMap { node ->
            when (node) {
                is InlineNode.Revision -> listOf(node) + allRevisions(node.children)
                is InlineNode.Span -> allRevisions(node.children)
                is InlineNode.Hyperlink -> allRevisions(node.children)
                is InlineNode.Field -> allRevisions(node.result)
                is InlineNode.ContentControl -> allRevisions(node.children)
                else -> emptyList()
            }
        }

        val revisions = allRevisions(inlines)

        val paraChange = revisions.first {
            it.details?.oldProperties != null && it.children.any { c -> c is InlineNode.Revision }
        }
        assertEquals(RevisionKind.FORMAT_CHANGE, paraChange.kind)
        assertNotNull(paraChange.details?.oldProperties?.serializedXml)

        val runChange = revisions.first { it.details?.changeId == "31" }
        assertEquals(RevisionKind.FORMAT_CHANGE, runChange.kind)
        assertEquals("Bob", runChange.author)
        assertTrue(runChange.details!!.oldProperties!!.serializedXml.contains("w:i"))
    }

    @Test
    fun `unhandled change containers warn and preserve current properties`() {
        val result = parse(
            """
            <w:document $w><w:body><w:p>
              <w:pPr>
                <w:numPr><w:ilvl w:val="0"/><w:numId w:val="1"/></w:numPr>
                <w:numberingChange w:id="40" w:author="Ada" w:date="2024-02-03T00:00:00Z"/>
              </w:pPr>
              <w:r><w:t>item</w:t></w:r>
            </w:p></w:body></w:document>
        """.trimIndent()
        )

        assertTrue(
            result.diagnostics.any {
                it.construct == "w:numberingChange" &&
                        it.severity == ParseDiagnostic.Severity.WARNING
            }
        )
    }

    @Test
    fun `table property changes produce format-change diagnostics`() {
        val result = parse(
            """
            <w:document $w><w:body><w:tbl>
              <w:tblPr>
                <w:tblW w:w="5000" w:type="dxa"/>
                <w:tblPrChange w:id="50" w:author="Ada" w:date="2024-02-04T00:00:00Z"/>
              </w:tblPr>
              <w:tr><w:tc><w:p><w:r><w:t>cell</w:t></w:r></w:p></w:tc></w:tr>
            </w:tbl></w:body></w:document>
        """.trimIndent()
        )

        assertTrue(
            result.diagnostics.any {
                it.construct == "w:tblPrChange" &&
                        it.severity == ParseDiagnostic.Severity.WARNING
            }
        )
    }

    @Test
    fun `unknown block-level change element is preserved as opaque`() {
        val result = parse(
            """
            <w:document $w><w:body>
              <w:customChange w:id="60"><w:p><w:r><w:t>x</w:t></w:r></w:p></w:customChange>
              <w:p><w:r><w:t>after</w:t></w:r></w:p>
            </w:body></w:document>
        """.trimIndent()
        )

        val opaque = result.document.blocks.filterIsInstance<BlockNode.Opaque>()
        assertEquals(1, opaque.size)
        assertTrue(opaque.single().node.serializedXml.contains("customChange"))
    }
}
