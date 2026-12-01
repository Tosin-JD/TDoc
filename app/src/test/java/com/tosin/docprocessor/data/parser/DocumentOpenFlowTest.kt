package com.tosin.docprocessor.data.parser

import com.tosin.docprocessor.data.parser.docx.DocxDocumentParser
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.DocumentFormat
import com.tosin.docprocessor.domain.model.MimeTypes
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Covers the byte-level portion of the SAF open flow: given raw file bytes and
 * provider-reported metadata, [DocumentFormatResolver] picks the right parser and
 * the parser produces a usable document.
 */
class DocumentOpenFlowTest {

    private fun docxEntries(): Map<String, ByteArray> = mapOf(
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
        "word/document.xml" to """
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p><w:r><w:t>Hello from SAF</w:t></w:r></w:p>
              </w:body>
            </w:document>
        """.trimIndent().toByteArray()
    )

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

    private fun resolve(bytes: ByteArray, fileName: String, mime: String?): DocumentFormat {
        val magic = bytes.copyOfRange(0, minOf(bytes.size, 8))
        val isZip = DocumentFormatResolver.isZipPackage(magic)
        return DocumentFormatResolver.resolve(
            fileName = fileName,
            reportedMime = mime,
            magic = magic,
            zipEntries = if (isZip) DocumentFormatResolver.sniffZipEntries(bytes) else null,
            odfMimetype = if (isZip) DocumentFormatResolver.sniffMimetypeValue(bytes) else null
        )
    }

    @Test
    fun `docx bytes with octet-stream mime still resolve and parse`() = runTest {
        val bytes = zipOf(docxEntries())

        val format = resolve(bytes, "download", "application/octet-stream")
        assertEquals(DocumentFormat.DOCX, format)
        assertEquals(MimeTypes.DOCX, DocumentFormatResolver.mimeTypeFor(format))

        val result = DocxDocumentParser.fromBytes(bytes).parseWithReport(
            java.io.ByteArrayInputStream(bytes)
        ).getOrThrow()

        val paragraphs = result.document.blocks.filterIsInstance<BlockNode.Paragraph>()
        assertTrue(paragraphs.isNotEmpty())
        assertTrue(result.content.any { it is DocumentElement.Paragraph })
        assertTrue(result.diagnostics.none { it.severity == ParseDiagnostic.Severity.ERROR })
    }

    @Test
    fun `docx bytes with null mime and no extension resolve via package contents`() = runTest {
        val bytes = zipOf(docxEntries())

        val format = resolve(bytes, "", null)
        assertEquals(DocumentFormat.DOCX, format)
    }

    @Test
    fun `odt package resolves to ODT via mimetype entry`() = runTest {
        val bytes = zipOf(
            mapOf(
                "mimetype" to "application/vnd.oasis.opendocument.text".toByteArray(),
                "content.xml" to "<office:document-content/>".toByteArray()
            )
        )

        val format = resolve(bytes, "file.bin", null)
        assertEquals(DocumentFormat.ODT, format)
        assertEquals(MimeTypes.ODT, DocumentFormatResolver.mimeTypeFor(format))
    }

    @Test
    fun `html bytes resolve and parse through the rich pipeline`() = runTest {
        val bytes = "<!DOCTYPE html><html><body><h1>Hi</h1><p>para</p></body></html>"
            .toByteArray()

        // The repository passes a 1 KB magic prefix; mirror that here.
        val format = DocumentFormatResolver.resolve(
            fileName = "page",
            reportedMime = "application/octet-stream",
            magic = bytes.copyOfRange(0, minOf(bytes.size, 1024))
        )
        assertEquals(DocumentFormat.HTML, format)
        assertEquals(MimeTypes.HTML, DocumentFormatResolver.mimeTypeFor(format))

        val result = com.tosin.docprocessor.data.parser.html.HtmlDocumentParser()
            .parseWithReport(java.io.ByteArrayInputStream(bytes)).getOrThrow()

        assertTrue(result.document.blocks.any { it is BlockNode.Heading })
        assertTrue(result.content.any {
            it is DocumentElement.Paragraph ||
                    it is DocumentElement.SectionHeader
        })
        assertEquals(MimeTypes.HTML, result.sourceMimeType)
    }

    @Test
    fun `txt bytes resolve to TXT and parse into per-line paragraphs`() = runTest {
        val bytes = "first\nsecond\nthird\n".toByteArray()

        val format = resolve(bytes, "notes.txt", "text/plain")
        assertEquals(DocumentFormat.TXT, format)
        assertEquals(MimeTypes.PLAIN_TEXT, DocumentFormatResolver.mimeTypeFor(format))

        val result = com.tosin.docprocessor.data.parser.text.PlainTextDocumentParser()
            .parseWithReport(java.io.ByteArrayInputStream(bytes)).getOrThrow()

        val texts = result.document.blocks
            .filterIsInstance<BlockNode.Paragraph>()
            .map { block ->
                block.inlines.filterIsInstance<com.tosin.docprocessor.domain.document.model.InlineNode.Text>()
                    .joinToString("") { it.text }
            }
        assertEquals(listOf("first", "second", "third"), texts)
        assertEquals(MimeTypes.PLAIN_TEXT, result.sourceMimeType)
        assertTrue(result.diagnostics.none { it.severity == ParseDiagnostic.Severity.ERROR })
    }

    @Test
    fun `octet-stream mime with txt extension and text bytes resolves to TXT`() = runTest {
        val bytes = "just some text".toByteArray()
        val format = resolve(bytes, "notes.txt", "application/octet-stream")
        assertEquals(DocumentFormat.TXT, format)
    }

    @Test
    fun `markdown extension resolves to TXT`() = runTest {
        val bytes = "# Title\n\nbody".toByteArray()
        assertEquals(DocumentFormat.TXT, resolve(bytes, "README.md", null))
        assertEquals(DocumentFormat.TXT, resolve(bytes, "README.markdown", "text/markdown"))
    }

    @Test
    fun `utf-16 txt bytes resolve and decode end to end`() = runTest {
        val bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) +
                "héllo\nwörld".toByteArray(java.nio.charset.Charset.forName("UTF-16LE"))

        val format = resolve(bytes, "unicode.txt", "text/plain")
        assertEquals(DocumentFormat.TXT, format)

        val result = com.tosin.docprocessor.data.parser.text.PlainTextDocumentParser()
            .parseWithReport(java.io.ByteArrayInputStream(bytes)).getOrThrow()
        val texts = result.document.blocks
            .filterIsInstance<BlockNode.Paragraph>()
            .map { block ->
                block.inlines.filterIsInstance<com.tosin.docprocessor.domain.document.model.InlineNode.Text>()
                    .joinToString("") { it.text }
            }
        assertEquals(listOf("héllo", "wörld"), texts)
    }

    @Test
    fun `binary renamed txt resolves to TXT but parser rejects it`() = runTest {
        val bytes = ByteArray(300) { (it * 29 % 256).toByte() }

        // Two-layer behavior: the resolver is permissive, the parser is strict.
        assertEquals(DocumentFormat.TXT, resolve(bytes, "fake.txt", "text/plain"))

        val result = com.tosin.docprocessor.data.parser.text.PlainTextDocumentParser()
            .parseWithReport(java.io.ByteArrayInputStream(bytes)).getOrThrow()
        assertTrue(
            result.diagnostics.any {
                it.severity == ParseDiagnostic.Severity.ERROR
            }
        )
        assertTrue(result.content.isEmpty())
    }

    @Test
    fun `rich parser failure keeps exception context instead of swallowing it`() = runTest {
        // A package without relationships/content types: parseEntries throws
        // and the failure must surface as a ParseException carrying context.
        val entries = mapOf("word/document.xml" to "<x/>".toByteArray())
        val bytes = "unused".toByteArray()
        val result = DocxDocumentParser(entries)
            .parseWithReport(java.io.ByteArrayInputStream(bytes))

        val failure = result.exceptionOrNull()
        assertTrue(failure is com.tosin.docprocessor.data.parser.exception.ParseException)
        val context = (failure as com.tosin.docprocessor.data.parser.exception.ParseException).context
        assertEquals("word/document.xml", context.fileName)
        assertTrue(context.bytesParsed!! > 0)
        assertTrue(failure.cause != null || failure.message != null)
    }

    @Test
    fun `legacy fallback produces a user-visible fidelity warning`() {
        val failure = com.tosin.docprocessor.data.parser.exception.ParseException(
            "Not a valid DOCX: no main document part found",
            com.tosin.docprocessor.data.parser.exception.ParseErrorContext(
                fileName = "word/document.xml"
            )
        )
        val diagnostic = com.tosin.docprocessor.data.repository.richParserFallbackDiagnostic(failure)

        assertEquals(ParseDiagnostic.Severity.WARNING, diagnostic.severity)
        assertTrue(diagnostic.message.contains("reduced fidelity"))
        assertTrue(diagnostic.message.contains("word/document.xml"))
        assertEquals("word/document.xml", diagnostic.packagePart)
    }

    @Test
    fun `garbage bytes named docx are rejected before parsing`() = runTest {
        val bytes = "this is not a zip".toByteArray()

        val format = resolve(bytes, "broken.docx", MimeTypes.DOCX)
        assertEquals(DocumentFormat.UNSUPPORTED, format)
        assertEquals(null, DocumentFormatResolver.mimeTypeFor(format))
    }
}
