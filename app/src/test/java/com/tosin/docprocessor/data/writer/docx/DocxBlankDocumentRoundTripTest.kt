package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.data.parser.DocumentFormatResolver
import com.tosin.docprocessor.data.parser.common.LegacyElementAdapter
import com.tosin.docprocessor.data.parser.docx.DocxDocumentParser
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

/**
 * WF-A9: proves the blank document produced by [DocumentTemplateFactory] and
 * written by [DocxDocumentWriter] is a valid DOCX package that the parser can
 * read back with no errors — the same round-trip the create flow performs.
 */
class DocxBlankDocumentRoundTripTest {

    private fun writeTemplate(): ByteArray {
        val output = ByteArrayOutputStream()
        runBlocking {
            DocxDocumentWriter().write(
                DocumentTemplateFactory.createDefault(MimeTypes.DOCX),
                output
            )
        }
        return output.toByteArray()
    }

    @Test
    fun templateWritesRecognizableDocxPackage() {
        val bytes = writeTemplate()
        val entries = DocumentFormatResolver.sniffZipEntries(bytes)
        assertTrue(entries.contains("word/document.xml"))
        assertTrue(entries.contains("[Content_Types].xml"))
        assertTrue(entries.contains("word/styles.xml"))
    }

    @Test
    fun writtenTemplateParsesBackWithoutErrors() = runBlocking {
        val bytes = writeTemplate()
        val result = DocxDocumentParser.fromBytes(bytes)
            .parseWithReport(ByteArrayInputStream(bytes))
            .getOrThrow()

        assertEquals(SourceFormat.DOCX, result.document.sourceFormat)
        assertTrue(
            "expected at least one paragraph block, got ${result.document.blocks}",
            result.document.blocks.any { it is BlockNode.Paragraph }
        )
        assertTrue(result.document.sections.isNotEmpty())
        assertTrue(
            "no ERROR diagnostics expected, got ${result.diagnostics}",
            result.diagnostics.none { it.severity == ParseDiagnostic.Severity.ERROR }
        )
        assertTrue(
            "editor legacy projection must not be empty",
            LegacyElementAdapter().adapt(result.document).isNotEmpty()
        )
    }

    @Test
    fun createdUriResolvesToDocxOutputFormat() {
        assertEquals(MimeTypes.DOCX, DocumentOutputFormatResolver.resolve("Untitled.docx", MimeTypes.DOCX))
        assertEquals(MimeTypes.DOCX, DocumentOutputFormatResolver.resolve("Untitled.docx", null))
    }
}
