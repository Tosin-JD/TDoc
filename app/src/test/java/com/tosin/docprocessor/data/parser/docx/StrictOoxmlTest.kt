package com.tosin.docprocessor.data.parser.docx

import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.SourceFormat
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Strict OOXML (ISO/IEC 29500 Strict) uses `purl.oclc.org` namespace URIs.
 * The parser must treat them as equivalent to the transitional URIs.
 */
class StrictOoxmlTest {

    private val strictW = "http://purl.oclc.org/ooxml/wordprocessingml/main"
    private val strictR = "http://purl.oclc.org/ooxml/officeDocument/relationships"

    private fun contentTypes(): ByteArray = """
        <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
          <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
          <Default Extension="xml" ContentType="application/xml"/>
          <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
        </Types>
    """.trimIndent().toByteArray()

    private fun rootRels(relationshipType: String =
        "http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument"
    ): ByteArray = """
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
          <Relationship Id="rId1" Type="$relationshipType" Target="word/document.xml"/>
        </Relationships>
    """.trimIndent().toByteArray()

    private fun documentRels(): ByteArray = """
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
          <Relationship Id="rId2" Type="http://purl.oclc.org/ooxml/officeDocument/relationships/hyperlink"
            Target="https://example.com" TargetMode="External"/>
        </Relationships>
    """.trimIndent().toByteArray()

    private fun strictDocumentXml(): ByteArray = """
        <w:document xmlns:w="$strictW" xmlns:r="$strictR">
          <w:body>
            <w:p><w:r><w:t>Strict hello</w:t></w:r></w:p>
            <w:p><w:hyperlink r:id="rId2"><w:r><w:t>Strict link</w:t></w:r></w:hyperlink></w:p>
            <w:p><w:r><w:rPr><w:b/></w:rPr><w:t>Strict bold</w:t></w:r></w:p>
          </w:body>
        </w:document>
    """.trimIndent().toByteArray()

    private fun transitionalDocumentXml(): ByteArray = """
        <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
                    xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
          <w:body>
            <w:p><w:r><w:t>Transitional hello</w:t></w:r></w:p>
          </w:body>
        </w:document>
    """.trimIndent().toByteArray()

    private fun zipOf(entries: Map<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun baseEntries(documentXml: ByteArray): Map<String, ByteArray> = mapOf(
        "[Content_Types].xml" to contentTypes(),
        "_rels/.rels" to rootRels(),
        "word/_rels/document.xml.rels" to documentRels(),
        "word/document.xml" to documentXml
    )

    @Test
    fun `strict namespace document parses text and styles`() = runTest {
        val bytes = zipOf(baseEntries(strictDocumentXml()))
        val result = DocxDocumentParser.fromBytes(bytes)
            .parseWithReport(java.io.ByteArrayInputStream(bytes)).getOrThrow()

        assertEquals(SourceFormat.DOCX, result.document.sourceFormat)
        val paragraphs = result.document.blocks.filterIsInstance<BlockNode.Paragraph>()
        assertTrue(paragraphs.size >= 3)
        val allText = paragraphs.flatMap { it.inlines }
            .filterIsInstance<InlineNode.Text>().joinToString("") { it.text }
        assertTrue(allText.contains("Strict hello"))
        assertTrue(allText.contains("Strict bold"))
        assertTrue(result.diagnostics.none { it.severity == ParseDiagnostic.Severity.ERROR })
    }

    @Test
    fun `strict r id resolves hyperlink relationship`() = runTest {
        val bytes = zipOf(baseEntries(strictDocumentXml()))
        val result = DocxDocumentParser.fromBytes(bytes)
            .parseWithReport(java.io.ByteArrayInputStream(bytes)).getOrThrow()

        val hyperlinks = result.document.blocks
            .flatMap { (it as? BlockNode.Paragraph)?.inlines ?: emptyList() }
            .filterIsInstance<InlineNode.Hyperlink>()
        assertEquals(1, hyperlinks.size)
        assertEquals("https://example.com", hyperlinks.first().target)
    }

    @Test
    fun `strict root relationship type still finds main document`() = runTest {
        val entries = baseEntries(strictDocumentXml()) +
            ("_rels/.rels" to rootRels(
                "http://purl.oclc.org/ooxml/officeDocument/relationships/officeDocument"
            ))
        val bytes = zipOf(entries)
        val result = DocxDocumentParser.fromBytes(bytes)
            .parseWithReport(java.io.ByteArrayInputStream(bytes)).getOrThrow()
        assertTrue(result.document.blocks.isNotEmpty())
    }

    @Test
    fun `transitional document still parses`() = runTest {
        val bytes = zipOf(baseEntries(transitionalDocumentXml()))
        val result = DocxDocumentParser.fromBytes(bytes)
            .parseWithReport(java.io.ByteArrayInputStream(bytes)).getOrThrow()
        val text = result.document.blocks
            .filterIsInstance<BlockNode.Paragraph>()
            .flatMap { it.inlines }
            .filterIsInstance<InlineNode.Text>().joinToString("") { it.text }
        assertTrue(text.contains("Transitional hello"))
    }
}
