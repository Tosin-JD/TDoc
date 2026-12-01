package com.tosin.docprocessor.domain.editor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutosavePolicyTest {

    @Test
    fun `shouldAutosave returns true when dirty debounce elapsed and writable`() {
        assertTrue(
            AutosavePolicy.shouldAutosave(
                isDirty = true,
                isReadOnly = false,
                hasWritableTarget = true,
                now = 100_000,
                lastChangeAt = 60_000,
                lastAutosaveAt = null,
                debounceMs = 30_000
            )
        )
    }

    @Test
    fun `shouldAutosave returns false when not dirty`() {
        assertFalse(
            AutosavePolicy.shouldAutosave(
                isDirty = false, isReadOnly = false, hasWritableTarget = true,
                now = 100_000, lastChangeAt = 0, lastAutosaveAt = null
            )
        )
    }

    @Test
    fun `shouldAutosave returns false when read-only`() {
        assertFalse(
            AutosavePolicy.shouldAutosave(
                isDirty = true, isReadOnly = true, hasWritableTarget = true,
                now = 100_000, lastChangeAt = 0, lastAutosaveAt = null
            )
        )
    }

    @Test
    fun `shouldAutosave returns false when no writable target`() {
        assertFalse(
            AutosavePolicy.shouldAutosave(
                isDirty = true, isReadOnly = false, hasWritableTarget = false,
                now = 100_000, lastChangeAt = 0, lastAutosaveAt = null
            )
        )
    }

    @Test
    fun `shouldAutosave returns false inside debounce window`() {
        assertFalse(
            AutosavePolicy.shouldAutosave(
                isDirty = true, isReadOnly = false, hasWritableTarget = true,
                now = 40_000, lastChangeAt = 30_000, lastAutosaveAt = null,
                debounceMs = 30_000
            )
        )
    }

    @Test
    fun `shouldAutosave returns false when last autosave covers last change`() {
        assertFalse(
            AutosavePolicy.shouldAutosave(
                isDirty = true, isReadOnly = false, hasWritableTarget = true,
                now = 100_000, lastChangeAt = 50_000, lastAutosaveAt = 60_000
            )
        )
    }

    @Test
    fun `shouldAutosave returns true when changes arrived after last autosave`() {
        assertTrue(
            AutosavePolicy.shouldAutosave(
                isDirty = true, isReadOnly = false, hasWritableTarget = true,
                now = 100_000, lastChangeAt = 90_000, lastAutosaveAt = 60_000,
                debounceMs = 5_000
            )
        )
    }
}
