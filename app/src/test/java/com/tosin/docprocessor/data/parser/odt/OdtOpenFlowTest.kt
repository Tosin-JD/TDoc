package com.tosin.docprocessor.data.parser.odt

import com.tosin.docprocessor.data.parser.DocumentFormatResolver
import com.tosin.docprocessor.data.parser.exception.EncryptedDocumentException
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.SourceFormat
import com.tosin.docprocessor.domain.model.DocumentFormat
import com.tosin.docprocessor.domain.model.MimeTypes
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * End-to-end coverage for the SAF open path of ODT documents: raw package bytes
 * plus provider-reported metadata go through [DocumentFormatResolver] and
 * [OdtDocumentParser.fromBytes] exactly as `DocumentRepositoryImpl` drives them.
 */
class OdtOpenFlowTest {

    private val ns = """
        xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
        xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"
        xmlns:style="urn:oasis:names:tc:opendocument:xmlns:style:1.0"
        xmlns:fo="urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0"
        xmlns:manifest="urn:oasis:names:tc:opendocument:xmlns:manifest:1.0"
    """.trimIndent()

    private val manifestXml = """
        <manifest:manifest $ns>
          <manifest:file-entry manifest:full-path="/" manifest:media-type="application/vnd.oasis.opendocument.text"/>
          <manifest:file-entry manifest:full-path="content.xml" manifest:media-type="text/xml"/>
        </manifest:manifest>
    """.trimIndent()

    private val encryptedManifestXml = """
        <manifest:manifest $ns>
          <manifest:file-entry manifest:full-path="/" manifest:media-type="application/vnd.oasis.opendocument.text"/>
          <manifest:file-entry manifest:full-path="content.xml" manifest:media-type="text/xml"
            manifest:encryption-data="SHA1" manifest:checksum-type="SHA1/1K"/>
        </manifest:manifest>
    """.trimIndent()

    private val contentXml = """
        <office:document-content $ns>
          <office:body>
            <office:text>
              <text:p>Hello from SAF ODT</text:p>
            </office:text>
          </office:body>
        </office:document-content>
    """.trimIndent()

    private val stylesXml = """
        <office:document-styles $ns><office:styles/></office:document-styles>
    """.trimIndent()

    /**
     * Builds an ODT package with `mimetype` first and STORED, as the ODF spec
     * requires, followed by the remaining entries in order.
     */
    private fun odtBytes(
        mimetype: String? = MimeTypes.ODT,
        manifest: String? = manifestXml,
        includeStyles: Boolean = true
    ): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            mimetype?.let { mime ->
                val payload = mime.toByteArray()
                val entry = ZipEntry("mimetype")
                entry.method = ZipEntry.STORED
                entry.size = payload.size.toLong()
                entry.compressedSize = payload.size.toLong()
                entry.crc = CRC32().apply { update(payload) }.value
                zip.putNextEntry(entry)
                zip.write(payload)
                zip.closeEntry()
            }
            manifest?.let {
                zip.putNextEntry(ZipEntry("META-INF/manifest.xml"))
                zip.write(it.toByteArray())
                zip.closeEntry()
            }
            if (includeStyles) {
                zip.putNextEntry(ZipEntry("styles.xml"))
                zip.write(stylesXml.toByteArray())
                zip.closeEntry()
            }
            zip.putNextEntry(ZipEntry("content.xml"))
            zip.write(contentXml.toByteArray())
            zip.closeEntry()
        }
        return out.toByteArray()
    }

    /** Mirrors DocumentRepositoryImpl.readDocumentFromUri's resolution steps. */
    private fun resolve(bytes: ByteArray, fileName: String, mime: String?): DocumentFormat {
        val magic = bytes.copyOfRange(0, minOf(bytes.size, 8))
        return DocumentFormatResolver.resolve(
            fileName = fileName,
            reportedMime = mime,
            magic = magic,
            zipEntries = if (DocumentFormatResolver.isZipPackage(magic)) {
                DocumentFormatResolver.sniffZipEntries(bytes)
            } else {
                null
            },
            odfMimetype = if (DocumentFormatResolver.isZipPackage(magic)) {
                DocumentFormatResolver.sniffMimetypeValue(bytes)
            } else {
                null
            }
        )
    }

    private suspend fun assertParsesToOdt(bytes: ByteArray) {
        val result = OdtDocumentParser.fromBytes(bytes)
            .parseWithReport(ByteArrayInputStream(bytes))
            .getOrThrow()

        assertEquals(SourceFormat.ODT, result.document.sourceFormat)
        assertTrue(result.document.blocks.any { it is BlockNode.Paragraph })
        assertTrue(result.content.isNotEmpty())
        assertTrue(result.diagnostics.none { it.severity == ParseDiagnostic.Severity.ERROR })
    }

    @Test
    fun `odt bytes with proper mime resolve and parse end to end`() = runTest {
        val bytes = odtBytes()

        val format = resolve(bytes, "report.odt", MimeTypes.ODT)
        assertEquals(DocumentFormat.ODT, format)
        assertEquals(MimeTypes.ODT, DocumentFormatResolver.mimeTypeFor(format))

        assertParsesToOdt(bytes)
    }

    @Test
    fun `odt bytes with octet-stream mime and no extension still resolve`() = runTest {
        val bytes = odtBytes()

        val format = resolve(bytes, "download", "application/octet-stream")
        assertEquals(DocumentFormat.ODT, format)

        assertParsesToOdt(bytes)
    }

    @Test
    fun `odt bytes with null mime resolve via mimetype entry`() = runTest {
        val bytes = odtBytes()

        assertEquals(DocumentFormat.ODT, resolve(bytes, "", null))
        assertParsesToOdt(bytes)
    }

    @Test
    fun `odt without mimetype entry resolves via package structure`() = runTest {
        val bytes = odtBytes(mimetype = null)

        assertEquals(DocumentFormat.ODT, resolve(bytes, "notes", null))
        assertParsesToOdt(bytes)
    }

    @Test
    fun `non-text odf package resolves to ODF_OTHER`() {
        val bytes = odtBytes(mimetype = "application/vnd.oasis.opendocument.spreadsheet")

        val format = resolve(bytes, "budget.ods", "application/vnd.oasis.opendocument.spreadsheet")
        assertEquals(DocumentFormat.ODF_OTHER, format)
        assertEquals(null, DocumentFormatResolver.mimeTypeFor(format))
    }

    @Test
    fun `encrypted odt fails with dedicated exception`() = runTest {
        val bytes = odtBytes(manifest = encryptedManifestXml)

        val result = OdtDocumentParser.fromBytes(bytes)
            .parseWithReport(ByteArrayInputStream(bytes))

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is EncryptedDocumentException)
    }

    @Test
    fun `corrupt odt produces a failure with stage context, not a crash`() = runTest {
        val bytes = "PK\u0003\u0004truncated-garbage".toByteArray()

        val outcome = runCatching {
            OdtDocumentParser.fromBytes(bytes)
                .parseWithReport(ByteArrayInputStream(bytes))
        }

        assertTrue(outcome.isFailure || outcome.getOrNull()?.isFailure == true)
    }

    @Test
    fun `odt with unsafe entry names is rejected by bounded extractor`() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("mimetype"))
            zip.write(MimeTypes.ODT.toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("../evil.xml"))
            zip.write("x".toByteArray())
            zip.closeEntry()
        }
        val bytes = out.toByteArray()

        val result = runCatching { OdtDocumentParser.fromBytes(bytes) }
        assertTrue(result.isFailure)
    }
}
