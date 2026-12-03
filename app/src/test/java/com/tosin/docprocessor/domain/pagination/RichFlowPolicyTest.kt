package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.pagination.RichFlowPolicy.Atomic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P4-T05 golden scenarios for the rich paragraph flow policy: keep-with-next,
 * keep-lines, widow/orphan control, page-break-before and forced breaks.
 */
class RichFlowPolicyTest {

    private fun para(id: String, lines: Int, vararg flags: Pair<String, Boolean> = emptyArray()) =
        RichFlowPolicy.Paragraph(
            blockId = id,
            height = lines,
            keepNext = flags.any { it.first == "keepNext" && it.second },
            keepLines = flags.any { it.first == "keepLines" && it.second },
            pageBreakBefore = flags.any { it.first == "pageBreakBefore" && it.second },
            widowControl = flags.none { it.first == "widowControl" && it.second == false }
        )

    private fun pageLines(page: RichFlowPolicy.RichFlowPage) = page.lineCount

    @Test
    fun `paragraphs fill pages greedily`() {
        val pages = RichFlowPolicy.paginate(
            units = listOf(para("a", 4), para("b", 4), para("c", 4)),
            linesPerPage = 8
        )
        assertEquals(2, pages.size)
        assertEquals(listOf("a", "b"), pages[0].fragments.map { it.blockId })
        assertEquals(listOf("c"), pages[1].fragments.map { it.blockId })
        assertTrue(pageLines(pages[0]) <= 8)
    }

    @Test
    fun `oversized paragraph splits at legal widow-safe line`() {
        // h=10, cap=6: legal splits need >=2 lines each side -> take in [2,8];
        // largest take <= 6 is 6? right=4>=2 ok, take=6 left=6>=2 -> break at 6.
        val pages = RichFlowPolicy.paginate(
            units = listOf(para("big", 10)),
            linesPerPage = 6
        )
        assertEquals(2, pages.size)
        assertEquals(6, pages[0].fragments.single().endLine)
        assertEquals(4, pages[1].fragments.single().lineCount)
    }

    @Test
    fun `widow control prevents single trailing line`() {
        // P1 takes 4 of 5 lines; P2 (h=5) can only place 1 line -> illegal
        // (left=1 < minBefore=2), so P2 moves wholly to page 2.
        val pages = RichFlowPolicy.paginate(
            units = listOf(para("p1", 4), para("p2", 5)),
            linesPerPage = 5
        )
        assertEquals(2, pages.size)
        assertEquals(listOf("p1"), pages[0].fragments.map { it.blockId })
        assertEquals(listOf("p2"), pages[1].fragments.map { it.blockId })
    }

    @Test
    fun `orphan control prevents single leading line`() {
        // P1 h=4 leaves 1 line on page 1; splitting P2 there would leave a
        // single leading line (orphan), so P2 starts fresh on page 2 and
        // splits 5+4 across pages 2-3.
        val pages = RichFlowPolicy.paginate(
            units = listOf(para("p1", 4), para("p2", 9)),
            linesPerPage = 5
        )
        assertEquals(3, pages.size)
        assertEquals(listOf("p1"), pages[0].fragments.map { it.blockId })
        val p2a = pages[1].fragments.single { it.blockId == "p2" }
        assertEquals(0, p2a.startLine)
        assertTrue(p2a.lineCount >= 2)
        assertEquals(13, pages.sumOf { page -> page.fragments.sumOf { it.lineCount } })
    }

    @Test
    fun `keepNext paragraph is not stranded at page bottom`() {
        // Filler h=4, heading keepNext h=1, body h=8, cap=5.
        // Without keepNext the heading would end page 1 alone; the policy must
        // push the break before the heading.
        val pages = RichFlowPolicy.paginate(
            units = listOf(
                para("fill", 4),
                para("head", 1, "keepNext" to true),
                para("body", 8)
            ),
            linesPerPage = 5
        )
        // Body (8 lines) cannot finish on page 2, so it continues on page 3;
        // keepNext is still satisfied because the heading shares page 2.
        assertEquals(3, pages.size)
        assertEquals(listOf("fill"), pages[0].fragments.map { it.blockId })
        // Heading shares page 2 with the start of the body.
        assertEquals("head", pages[1].fragments.first().blockId)
        assertEquals("body", pages[1].fragments[1].blockId)
    }

    @Test
    fun `keepNext chain keeps heading group together`() {
        val pages = RichFlowPolicy.paginate(
            units = listOf(
                para("fill", 4),
                para("h1", 1, "keepNext" to true),
                para("h2", 1, "keepNext" to true),
                para("body", 6)
            ),
            linesPerPage = 5
        )
        // h1+h2+body = 8 lines > 5, so the body continues onto page 3 while
        // the heading pair stays together on page 2.
        assertEquals(3, pages.size)
        assertEquals(listOf("fill"), pages[0].fragments.map { it.blockId })
        assertEquals(
            listOf("h1", "h2", "body"),
            pages[1].fragments.map { it.blockId }
        )
    }

    @Test
    fun `keepLines paragraph moves whole to next page`() {
        // P1 h=3 leaves 2 lines; P2 h=4 keepLines cannot split -> page 2.
        val pages = RichFlowPolicy.paginate(
            units = listOf(
                para("p1", 3),
                para("p2", 4, "keepLines" to true)
            ),
            linesPerPage = 5
        )
        assertEquals(2, pages.size)
        assertEquals(listOf("p1"), pages[0].fragments.map { it.blockId })
        assertEquals(4, pages[1].fragments.single().lineCount)
    }

    @Test
    fun `keepLines paragraph taller than page still splits`() {
        val pages = RichFlowPolicy.paginate(
            units = listOf(para("big", 8, "keepLines" to true)),
            linesPerPage = 5
        )
        assertTrue(pages.size >= 2)
        assertEquals(8, pages.sumOf { page -> page.fragments.sumOf { it.lineCount } })
    }

    @Test
    fun `pageBreakBefore forces a new page`() {
        val pages = RichFlowPolicy.paginate(
            units = listOf(
                para("a", 2),
                para("b", 2, "pageBreakBefore" to true),
                para("c", 2)
            ),
            linesPerPage = 10
        )
        assertEquals(2, pages.size)
        assertEquals(listOf("a"), pages[0].fragments.map { it.blockId })
        assertEquals(listOf("b", "c"), pages[1].fragments.map { it.blockId })
    }

    @Test
    fun `forced break partitions the flow`() {
        val pages = RichFlowPolicy.paginate(
            units = listOf(
                para("a", 3),
                RichFlowPolicy.ForcedBreak("brk"),
                para("b", 3)
            ),
            linesPerPage = 10
        )
        assertEquals(2, pages.size)
        assertEquals(listOf("a"), pages[0].fragments.map { it.blockId })
        assertEquals(listOf("b"), pages[1].fragments.map { it.blockId })
    }

    @Test
    fun `atomic units never split and overflow alone when oversized`() {
        val pages = RichFlowPolicy.paginate(
            units = listOf(
                Atomic("img", 3),
                Atomic("huge", 12),
                para("after", 2)
            ),
            linesPerPage = 5
        )
        // img(3) can't share with huge(12>5) -> page1 img; page2 huge alone;
        // page3 'after'.
        assertEquals(3, pages.size)
        assertEquals("img", pages[0].fragments.single().blockId)
        assertEquals("huge", pages[1].fragments.single().blockId)
        assertEquals(12, pages[1].fragments.single().lineCount)
        assertEquals("after", pages[2].fragments.single().blockId)
    }

    @Test
    fun `mixed document conserves every line`() {
        val units = listOf(
            para("h", 1, "keepNext" to true),
            para("p1", 7),
            Atomic("table", 4),
            para("p2", 6, "keepLines" to true),
            para("p3", 3, "pageBreakBefore" to true),
            RichFlowPolicy.ForcedBreak("sec"),
            para("p4", 5)
        )
        val pages = RichFlowPolicy.paginate(units, linesPerPage = 8)
        val total = units.filter { it !is RichFlowPolicy.ForcedBreak }
            .sumOf { it.height }
        val laidOut = pages.sumOf { page -> page.fragments.sumOf { it.lineCount } }
        assertEquals(total, laidOut)
        // No page exceeds capacity except pages containing an oversized unit.
        pages.forEach { page ->
            val oversized = page.fragments.any {
                it.isAtomic && it.lineCount > 8
            }
            if (!oversized) assertTrue(page.lineCount <= 8)
        }
        // keepNext heading never ends a page while a following unit exists.
        val headPages = pages.filter { page ->
            page.fragments.lastOrNull()?.blockId == "h"
        }
        assertTrue(headPages.isEmpty())
    }
}
