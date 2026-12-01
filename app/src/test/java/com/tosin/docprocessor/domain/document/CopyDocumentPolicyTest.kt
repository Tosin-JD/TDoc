package com.tosin.docprocessor.domain.document

import com.tosin.docprocessor.domain.model.MimeTypes
import org.junit.Assert.assertEquals
import org.junit.Test

class CopyDocumentPolicyTest {

    @Test
    fun `suggestCopyName prepends Copy of and preserves extension`() {
        assertEquals("Copy of report.docx", CopyDocumentPolicy.suggestCopyName("report.docx"))
        assertEquals("Copy of notes", CopyDocumentPolicy.suggestCopyName("notes"))
        assertEquals("Copy of document", CopyDocumentPolicy.suggestCopyName(""))
    }

    @Test
    fun `resolveCopyMime prefers source mime`() {
        assertEquals(
            MimeTypes.ODT,
            CopyDocumentPolicy.resolveCopyMime(MimeTypes.ODT, "a.docx")
        )
    }

    @Test
    fun `resolveCopyMime falls back to extension then wildcard`() {
        assertEquals(MimeTypes.DOCX, CopyDocumentPolicy.resolveCopyMime(null, "a.docx"))
        assertEquals("*/*", CopyDocumentPolicy.resolveCopyMime("", "noext"))
        assertEquals(MimeTypes.DOCX, CopyDocumentPolicy.resolveCopyMime("application/octet-stream", "a.docx"))
    }
}
