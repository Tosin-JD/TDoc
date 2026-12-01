package com.tosin.docprocessor.ui.home

import com.tosin.docprocessor.domain.model.MimeTypes
import org.junit.Assert.assertEquals
import org.junit.Test

class CreateDocumentFormatTest {

    @Test
    fun `each format maps to its mime type and suggested name`() {
        assertEquals(MimeTypes.DOCX, CreateDocumentFormat.DOCX.mimeType)
        assertEquals("Untitled.docx", CreateDocumentFormat.DOCX.suggestedName)
        assertEquals(MimeTypes.ODT, CreateDocumentFormat.ODT.mimeType)
        assertEquals("Untitled.odt", CreateDocumentFormat.ODT.suggestedName)
    }

    @Test
    fun `entries cover both writable formats`() {
        assertEquals(
            setOf(MimeTypes.DOCX, MimeTypes.ODT),
            CreateDocumentFormat.entries.map { it.mimeType }.toSet()
        )
    }
}
