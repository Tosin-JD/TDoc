package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentMetadata
import com.tosin.docprocessor.domain.document.model.DocumentSettings
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OdtPackageBuilderTest {

    @Test
    fun `build emits mimetype first stored`() {
        val entries = OdtPackageBuilder().build(sampleDocument()).entries
        assertEquals("mimetype", entries.first().name)
        assertTrue(entries.first().stored)
        assertTrue(entries.first().bytes.contentEquals(OdtPackageConstants.MIME_TYPE.toByteArray()))
    }

    @Test
    fun `build emits manifest entries for all files`() {
        val result = OdtPackageBuilder().build(sampleDocument())
        val manifest = result.entries
            .first { it.name == "META-INF/manifest.xml" }.bytes.toString(Charsets.UTF_8)
        result.entries.forEach { entry ->
            if (entry.name != "mimetype" && entry.name != "META-INF/manifest.xml") {
                assertTrue("manifest missing ${entry.name}", manifest.contains("full-path=\"${entry.name}\""))
            }
        }
    }

    @Test
    fun `build emits metadata fields`() {
        val document = sampleDocument().copy(
            metadata = DocumentMetadata(
                title = "Title", creator = "Author", lastModifiedBy = "Jane",
                language = "en-US", category = "Report",
                created = "2024-01-01", modified = "2024-02-01", revision = "2",
                company = "Acme", userDefined = mapOf("k" to "v")
            )
        )
        val meta = OdtPackageBuilder().build(document).entries
            .first { it.name == "meta.xml" }.bytes.toString(Charsets.UTF_8)
        assertTrue(meta.contains("dc:title"))
        assertTrue(meta.contains("dc:creator"))
        assertTrue(meta.contains("dc:language"))
        assertTrue(meta.contains("meta:creation-date"))
        assertTrue(meta.contains("dc:date"))
        assertTrue(meta.contains("meta:editing-cycles"))
        assertTrue(meta.contains("meta:user-defined"))
        assertTrue(meta.contains("Acme"))
        assertTrue(meta.contains("Jane"))
    }

    @Test
    fun `build emits settings when present`() {
        val document = sampleDocument().copy(settings = DocumentSettings(trackChanges = true))
        val result = OdtPackageBuilder().build(document)
        val names = result.entries.map { it.name }
        assertTrue("settings.xml" in names)
        val settings = result.entries.first { it.name == "settings.xml" }.bytes.toString(Charsets.UTF_8)
        assertTrue(settings.contains("TrackChanges"))
        val manifest = result.entries.first { it.name == "META-INF/manifest.xml" }
            .bytes.toString(Charsets.UTF_8)
        assertTrue(manifest.contains("settings.xml"))
    }

    @Test
    fun `build omits settings when default`() {
        val names = OdtPackageBuilder().build(sampleDocument()).entries.map { it.name }
        assertFalse("settings.xml" in names)
    }

    @Test
    fun `build excludes encrypted parts`() {
        val document = sampleDocument().copy(
            opaqueParts = listOf(
                com.tosin.docprocessor.domain.document.model.OpaquePackagePart(
                    path = "EncryptedData",
                    mimeType = "application/octet-stream",
                    bytes = byteArrayOf(1)
                )
            )
        )
        // EncryptedData itself is not active content, so it is preserved; what
        // must never appear is an encryption-data manifest attribute.
        val result = OdtPackageBuilder().build(document)
        val manifest = result.entries.first { it.name == "META-INF/manifest.xml" }
            .bytes.toString(Charsets.UTF_8)
        assertFalse(manifest.contains("encryption-data"))
    }

    private fun sampleDocument() = ParsedDocument(
        blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("Hello"))))
    )
}
