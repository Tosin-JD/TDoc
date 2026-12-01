package com.tosin.docprocessor.data.local

import com.tosin.docprocessor.testing.FakeSharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomePreferencesTest {

    @Test
    fun `defaults are empty when nothing stored`() {
        val prefs = HomePreferences(FakeSharedPreferences())
        assertTrue(prefs.starredUris.isEmpty())
        assertNull(prefs.layoutMode)
        assertNull(prefs.sortOption)
        assertNull(prefs.sortDirection)
    }

    @Test
    fun `values round trip through a new instance`() {
        val backing = FakeSharedPreferences()
        val first = HomePreferences(backing)
        first.starredUris = setOf("content://a", "content://b")
        first.layoutMode = "GRID"
        first.sortOption = "SIZE"
        first.sortDirection = "ASCENDING"

        val second = HomePreferences(backing)
        assertEquals(setOf("content://a", "content://b"), second.starredUris)
        assertEquals("GRID", second.layoutMode)
        assertEquals("SIZE", second.sortOption)
        assertEquals("ASCENDING", second.sortDirection)
    }

    @Test
    fun `starredUris replaces the set atomically`() {
        val prefs = HomePreferences(FakeSharedPreferences())
        prefs.starredUris = setOf("a")
        prefs.starredUris = setOf("b", "c")
        assertEquals(setOf("b", "c"), prefs.starredUris)
        prefs.starredUris = emptySet()
        assertTrue(prefs.starredUris.isEmpty())
    }

    @Test
    fun `starredUrisFlow emits the persisted set`() {
        val prefs = HomePreferences(FakeSharedPreferences())
        assertTrue(prefs.starredUrisFlow.value.isEmpty())

        prefs.starredUris = setOf("content://a")
        assertEquals(setOf("content://a"), prefs.starredUrisFlow.value)

        prefs.starredUris = emptySet()
        assertTrue(prefs.starredUrisFlow.value.isEmpty())
    }

    @Test
    fun `starredUrisFlow picks up values written before construction`() {
        val backing = FakeSharedPreferences()
        HomePreferences(backing).starredUris = setOf("content://a", "content://b")

        val second = HomePreferences(backing)
        assertEquals(setOf("content://a", "content://b"), second.starredUrisFlow.value)
    }

    @Test
    fun `writing an identical starred set does not disturb the flow`() {
        val prefs = HomePreferences(FakeSharedPreferences())
        prefs.starredUris = setOf("a")
        prefs.starredUris = setOf("a")
        assertEquals(setOf("a"), prefs.starredUris)
        assertEquals(setOf("a"), prefs.starredUrisFlow.value)
    }

    @Test
    fun `corrupt enum names are stored verbatim for caller-side fallback`() {
        val backing = FakeSharedPreferences()
        val first = HomePreferences(backing)
        first.sortOption = "NOT_A_REAL_OPTION"
        // HomePreferences stores raw strings; HomeViewModel's enumValueOf
        // runCatching is what tolerates unknown values.
        assertEquals("NOT_A_REAL_OPTION", HomePreferences(backing).sortOption)
    }
}
