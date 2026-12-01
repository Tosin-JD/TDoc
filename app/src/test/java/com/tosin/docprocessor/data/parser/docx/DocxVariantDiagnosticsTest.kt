package com.tosin.docprocessor.data.parser.docx

import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Diagnostics for macro-enabled and template OOXML variants (.docm/.dotm/.dotx). */
class DocxVariantDiagnosticsTest {

    private fun entries(
        extra: Map<String, ByteArray> = emptyMap(),
        mainContentType: String =
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"
    ): Map<String, ByteArray> = mapOf(
        "[Content_Types].xml" to """
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
              <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
              <Default Extension="xml" ContentType="application/xml"/>
              <Override PartName="/word/document.xml" ContentType="$mainContentType"/>
            </Types>
        """.trimIndent().toByteArray(),
        "_rels/.rels" to """
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
            </Relationships>
        """.trimIndent().toByteArray(),
        "word/document.xml" to """
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body><w:p><w:r><w:t>Variant doc</w:t></w:r></w:p></w:body>
            </w:document>
        """.trimIndent().toByteArray()
    ) + extra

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

    private suspend fun parse(entries: Map<String, ByteArray>) = run {
        val bytes = zipOf(entries)
        DocxDocumentParser.fromBytes(bytes)
            .parseWithReport(java.io.ByteArrayInputStream(bytes)).getOrThrow()
    }

    @Test
    fun `vbaProject bin produces macro warning`() = runTest {
        val result = parse(entries(extra = mapOf("word/vbaProject.bin" to byteArrayOf(1, 2, 3))))
        assertTrue(result.document.blocks.filterIsInstance<BlockNode.Paragraph>().isNotEmpty())
        assertTrue(
            result.diagnostics.any {
                it.severity == ParseDiagnostic.Severity.WARNING &&
                    it.message.contains("macro", ignoreCase = true)
            }
        )
    }

    @Test
    fun `template content type produces info diagnostic`() = runTest {
        val result = parse(
            entries(
                mainContentType =
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.template.main+xml"
            )
        )
        assertTrue(
            result.diagnostics.any {
                it.severity == ParseDiagnostic.Severity.INFO &&
                    it.message.contains("template", ignoreCase = true)
            }
        )
    }

    @Test
    fun `plain docx has no macro or template diagnostics`() = runTest {
        val result = parse(entries())
        assertTrue(
            result.diagnostics.none {
                it.message.contains("macro", ignoreCase = true) ||
                    it.message.contains("template", ignoreCase = true)
            }
        )
        val text = result.document.blocks.filterIsInstance<BlockNode.Paragraph>()
            .flatMap { it.inlines }.filterIsInstance<InlineNode.Text>()
            .joinToString("") { it.text }
        assertTrue(text.contains("Variant doc"))
    }
}
