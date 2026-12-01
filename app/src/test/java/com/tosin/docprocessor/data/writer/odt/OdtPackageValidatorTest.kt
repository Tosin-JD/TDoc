package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentMetadata
import com.tosin.docprocessor.domain.document.model.DocumentSettings
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.data.writer.common.PackageIssue
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class OdtPackageValidatorTest {

    @Test
    fun `validate passes for writer-produced package`() = runBlocking {
        val bytes = ByteArrayOutputStream().also {
            OdtDocumentWriter().write(sampleDocument(), it)
        }.toByteArray()
        val issues = OdtPackageValidator.validate(bytes)
        assertTrue(
            "expected no errors but got: ${issues.filter { it.severity == PackageIssue.Severity.ERROR }}",
            issues.none { it.severity == PackageIssue.Severity.ERROR }
        )
    }

    @Test
    fun `validate fails when mimetype not first`() {
        val bytes = zipOf(
            "content.xml" to contentXml(),
            "styles.xml" to stylesXml(),
            "meta.xml" to metaXml(),
            "META-INF/manifest.xml" to manifest(),
            "mimetype" to OdtPackageConstants.MIME_TYPE.toByteArray()
        )
        val issues = OdtPackageValidator.validate(bytes)
        assertTrue(issues.any { it.code == "MIMETYPE_NOT_FIRST" })
    }

    @Test
    fun `validate fails when manifest missing entry`() {
        val bytes = zipOfStored(
            "mimetype" to OdtPackageConstants.MIME_TYPE.toByteArray(),
            "content.xml" to contentXml(),
            "styles.xml" to stylesXml(),
            "meta.xml" to metaXml(),
            "META-INF/manifest.xml" to """<?xml version="1.0"?>
                <manifest:manifest xmlns:manifest="urn:oasis:names:tc:opendocument:xmlns:manifest:1.0" manifest:version="1.2">
                <manifest:file-entry manifest:full-path="/" manifest:media-type="application/vnd.oasis.opendocument.text"/>
                </manifest:manifest>""".trimIndent().toByteArray()
        )
        val issues = OdtPackageValidator.validate(bytes)
        assertTrue(issues.any { it.code == "MANIFEST_ENTRY_MISSING" })
    }

    @Test
    fun `validate fails when content xml malformed`() {
        val bytes = zipOfStored(
            "mimetype" to OdtPackageConstants.MIME_TYPE.toByteArray(),
            "content.xml" to "<office:document-content><unclosed>".toByteArray(),
            "styles.xml" to stylesXml(),
            "meta.xml" to metaXml(),
            "META-INF/manifest.xml" to manifest()
        )
        val issues = OdtPackageValidator.validate(bytes)
        assertTrue(issues.any { it.code == "MALFORMED_XML" })
    }

    @Test
    fun `validate fails when media missing`() {
        val bytes = zipOfStored(
            "mimetype" to OdtPackageConstants.MIME_TYPE.toByteArray(),
            "content.xml" to """<?xml version="1.0"?>
                <office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
                  xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"
                  xmlns:draw="urn:oasis:names:tc:opendocument:xmlns:drawing:1.0"
                  xmlns:xlink="http://www.w3.org/1999/xlink" office:version="1.2">
                <office:body><office:text><text:p><draw:frame draw:name="img"><draw:image xlink:href="Pictures/missing.png"/></draw:frame></text:p></office:text></office:body>
                </office:document-content>""".trimIndent().toByteArray(),
            "styles.xml" to stylesXml(),
            "meta.xml" to metaXml(),
            "META-INF/manifest.xml" to manifest()
        )
        val issues = OdtPackageValidator.validate(bytes)
        assertTrue(issues.any { it.code == "MEDIA_REFERENCE_MISSING" })
    }

    @Test
    fun `validate accepts settings xml with manifest entry`() = runBlocking {
        val document = sampleDocument().copy(settings = DocumentSettings(trackChanges = true))
        val bytes = ByteArrayOutputStream().also {
            OdtDocumentWriter().write(document, it)
        }.toByteArray()
        val issues = OdtPackageValidator.validate(bytes)
        assertTrue(issues.none { it.severity == PackageIssue.Severity.ERROR })
    }

    private fun sampleDocument() = ParsedDocument(
        blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("Hello")))),
        metadata = DocumentMetadata(title = "T"),
        settings = DocumentSettings()
    )

    private fun contentXml() = """<?xml version="1.0"?>
        <office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
          xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0" office:version="1.2">
        <office:body><office:text><text:p/></office:text></office:body>
        </office:document-content>""".trimIndent().toByteArray()

    private fun stylesXml() = """<?xml version="1.0"?>
        <office:document-styles xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" office:version="1.2"/>"""
        .trimIndent().toByteArray()

    private fun metaXml() = """<?xml version="1.0"?>
        <office:document-meta xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
          xmlns:meta="urn:oasis:names:tc:opendocument:xmlns:meta:1.0" office:version="1.2"><office:meta/></office:document-meta>"""
        .trimIndent().toByteArray()

    private fun manifest() = """<?xml version="1.0"?>
        <manifest:manifest xmlns:manifest="urn:oasis:names:tc:opendocument:xmlns:manifest:1.0" manifest:version="1.2">
        <manifest:file-entry manifest:full-path="/" manifest:media-type="application/vnd.oasis.opendocument.text"/>
        <manifest:file-entry manifest:full-path="content.xml" manifest:media-type="text/xml"/>
        <manifest:file-entry manifest:full-path="styles.xml" manifest:media-type="text/xml"/>
        <manifest:file-entry manifest:full-path="meta.xml" manifest:media-type="text/xml"/>
        </manifest:manifest>""".trimIndent().toByteArray()

    private fun zipOf(vararg entries: Pair<String, ByteArray>): ByteArray =
        zip(entries, storedFirst = false)

    private fun zipOfStored(vararg entries: Pair<String, ByteArray>): ByteArray =
        zip(entries, storedFirst = true)

    private fun zip(entries: Array<out Pair<String, ByteArray>>, storedFirst: Boolean): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            val ordered = if (storedFirst) {
                entries.sortedBy { if (it.first == "mimetype") 0 else 1 }
            } else entries.toList()
            ordered.forEach { (name, bytes) ->
                val entry = ZipEntry(name)
                if (name == "mimetype") {
                    entry.method = ZipEntry.STORED
                    val crc = java.util.zip.CRC32().apply { update(bytes) }
                    entry.size = bytes.size.toLong()
                    entry.compressedSize = bytes.size.toLong()
                    entry.crc = crc.value
                }
                zip.putNextEntry(entry)
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
