package com.tosin.docprocessor.domain.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageRangeParserTest {

    @Test
    fun `all and blank select every page`() {
        val all = PageRangeParser.parse("all", 4)
        val blank = PageRangeParser.parse("  ", 4)
        assertTrue(all is PageRangeParser.Result.Success)
        assertTrue(blank is PageRangeParser.Result.Success)
        assertEquals(listOf(0, 1, 2, 3), (all as PageRangeParser.Result.Success).selection.indices)
    }

    @Test
    fun `single pages and ranges parse to sorted unique indices`() {
        val result = PageRangeParser.parse("3,1-2,2", 5)
        assertTrue(result is PageRangeParser.Result.Success)
        assertEquals(listOf(0, 1, 2), (result as PageRangeParser.Result.Success).selection.indices)
    }

    @Test
    fun `ranges clamp to total pages`() {
        val result = PageRangeParser.parse("4-9", 5)
        assertTrue(result is PageRangeParser.Result.Success)
        assertEquals(listOf(3, 4), (result as PageRangeParser.Result.Success).selection.indices)
    }

    @Test
    fun `current resolves to current page index`() {
        val result = PageRangeParser.parse("current", 5, currentPageIndex = 2)
        assertTrue(result is PageRangeParser.Result.Success)
        assertEquals(listOf(2), (result as PageRangeParser.Result.Success).selection.indices)
    }

    @Test
    fun `current without active page is an error`() {
        val result = PageRangeParser.parse("current", 5)
        assertTrue(result is PageRangeParser.Result.Error)
    }

    @Test
    fun `invalid tokens are errors`() {
        assertTrue(PageRangeParser.parse("abc", 5) is PageRangeParser.Result.Error)
        assertTrue(PageRangeParser.parse("0", 5) is PageRangeParser.Result.Error)
        assertTrue(PageRangeParser.parse("5-2", 5) is PageRangeParser.Result.Error)
        assertTrue(PageRangeParser.parse("", 0) is PageRangeParser.Result.Error)
    }
}
