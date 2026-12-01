package com.tosin.docprocessor.domain.export

import com.tosin.docprocessor.domain.document.DocumentOutputTarget
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.model.layout.PageModel
import com.tosin.docprocessor.domain.export.PageRangeParser.PageSelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageSelectionPolicyTest {

    private fun pages(count: Int): List<PageModel> =
        (0 until count).map { PageModel(index = it, dimensions = PageDimensions.Default, elements = emptyList()) }

    @Test
    fun `package targets do not support ranges`() {
        DocumentOutputTarget.entries.forEach {
            assertFalse(PageSelectionPolicy.supportsRange(it))
        }
        assertTrue(PageSelectionPolicy.supportsRange(PageSelectionPolicy.PaginatedOutput.PDF))
        assertTrue(PageSelectionPolicy.supportsRange(PageSelectionPolicy.PaginatedOutput.PRINT))
    }

    @Test
    fun `selectPages keeps document order and identity`() {
        val all = pages(5)
        val selected = PageSelectionPolicy.selectPages(all, PageSelection(listOf(4, 1, 1, 3)))
        assertEquals(listOf(1, 3, 4), selected.map { it.index })
    }

    @Test
    fun `selectBySpec returns failure for bad input`() {
        assertTrue(PageSelectionPolicy.selectBySpec(pages(3), "bogus").isFailure)
    }

    @Test
    fun `selectBySpec returns subset for valid spec`() {
        val result = PageSelectionPolicy.selectBySpec(pages(4), "2-3")
        assertTrue(result.isSuccess)
        assertEquals(listOf(1, 2), result.getOrThrow().map { it.index })
    }
}
