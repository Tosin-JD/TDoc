package com.tosin.docprocessor.domain.document

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RenameDocumentPolicyTest {

    @Test
    fun `validateFileName rejects blank`() {
        assertTrue(RenameDocumentPolicy.validateFileName("") is RenameResult.Error)
        assertTrue(RenameDocumentPolicy.validateFileName("   ") is RenameResult.Error)
    }

    @Test
    fun `validateFileName rejects illegal characters`() {
        listOf("a/b", "a\\b", "a:b", "a*b", "a?b", "a\"b", "a<b", "a>b", "a|b").forEach { name ->
            val result = RenameDocumentPolicy.validateFileName(name)
            assertTrue("expected error for $name", result is RenameResult.Error)
        }
    }

    @Test
    fun `validateFileName rejects reserved names`() {
        listOf("CON", "con.txt", "PRN", "AUX.docx", "NUL", "COM1", "LPT9.odt").forEach { name ->
            val result = RenameDocumentPolicy.validateFileName(name)
            assertTrue("expected error for $name", result is RenameResult.Error)
        }
    }

    @Test
    fun `validateFileName trims and normalizes`() {
        val result = RenameDocumentPolicy.validateFileName("  report final.docx  ")
        assertEquals(RenameResult.Success("report final.docx"), result)
    }

    @Test
    fun `validateFileName rejects edge dots`() {
        assertTrue(RenameDocumentPolicy.validateFileName(".hidden") is RenameResult.Error)
        assertTrue(RenameDocumentPolicy.validateFileName("name.") is RenameResult.Error)
    }

    @Test
    fun `validateFileName rejects overlong names`() {
        val long = "a".repeat(RenameDocumentPolicy.MAX_NAME_LENGTH + 1)
        assertTrue(RenameDocumentPolicy.validateFileName(long) is RenameResult.Error)
    }

    @Test
    fun `validateFileName accepts valid names`() {
        listOf("report.docx", "My Document (final).odt", "notes 2024.txt").forEach { name ->
            assertEquals(RenameResult.Success(name), RenameDocumentPolicy.validateFileName(name))
        }
    }

    @Test
    fun `losesExtension detects dropped or changed extension`() {
        assertTrue(RenameDocumentPolicy.losesExtension("a.docx", "a.txt"))
        assertTrue(RenameDocumentPolicy.losesExtension("a.docx", "a"))
        assertTrue(!RenameDocumentPolicy.losesExtension("a.docx", "b.docx"))
        assertTrue(!RenameDocumentPolicy.losesExtension("README", "NOTES"))
    }
}
