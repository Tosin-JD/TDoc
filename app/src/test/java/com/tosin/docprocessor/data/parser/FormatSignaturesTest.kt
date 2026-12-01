package com.tosin.docprocessor.data.parser

import com.tosin.docprocessor.domain.model.DocumentFormat
import com.tosin.docprocessor.domain.model.MimeTypes
import org.junit.Assert.assertEquals
import org.junit.Test

/** Signature-sniffing coverage: ODF mimetype values, PDF and HTML detection. */
class FormatSignaturesTest {

    // region mimetype sniffing

    @Test
    fun `sniffMimetypeValue reads stored mimetype entry`() {
        val bytes = resolverZipWithStoredMimetype("application/vnd.oasis.opendocument.text")
        assertEquals(
            "application/vnd.oasis.opendocument.text",
            DocumentFormatResolver.sniffMimetypeValue(bytes)
        )
    }

    @Test
    fun `sniffMimetypeValue reads deflated mimetype entry`() {
        val bytes = resolverZipPairs("mimetype" to "application/vnd.oasis.opendocument.text".toByteArray())
        assertEquals(
            "application/vnd.oasis.opendocument.text",
            DocumentFormatResolver.sniffMimetypeValue(bytes)
        )
    }

    @Test
    fun `sniffMimetypeValue returns null without the entry or for non zip`() {
        assertEquals(null, DocumentFormatResolver.sniffMimetypeValue(resolverZipBytes("content.xml")))
        assertEquals(null, DocumentFormatResolver.sniffMimetypeValue(resolverTextBytes))
        assertEquals(null, DocumentFormatResolver.sniffMimetypeValue(ByteArray(0)))
    }

    // endregion

    // region PDF

    @Test
    fun `pdf magic resolves to PDF`() {
        assertEquals(
            DocumentFormat.PDF,
            DocumentFormatResolver.resolve("report", null, resolverPdfMagic)
        )
    }

    @Test
    fun `pdf mime and extension resolve to PDF`() {
        assertEquals(
            DocumentFormat.PDF,
            DocumentFormatResolver.resolve("report", MimeTypes.PDF, resolverPdfMagic)
        )
        assertEquals(
            DocumentFormat.PDF,
            DocumentFormatResolver.resolve("report.pdf", "application/octet-stream", resolverPdfMagic)
        )
    }

    @Test
    fun `pdf magic wins over docx name`() {
        assertEquals(
            DocumentFormat.PDF,
            DocumentFormatResolver.resolve("report.docx", resolverDocxMime, resolverPdfMagic)
        )
    }

    @Test
    fun `pdf magic at nonzero offset resolves to PDF`() {
        val junkPrefix = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
                "  \n".toByteArray() + resolverPdfMagic + "rest".toByteArray()
        assertEquals(
            DocumentFormat.PDF,
            DocumentFormatResolver.resolve("scan", null, junkPrefix)
        )
    }

    @Test
    fun `pdf extension without magic is unsupported`() {
        assertEquals(
            DocumentFormat.UNSUPPORTED,
            DocumentFormatResolver.resolve("fake.pdf", MimeTypes.PDF, resolverTextBytes)
        )
        assertEquals(
            DocumentFormat.UNSUPPORTED,
            DocumentFormatResolver.resolve("fake.pdf", null, resolverTextBytes)
        )
    }

    @Test
    fun `pdf mime without magic is unsupported`() {
        assertEquals(
            DocumentFormat.UNSUPPORTED,
            DocumentFormatResolver.resolve("blob", MimeTypes.PDF, resolverTextBytes)
        )
    }

    @Test
    fun `pdf extension on a zip package falls back to docx`() {
        // A DOCX renamed to .pdf: package sniffing already classified it, but
        // even without entries the ambiguous-ZIP fallback applies.
        assertEquals(
            DocumentFormat.DOCX,
            DocumentFormatResolver.resolve("renamed.pdf", "application/octet-stream", resolverZipMagic)
        )
    }

    @Test
    fun `isPdfPackage detects header within scan window`() {
        assertEquals(true, DocumentFormatResolver.isPdfPackage(resolverPdfMagic))
        assertEquals(
            true,
            DocumentFormatResolver.isPdfPackage("junk%PDF-1.4 tail".toByteArray())
        )
        assertEquals(false, DocumentFormatResolver.isPdfPackage(resolverTextBytes))
        assertEquals(false, DocumentFormatResolver.isPdfPackage(ByteArray(0)))
        // Beyond the 1 KB scan window it must not match.
        val farAway = ByteArray(2048) { 'x'.code.toByte() } + "%PDF-".toByteArray()
        assertEquals(false, DocumentFormatResolver.isPdfPackage(farAway))
    }

    @Test
    fun `mimeTypeFor maps PDF`() {
        assertEquals(MimeTypes.PDF, DocumentFormatResolver.mimeTypeFor(DocumentFormat.PDF))
    }

    // endregion

    // region HTML

    @Test
    fun `html mime and extensions resolve to HTML`() {
        assertEquals(
            DocumentFormat.HTML,
            DocumentFormatResolver.resolve("page", MimeTypes.HTML, resolverHtmlBytes)
        )
        assertEquals(
            DocumentFormat.HTML,
            DocumentFormatResolver.resolve("page.xhtml", "application/xhtml+xml", resolverHtmlBytes)
        )
        for (name in listOf("a.html", "a.htm")) {
            assertEquals(
                name,
                DocumentFormat.HTML,
                DocumentFormatResolver.resolve(name, "application/octet-stream", resolverHtmlBytes)
            )
        }
    }

    @Test
    fun `html signature wins over misleading name and mime`() {
        // A .txt (or extensionless/octet-stream) file starting with an HTML
        // prolog is classified as HTML, same philosophy as the {\rtf rule.
        assertEquals(
            DocumentFormat.HTML,
            DocumentFormatResolver.resolve("notes.txt", "text/plain", resolverHtmlBytes)
        )
        assertEquals(
            DocumentFormat.HTML,
            DocumentFormatResolver.resolve("download", "application/octet-stream", resolverHtmlBytes)
        )
        assertEquals(
            DocumentFormat.HTML,
            DocumentFormatResolver.resolve("page.docx", resolverDocxMime, resolverHtmlBytes)
        )
    }

    @Test
    fun `html signature tolerates prolog whitespace xml pi and comments`() {
        val variants = listOf(
            "  \n<!DOCTYPE html><p>x</p>",
            "<?xml version=\"1.0\"?><html><body>x</body></html>",
            "<!-- saved from url -->\n<HTML><BODY>x</BODY></HTML>",
            "<body><p>x</p></body>",
            "<head><title>t</title></head><p>x</p>"
        )
        variants.forEach { html ->
            assertEquals(
                html,
                DocumentFormat.HTML,
                DocumentFormatResolver.resolve("f", null, html.toByteArray())
            )
        }
    }

    @Test
    fun `plain markup fragment without document prolog stays text`() {
        // A .txt starting with <p> but no doctype/html prolog is not HTML; it
        // resolves as plain text and the decoder/parser decide what to do.
        val fragment = "<p>just a fragment</p>".toByteArray()
        assertEquals(
            DocumentFormat.TXT,
            DocumentFormatResolver.resolve("notes.txt", "text/plain", fragment)
        )
    }

    @Test
    fun `html claim on a zip package falls back to docx`() {
        assertEquals(
            DocumentFormat.DOCX,
            DocumentFormatResolver.resolve("blob", MimeTypes.HTML, resolverZipMagic)
        )
    }

    @Test
    fun `isHtmlPackage signature checks`() {
        assertEquals(true, DocumentFormatResolver.isHtmlPackage(resolverHtmlBytes))
        assertEquals(true, DocumentFormatResolver.isHtmlPackage("<HTML>x</HTML>".toByteArray()))
        assertEquals(false, DocumentFormatResolver.isHtmlPackage(resolverTextBytes))
        assertEquals(false, DocumentFormatResolver.isHtmlPackage(ByteArray(0)))
        // <header> must not match the <head prefix.
        assertEquals(false, DocumentFormatResolver.isHtmlPackage("<header>x</header>".toByteArray()))
    }

    @Test
    fun `mimeTypeFor maps HTML`() {
        assertEquals(MimeTypes.HTML, DocumentFormatResolver.mimeTypeFor(DocumentFormat.HTML))
    }

    // endregion
}
