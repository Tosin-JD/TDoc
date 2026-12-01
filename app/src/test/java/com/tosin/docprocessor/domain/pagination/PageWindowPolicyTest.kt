package com.tosin.docprocessor.domain.pagination

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageWindowPolicyTest {

    @Test
    fun `window is symmetric and clamped at start`() {
        val window = PageWindowPolicy.windowFor(
            visibleIndices = listOf(0, 1),
            prefetch = 2,
            totalEstimatedPages = 100
        )

        assertEquals(0..3, window.range)
        assertTrue(PageWindowPolicy.shouldGenerate(2, window))
        assertFalse(PageWindowPolicy.shouldGenerate(4, window))
    }

    @Test
    fun `window is clamped at end`() {
        val window = PageWindowPolicy.windowFor(
            visibleIndices = listOf(99),
            prefetch = 3,
            totalEstimatedPages = 100
        )

        assertEquals(96..99, window.range)
    }

    @Test
    fun `max retained pages bounds the window`() {
        val window = PageWindowPolicy.windowFor(
            visibleIndices = listOf(50),
            prefetch = 20,
            totalEstimatedPages = 1000,
            maxRetainedPages = 8
        )

        assertEquals(8, window.range.last - window.range.first + 1)
        assertTrue(window.contains(50))
    }

    @Test
    fun `unknown total still builds a prefetch window`() {
        val window = PageWindowPolicy.windowFor(
            visibleIndices = listOf(5),
            prefetch = 2,
            totalEstimatedPages = 0
        )

        assertEquals(3..7, window.range)
        assertEquals(0, window.totalPages)
    }

    @Test
    fun `empty visible indices produce empty window`() {
        val window = PageWindowPolicy.windowFor(emptyList(), 2, 10)

        assertTrue(window.isEmpty)
        assertEquals(emptyList<Int>(), PageWindowPolicy.evictionCandidates(listOf(0, 1), window))
    }

    @Test
    fun `eviction keeps only pages outside the window`() {
        val window = PageWindowPolicy.windowFor(listOf(5), 2, 20)

        assertEquals(listOf(0, 1, 9), PageWindowPolicy.evictionCandidates(listOf(9, 0, 5, 1, 7), window))
    }
}
