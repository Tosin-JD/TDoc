package com.tosin.docprocessor.domain.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutDependencyGraphTest {

    private val graph = LayoutDependencyGraph()
    private val b1 = "b1"
    private val b2 = "b2"
    private val b3 = "b3"
    private val blocks = listOf(b1, b2, b3)

    @Test
    fun `text edit invalidates only edited block and suffix`() {
        val plan = graph.computeInvalidation(
            orderedBlockIds = blocks,
            reason = LayoutDependencyGraph.InvalidationReason.TextEdit(b2)
        )
        assertEquals(setOf(b2), plan.dirtyBlockIds)
        assertEquals(1, plan.suffixStartIndex)
        assertFalse(plan.fullRelayout)
    }

    @Test
    fun `structure edit invalidates affected blocks from earliest index`() {
        val plan = graph.computeInvalidation(
            orderedBlockIds = blocks,
            reason = LayoutDependencyGraph.InvalidationReason.StructureEdit(setOf(b2, b3))
        )
        assertEquals(setOf(b2, b3), plan.dirtyBlockIds)
        assertEquals(1, plan.suffixStartIndex)
        assertFalse(plan.fullRelayout)
    }

    @Test
    fun `section edit invalidates section blocks and suffix`() {
        val plan = graph.computeInvalidation(
            orderedBlockIds = blocks,
            blockSections = mapOf(b1 to 0, b2 to 1, b3 to 1),
            reason = LayoutDependencyGraph.InvalidationReason.SectionEdit(1)
        )
        assertEquals(setOf(b2, b3), plan.dirtyBlockIds)
        assertEquals(1, plan.suffixStartIndex)
        assertFalse(plan.fullRelayout)
    }

    @Test
    fun `numbering edit invalidates list blocks and suffix`() {
        val plan = graph.computeInvalidation(
            orderedBlockIds = blocks,
            blockListIds = mapOf(b1 to "list-a", b2 to "list-b", b3 to "list-b"),
            reason = LayoutDependencyGraph.InvalidationReason.NumberingEdit("list-b")
        )
        assertEquals(setOf(b2, b3), plan.dirtyBlockIds)
        assertEquals(1, plan.suffixStartIndex)
        assertFalse(plan.fullRelayout)
    }

    @Test
    fun `header footer and theme edits trigger full relayout`() {
        val hfPlan = graph.computeInvalidation(
            orderedBlockIds = blocks,
            reason = LayoutDependencyGraph.InvalidationReason.HeaderFooterEdit("header-1")
        )
        assertTrue(hfPlan.fullRelayout)
        assertEquals(0, hfPlan.suffixStartIndex)

        val themePlan = graph.computeInvalidation(
            orderedBlockIds = blocks,
            reason = LayoutDependencyGraph.InvalidationReason.ThemeOrStyleEdit
        )
        assertTrue(themePlan.fullRelayout)
        assertEquals(0, themePlan.suffixStartIndex)
    }
}
