package com.tosin.docprocessor.data.parser.odt

import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.RevisionKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OdfTrackedChangesParsingTest {

    private val ns = """
        xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
        xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"
        xmlns:dc="http://purl.org/dc/elements/1.1/"
        xmlns:meta="urn:oasis:names:tc:opendocument:xmlns:meta:1.0"
    """.trimIndent()

    private fun entries(contentXml: String): Map<String, ByteArray> = mapOf(
        "mimetype" to "application/vnd.oasis.opendocument.text".toByteArray(),
        "content.xml" to contentXml.toByteArray(),
        "styles.xml" to "<office:document-styles $ns><office:styles/></office:document-styles>".toByteArray()
    )

    private fun parse(contentXml: String) =
        OdtDocumentParser(entries(contentXml)).parseEntries(entries(contentXml))

    private fun document(inner: String) = """
        <office:document-content $ns>
          <office:body><office:text>
            $inner
          </office:text></office:body>
        </office:document-content>
    """.trimIndent()

    @Test
    fun `canonical changed regions map insertion deletion and format change`() {
        val content = document(
            """
            <text:p>body</text:p>
            <text:tracked-changes>
              <text:changed-region text:id="ins1">
                <text:insertion>
                  <office:change-info>
                    <dc:creator>Ada</dc:creator>
                    <dc:date>2024-01-01T10:00:00</dc:date>
                  </office:change-info>
                  <text:p>added</text:p>
                </text:insertion>
              </text:changed-region>
              <text:changed-region text:id="del1">
                <text:deletion>
                  <office:change-info>
                    <dc:creator>Bob</dc:creator>
                    <dc:date>2024-01-02T10:00:00</dc:date>
                    <dc:description>removed</dc:description>
                  </office:change-info>
                  <text:p>gone</text:p>
                </text:deletion>
              </text:changed-region>
              <text:changed-region text:id="fmt1">
                <text:format-change>
                  <office:change-info>
                    <dc:creator>Cy</dc:creator>
                    <dc:date>2024-01-03T10:00:00</dc:date>
                    <dc:description>bold</dc:description>
                  </office:change-info>
                  <text:p>restyled</text:p>
                </text:format-change>
              </text:changed-region>
            </text:tracked-changes>
        """.trimIndent()
        )

        val result = parse(content)
        val revisions = result.document.blocks.filterIsInstance<BlockNode.RevisionBlock>()
        assertEquals(3, revisions.size)

        val ins = revisions[0]
        assertEquals(RevisionKind.INSERTION, ins.kind)
        assertEquals("Ada", ins.author)
        assertEquals("ins1", ins.details?.changeId)
        assertEquals("ins1", ins.anchor?.nativeId)

        val del = revisions[1]
        assertEquals(RevisionKind.DELETION, del.kind)
        assertEquals("Bob", del.author)
        assertEquals("removed", del.details?.oldValue)

        val fmt = revisions[2]
        assertEquals(RevisionKind.FORMAT_CHANGE, fmt.kind)
        assertEquals("Cy", fmt.author)
        assertEquals("bold", fmt.details?.oldValue)
    }

    @Test
    fun `inline change markers resolve kind author and date from the registry`() {
        val content = document(
            """
            <text:p>keep<text:change-start text:change-id="d1"/>gone<text:change-end text:change-id="d1"/>tail</text:p>
            <text:p>a<text:change-start text:change-id="f1"/>b<text:change-end text:change-id="f1"/>c</text:p>
            <text:tracked-changes>
              <text:changed-region text:id="d1">
                <text:deletion>
                  <office:change-info><dc:creator>Ada</dc:creator><dc:date>2024-02-01</dc:date></office:change-info>
                </text:deletion>
              </text:changed-region>
              <text:changed-region text:id="f1">
                <text:format-change>
                  <office:change-info><dc:creator>Bob</dc:creator><dc:date>2024-02-02</dc:date></office:change-info>
                </text:format-change>
              </text:changed-region>
            </text:tracked-changes>
        """.trimIndent()
        )

        val result = parse(content)
        val paragraphs = result.document.blocks.filterIsInstance<BlockNode.Paragraph>()
        val delRev = paragraphs[0].inlines.filterIsInstance<InlineNode.Revision>().single()
        assertEquals(RevisionKind.DELETION, delRev.kind)
        assertEquals("Ada", delRev.author)
        assertEquals("2024-02-01", delRev.date)
        assertEquals("d1", delRev.details?.changeId)

        val fmtRev = paragraphs[1].inlines.filterIsInstance<InlineNode.Revision>().single()
        assertEquals(RevisionKind.FORMAT_CHANGE, fmtRev.kind)
        assertEquals("Bob", fmtRev.author)
        assertEquals("f1", fmtRev.details?.changeId)
    }

    @Test
    fun `standalone text change resolves deletion metadata`() {
        val content = document(
            """
            <text:p>before<text:change text:change-id="s1">cached</text:change>after</text:p>
            <text:tracked-changes>
              <text:changed-region text:id="s1">
                <text:deletion>
                  <office:change-info><dc:creator>Zed</dc:creator><dc:date>2024-03-01</dc:date></office:change-info>
                  <text:p>cached</text:p>
                </text:deletion>
              </text:changed-region>
            </text:tracked-changes>
        """.trimIndent()
        )

        val result = parse(content)
        val revision = (result.document.blocks.filterIsInstance<BlockNode.Paragraph>().first())
            .inlines.filterIsInstance<InlineNode.Revision>().single()
        assertEquals(RevisionKind.DELETION, revision.kind)
        assertEquals("Zed", revision.author)
        assertEquals("s1", revision.details?.changeId)
    }

    @Test
    fun `unresolved change id warns and falls back to insertion`() {
        val content = document(
            """
            <text:p>a<text:change-start text:change-id="missing"/>b<text:change-end text:change-id="missing"/>c</text:p>
        """.trimIndent()
        )

        val result = parse(content)
        val revision = (result.document.blocks.single() as BlockNode.Paragraph)
            .inlines.filterIsInstance<InlineNode.Revision>().single()
        assertEquals(RevisionKind.INSERTION, revision.kind)
        assertTrue(
            result.diagnostics.any {
                it.severity == ParseDiagnostic.Severity.WARNING && it.message.contains("missing")
            }
        )
    }

    @Test
    fun `annotation and note anchors carry native ids`() {
        val content = document(
            """
            <text:p>text<office:annotation office:name="ann1"><text:p>comment</text:p></office:annotation><text:note text:id="n1" text:note-class="footnote"><text:note-body><text:p>note body</text:p></text:note-body></text:note></text:p>
        """.trimIndent()
        )

        val result = parse(content)
        val inlines = (result.document.blocks.single() as BlockNode.Paragraph).inlines
        val commentRef = inlines.filterIsInstance<InlineNode.CommentReference>().single()
        assertEquals("ann1", commentRef.anchor?.nativeId)
        val noteRef = inlines.filterIsInstance<InlineNode.NoteReference>().single()
        assertEquals("n1", noteRef.anchor?.nativeId)
        assertNotNull(result.document.comments["ann1"])
        assertNotNull(result.document.notes["n1"])
    }
}
