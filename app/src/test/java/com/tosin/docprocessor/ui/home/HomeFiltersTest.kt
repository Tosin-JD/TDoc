package com.tosin.docprocessor.ui.home

import com.tosin.docprocessor.domain.model.MimeTypes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeFiltersTest {

    private fun item(
        name: String,
        mimeType: String = MimeTypes.DOCX,
        sizeBytes: Long? = null
    ) = HomeDocumentItem(
        uri = "content://test/$name",
        name = name,
        mimeType = mimeType,
        lastOpened = 0L,
        lastModified = null,
        sizeBytes = sizeBytes
    )

    // --- matchesQuery ---

    @Test
    fun `matchesQuery blank or whitespace query matches everything`() {
        val doc = item("Report.docx")
        assertTrue(matchesQuery(doc, ""))
        assertTrue(matchesQuery(doc, "   "))
    }

    @Test
    fun `matchesQuery is case-insensitive substring on name`() {
        val doc = item("Quarterly Report.docx")
        assertTrue(matchesQuery(doc, "quarterly"))
        assertTrue(matchesQuery(doc, "REPORT"))
        assertFalse(matchesQuery(doc, "invoice"))
    }

    @Test
    fun `matchesQuery trims surrounding whitespace`() {
        assertTrue(matchesQuery(item("Report.docx"), "  report  "))
    }

    @Test
    fun `matchesQuery falls back to extension`() {
        // Display name without extension still matches on the stored name's ext.
        val doc = item("report", mimeType = "")
        assertTrue(matchesQuery(doc, "report"))
        // Extension match: query "odt" hits substringAfterLast on a name that
        // contains it, and literal special chars are not treated as regex.
        assertTrue(matchesQuery(item("a.b.odt", mimeType = MimeTypes.ODT), "odt"))
        assertFalse(matchesQuery(item("a.b.odt", mimeType = MimeTypes.ODT), "a.c"))
    }

    @Test
    fun `matchesQuery treats regex metacharacters literally`() {
        assertTrue(matchesQuery(item("file.name.docx"), "file.name"))
        assertFalse(matchesQuery(item("fileXname.docx"), "file.name"))
    }

    @Test
    fun `matchesQuery handles unicode names`() {
        val doc = item("Документ 😀.docx")
        assertTrue(matchesQuery(doc, "документ"))
        assertTrue(matchesQuery(doc, "😀"))
        assertFalse(matchesQuery(doc, "zzz"))
    }

    // --- formatKey / formatLabel / availableFormatKeys ---

    @Test
    fun `formatKey prefers canonical mime family`() {
        assertEquals("DOCX", formatKey(item("a.docx", MimeTypes.DOCX)))
        assertEquals("ODT", formatKey(item("b.odt", MimeTypes.ODT)))
        assertEquals("TXT", formatKey(item("c.txt", MimeTypes.PLAIN_TEXT)))
        assertEquals("PDF", formatKey(item("d.pdf", MimeTypes.PDF)))
        assertEquals("HTML", formatKey(item("e.xhtml", "application/xhtml+xml")))
    }

    @Test
    fun `formatKey falls back to extension then OTHER`() {
        assertEquals("ODT", formatKey(item("f.odt", mimeType = "application/octet-stream")))
        assertEquals("OTHER", formatKey(item("noext", mimeType = "")))
    }

    @Test
    fun `availableFormatKeys dedupes and sorts deterministically`() {
        val items = listOf(
            item("b.odt", MimeTypes.ODT),
            item("a.docx", MimeTypes.DOCX),
            item("c.docx", MimeTypes.DOCX),
            item("d.txt", MimeTypes.PLAIN_TEXT)
        )
        assertEquals(listOf("DOCX", "ODT", "TXT"), availableFormatKeys(items))
    }

    @Test
    fun `formatLabel maps known keys`() {
        assertEquals("Text", formatLabel("TXT"))
        assertEquals("Markdown", formatLabel("MD"))
        assertEquals("ODT", formatLabel("ODT"))
    }

    // --- formatFileSize ---

    @Test
    fun `formatFileSize handles null and small values`() {
        assertEquals("—", formatFileSize(null))
        assertEquals("0 B", formatFileSize(0L))
        assertEquals("512 B", formatFileSize(512L))
        assertEquals("1023 B", formatFileSize(1023L))
    }

    @Test
    fun `formatFileSize scales units`() {
        assertEquals("1 KB", formatFileSize(1024L))
        assertEquals("2 KB", formatFileSize(2048L))
        assertEquals("1.5 MB", formatFileSize(1_572_864L))
        assertEquals("5 MB", formatFileSize(5_242_880L))
        assertEquals("1 GB", formatFileSize(1_073_741_824L))
    }

    // --- sort direction defaults ---

    @Test
    fun `defaultSortDirection is descending except name`() {
        assertEquals(SortDirection.DESCENDING, defaultSortDirection(DocumentSortOption.LAST_OPENED))
        assertEquals(SortDirection.DESCENDING, defaultSortDirection(DocumentSortOption.LAST_MODIFIED))
        assertEquals(SortDirection.DESCENDING, defaultSortDirection(DocumentSortOption.SIZE))
        assertEquals(SortDirection.ASCENDING, defaultSortDirection(DocumentSortOption.NAME))
    }

    @Test
    fun `last opened ascending reverses order`() {
        val docs = listOf(
            HomeDocumentItem("u1", "a.docx", MimeTypes.DOCX, lastOpened = 100L, lastModified = null),
            HomeDocumentItem("u2", "b.docx", MimeTypes.DOCX, lastOpened = 300L, lastModified = null)
        )
        val asc = docs.sortedWith(homeSortComparator(DocumentSortOption.LAST_OPENED, SortDirection.ASCENDING))
        assertEquals(listOf("u1", "u2"), asc.map { it.uri })
    }

    @Test
    fun `null sort keys sort last in both directions`() {
        val docs = listOf(
            HomeDocumentItem("n", "n.docx", MimeTypes.DOCX, lastOpened = 0L, lastModified = null),
            HomeDocumentItem("m", "m.docx", MimeTypes.DOCX, lastOpened = 0L, lastModified = 5L)
        )
        val desc = docs.sortedWith(homeSortComparator(DocumentSortOption.LAST_MODIFIED, SortDirection.DESCENDING))
        assertEquals("m", desc.first().uri)
        val asc = docs.sortedWith(homeSortComparator(DocumentSortOption.LAST_MODIFIED, SortDirection.ASCENDING))
        assertEquals("m", asc.first().uri)
    }

    @Test
    fun `size ascending with equal sizes falls back to name`() {
        val docs = listOf(
            item("b.docx", sizeBytes = 100L),
            item("a.docx", sizeBytes = 100L)
        )
        val sorted = docs.sortedWith(homeSortComparator(DocumentSortOption.SIZE, SortDirection.ASCENDING))
        assertEquals(listOf("a.docx", "b.docx"), sorted.map { it.name })
    }

    @Test
    fun `comparator handles empty list`() {
        assertTrue(emptyList<HomeDocumentItem>().sortedWith(
            homeSortComparator(DocumentSortOption.SIZE, SortDirection.DESCENDING)
        ).isEmpty())
    }
}
