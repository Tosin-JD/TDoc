package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentMetadata
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.Resource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

class DocxPackageBuilderTest {

    @Test
    fun `build emits required OPC entries`() {
        val entries = DocxPackageBuilder().build(sampleDocument()).entries
        val names = entries.map { it.name }.toSet()
        assertTrue(names.containsAll(setOf(
            "[Content_Types].xml", "_rels/.rels",
            "word/document.xml", "word/styles.xml",
            "docProps/core.xml", "word/_rels/document.xml.rels"
        )))
    }

    @Test
    fun `build emits unique relationship ids for multiple images`() {
        val entries = DocxPackageBuilder().build(twoImageDocument()).entries
        val relsBytes = entries.first { it.name == "word/_rels/document.xml.rels" }.bytes
        val rels = parseXml(relsBytes)
        val nodes = rels.getElementsByTagNameNS(
            "http://schemas.openxmlformats.org/package/2006/relationships", "Relationship"
        )
        val ids = (0 until nodes.length).map { (nodes.item(it) as Element).getAttribute("Id") }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.size >= 3) // styles + 2 images
    }

    @Test
    fun `build emits app and custom properties when present`() {
        val document = sampleDocument().copy(
            metadata = DocumentMetadata(
                title = "T", application = "Word", company = "Acme",
                template = "tpl.dotx", words = 10, pages = 2,
                userDefined = mapOf("Region" to "EU")
            )
        )
        val entries = DocxPackageBuilder().build(document).entries
        val names = entries.map { it.name }.toSet()
        assertTrue("docProps/app.xml" in names)
        assertTrue("docProps/custom.xml" in names)

        val app = entries.first { it.name == "docProps/app.xml" }.bytes.toString(Charsets.UTF_8)
        assertTrue(app.contains("Acme"))
        assertTrue(app.contains("tpl.dotx"))

        val custom = entries.first { it.name == "docProps/custom.xml" }.bytes.toString(Charsets.UTF_8)
        assertTrue(custom.contains("Region"))
        assertTrue(custom.contains("EU"))

        val contentTypes = entries.first { it.name == "[Content_Types].xml" }.bytes.toString(Charsets.UTF_8)
        assertTrue(contentTypes.contains("extended-properties"))
        assertTrue(contentTypes.contains("custom-properties"))

        val rootRels = entries.first { it.name == "_rels/.rels" }.bytes.toString(Charsets.UTF_8)
        assertTrue(rootRels.contains("docProps/app.xml"))
        assertTrue(rootRels.contains("docProps/custom.xml"))
    }

    @Test
    fun `build omits app and custom properties when absent`() {
        val names = DocxPackageBuilder().build(sampleDocument()).entries.map { it.name }.toSet()
        assertFalse("docProps/app.xml" in names)
        assertFalse("docProps/custom.xml" in names)
    }

    @Test
    fun `build excludes vbaProject opaque part`() {
        val document = sampleDocument().copy(
            opaqueParts = listOf(
                com.tosin.docprocessor.domain.document.model.OpaquePackagePart(
                    path = "word/vbaProject.bin",
                    mimeType = "application/vnd.ms-office.vbaProject",
                    bytes = byteArrayOf(1)
                )
            )
        )
        val result = DocxPackageBuilder().build(document)
        assertFalse(result.entries.any { it.name.equals("word/vbaProject.bin", true) })
        assertTrue(result.diagnostics.any { it.code == "OPAQUE_PART_EXCLUDED" })
    }

    @Test
    fun `core properties include extended metadata fields`() {
        val document = sampleDocument().copy(
            metadata = DocumentMetadata(
                category = "Report", contentStatus = "Final",
                language = "en-US", revision = "3",
                created = "2024-01-01T00:00:00Z", modified = "2024-02-01T00:00:00Z",
                lastModifiedBy = "Jane"
            )
        )
        val core = DocxPackageBuilder().build(document).entries
            .first { it.name == "docProps/core.xml" }.bytes.toString(Charsets.UTF_8)
        assertTrue(core.contains("Report"))
        assertTrue(core.contains("Final"))
        assertTrue(core.contains("en-US"))
        assertTrue(core.contains("Jane"))
        assertTrue(core.contains("dcterms:created"))
        assertTrue(core.contains("dcterms:modified"))
    }

    @Test
    fun `build includes media files`() {
        val entries = DocxPackageBuilder().build(sampleDocument()).entries
        assertTrue(entries.any { it.name.startsWith("word/media/") })
    }

    private fun sampleDocument() = ParsedDocument(
        blocks = listOf(
            BlockNode.Paragraph(listOf(InlineNode.Text("Hello"))),
            BlockNode.Figure(resourceId = "img/a.png", altText = "a")
        ),
        resources = mapOf(
            "img/a.png" to Resource(
                id = "img/a.png", logicalUri = "img/a.png",
                mimeType = "image/png", contentHash = "h", bytes = byteArrayOf(1)
            )
        )
    )

    private fun twoImageDocument() = ParsedDocument(
        blocks = listOf(
            BlockNode.Figure(resourceId = "img/a.png", altText = "a"),
            BlockNode.Figure(resourceId = "img/b.png", altText = "b")
        ),
        resources = mapOf(
            "img/a.png" to Resource("img/a.png", "img/a.png", "image/png", "h1", byteArrayOf(1)),
            "img/b.png" to Resource("img/b.png", "img/b.png", "image/png", "h2", byteArrayOf(2))
        )
    )

    private fun parseXml(bytes: ByteArray) = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
    }.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
}
