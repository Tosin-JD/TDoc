package com.tosin.docprocessor.data.parser

import com.tosin.docprocessor.domain.model.DocumentFormat
import org.junit.Assert.assertEquals
import org.junit.Test

/** ZIP package-content signals: entry sniffing and ODF mimetype resolution. */
class ZipFormatInspectorTest {

    // region package-content signals

    @Test
    fun `zip containing mimetype entry resolves to ODT without metadata`() {
        val bytes = resolverZipBytes("mimetype", "content.xml", "META-INF/manifest.xml")
        val entries = resolverEntriesOf(bytes)

        assertEquals(
            DocumentFormat.ODT,
            DocumentFormatResolver.resolve(
                "download",
                "application/octet-stream",
                bytes.copyOf(4),
                entries
            )
        )
    }

    @Test
    fun `zip containing word document part resolves to DOCX without metadata`() {
        val bytes = resolverZipBytes("[Content_Types].xml", "word/document.xml")
        val entries = resolverEntriesOf(bytes)

        assertEquals(
            DocumentFormat.DOCX,
            DocumentFormatResolver.resolve(
                "download",
                null,
                bytes.copyOf(4),
                entries
            )
        )
    }

    @Test
    fun `package entries override a wrong reported mime`() {
        val bytes = resolverZipBytes("mimetype", "content.xml")
        val entries = resolverEntriesOf(bytes)

        assertEquals(
            DocumentFormat.ODT,
            DocumentFormatResolver.resolve("x.bin", resolverDocxMime, bytes.copyOf(4), entries)
        )
    }

    @Test
    fun `odf text mimetype value resolves to ODT`() {
        val bytes = resolverZipBytes("mimetype", "content.xml", "styles.xml")
        val entries = resolverEntriesOf(bytes)

        assertEquals(
            DocumentFormat.ODT,
            DocumentFormatResolver.resolve(
                "sheet.bin",
                "application/octet-stream",
                bytes.copyOf(4),
                entries,
                odfMimetype = "application/vnd.oasis.opendocument.text"
            )
        )
    }

    @Test
    fun `odf template mimetype resolves to ODT`() {
        val bytes = resolverZipBytes("mimetype", "content.xml")
        assertEquals(
            DocumentFormat.ODT,
            DocumentFormatResolver.resolve(
                "tpl", null, bytes.copyOf(4), resolverEntriesOf(bytes),
                odfMimetype = "application/vnd.oasis.opendocument.text-template"
            )
        )
    }

    @Test
    fun `non-text odf mimetype resolves to ODF_OTHER`() {
        val bytes = resolverZipBytes("mimetype", "content.xml", "styles.xml")
        val entries = resolverEntriesOf(bytes)

        assertEquals(
            DocumentFormat.ODF_OTHER,
            DocumentFormatResolver.resolve(
                "budget", null, bytes.copyOf(4), entries,
                odfMimetype = "application/vnd.oasis.opendocument.spreadsheet"
            )
        )
        assertEquals(null, DocumentFormatResolver.mimeTypeFor(DocumentFormat.ODF_OTHER))
    }

    @Test
    fun `odf mimetype value overrides docx package entries`() {
        // A mislabeled package: ODF mimetype wins over OOXML-looking entries.
        val bytes = resolverZipBytes("mimetype", "content.xml", "word/document.xml")
        assertEquals(
            DocumentFormat.ODT,
            DocumentFormatResolver.resolve(
                "odd", resolverDocxMime, bytes.copyOf(4), resolverEntriesOf(bytes),
                odfMimetype = "application/vnd.oasis.opendocument.text"
            )
        )
    }

    @Test
    fun `odf structure without mimetype resolves to ODT`() {
        val bytes = resolverZipBytes("content.xml", "styles.xml", "META-INF/manifest.xml")
        assertEquals(
            DocumentFormat.ODT,
            DocumentFormatResolver.resolve("doc", null, bytes.copyOf(4), resolverEntriesOf(bytes))
        )
    }

    @Test
    fun `content xml alone is not enough for odf structure`() {
        val bytes = resolverZipBytes("content.xml", "random.bin")
        // No styles/manifest/mimetype companion part: falls back to ambiguous-ZIP DOCX.
        assertEquals(
            DocumentFormat.DOCX,
            DocumentFormatResolver.resolve("blob", null, bytes.copyOf(4), resolverEntriesOf(bytes))
        )
    }

    @Test
    fun `ambiguous zip defaults to DOCX`() {
        val bytes = resolverZipBytes("random.txt")
        assertEquals(
            DocumentFormat.DOCX,
            DocumentFormatResolver.resolve("blob", null, bytes.copyOf(4), resolverEntriesOf(bytes))
        )
    }

    // endregion
}
