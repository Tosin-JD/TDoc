package com.tosin.docprocessor.domain.layout

import com.tosin.docprocessor.domain.document.model.DocumentPosition
import com.tosin.docprocessor.domain.document.model.DocumentRevision
import com.tosin.docprocessor.domain.document.model.StableNodeId
import com.tosin.docprocessor.domain.model.layout.LayoutPageId
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.model.layout.PageModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * P4-T12: page identity must survive repagination. Page indices are
 * presentation order; `LayoutPageId.startPosition` is content identity.
 */
class PageAnchorPolicyTest {

    private fun position(block: String, offset: Int) = DocumentPosition(
        blockId = StableNodeId(block),
        utf16Offset = offset
    )

    private fun page(
        index: Int,
        block: String?,
        offset: Int = 0,
        section: Int = 0,
        stableKey: String = "page:$index"
    ) = PageModel(
        index = index,
        dimensions = PageDimensions.Default,
        elements = emptyList(),
        sectionIndex = section,
        stableKey = stableKey,
        layoutPageId = block?.let {
            LayoutPageId(
                documentRevision = DocumentRevision(1),
                sectionId = null,
                sectionIndex = section,
                startPosition = position(it, offset),
                endPosition = position(it, offset + 10),
                variantKey = "body"
            )
        }
    )

    @Test
    fun `anchor resolves to the same page when indices do not move`() {
        val pages = listOf(page(0, "b1"), page(1, "b2"), page(2, "b3"))
        val anchor = PageAnchorPolicy.anchorOf(pages[1])
        assertEquals(1, PageAnchorPolicy.resolveIndex(pages, anchor))
    }

    @Test
    fun `anchor follows content when an edit above shifts every index`() {
        val before = listOf(page(0, "b1"), page(1, "b2"), page(2, "b3"))
        val anchor = PageAnchorPolicy.anchorOf(before[2])

        // b1's edit pushed b2 onto page 2 and b3 onto page 3.
        val after = listOf(page(0, "b1"), page(1, "b1", 50), page(2, "b2"), page(3, "b3"))
        assertEquals(3, PageAnchorPolicy.resolveIndex(after, anchor))
    }

    @Test
    fun `anchor falls back to the page now containing the anchored block`() {
        val before = listOf(page(0, "b1"), page(1, "b2"), page(2, "b3"))
        // Anchor mid-block so neither page starts exactly at the offset.
        val anchor = PageAnchorPolicy.Anchor(
            sectionIndex = 0,
            blockId = "b2",
            utf16Offset = 40,
            fallbackKey = null
        )
        val after = listOf(page(0, "b1"), page(1, "b2", 10), page(2, "b2", 35), page(3, "b3"))
        assertEquals(2, PageAnchorPolicy.resolveIndex(after, anchor))
    }

    @Test
    fun `anchor with no rich page id falls back to the stable compose key`() {
        val before = listOf(page(0, "b1", stableKey = "k1"), page(1, null, stableKey = "k2"))
        val anchor = PageAnchorPolicy.anchorOf(before[1])
        assertEquals("k2", anchor?.fallbackKey)
        val after = listOf(
            page(0, "b1", stableKey = "k1"),
            page(1, "b1", 20, stableKey = "k1b"),
            page(2, null, stableKey = "k2")
        )
        assertEquals(2, PageAnchorPolicy.resolveIndex(after, anchor))
    }

    @Test
    fun `anchors stay inside their section`() {
        val pages = listOf(
            page(0, "b1", section = 0),
            page(1, "b2", section = 1)
        )
        // Same block id in a different section must not be picked.
        val anchor = PageAnchorPolicy.Anchor(0, "b1", 0, null)
        assertEquals(0, PageAnchorPolicy.resolveIndex(pages, anchor))
    }

    @Test
    fun `unknown anchor returns null so the caller keeps its index`() {
        val pages = listOf(page(0, "b1"))
        assertNull(PageAnchorPolicy.resolveIndex(pages, PageAnchorPolicy.Anchor(0, "gone", 0, null)))
        assertNull(PageAnchorPolicy.resolveIndex(emptyList(), PageAnchorPolicy.Anchor(0, "b1", 0, null)))
        assertNull(PageAnchorPolicy.resolveIndex(pages, null))
    }
}
