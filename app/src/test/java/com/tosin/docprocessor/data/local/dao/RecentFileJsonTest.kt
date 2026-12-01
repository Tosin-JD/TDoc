package com.tosin.docprocessor.data.local.dao

import com.tosin.docprocessor.data.local.entities.RecentFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM tests for the recents JSON codec extracted from
 * [SharedPrefsRecentFileDao] — no Android Context required.
 */
class RecentFileJsonTest {

    @Test
    fun `round trip preserves all fields`() {
        val files = listOf(
            RecentFile(
                uri = "content://docs/1",
                fileName = "Resume.docx",
                mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                fileSize = 12345L,
                lastAccessed = 1_700_000_000_000L
            ),
            RecentFile(uri = "content://docs/2", fileName = "Notes.odt", lastAccessed = 42L)
        )

        val decoded = recentFilesFromJson(recentFilesToJson(files))

        // Decoded list is sorted newest-first by lastAccessed.
        assertEquals(files[0].uri, decoded[0].uri)
        assertEquals(files[1].uri, decoded[1].uri)
        assertEquals("Resume.docx", decoded[0].fileName)
        assertEquals(12345L, decoded[0].fileSize)
        assertEquals(1_700_000_000_000L, decoded[0].lastAccessed)
        assertEquals("", decoded[1].mimeType)
        assertEquals(0L, decoded[1].fileSize)
    }

    @Test
    fun `null or corrupt json yields empty list`() {
        assertTrue(recentFilesFromJson(null).isEmpty())
        assertTrue(recentFilesFromJson("not json {").isEmpty())
        assertTrue(recentFilesFromJson("""{"not":"an array"}""").isEmpty())
    }

    @Test
    fun `missing fields default safely`() {
        val decoded = recentFilesFromJson(
            """[{"uri":"content://x","fileName":"a.docx"}]"""
        )
        assertEquals(1, decoded.size)
        assertEquals("content://x", decoded[0].uri)
        assertEquals("", decoded[0].mimeType)
        assertEquals(0L, decoded[0].fileSize)
    }
}
