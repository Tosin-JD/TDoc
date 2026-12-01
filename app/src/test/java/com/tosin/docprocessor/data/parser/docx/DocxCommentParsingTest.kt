package com.tosin.docprocessor.data.parser.docx

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.CommentStatus
import com.tosin.docprocessor.domain.document.model.InlineNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DocxCommentParsingTest {

    private val w = """xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main""""
    private val w14 = """xmlns:w14="http://schemas.microsoft.com/office/word/2010/wordml""""
    private val w15 = """xmlns:w15="http://schemas.microsoft.com/office/word/2012/wordml""""
    private val w16cid = """xmlns:w16cid="http://schemas.microsoft.com/office/word/2016/wordml/cid""""

    private fun baseEntries(
        documentXml: String,
        rels: String = ""
    ): MutableMap<String, ByteArray> {
        val map = linkedMapOf(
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
        if (rels.isNotBlank()) {
            map["word/_rels/document.xml.rels"] = """
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  $rels
                </Relationships>
            """.trimIndent().toByteArray()
        }
        return map
    }

    private fun parse(entries: Map<String, ByteArray>) =
        DocxDocumentParser(entries).parseEntries(entries)

    @Test
    fun `comments resolve through relationship to a non-default part path`() {
        val entries = baseEntries(
            documentXml = """
                <w:document $w><w:body><w:p><w:r><w:t>Hello</w:t></w:r></w:p></w:body></w:document>
            """.trimIndent(),
            rels = """
                <Relationship Id="c1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/comments" Target="custom/notes/comments.xml"/>
            """.trimIndent()
        )
        entries["word/custom/notes/comments.xml"] = """
            <w:comments $w>
              <w:comment w:id="7" w:author="Ada" w:initials="A" w:date="2024-01-02T00:00:00Z">
                <w:p><w:r><w:t>Check this</w:t></w:r></w:p>
              </w:comment>
            </w:comments>
        """.trimIndent().toByteArray()

        val result = parse(entries)
        val comment = result.document.comments["7"]
        assertNotNull(comment)
        assertEquals("Ada", comment!!.author)
        assertEquals("A", comment.initials)
        assertEquals("2024-01-02T00:00:00Z", comment.date)
        assertEquals("Check this", comment.text)
        assertEquals(CommentStatus.OPEN, comment.status)
    }

    @Test
    fun `comments fall back to default path with a warning when relationship is missing`() {
        val entries = baseEntries(
            documentXml = """
                <w:document $w><w:body><w:p><w:r><w:t>Hello</w:t></w:r></w:p></w:body></w:document>
            """.trimIndent()
        )
        entries["word/comments.xml"] = """
            <w:comments $w>
              <w:comment w:id="0" w:author="Bob"><w:p><w:r><w:t>Note</w:t></w:r></w:p></w:comment>
            </w:comments>
        """.trimIndent().toByteArray()

        val result = parse(entries)
        assertNotNull(result.document.comments["0"])
        assertTrue(
            result.diagnostics.any {
                it.message.contains("word/comments.xml") && it.severity == com.tosin.docprocessor.domain.document.ParseDiagnostic.Severity.WARNING
            }
        )
    }

    @Test
    fun `extended comment parts populate parentId paraId nativeId and status`() {
        val entries = baseEntries(
            documentXml = """
                <w:document $w $w14><w:body><w:p><w:r><w:t>Hello</w:t></w:r></w:p></w:body></w:document>
            """.trimIndent(),
            rels = """
                <Relationship Id="c1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/comments" Target="comments.xml"/>
                <Relationship Id="ce" Type="http://schemas.microsoft.com/office/word/2012/relationships/commentsExtended" Target="commentsExtended.xml"/>
                <Relationship Id="ci" Type="http://schemas.microsoft.com/office/word/2016/relationships/commentsIds" Target="commentsIds.xml"/>
            """.trimIndent()
        )
        entries["word/comments.xml"] = """
            <w:comments $w $w14>
              <w:comment w:id="0" w:author="Ada" w14:paraId="PARENT">
                <w:p><w:r><w:t>Parent</w:t></w:r></w:p>
              </w:comment>
              <w:comment w:id="1" w:author="Bob" w14:paraId="CHILD">
                <w:p><w:r><w:t>Reply</w:t></w:r></w:p>
              </w:comment>
            </w:comments>
        """.trimIndent().toByteArray()
        entries["word/commentsExtended.xml"] = """
            <w15:commentsEx $w15>
              <w15:commentEx w15:paraId="CHILD" w15:parentId="PARENT" w15:done="1" w15:dateUtc="2024-05-01T10:00:00Z"/>
            </w15:commentsEx>
        """.trimIndent().toByteArray()
        entries["word/commentsIds.xml"] = """
            <w16cid:commentsIds $w16cid>
              <w16cid:commentId w16cid:paraId="CHILD" w16cid:durableId="durable-1"/>
            </w16cid:commentsIds>
        """.trimIndent().toByteArray()

        val result = parse(entries)
        val child = result.document.comments["1"]!!
        assertEquals("CHILD", child.paraId)
        assertEquals("durable-1", child.nativeId)
        assertEquals("0", child.parentId)
        assertEquals(CommentStatus.RESOLVED, child.status)
        assertEquals("2024-05-01T10:00:00Z", child.resolvedAt)
        assertEquals(CommentStatus.OPEN, result.document.comments["0"]!!.status)
    }

    @Test
    fun `missing extended parts leave defaults`() {
        val entries = baseEntries(
            documentXml = """
                <w:document $w><w:body><w:p><w:r><w:t>Hello</w:t></w:r></w:p></w:body></w:document>
            """.trimIndent()
        )
        entries["word/comments.xml"] = """
            <w:comments $w>
              <w:comment w:id="3" w:author="Cy"><w:p><w:r><w:t>Solo</w:t></w:r></w:p></w:comment>
            </w:comments>
        """.trimIndent().toByteArray()

        val result = parse(entries)
        val comment = result.document.comments["3"]!!
        assertNull(comment.parentId)
        assertNull(comment.paraId)
        assertNull(comment.nativeId)
        assertEquals(CommentStatus.OPEN, comment.status)
    }

    @Test
    fun `block-level comment ranges become boundary markers`() {
        val entries = baseEntries(
            documentXml = """
                <w:document $w><w:body>
                  <w:commentRangeStart w:id="5"/>
                  <w:p><w:r><w:t>Spanned</w:t></w:r></w:p>
                  <w:commentRangeEnd w:id="5"/>
                </w:body></w:document>
            """.trimIndent()
        )

        val result = parse(entries)
        val boundaryParagraphs = result.document.blocks.filterIsInstance<BlockNode.Paragraph>()
            .filter { p -> p.inlines.any { it is InlineNode.CommentBoundary } }
        assertEquals(1, boundaryParagraphs.size)
        val boundaries = boundaryParagraphs.single().inlines.filterIsInstance<InlineNode.CommentBoundary>()
        assertEquals(2, boundaries.size)
        assertTrue(boundaries[0].isStart)
        assertEquals("5", boundaries[0].anchor?.nativeId)
    }
}
