package com.tosin.docprocessor.ui.home

import com.tosin.docprocessor.domain.model.MimeTypes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeDocumentFilterTest {

    private fun item(
        uri: String,
        name: String,
        mimeType: String = MimeTypes.DOCX,
        lastOpened: Long = 0L,
        lastModified: Long? = null,
        sizeBytes: Long? = null,
        isStarred: Boolean = false
    ) = HomeDocumentItem(
        uri = uri,
        name = name,
        mimeType = mimeType,
        lastOpened = lastOpened,
        lastModified = lastModified,
        sizeBytes = sizeBytes,
        isStarred = isStarred
    )

    private val docs = listOf(
        item("u1", "Resume.docx", lastOpened = 100L, lastModified = 50L),
        item("u2", "Meeting notes.odt", mimeType = MimeTypes.ODT, lastOpened = 300L, lastModified = 200L, isStarred = true),
        item("u3", "Budget.xlsx", mimeType = "application/vnd.ms-excel", lastOpened = 200L)
    )

    private fun select(
        items: List<HomeDocumentItem> = docs,
        query: String = "",
        sort: DocumentSortOption = DocumentSortOption.LAST_OPENED,
        direction: SortDirection = defaultSortDirection(sort),
        location: BrowseLocation = BrowseLocation.RECENT,
        formatFilter: String? = null
    ) = selectHomeDocuments(items, query, sort, direction, location, formatFilter)

    @Test
    fun `blank query returns all supported documents sorted by last opened`() {
        val result = select()
        // Budget.xlsx is unsupported and drops out; newest-first by lastOpened.
        assertEquals(listOf("u2", "u1"), result.map { it.uri })
    }

    @Test
    fun `search filters by name case-insensitively`() {
        val result = select(query = "RESUME", sort = DocumentSortOption.NAME)
        assertEquals(listOf("u1"), result.map { it.uri })
    }

    @Test
    fun `search with no match yields empty list`() {
        assertTrue(select(query = "zzz", sort = DocumentSortOption.NAME).isEmpty())
    }

    @Test
    fun `query is trimmed before matching`() {
        val result = select(query = "  resume  ", sort = DocumentSortOption.NAME)
        assertEquals(listOf("u1"), result.map { it.uri })
    }

    @Test
    fun `search matches file extension`() {
        val result = select(query = "odt", sort = DocumentSortOption.NAME)
        assertEquals(listOf("u2"), result.map { it.uri })
    }

    @Test
    fun `starred location keeps only starred supported docs`() {
        val result = select(sort = DocumentSortOption.NAME, location = BrowseLocation.STARRED)
        assertEquals(listOf("u2"), result.map { it.uri })
    }

    @Test
    fun `name sort is alphabetical`() {
        val result = select(sort = DocumentSortOption.NAME)
        assertEquals(listOf("Meeting notes.odt", "Resume.docx"), result.map { it.name })
    }

    @Test
    fun `name sort descending reverses order`() {
        val result = select(sort = DocumentSortOption.NAME, direction = SortDirection.DESCENDING)
        assertEquals(listOf("Resume.docx", "Meeting notes.odt"), result.map { it.name })
    }

    @Test
    fun `last modified sort falls back to name on ties`() {
        val tied = listOf(
            item("b", "Beta.docx", lastModified = 10L),
            item("a", "Alpha.docx", lastModified = 10L)
        )
        val result = select(tied, sort = DocumentSortOption.LAST_MODIFIED)
        assertEquals(listOf("a", "b"), result.map { it.uri })
    }

    @Test
    fun `size sort orders largest first with unknown sizes last`() {
        val sized = listOf(
            item("small", "a.docx", sizeBytes = 10L),
            item("big", "b.docx", sizeBytes = 3_000_000L),
            item("unknown", "c.docx", sizeBytes = null),
            item("mid", "d.docx", sizeBytes = 1_000L)
        )
        val result = select(sized, sort = DocumentSortOption.SIZE)
        assertEquals(listOf("big", "mid", "small", "unknown"), result.map { it.uri })
    }

    @Test
    fun `size sort ascending puts unknown sizes last`() {
        val sized = listOf(
            item("small", "a.docx", sizeBytes = 10L),
            item("unknown", "c.docx", sizeBytes = null),
            item("mid", "d.docx", sizeBytes = 1_000L)
        )
        val result = select(
            sized, sort = DocumentSortOption.SIZE, direction = SortDirection.ASCENDING
        )
        assertEquals(listOf("small", "mid", "unknown"), result.map { it.uri })
    }

    @Test
    fun `format filter keeps only matching format`() {
        val mixed = listOf(
            item("doc", "a.docx", mimeType = MimeTypes.DOCX),
            item("odt", "b.odt", mimeType = MimeTypes.ODT),
            item("txt", "c.txt", mimeType = MimeTypes.PLAIN_TEXT)
        )
        val result = select(mixed, sort = DocumentSortOption.NAME, formatFilter = "ODT")
        assertEquals(listOf("odt"), result.map { it.uri })
    }

    @Test
    fun `format filter composes with query and starred location`() {
        val mixed = listOf(
            item("doc", "report.docx", mimeType = MimeTypes.DOCX, isStarred = true),
            item("odt", "report.odt", mimeType = MimeTypes.ODT, isStarred = true),
            item("odt2", "other.odt", mimeType = MimeTypes.ODT, isStarred = false)
        )
        val result = select(
            mixed,
            query = "report",
            sort = DocumentSortOption.NAME,
            location = BrowseLocation.STARRED,
            formatFilter = "ODT"
        )
        assertEquals(listOf("odt"), result.map { it.uri })
    }
}
