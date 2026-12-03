package com.tosin.docprocessor.domain.layout

import com.tosin.docprocessor.domain.layout.LayoutDependencyGraph.InvalidationPlan
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.model.layout.PageModel
import com.tosin.docprocessor.domain.model.layout.PositionedElement
import com.tosin.docprocessor.domain.document.model.DocumentRevision
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RichLayoutPlanMapperTest {

    private fun paragraph(id: String) = DocumentElement.Paragraph(
        id = id,
        spans = listOf(com.tosin.docprocessor.data.parser.internal.models.TextSpan("text"))
    )

    @Test
    fun `single dirty block maps to its flat projection index`() {
        val elements = listOf(paragraph("a"), paragraph("b"), paragraph("c"))
        val plan = InvalidationPlan(
            dirtyBlockIds = setOf("b"),
            suffixStartIndex = 1,
            fullRelayout = false
        )

        val mapped = RichLayoutPlanMapper.map(plan, elements)

        assertFalse(mapped.fullRelayout)
        assertEquals(1, mapped.changedElementIndex)
    }

    @Test
    fun `missing dirty block falls back to full relayout`() {
        val elements = listOf(paragraph("a"), paragraph("b"))
        val plan = InvalidationPlan(
            dirtyBlockIds = setOf("table-not-projected"),
            suffixStartIndex = 0,
            fullRelayout = false
        )

        val mapped = RichLayoutPlanMapper.map(plan, elements)

        assertTrue(mapped.fullRelayout)
        assertNull(mapped.changedElementIndex)
    }

    @Test
    fun `full relayout plan is preserved`() {
        val mapped = RichLayoutPlanMapper.map(
            InvalidationPlan(emptySet(), suffixStartIndex = 0, fullRelayout = true),
            listOf(paragraph("a"))
        )

        assertTrue(mapped.fullRelayout)
    }

    @Test
    fun `no plan leaves pagination hint untouched`() {
        val mapped = RichLayoutPlanMapper.map(null, listOf(paragraph("a")))
        assertFalse(mapped.fullRelayout)
        assertNull(mapped.changedElementIndex)
    }

    @Test
    fun `projection emits authoritative rich fragments from live pages`() {
        val document = ParsedDocument(
            blocks = listOf(
                com.tosin.docprocessor.domain.document.model.BlockNode.Paragraph(
                    inlines = listOf(
                        com.tosin.docprocessor.domain.document.model.InlineNode.Text("hello world")
                    )
                )
            )
        )
        val id = com.tosin.docprocessor.domain.document.model.StableNodeId("p1")
        val element = paragraph(id.value).copy(
            spans = listOf(
                com.tosin.docprocessor.data.parser.internal.models.TextSpan("hello world")
            )
        )
        val positioned = PositionedElement(
            elementId = id.value,
            element = element,
            pageIndex = 0,
            bounds = android.graphics.RectF(0f, 0f, 100f, 20f),
            logicalElementId = id.value,
            charStart = 0,
            charEnd = element.spans.sumOf { it.text.length }
        )
        val page = PageModel(
            index = 0,
            dimensions = PageDimensions.Default,
            elements = listOf(positioned)
        )

        val snapshot = DocumentLayoutProjection.snapshot(
            document = document,
            pages = listOf(page),
            revision = DocumentRevision(3),
            widthKey = 612,
            fontScaleKey = 1000
        )

        assertEquals(1, snapshot.fragments.size)
        assertEquals(id.value, snapshot.fragments.single().blockId)
        assertEquals(0, snapshot.fragments.single().modelStart.utf16Offset)
        assertEquals(11, snapshot.fragments.single().modelEnd.utf16Offset)
    }
}
