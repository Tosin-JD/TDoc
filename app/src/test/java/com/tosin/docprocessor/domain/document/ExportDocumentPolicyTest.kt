package com.tosin.docprocessor.domain.document

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportDocumentPolicyTest {

    @Test
    fun `shouldByteCopy only for same format`() {
        assertTrue(ExportDocumentPolicy.shouldByteCopy(ExportDocumentPolicy.ExportChoice.SAME_FORMAT))
        ExportDocumentPolicy.ExportChoice.entries
            .filter { it != ExportDocumentPolicy.ExportChoice.SAME_FORMAT }
            .forEach {
                assertTrue(!ExportDocumentPolicy.shouldByteCopy(it))
            }
    }

    @Test
    fun `suggestExportName keeps base and swaps extension`() {
        assertEquals(
            "report.odt",
            ExportDocumentPolicy.suggestExportName("report.docx", DocumentOutputTarget.ODT)
        )
        assertEquals(
            "report.docx",
            ExportDocumentPolicy.suggestExportName("report.docx", DocumentOutputTarget.DOCX)
        )
        assertEquals(
            "report.pdf",
            ExportDocumentPolicy.suggestExportName("report.pdf", null)
        )
        assertEquals(
            "document.txt",
            ExportDocumentPolicy.suggestExportName("", DocumentOutputTarget.TXT)
        )
    }

    @Test
    fun `export choices map to writable targets only`() {
        assertEquals(null, ExportDocumentPolicy.ExportChoice.SAME_FORMAT.toTarget())
        assertEquals(DocumentOutputTarget.DOCX, ExportDocumentPolicy.ExportChoice.DOCX.toTarget())
        assertEquals(DocumentOutputTarget.TXT, ExportDocumentPolicy.ExportChoice.TXT.toTarget())
    }
}
