package com.tosin.docprocessor.data.parser.odt

import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.RevisionKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Text-level ODF coverage: text boxes, tracked changes, paragraph properties. */
class OdfTextPropertiesTest {

    private val ns = OdfTestNamespaces

    private fun parse(contentXml: String) = parseOdtContent(contentXml)

    @Test
    fun `inline frame with a text box becomes an inline text box with position`() {
        val content = """
            <office:document-content $ns>
              <office:body>
                <office:text>
                  <text:p>before
                    <draw:frame text:anchor-type="as-char" svg:x="1in" svg:y="2in" draw:z-index="3">
                      <draw:wrap-square/>
                      <draw:text-box><text:p>Inner box</text:p></draw:text-box>
                    </draw:frame>
                  after
                  </text:p>
                </office:text>
              </office:body>
            </office:document-content>
        """.trimIndent()

        val result = parse(content)

        val paragraph = result.document.blocks.single() as BlockNode.Paragraph
        val box = paragraph.inlines.filterIsInstance<InlineNode.TextBox>().single()
        val inner = box.blocks.single() as BlockNode.Paragraph
        assertEquals("Inner box", inner.inlines.filterIsInstance<InlineNode.Text>().single().text.trim())
        assertNull(box.frameStyle.positionXPoints)
        assertNull(box.frameStyle.positionYPoints)
        assertEquals("square", box.frameStyle.wrapStyle)
        assertEquals(3, box.frameStyle.zOrder)
    }

    @Test
    fun `tracked changes map to revision blocks with author and date`() {
        val content = """
            <office:document-content $ns>
              <office:body>
                <office:text>
                  <text:tracked-changes>
                    <text:insertion>
                      <office:change-info>
                        <dc:creator>Ann</dc:creator>
                        <dc:date>2024-01-01T10:00:00</dc:date>
                      </office:change-info>
                      <text:p>Inserted text</text:p>
                    </text:insertion>
                    <text:deletion>
                      <office:change-info><dc:creator>Bob</dc:creator></office:change-info>
                      <text:p>Deleted text</text:p>
                    </text:deletion>
                  </text:tracked-changes>
                  <text:p>Stable</text:p>
                </office:text>
              </office:body>
            </office:document-content>
        """.trimIndent()

        val result = parse(content)

        val insertion = result.document.blocks[0] as BlockNode.RevisionBlock
        assertEquals(RevisionKind.INSERTION, insertion.kind)
        assertEquals("Ann", insertion.author)
        assertEquals("2024-01-01T10:00:00", insertion.date)
        assertTrue(insertion.blocks.first() is BlockNode.Paragraph)

        val deletion = result.document.blocks[1] as BlockNode.RevisionBlock
        assertEquals(RevisionKind.DELETION, deletion.kind)
        assertEquals("Bob", deletion.author)

        assertEquals("Stable", (result.document.blocks[2] as BlockNode.Paragraph).let { p ->
            p.inlines.filterIsInstance<InlineNode.Text>().joinToString("") { it.text }
        })
    }

    @Test
    fun `inline change markers wrap the changed range in a revision`() {
        val content = """
            <office:document-content $ns>
              <office:body>
                <office:text>
                  <text:p>keep<text:change-start text:id="cd1"/>changed<text:change-end text:id="cd1"/>tail</text:p>
                </office:text>
              </office:body>
            </office:document-content>
        """.trimIndent()

        val result = parse(content)

        val paragraph = result.document.blocks.single() as BlockNode.Paragraph
        val revision = paragraph.inlines.filterIsInstance<InlineNode.Revision>().single()
        assertEquals(RevisionKind.INSERTION, revision.kind)
        assertEquals(
            "changed",
            revision.children.filterIsInstance<InlineNode.Text>().joinToString("") { it.text }
        )
    }

    @Test
    fun `unmatched change boundary logs a preserve diagnostic`() {
        val content = """
            <office:document-content $ns>
              <office:body>
                <office:text>
                  <text:p>before<text:change-end text:id="orphan"/>after</text:p>
                </office:text>
              </office:body>
            </office:document-content>
        """.trimIndent()

        val result = parse(content)

        // The orphan boundary is skipped, not turned into an empty revision.
        val paragraph = result.document.blocks.single() as BlockNode.Paragraph
        assertEquals(
            "beforeafter",
            paragraph.inlines.filterIsInstance<InlineNode.Text>().joinToString("") { it.text }
        )
        assertTrue(
            result.diagnostics.any {
                it.construct == "text:change-end" && it.severity == ParseDiagnostic.Severity.WARNING
            }
        )
    }

    @Test
    fun `odf paragraph tabs direction ruby and index entries are mapped`() {
        val content = """
            <office:document-content $ns>
              <office:automatic-styles>
                <style:style style:name="p1" style:family="paragraph">
                  <style:paragraph-properties fo:keep-together="always" fo:direction="rtl">
                    <style:tab-stops>
                      <style:tab-stop style:position="1in" style:type="center" style:leader-style="dotted"/>
                    </style:tab-stops>
                  </style:paragraph-properties>
                </style:style>
              </office:automatic-styles>
              <office:body><office:text>
                <text:p text:style-name="p1">
                  <text:ruby><text:ruby-base>base</text:ruby-base><text:ruby-text>ruby</text:ruby-text></text:ruby>
                </text:p>
                <text:table-of-content>
                  <text:index-body>
                    <text:index-title><text:p>Contents</text:p></text:index-title>
                    <text:index-entry><text:index-entry-text>First heading</text:index-entry-text></text:index-entry>
                    <text:index-entry><text:index-entry-text>Second heading</text:index-entry-text></text:index-entry>
                  </text:index-body>
                </text:table-of-content>
              </office:text></office:body>
            </office:document-content>
        """.trimIndent()

        val result = parse(content)
        val paragraph = result.document.blocks[0] as BlockNode.Paragraph
        val ruby = paragraph.inlines.filterIsInstance<InlineNode.Ruby>().single()
        assertEquals("base", ruby.base.filterIsInstance<InlineNode.Text>().joinToString("") { it.text })
        assertEquals("ruby", ruby.rubyText.filterIsInstance<InlineNode.Text>().joinToString("") { it.text })
        assertEquals(true, paragraph.style.keepLines)
        assertEquals(72.0, paragraph.style.tabs.single().positionPoints, 0.01)
        assertEquals("center", paragraph.style.tabs.single().alignment)
        assertEquals("rtl", (paragraph.style.defaultRunStyle ?: error("Expected run direction")).direction)

        val index = result.document.blocks[1] as BlockNode.IndexBlock
        assertEquals("Contents", index.title)
        assertEquals(listOf("First heading", "Second heading"), index.entries.map { it.text })
    }
}
