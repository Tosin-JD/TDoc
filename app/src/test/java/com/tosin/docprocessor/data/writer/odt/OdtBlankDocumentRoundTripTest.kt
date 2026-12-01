package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.data.parser.DocumentFormatResolver
import com.tosin.docprocessor.data.parser.odt.OdtDocumentParser
import com.tosin.docprocessor.data.writer.DocumentOutputFormatResolver
import com.tosin.docprocessor.data.writer.common.DocumentTemplateFactory
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.SourceFormat
import com.tosin.docprocessor.domain.model.MimeTypes
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

/**
 * WF-A10: proves the blank document produced by [DocumentTemplateFactory] and
 * written by [OdtDocumentWriter] is a valid ODT package that the parser can
 * read back with no errors — the same round-trip the create flow performs.
 */
class OdtBlankDocumentRoundTripTest {

    private fun writeTemplate(): ByteArray {
        val output = ByteArrayOutputStream()
        runBlocking {
            OdtDocumentWriter().write(
                DocumentTemplateFactory.createDefault(MimeTypes.ODT),
                output
            )
        }
        return output.toByteArray()
    }

    @Test
    fun templateWritesRecognizableOdtPackage() {
        val bytes = writeTemplate()
        val entries = DocumentFormatResolver.sniffZipEntries(bytes)
        assertTrue(entries.contains("content.xml"))
        assertTrue(entries.contains("styles.xml"))
        assertTrue(entries.contains("META-INF/manifest.xml"))
        assertTrue(entries.contains("mimetype"))
        assertEquals(MimeTypes.ODT, DocumentFormatResolver.sniffMimetypeValue(bytes))

        // ODF requires the mimetype entry first and stored uncompressed.
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            val first = zip.nextEntry
            assertEquals("mimetype", first?.name)
            assertEquals(ZipEntry.STORED, first?.method)
        }
    }

    @Test
    fun writtenTemplateParsesBackWithoutErrors() = runBlocking {
        val bytes = writeTemplate()
        val result = OdtDocumentParser.fromBytes(bytes)
            .parseWithReport(ByteArrayInputStream(bytes))
            .getOrThrow()

        assertEquals(SourceFormat.ODT, result.document.sourceFormat)
        assertTrue(
            "expected at least one paragraph block, got ${result.document.blocks}",
            result.document.blocks.any { it is BlockNode.Paragraph }
        )
        assertTrue(
            "expected the template's A4 section to round-trip, got ${result.document.sections}",
            result.document.sections.isNotEmpty()
        )
        result.document.sections.first().page.widthPoints?.let { width ->
            assertEquals(595.28, width, 0.5)
        }
        assertTrue(
            "no ERROR diagnostics expected, got ${result.diagnostics}",
            result.diagnostics.none { it.severity == ParseDiagnostic.Severity.ERROR }
        )
        assertTrue(
            "editor legacy projection must not be empty",
            result.content.isNotEmpty()
        )
    }

    @Test
    fun createdUriResolvesToOdtOutputFormat() {
        assertEquals(MimeTypes.ODT, DocumentOutputFormatResolver.resolve("Untitled.odt", MimeTypes.ODT))
        assertEquals(MimeTypes.ODT, DocumentOutputFormatResolver.resolve("Untitled.odt", null))
    }
}
