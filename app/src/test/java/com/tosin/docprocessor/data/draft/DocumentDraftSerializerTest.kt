package com.tosin.docprocessor.data.draft

import com.tosin.docprocessor.domain.document.model.SourceFormat
import com.tosin.docprocessor.domain.draft.DocumentDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DocumentDraftSerializerTest {

    @Test
    fun `round trip preserves all metadata fields`() {
        val draft = DocumentDraft(
            id = "content://doc/1",
            documentKey = "content://doc/1",
            sourceUri = "content://doc/1",
            fileName = "Report.docx",
            mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            sourceFormat = SourceFormat.DOCX,
            modifiedAt = 1_700_000_000_000L
        )
        val json = DocumentDraftSerializer.serialize(draft)
        val decoded = DocumentDraftSerializer.deserialize(json)
        assertEquals(draft, decoded)
    }

    @Test
    fun `malformed json returns null`() {
        assertNull(DocumentDraftSerializer.deserialize("{not valid json"))
        assertNull(DocumentDraftSerializer.deserialize(""))
    }

    @Test
    fun `unsupported schema version returns null`() {
        val draft = DocumentDraft(
            id = "k",
            documentKey = "k",
            sourceUri = null,
            fileName = "Doc.docx",
            mimeType = "",
            sourceFormat = SourceFormat.DOCX,
            modifiedAt = 1L,
            schemaVersion = DocumentDraft.SCHEMA_VERSION + 99
        )
        val json = DocumentDraftSerializer.serialize(draft)
        assertNull(DocumentDraftSerializer.deserialize(json))
    }

    @Test
    fun `missing required fields returns null`() {
        assertNull(DocumentDraftSerializer.deserialize("""{"schemaVersion":1,"id":"k"}"""))
    }
}
