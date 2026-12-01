package com.tosin.docprocessor.data.writer

import com.tosin.docprocessor.domain.model.MimeTypes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentOutputFormatResolverTest {
    @Test
    fun extensionSelectsDocumentFormatWhenProviderMimeIsGeneric() {
        assertEquals(MimeTypes.DOCX, DocumentOutputFormatResolver.resolve("Report.DOCX", "application/octet-stream"))
        assertEquals(MimeTypes.ODT, DocumentOutputFormatResolver.resolve("Report.odt", "application/octet-stream"))
    }

    @Test
    fun recognizedMimeTypeIsUsedWhenExtensionIsMissingOrUnknown() {
        assertEquals(MimeTypes.DOCX, DocumentOutputFormatResolver.resolve("Report", MimeTypes.DOCX))
        assertEquals(MimeTypes.ODT, DocumentOutputFormatResolver.resolve("Report.data", MimeTypes.ODT))
    }

    @Test
    fun ooxmlVariantsAlwaysSaveAsTransitionalDocx() {
        assertEquals(MimeTypes.DOCX, DocumentOutputFormatResolver.resolve("Report.docm", MimeTypes.DOCM))
        assertEquals(MimeTypes.DOCX, DocumentOutputFormatResolver.resolve("Report.dotx", "application/octet-stream"))
        assertEquals(MimeTypes.DOCX, DocumentOutputFormatResolver.resolve("Report.dotm", MimeTypes.DOTM))
        assertEquals(MimeTypes.DOCX, DocumentOutputFormatResolver.resolve("Report", MimeTypes.DOCM))
    }

    @Test
    fun textOutputIsExplicitAndUnsupportedTypesAreRejected() {
        assertEquals("text/plain", DocumentOutputFormatResolver.resolve("notes.txt", "application/octet-stream"))
        assertEquals(MimeTypes.DOCX, DocumentOutputFormatResolver.resolve("notes.docx", "text/plain"))
        assertThrows(IllegalArgumentException::class.java) {
            DocumentOutputFormatResolver.resolve("notes.unknown", "application/octet-stream")
        }
    }

    @Test
    fun htmlExtensionAndMimeResolveToHtml() {
        assertEquals(MimeTypes.HTML, DocumentOutputFormatResolver.resolve("page.html", "application/octet-stream"))
        assertEquals(MimeTypes.HTML, DocumentOutputFormatResolver.resolve("page.htm", null))
        assertEquals(MimeTypes.HTML, DocumentOutputFormatResolver.resolve("page", MimeTypes.HTML))
        assertEquals(MimeTypes.HTML, DocumentOutputFormatResolver.resolve("page", "application/xhtml+xml"))
    }

    @Test
    fun pdfOutputIsRefusedWithActionableMessage() {
        val byExtension = assertThrows(IllegalArgumentException::class.java) {
            DocumentOutputFormatResolver.resolve("report.pdf", "application/octet-stream")
        }
        assertTrue(byExtension.message!!.contains("Export as PDF"))

        val byMime = assertThrows(IllegalArgumentException::class.java) {
            DocumentOutputFormatResolver.resolve("report", MimeTypes.PDF)
        }
        assertTrue(byMime.message!!.contains("Export as PDF"))
    }

    @Test
    fun knownUnavailableFormatsFailWithCapabilityReason() {
        val byExtension = assertThrows(IllegalArgumentException::class.java) {
            DocumentOutputFormatResolver.resolve("report.xps", "application/octet-stream")
        }
        assertTrue(byExtension.message!!.contains("XPS"))

        val byMime = assertThrows(IllegalArgumentException::class.java) {
            DocumentOutputFormatResolver.resolve("report", "application/epub+zip")
        }
        assertTrue(byMime.message!!.contains("EPUB"))
    }
}
