package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.OpaquePackagePart
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.data.parser.docx.DocxDocumentParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import java.io.ByteArrayInputStream

/**
 * WF-A29: unrecognized DOCX parts must survive parse → write → parse → write.
 */
class DocxOpaquePartRoundTripTest {

    private val glossaryBytes = """<?xml version="1.0"?>
        <w:glossaryDocument xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:docParts/></w:glossaryDocument>"""
        .trimIndent().toByteArray()
    private val customXmlBytes = """<?xml version="1.0"?>
        <root><item>custom data</item></root>""".trimIndent().toByteArray()

    private fun documentWithOpaqueParts() = ParsedDocument(
        blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("Body")))),
        opaqueParts = listOf(
            OpaquePackagePart(
                path = "word/glossary/document.xml",
                mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.glossary+xml",
                bytes = glossaryBytes,
                role = "glossary"
            ),
            OpaquePackagePart(
                path = "customXml/item1.xml",
                mimeType = "application/xml",
                bytes = customXmlBytes
            ),
            OpaquePackagePart(
                path = "word/vbaProject.bin",
                mimeType = "application/vnd.ms-office.vbaProject",
                bytes = byteArrayOf(9, 9, 9)
            )
        )
    )

    private suspend fun write(document: ParsedDocument): ByteArray =
        ByteArrayOutputStream().also { DocxDocumentWriter().write(document, it) }.toByteArray()

    private fun unzip(bytes: ByteArray): Map<String, ByteArray> {
        val entries = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries[entry.name] = zip.readBytes()
            }
        }
        return entries
    }

    @Test
    fun `roundTrip preserves glossary part`() = runBlocking {
        val first = write(documentWithOpaqueParts())
        val entries = unzip(first)
        assertTrue(entries.containsKey("word/glossary/document.xml"))
        assertTrue(glossaryBytes.contentEquals(entries.getValue("word/glossary/document.xml")))

        val reparsed = DocxDocumentParser(entries).parseEntries(entries)
        val preserved = reparsed.document.opaqueParts.map { it.path }
        assertTrue("word/glossary/document.xml" in preserved)
        assertEquals(
            "glossary",
            reparsed.document.opaqueParts.first { it.path == "word/glossary/document.xml" }.role
        )

        val second = write(reparsed.document)
        assertTrue(unzip(second).containsKey("word/glossary/document.xml"))
    }

    @Test
    fun `roundTrip preserves customXml part`() = runBlocking {
        val first = write(documentWithOpaqueParts())
        val entries = unzip(first)
        assertTrue(entries.containsKey("customXml/item1.xml"))
        assertTrue(customXmlBytes.contentEquals(entries.getValue("customXml/item1.xml")))

        val reparsed = DocxDocumentParser(entries).parseEntries(entries)
        val preserved = reparsed.document.opaqueParts.map { it.path }
        assertTrue("customXml/item1.xml" in preserved)

        val second = write(reparsed.document)
        assertTrue(unzip(second).containsKey("customXml/item1.xml"))
    }

    @Test
    fun `roundTrip excludes vbaProject`() = runBlocking {
        val bytes = write(documentWithOpaqueParts())
        val entries = unzip(bytes)
        assertFalse(entries.keys.any { it.equals("word/vbaProject.bin", ignoreCase = true) })
    }

    @Test
    fun `build adds content type override for opaque part`() = runBlocking {
        val bytes = write(documentWithOpaqueParts())
        val contentTypes = unzip(bytes).getValue("[Content_Types].xml").toString(Charsets.UTF_8)
        assertTrue(contentTypes.contains("/customXml/item1.xml"))
        assertTrue(contentTypes.contains("glossary+xml"))
    }

    @Test
    fun `build handles path conflicts deterministically`() = runBlocking {
        // An opaque part colliding with a generated path is skipped, not duplicated.
        val document = ParsedDocument(
            blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("Body")))),
            opaqueParts = listOf(
                OpaquePackagePart(
                    path = "word/document.xml",
                    mimeType = "application/xml",
                    bytes = "<conflict/>".toByteArray()
                )
            )
        )
        val entries = unzip(write(document))
        assertEquals(1, entries.keys.count { it == "word/document.xml" })
        assertTrue(entries.getValue("word/document.xml").toString(Charsets.UTF_8).contains("w:document"))
    }
}
