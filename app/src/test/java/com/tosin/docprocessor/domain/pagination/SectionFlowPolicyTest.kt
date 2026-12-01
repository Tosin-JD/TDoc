package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.data.parser.internal.models.SectionProperties
import com.tosin.docprocessor.domain.document.model.style.SectionBreakType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for the pure section-boundary decisions extracted from PrintPaginator. */
class SectionFlowPolicyTest {

    @Test
    fun `odd page break skips a page only when displayed parity is wrong`() {
        // Parity is computed on the displayed page number, not the 0-based index.
        assertEquals(1, SectionFlowPolicy.pagesToSkip(SectionBreakType.ODD_PAGE, 2))
        assertEquals(0, SectionFlowPolicy.pagesToSkip(SectionBreakType.ODD_PAGE, 3))
        assertEquals(1, SectionFlowPolicy.pagesToSkip(SectionBreakType.EVEN_PAGE, 3))
        assertEquals(0, SectionFlowPolicy.pagesToSkip(SectionBreakType.EVEN_PAGE, 2))
    }

    @Test
    fun `even odd parity follows pgNumType start via the display number`() {
        // A section restarting at page 10 (even) needs no skip for EVEN_PAGE
        // even though it may sit on an odd physical page index.
        assertEquals(0, SectionFlowPolicy.pagesToSkip(SectionBreakType.EVEN_PAGE, 10))
        assertEquals(1, SectionFlowPolicy.pagesToSkip(SectionBreakType.ODD_PAGE, 10))
        // Restart at an odd number flips the required skips the other way.
        assertEquals(1, SectionFlowPolicy.pagesToSkip(SectionBreakType.EVEN_PAGE, 7))
        assertEquals(0, SectionFlowPolicy.pagesToSkip(SectionBreakType.ODD_PAGE, 7))
    }

    @Test
    fun `continuous next-page and next-column breaks never skip pages`() {
        assertEquals(0, SectionFlowPolicy.pagesToSkip(SectionBreakType.CONTINUOUS, 3))
        assertEquals(0, SectionFlowPolicy.pagesToSkip(SectionBreakType.NEXT_PAGE, 3))
        assertEquals(0, SectionFlowPolicy.pagesToSkip(SectionBreakType.NEXT_COLUMN, 3))
    }

    @Test
    fun `nextColumn maps from the docx sectPr type value`() {
        val transition = SectionFlowPolicy.transition(
            SectionProperties(sectionIndex = 2, source = "test", type = "nextColumn")
        )
        assertEquals(SectionBreakType.NEXT_COLUMN, transition.breakType)
    }

    @Test
    fun `flush happens only when the current page has body elements`() {
        assertFalse(SectionFlowPolicy.shouldFlush(SectionBreakType.NEXT_PAGE, false))
        assertFalse(SectionFlowPolicy.shouldFlush(SectionBreakType.EVEN_PAGE, false))
        assertTrue(SectionFlowPolicy.shouldFlush(SectionBreakType.CONTINUOUS, true))
        assertTrue(SectionFlowPolicy.shouldFlush(SectionBreakType.ODD_PAGE, true))
    }

    @Test
    fun `transition maps authored section properties`() {
        val props = SectionProperties(
            sectionIndex = 2,
            source = "test",
            type = "oddPage",
            pageNumberStart = 7,
            hasDifferentFirstPage = true,
            hasDifferentEvenOdd = false
        )
        val transition = SectionFlowPolicy.transition(props)
        assertEquals(SectionBreakType.ODD_PAGE, transition.breakType)
        assertEquals(2, transition.sectionIndex)
        assertEquals(7, transition.pageNumberStart)
        assertEquals(true to false, transition.variantFlags)
    }
}
