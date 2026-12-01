package com.tosin.docprocessor.data.parser

import com.tosin.docprocessor.domain.model.DocumentFormat
import com.tosin.docprocessor.domain.model.MimeTypes
import org.junit.Assert.assertEquals
import org.junit.Test

/** Core resolve() coverage: MIME/extension signals, negatives, DOC and OOXML variants. */
class DocumentFormatResolverTest {

    // region MIME / extension signals

    @Test
    fun `docx mime resolves to DOCX`() {
        assertEquals(
            DocumentFormat.DOCX,
            DocumentFormatResolver.resolve("report", resolverDocxMime, resolverZipMagic)
        )
    }

    @Test
    fun `odt mime resolves to ODT`() {
        assertEquals(
            DocumentFormat.ODT,
            DocumentFormatResolver.resolve("report", resolverOdtMime, resolverZipMagic)
        )
    }

    @Test
    fun `docx extension resolves to DOCX when mime is missing`() {
        assertEquals(
            DocumentFormat.DOCX,
            DocumentFormatResolver.resolve("Report.DOCX", null, resolverZipMagic)
        )
    }

    @Test
    fun `odt extension resolves to ODT when mime is octet-stream`() {
        assertEquals(
            DocumentFormat.ODT,
            DocumentFormatResolver.resolve(
                "notes.odt",
                "application/octet-stream",
                resolverZipMagic
            )
        )
    }

    @Test
    fun `claimed office format with non-zip bytes is unsupported`() {
        assertEquals(
            DocumentFormat.UNSUPPORTED,
            DocumentFormatResolver.resolve("fake.docx", resolverDocxMime, resolverTextBytes)
        )
        assertEquals(
            DocumentFormat.UNSUPPORTED,
            DocumentFormatResolver.resolve("fake.docx", null, resolverTextBytes)
        )
    }

    // endregion

    // region negative cases

    @Test
    fun `plain text resolves to TXT`() {
        assertEquals(
            DocumentFormat.TXT,
            DocumentFormatResolver.resolve("notes.txt", "text/plain", resolverTextBytes)
        )
        assertEquals(
            MimeTypes.PLAIN_TEXT,
            DocumentFormatResolver.mimeTypeFor(DocumentFormat.TXT)
        )
    }

    @Test
    fun `unknown binary is unsupported`() {
        val bytes = byteArrayOf(0x00, 0x01, 0x02, 0x03, 0x04)
        assertEquals(
            DocumentFormat.UNSUPPORTED,
            DocumentFormatResolver.resolve("data.bin", "application/octet-stream", bytes)
        )
    }

    @Test
    fun `empty file is unsupported`() {
        assertEquals(
            DocumentFormat.UNSUPPORTED,
            DocumentFormatResolver.resolve("empty.docx", resolverDocxMime, ByteArray(0))
        )
    }

    @Test
    fun `mimeTypeFor maps supported formats`() {
        assertEquals(resolverDocxMime, DocumentFormatResolver.mimeTypeFor(DocumentFormat.DOCX))
        assertEquals(resolverOdtMime, DocumentFormatResolver.mimeTypeFor(DocumentFormat.ODT))
        assertEquals(null, DocumentFormatResolver.mimeTypeFor(DocumentFormat.ODF_OTHER))
        assertEquals(null, DocumentFormatResolver.mimeTypeFor(DocumentFormat.UNSUPPORTED))
    }

    // endregion

    // region magic / sniffing helpers

    @Test
    fun `isZipPackage detects local and empty archive headers`() {
        assertEquals(true, DocumentFormatResolver.isZipPackage(byteArrayOf('P'.code.toByte(), 'K'.code.toByte(), 3, 4)))
        assertEquals(true, DocumentFormatResolver.isZipPackage(byteArrayOf('P'.code.toByte(), 'K'.code.toByte(), 5, 6)))
        assertEquals(false, DocumentFormatResolver.isZipPackage("PK".toByteArray()))
        assertEquals(false, DocumentFormatResolver.isZipPackage(resolverTextBytes))
    }

    @Test
    fun `sniffZipEntries returns empty set for non zip`() {
        assertEquals(emptySet<String>(), DocumentFormatResolver.sniffZipEntries(resolverTextBytes))
    }

    // endregion

    // region legacy binary DOC

    @Test
    fun `cfb magic with doc extension resolves to DOC`() {
        assertEquals(
            DocumentFormat.DOC,
            DocumentFormatResolver.resolve("report.doc", null, resolverCfbMagic)
        )
    }

    @Test
    fun `cfb magic with msword mime and no extension resolves to DOC`() {
        assertEquals(
            DocumentFormat.DOC,
            DocumentFormatResolver.resolve("report", MimeTypes.DOC, resolverCfbMagic)
        )
    }

    @Test
    fun `cfb magic wins over docx extension`() {
        assertEquals(
            DocumentFormat.DOC,
            DocumentFormatResolver.resolve("report.docx", resolverDocxMime, resolverCfbMagic)
        )
    }

    @Test
    fun `doc extension with non cfb non zip bytes is unsupported`() {
        assertEquals(
            DocumentFormat.UNSUPPORTED,
            DocumentFormatResolver.resolve("report.doc", MimeTypes.DOC, resolverTextBytes)
        )
    }

    @Test
    fun `doc mime maps back for parser dispatch`() {
        assertEquals(MimeTypes.DOC, DocumentFormatResolver.mimeTypeFor(DocumentFormat.DOC))
    }

    // endregion

    // region OOXML variants (.docm/.dotx/.dotm)

    @Test
    fun `docm mime resolves to DOCX`() {
        assertEquals(
            DocumentFormat.DOCX,
            DocumentFormatResolver.resolve("report", MimeTypes.DOCM, resolverZipMagic)
        )
    }

    @Test
    fun `dotx and dotm mimes resolve to DOCX`() {
        assertEquals(
            DocumentFormat.DOCX,
            DocumentFormatResolver.resolve("t", MimeTypes.DOTX, resolverZipMagic)
        )
        assertEquals(
            DocumentFormat.DOCX,
            DocumentFormatResolver.resolve("t", MimeTypes.DOTM, resolverZipMagic)
        )
    }

    @Test
    fun `variant extensions resolve to DOCX`() {
        for (name in listOf("a.docm", "a.dotx", "a.dotm")) {
            assertEquals(
                name,
                DocumentFormat.DOCX,
                DocumentFormatResolver.resolve(name, null, resolverZipMagic)
            )
        }
    }

    @Test
    fun `docm extension with octet-stream and package entries resolves to DOCX`() {
        val entries = setOf("word/document.xml", "[Content_Types].xml", "word/vbaProject.bin")
        assertEquals(
            DocumentFormat.DOCX,
            DocumentFormatResolver.resolve("macro.docm", "application/octet-stream", resolverZipMagic, entries)
        )
    }

    @Test
    fun `vbaProject entry does not affect detection`() {
        val entries = setOf("word/document.xml", "word/vbaProject.bin")
        assertEquals(
            DocumentFormat.DOCX,
            DocumentFormatResolver.resolve("x", null, resolverZipMagic, entries)
        )
    }

    // endregion

    // region plain text (TXT)

    @Test
    fun `text extensions resolve to TXT`() {
        for (name in listOf("a.txt", "a.md", "a.markdown", "a.log", "a.csv")) {
            assertEquals(
                name,
                DocumentFormat.TXT,
                DocumentFormatResolver.resolve(name, "application/octet-stream", resolverTextBytes)
            )
        }
    }

    @Test
    fun `text mime types resolve to TXT`() {
        assertEquals(
            DocumentFormat.TXT,
            DocumentFormatResolver.resolve("data", "text/csv", resolverTextBytes)
        )
        assertEquals(
            DocumentFormat.TXT,
            DocumentFormatResolver.resolve("data", "text/markdown", resolverTextBytes)
        )
        // Unknown text/* payloads still open as plain text.
        assertEquals(
            DocumentFormat.TXT,
            DocumentFormatResolver.resolve("cal", "text/calendar", resolverTextBytes)
        )
    }

    @Test
    fun `txt claim on a zip package falls back to docx`() {
        assertEquals(
            DocumentFormat.DOCX,
            DocumentFormatResolver.resolve("blob", MimeTypes.PLAIN_TEXT, resolverZipMagic)
        )
        assertEquals(
            DocumentFormat.DOCX,
            DocumentFormatResolver.resolve("notes.txt", "application/octet-stream", resolverZipMagic)
        )
    }

    @Test
    fun `binary bytes named txt still resolve to TXT for the decoder to judge`() {
        // Resolution is permissive; PlainTextDecoder emits the
        // doesn't-look-like-text diagnostic downstream.
        val binary = byteArrayOf(0x00, 0x01, 0x02, 0x03)
        assertEquals(
            DocumentFormat.TXT,
            DocumentFormatResolver.resolve("fake.txt", "text/plain", binary)
        )
    }

    @Test
    fun `mime parameters do not break exact matching`() {
        // "text/html; charset=utf-8" must still resolve HTML, not fall into
        // the text wildcard and beat the .html extension claim.
        assertEquals(
            DocumentFormat.HTML,
            DocumentFormatResolver.resolve("page.html", "text/html; charset=utf-8", resolverHtmlBytes)
        )
        assertEquals(
            DocumentFormat.TXT,
            DocumentFormatResolver.resolve("notes.txt", "text/plain; charset=utf-8", resolverTextBytes)
        )
    }

    @Test
    fun `office mime still beats txt extension`() {
        // A .txt reported as DOCX without ZIP bytes stays UNSUPPORTED: the
        // container claim is authoritative over the text extension.
        assertEquals(
            DocumentFormat.UNSUPPORTED,
            DocumentFormatResolver.resolve("fake.txt", resolverDocxMime, resolverTextBytes)
        )
    }

    // endregion
}
