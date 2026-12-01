package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.domain.document.model.BlockNode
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

class DocxPackageValidatorTest {

    @Test
    fun `validate passes for writer-produced package`() = runBlocking {
        val bytes = ByteArrayOutputStream().also {
            DocxDocumentWriter().write(sampleDocument(), it)
        }.toByteArray()
        val issues = DocxPackageValidator.validate(bytes)
        assertTrue(
            "expected no errors but got: ${issues.filter { it.severity == PackageIssue.Severity.ERROR }}",
            issues.none { it.severity == PackageIssue.Severity.ERROR }
        )
    }

    @Test
    fun `validate reports no malformed part for writer output`() = runBlocking {
        val bytes = ByteArrayOutputStream().also {
            DocxDocumentWriter().write(sampleDocument(), it)
        }.toByteArray()

        val malformed = DocxPackageValidator.validate(bytes)
            .filter { it.code == "MALFORMED_XML" }

        assertTrue("unexpected: $malformed", malformed.isEmpty())
    }

    @Test
    fun `validate fails when document xml missing`() {
        val bytes = zipOf(
            "[Content_Types].xml" to contentTypes(),
            "_rels/.rels" to rootRels()
        )
        val issues = DocxPackageValidator.validate(bytes)
        assertTrue(issues.any { it.code == "MISSING_REQUIRED_PART" && it.severity == PackageIssue.Severity.ERROR })
    }

    @Test
    fun `validate fails when content types malformed`() {
        val bytes = zipOf(
            "[Content_Types].xml" to "<Types><unclosed>".toByteArray(),
            "_rels/.rels" to rootRels(),
            "word/document.xml" to documentXml()
        )
        val issues = DocxPackageValidator.validate(bytes)
        assertTrue(issues.any { it.code == "MALFORMED_XML" })
    }

    @Test
    fun `validate fails when relationship target missing`() {
        val bytes = zipOf(
            "[Content_Types].xml" to contentTypes(),
            "_rels/.rels" to rootRels(),
            "word/document.xml" to documentXml(),
            "word/_rels/document.xml.rels" to """<?xml version="1.0"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/missing.png"/>
                </Relationships>""".trimIndent().toByteArray()
        )
        val issues = DocxPackageValidator.validate(bytes)
        assertTrue(
            issues.any {
                it.code == "RELATIONSHIP_TARGET_MISSING" &&
                    it.severity == PackageIssue.Severity.ERROR
            }
        )
    }

    @Test
    fun `validate reports media mismatch via missing rel target`() {
        val bytes = zipOf(
            "[Content_Types].xml" to contentTypes(),
            "_rels/.rels" to rootRels(),
            "word/document.xml" to documentXml(),
            "word/media/image1.png" to byteArrayOf(1, 2, 3),
            "word/_rels/document.xml.rels" to """<?xml version="1.0"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/other.png"/>
                </Relationships>""".trimIndent().toByteArray()
        )
        val issues = DocxPackageValidator.validate(bytes)
        assertTrue(issues.any { it.code == "RELATIONSHIP_TARGET_MISSING" })
    }

    private fun sampleDocument() = ParsedDocument(
        blocks = listOf(
            BlockNode.Paragraph(listOf(InlineNode.Text("Hello")))
        )
    )

    private fun contentTypes() = """<?xml version="1.0" encoding="UTF-8"?>
        <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
        <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
        <Default Extension="xml" ContentType="application/xml"/>
        <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
        </Types>""".trimIndent().toByteArray()

    private fun rootRels() = """<?xml version="1.0" encoding="UTF-8"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
        <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
        </Relationships>""".trimIndent().toByteArray()

    private fun documentXml() = """<?xml version="1.0" encoding="UTF-8"?>
        <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body/></w:document>"""
        .trimIndent().toByteArray()

    private fun zipOf(vararg entries: Pair<String, ByteArray>): ByteArray {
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
}
