package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.data.parser.internal.models.HeaderFooterContent
import com.tosin.docprocessor.data.parser.internal.models.HeaderFooterKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** JVM tests for the print-specific header/footer variant selection. */
class PrintHeaderFooterSelectionTest {

    private fun content(
        variant: String,
        sectionIndices: Set<Int> = emptySet(),
        linkedToPrevious: Boolean = false,
        text: String = variant
    ) = HeaderFooterContent(
        kind = HeaderFooterKind.HEADER,
        variant = variant,
        sectionIndices = sectionIndices,
        text = text,
        linkedToPrevious = linkedToPrevious,
        paragraphCount = 1,
        tableCount = 0
    )

    private fun request(
        candidates: List<HeaderFooterContent>,
        sectionIndex: Int = 0,
        displayPageNumber: Int = 1,
        isFirstPageOfSection: Boolean = false,
        allowFirst: Boolean = false,
        allowEvenOdd: Boolean = false
    ) = PrintHeaderFooterSelection.Request(
        sectionIndex = sectionIndex,
        displayPageNumber = displayPageNumber,
        isFirstPageOfSection = isFirstPageOfSection,
        allowFirst = allowFirst,
        allowEvenOdd = allowEvenOdd,
        candidates = candidates
    )

    @Test
    fun `no candidates yields no story`() {
        assertNull(PrintHeaderFooterSelection.select(request(emptyList())))
    }

    @Test
    fun `first variant wins on the first page when allowed`() {
        val selected = PrintHeaderFooterSelection.select(
            request(
                listOf(content("default"), content("first")),
                isFirstPageOfSection = true,
                allowFirst = true
            )
        )
        assertEquals("first", selected?.variant)
    }

    @Test
    fun `first variant is not used when the section has no distinct first page`() {
        val selected = PrintHeaderFooterSelection.select(
            request(
                listOf(content("default"), content("first")),
                isFirstPageOfSection = true,
                allowFirst = false
            )
        )
        assertEquals("default", selected?.variant)
    }

    @Test
    fun `even variant wins on an even authored page when enabled`() {
        val selected = PrintHeaderFooterSelection.select(
            request(
                listOf(content("default"), content("even")),
                displayPageNumber = 2,
                allowEvenOdd = true
            )
        )
        assertEquals("even", selected?.variant)
    }

    @Test
    fun `only stories scoped to the current section are considered`() {
        val selected = PrintHeaderFooterSelection.select(
            request(
                listOf(content("scoped", sectionIndices = setOf(1)), content("other", sectionIndices = setOf(2))),
                sectionIndex = 1
            )
        )
        assertEquals("scoped", selected?.variant)
    }

    @Test
    fun `unscoped stories remain candidates for every section`() {
        val selected = PrintHeaderFooterSelection.select(
            request(
                listOf(content("unscoped"), content("other", sectionIndices = setOf(2))),
                sectionIndex = 1
            )
        )
        assertEquals("unscoped", selected?.variant)
    }

    @Test
    fun `linked to previous story applies to later sections`() {
        val selected = PrintHeaderFooterSelection.select(
            request(
                listOf(
                    content("default", sectionIndices = setOf(0), linkedToPrevious = true, text = "inherited")
                ),
                sectionIndex = 2
            )
        )
        assertEquals("inherited", selected?.text)
    }

    @Test
    fun `section without references inherits the nearest preceding section story`() {
        val selected = PrintHeaderFooterSelection.select(
            request(
                listOf(
                    content("default", sectionIndices = setOf(1), text = "s1"),
                    content("default", sectionIndices = setOf(2), text = "s2")
                ),
                sectionIndex = 3
            )
        )
        // Section 3 defines nothing: inherits from the nearest earlier section.
        assertEquals("s2", selected?.text)
    }

    @Test
    fun `explicit section reference beats inherited earlier story`() {
        val selected = PrintHeaderFooterSelection.select(
            request(
                listOf(
                    content("default", sectionIndices = setOf(1), text = "inherited"),
                    content("default", sectionIndices = setOf(3), text = "own")
                ),
                sectionIndex = 3
            )
        )
        assertEquals("own", selected?.text)
    }

    @Test
    fun `missing variant inherits that variant from the preceding section`() {
        val selected = PrintHeaderFooterSelection.select(
            request(
                listOf(
                    content("first", sectionIndices = setOf(1)),
                    content("default", sectionIndices = setOf(1)),
                    content("default", sectionIndices = setOf(2))
                ),
                sectionIndex = 2,
                isFirstPageOfSection = true,
                allowFirst = true
            )
        )
        // Section 2 has no `first` reference: it inherits section 1's first story.
        assertEquals("first", selected?.variant)
    }

    @Test
    fun `falls back to the only candidate when no variant matches`() {
        val selected = PrintHeaderFooterSelection.select(
            request(listOf(content("odd")), displayPageNumber = 2, allowEvenOdd = true)
        )
        assertEquals("odd", selected?.variant)
    }
}
