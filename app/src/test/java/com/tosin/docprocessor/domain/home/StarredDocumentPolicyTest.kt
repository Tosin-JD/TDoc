package com.tosin.docprocessor.domain.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class StarredDocumentPolicyTest {

    @Test
    fun `toggleStarredUri adds uri when absent`() {
        assertEquals(setOf("a"), StarredDocumentPolicy.toggleStarredUri(emptySet(), "a"))
        assertEquals(
            setOf("a", "b"),
            StarredDocumentPolicy.toggleStarredUri(setOf("a"), "b")
        )
    }

    @Test
    fun `toggleStarredUri removes uri when present`() {
        assertEquals(emptySet<String>(), StarredDocumentPolicy.toggleStarredUri(setOf("a"), "a"))
        assertEquals(
            setOf("b"),
            StarredDocumentPolicy.toggleStarredUri(setOf("a", "b"), "a")
        )
    }

    @Test
    fun `removeStarredUri leaves other stars unchanged`() {
        assertEquals(
            setOf("b", "c"),
            StarredDocumentPolicy.removeStarredUri(setOf("a", "b", "c"), "a")
        )
        // Unknown uri is a harmless no-op.
        assertEquals(
            setOf("a"),
            StarredDocumentPolicy.removeStarredUri(setOf("a"), "missing")
        )
    }

    @Test
    fun `pruneStarredUris removes uris not in recents`() {
        assertEquals(
            setOf("b", "c"),
            StarredDocumentPolicy.pruneStarredUris(setOf("a", "b", "c"), setOf("b", "c", "d"))
        )
        assertTrue(
            StarredDocumentPolicy.pruneStarredUris(setOf("x"), emptySet()).isEmpty()
        )
    }

    @Test
    fun `pruneStarredUris returns same set when nothing changes`() {
        val starred = setOf("a", "b")
        assertSame(
            starred,
            StarredDocumentPolicy.pruneStarredUris(starred, setOf("a", "b", "c"))
        )
    }
}
