package com.tosin.docprocessor.domain.layout

import com.tosin.docprocessor.domain.layout.LayoutDependencyGraph.InvalidationPlan
import com.tosin.docprocessor.domain.model.DocumentElement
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
}
