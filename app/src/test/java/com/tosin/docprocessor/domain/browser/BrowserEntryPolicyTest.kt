package com.tosin.docprocessor.domain.browser

import org.junit.Assert.assertEquals
import org.junit.Test

class BrowserEntryPolicyTest {

    private fun entry(
        name: String,
        isDirectory: Boolean = false,
        mimeType: String = "application/octet-stream",
        lastModified: Long? = null
    ) = BrowserEntry(
        name = name,
        documentId = name,
        documentUri = "content://tree/$name",
        mimeType = mimeType,
        isDirectory = isDirectory,
        lastModified = lastModified
    )

    @Test
    fun `sort puts directories first then files by recent modification`() {
        val sorted = BrowserEntryPolicy.sort(
            listOf(
                entry("b.docx", mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document", lastModified = 100L),
                entry("dir", isDirectory = true),
                entry("a.docx", mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document", lastModified = 300L),
                entry("c.txt", mimeType = "text/plain", lastModified = 200L)
            )
        )
        assertEquals(listOf("dir", "a.docx", "c.txt", "b.docx"), sorted.map { it.name })
    }

    @Test
    fun `applyFilter keeps directories and matching files only`() {
        val entries = listOf(
            entry("dir", isDirectory = true),
            entry("a.docx", mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
            entry("b.pdf", mimeType = "application/pdf"),
            entry("c.txt", mimeType = "text/plain"),
            entry("d.bin", mimeType = "application/octet-stream")
        )
        assertEquals(
            listOf("dir", "b.pdf"),
            BrowserEntryPolicy.applyFilter(entries, DocumentBrowserFilter.PDF).map { it.name }
        )
        assertEquals(
            listOf("dir", "a.docx"),
            BrowserEntryPolicy.applyFilter(entries, DocumentBrowserFilter.DOCUMENTS).map { it.name }
        )
        assertEquals(
            listOf("dir", "c.txt"),
            BrowserEntryPolicy.applyFilter(entries, DocumentBrowserFilter.TEXT).map { it.name }
        )
        assertEquals(5, BrowserEntryPolicy.applyFilter(entries, DocumentBrowserFilter.ALL).size)
    }

    @Test
    fun `categoryOf falls back to extension`() {
        assertEquals(
            DocumentBrowserFilter.PDF,
            DocumentBrowserFilter.categoryOf("application/octet-stream", "scan.pdf")
        )
        assertEquals(
            DocumentBrowserFilter.DOCUMENTS,
            DocumentBrowserFilter.categoryOf(null, "letter.odt")
        )
        assertEquals(
            DocumentBrowserFilter.OTHER,
            DocumentBrowserFilter.categoryOf("application/zip", "archive.zip")
        )
    }
}
