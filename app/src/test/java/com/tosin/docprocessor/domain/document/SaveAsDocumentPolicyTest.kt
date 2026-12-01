package com.tosin.docprocessor.domain.document

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveAsDocumentPolicyTest {

    @Test
    fun `suggestSaveAsName replaces mismatched extension`() {
        assertEquals(
            "report.odt",
            SaveAsDocumentPolicy.suggestSaveAsName("report.docx", DocumentOutputTarget.ODT)
        )
    }

    @Test
    fun `suggestSaveAsName keeps matching extension`() {
        assertEquals(
            "report.docx",
            SaveAsDocumentPolicy.suggestSaveAsName("report.docx", DocumentOutputTarget.DOCX)
        )
    }

    @Test
    fun `suggestSaveAsName handles missing base name`() {
        assertEquals(
            "Untitled.rtf",
            SaveAsDocumentPolicy.suggestSaveAsName("", DocumentOutputTarget.RTF)
        )
    }

    @Test
    fun `validateTarget accepts matching extensions`() {
        assertTrue(
            SaveAsDocumentPolicy.validateTarget("a.docx", DocumentOutputTarget.DOCX) is SaveAsResult.Success
        )
        assertTrue(
            SaveAsDocumentPolicy.validateTarget("a.html", DocumentOutputTarget.HTML) is SaveAsResult.Success
        )
        assertTrue(
            SaveAsDocumentPolicy.validateTarget("a.txt", DocumentOutputTarget.TXT) is SaveAsResult.Success
        )
        // OOXML variants still resolve to the DOCX writer.
        assertTrue(
            SaveAsDocumentPolicy.validateTarget("a.docm", DocumentOutputTarget.DOCX) is SaveAsResult.Success
        )
    }

    @Test
    fun `validateTarget rejects mismatched extension`() {
        val result = SaveAsDocumentPolicy.validateTarget("a.docx", DocumentOutputTarget.ODT)
        assertTrue(result is SaveAsResult.Error)
    }

    @Test
    fun `validateTarget rejects missing extension`() {
        assertTrue(
            SaveAsDocumentPolicy.validateTarget("noext", DocumentOutputTarget.DOCX) is SaveAsResult.Error
        )
    }

    @Test
    fun `fromMimeType maps output mimes back to targets`() {
        assertEquals(DocumentOutputTarget.DOCX, DocumentOutputTarget.fromMimeType("application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
        assertEquals(DocumentOutputTarget.ODT, DocumentOutputTarget.fromMimeType("application/vnd.oasis.opendocument.text"))
        assertEquals(DocumentOutputTarget.TXT, DocumentOutputTarget.fromMimeType("text/plain"))
        assertEquals(null, DocumentOutputTarget.fromMimeType("application/pdf"))
    }
}
