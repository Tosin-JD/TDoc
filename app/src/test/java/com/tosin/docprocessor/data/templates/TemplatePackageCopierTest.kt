package com.tosin.docprocessor.data.templates

import com.tosin.docprocessor.data.parser.DocumentFormatResolver
import com.tosin.docprocessor.domain.model.DocumentTemplate
import com.tosin.docprocessor.domain.model.DocumentFormat
import com.tosin.docprocessor.domain.model.MimeTypes
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class TemplatePackageCopierTest {

    private val docxTemplate = DocumentTemplate(
        id = "t-docx", name = "Docx template", mimeType = MimeTypes.DOCX,
        assetPath = "templates/x.docx", suggestedFileName = "X.docx"
    )
    private val odtTemplate = DocumentTemplate(
        id = "t-odt", name = "Odt template", mimeType = MimeTypes.ODT,
        assetPath = "templates/x.odt", suggestedFileName = "X.odt"
    )

    private fun zipOf(vararg entries: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private val docxBytes = zipOf(
        "[Content_Types].xml" to "<Types/>",
        "word/document.xml" to "<w:document/>",
        "word/_rels/document.xml.rels" to "<Relationships/>"
    )
    private val odtBytes = zipOf(
        "mimetype" to MimeTypes.ODT,
        "content.xml" to "<office:document-content/>",
        "META-INF/manifest.xml" to "<manifest:manifest/>"
    )

    @Test
    fun `copies exact template bytes to the output stream`() = runTest {
        val out = ByteArrayOutputStream()
        TemplatePackageCopier.copyToUri(
            template = docxTemplate,
            readAsset = { docxBytes },
            openOutput = { out }
        )
        assertArrayEquals(docxBytes, out.toByteArray())
    }

    @Test
    fun `null output stream throws`() = runTest {
        try {
            TemplatePackageCopier.copyToUri(
                template = docxTemplate,
                readAsset = { docxBytes },
                openOutput = { null }
            )
            fail("expected IllegalStateException")
        } catch (e: IllegalStateException) {
            // expected
        }
    }

    @Test
    fun `validate rejects non-zip bytes`() {
        try {
            TemplatePackageCopier.validate(docxTemplate, "not a zip".toByteArray())
            fail("expected IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("not an Office package"))
        }
    }

    @Test
    fun `validate rejects empty asset`() {
        try {
            TemplatePackageCopier.validate(docxTemplate, ByteArray(0))
            fail("expected IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            // expected
        }
    }

    @Test
    fun `validate rejects docx bytes declared as odt`() {
        try {
            TemplatePackageCopier.validate(odtTemplate, docxBytes)
            fail("expected IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("ODT package"))
        }
    }

    @Test
    fun `validate rejects unsupported template mime type`() {
        val pdfTemplate = docxTemplate.copy(mimeType = MimeTypes.PDF)
        try {
            TemplatePackageCopier.validate(pdfTemplate, docxBytes)
            fail("expected IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("Unsupported template MIME type"))
        }
    }

    @Test
    fun `written bytes resolve to the declared format`() {
        TemplatePackageCopier.validate(docxTemplate, docxBytes)
        TemplatePackageCopier.validate(odtTemplate, odtBytes)

        val docxFormat = DocumentFormatResolver.resolve(
            fileName = "X.docx",
            reportedMime = MimeTypes.DOCX,
            magic = docxBytes.copyOf(64),
            zipEntries = DocumentFormatResolver.sniffZipEntries(docxBytes),
            odfMimetype = null
        )
        assertEquals(DocumentFormat.DOCX, docxFormat)

        val odtFormat = DocumentFormatResolver.resolve(
            fileName = "X.odt",
            reportedMime = MimeTypes.ODT,
            magic = odtBytes.copyOf(64),
            zipEntries = DocumentFormatResolver.sniffZipEntries(odtBytes),
            odfMimetype = DocumentFormatResolver.sniffMimetypeValue(odtBytes)
        )
        assertEquals(DocumentFormat.ODT, odtFormat)
    }

    @Test
    fun `copied bytes feed the same parse-back path as opened files`() = runTest {
        val out = ByteArrayOutputStream()
        TemplatePackageCopier.copyToUri(
            template = docxTemplate,
            readAsset = { docxBytes },
            openOutput = { out }
        )
        val bytes = out.toByteArray()
        // Mirrors DocumentRepositoryImpl.readDocumentFromUri's format dispatch.
        val isZip = DocumentFormatResolver.isZipPackage(bytes.copyOf(1024))
        val format = DocumentFormatResolver.resolve(
            fileName = "X.docx",
            reportedMime = MimeTypes.DOCX,
            magic = bytes.copyOfRange(0, minOf(bytes.size, 1024)),
            zipEntries = if (isZip) DocumentFormatResolver.sniffZipEntries(bytes) else null,
            odfMimetype = if (isZip) DocumentFormatResolver.sniffMimetypeValue(bytes) else null
        )
        assertEquals(DocumentFormat.DOCX, format)
        assertEquals(MimeTypes.DOCX, DocumentFormatResolver.mimeTypeFor(format))
    }
}
