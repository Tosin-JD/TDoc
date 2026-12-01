package com.tosin.docprocessor.data.writer

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tosin.docprocessor.data.writer.common.PackageIssue
import com.tosin.docprocessor.data.writer.docx.DocxDocumentWriter
import com.tosin.docprocessor.data.writer.docx.DocxPackageValidator
import com.tosin.docprocessor.data.writer.odt.OdtDocumentWriter
import com.tosin.docprocessor.data.writer.odt.OdtPackageValidator
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream

/**
 * Regression for the on-device save failure where Android's JAXP factory rejects
 * XMLConstants.FEATURE_SECURE_PROCESSING and the validator reported every part
 * as malformed XML.
 */
@RunWith(AndroidJUnit4::class)
class PackageValidationAndroidTest {

    @Test
    fun docxGeneratedOnDevicePassesValidation() = runBlocking {
        val out = ByteArrayOutputStream()
        DocxDocumentWriter().write(sampleDocument(), out)
        val bytes = out.toByteArray()

        val issues = DocxPackageValidator.validate(bytes)

        assertTrue("DOCX not written", bytes.isNotEmpty())
        assertFalse(
            "unexpected issues: ${issues.filter { it.severity == PackageIssue.Severity.ERROR }}",
            issues.any { it.severity == PackageIssue.Severity.ERROR }
        )
    }

    @Test
    fun odtGeneratedOnDevicePassesValidation() = runBlocking {
        val out = ByteArrayOutputStream()
        OdtDocumentWriter().write(sampleDocument(), out)

        val issues = OdtPackageValidator.validate(out.toByteArray())

        assertFalse(
            "unexpected issues: ${issues.filter { it.severity == PackageIssue.Severity.ERROR }}",
            issues.any { it.severity == PackageIssue.Severity.ERROR }
        )
    }

    private fun sampleDocument() = ParsedDocument(
        blocks = listOf(
            BlockNode.Paragraph(listOf(InlineNode.Text("Hello from Android")))
        )
    )
}
