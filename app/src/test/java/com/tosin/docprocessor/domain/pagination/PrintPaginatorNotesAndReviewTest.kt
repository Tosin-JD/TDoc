package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.data.parser.internal.models.BookmarkBoundary
import com.tosin.docprocessor.data.parser.internal.models.BookmarkInfo
import com.tosin.docprocessor.data.parser.internal.models.CommentInfo
import com.tosin.docprocessor.data.parser.internal.models.FieldInfo
import com.tosin.docprocessor.data.parser.internal.models.NoteInfo
import com.tosin.docprocessor.data.parser.internal.models.NoteKind
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrintPaginatorNotesAndReviewTest {

    @Test
    fun `PrintContentFilter allows notes and gates comments on includeComments`() {
        val doc = DocumentData(
            filename = "Test",
            content = listOf(
                DocumentElement.Paragraph(id = "p1", spans = emptyList()),
                DocumentElement.Note(id = "n1", info = NoteInfo(id = "1", kind = NoteKind.FOOTNOTE, text = "Footnote text")),
                DocumentElement.Note(id = "n2", info = NoteInfo(id = "2", kind = NoteKind.ENDNOTE, text = "Endnote text")),
                DocumentElement.Comment(id = "c1", info = CommentInfo(id = "c1", author = "Alice", text = "Check this"))
            )
        )
        val filter = PrintContentFilter()
        val defaultBody = filter.bodyOf(doc, 0, includeComments = false)
        assertTrue(defaultBody.any { it is DocumentElement.Note })
        assertFalse(defaultBody.any { it is DocumentElement.Comment })

        val reviewBody = filter.bodyOf(doc, 0, includeComments = true)
        assertTrue(reviewBody.any { it is DocumentElement.Comment })
    }

    @Test
    fun `DocumentNavigationIndex extracts bookmarks and fields`() {
        val doc = DocumentData(
            filename = "Test",
            content = listOf(
                DocumentElement.Paragraph(id = "p1", spans = emptyList()),
                DocumentElement.Bookmark(id = "b1", info = BookmarkInfo(id = "b1", name = "sec1", boundary = BookmarkBoundary.START)),
                DocumentElement.Field(id = "f1", info = FieldInfo(type = "PAGE", instruction = "PAGE"))
            )
        )
        val bookmarks = DocumentNavigationIndex.bookmarks(doc)
        val fields = DocumentNavigationIndex.fields(doc)
        assertEquals(1, bookmarks.size)
        assertEquals("sec1", bookmarks[0].name)
        assertEquals(1, fields.size)
        assertEquals("PAGE", fields[0].type)
    }
}
