package com.tosin.docprocessor.domain.layout

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.HeaderFooterKind
import com.tosin.docprocessor.domain.document.model.HeaderFooterStory
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.HeaderFooterVariant
import com.tosin.docprocessor.domain.layout.LayoutDependencyGraph.InvalidationReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P4-T12: rich document diffs map to minimal layout invalidation plans.
 */
class RichLayoutInvalidatorTest {

    private val invalidator = RichLayoutInvalidator()

    private fun para(text: String) =
        BlockNode.Paragraph(inlines = listOf(InlineNode.Text(text)))

    private fun doc(vararg texts: String) = ParsedDocument(blocks = texts.map(::para))

    @Test
    fun `single text edit dirties only that block`() {
        val before = doc("a", "b", "c")
        val after = doc("a", "B", "c")
        val (diff, plan) = invalidator.invalidationPlan(before, after)

        assertEquals(1, diff.changedBlockIds.size)
        assertFalse(plan.fullRelayout)
        assertEquals(1, plan.dirtyBlockIds.size)
        // Suffix starts at the changed block's position (index 1).
        assertEquals(1, plan.suffixStartIndex)
    }

    @Test
    fun `inserted block invalidates from its position`() {
        val before = doc("a", "c")
        val after = doc("a", "b", "c")
        val (diff, plan) = invalidator.invalidationPlan(before, after)

        assertEquals(1, diff.addedBlockIds.size)
        assertFalse(plan.fullRelayout)
        assertEquals(1, plan.suffixStartIndex)
    }

    @Test
    fun `nested table cell edit surfaces as table change`() {
        fun tableDoc(text: String) = ParsedDocument(
            blocks = listOf(
                para("intro"),
                BlockNode.Table(
                    rows = listOf(
                        BlockNode.TableRow(
                            cells = listOf(BlockNode.TableCell(blocks = listOf(para(text))))
                        )
                    )
                )
            )
        )
        val (diff, plan) = invalidator.invalidationPlan(tableDoc("old"), tableDoc("new"))
        assertEquals(1, diff.changedBlockIds.size)
        assertFalse(plan.fullRelayout)
        assertEquals(1, plan.suffixStartIndex)
    }

    @Test
    fun `scoped story edit invalidates only its sections`() {
        fun storyDoc(storyText: String, sections: Set<Int>) = ParsedDocument(
            blocks = listOf(
                BlockNode.SectionBreak(com.tosin.docprocessor.domain.document.model.style.SectionStyle(index = 0)),
                para("s0"),
                BlockNode.SectionBreak(com.tosin.docprocessor.domain.document.model.style.SectionStyle(index = 1)),
                para("s1")
            ),
            headerFooters = listOf(
                HeaderFooterStory(
                    kind = HeaderFooterKind.HEADER,
                    variant = HeaderFooterVariant.DEFAULT,
                    sectionIndices = sections,
                    blocks = listOf(para(storyText))
                )
            )
        )

        // Dependency indexing assigns section = number of preceding
        // SectionBreaks: SB0->0, s0->1, SB1->1, s1->2. A story scoped to
        // section 2 therefore dirties only "s1" (top-level index 3).
        val before = storyDoc("h1", setOf(2))
        val after = storyDoc("h2", setOf(2))
        val (diff, plan) = invalidator.invalidationPlan(before, after)

        assertEquals(1, diff.changedStoryKeys.size)
        assertFalse(plan.fullRelayout)
        assertEquals(1, plan.dirtyBlockIds.size)
        val index = RichLayoutDependencies.build(after)
        assertEquals(3, index.orderedBlockIds.indexOf(plan.dirtyBlockIds.single()))
        assertEquals(3, plan.suffixStartIndex)
    }

    @Test
    fun `unscoped linked story edit requires full relayout`() {
        fun storyDoc(text: String) = ParsedDocument(
            blocks = listOf(para("body")),
            headerFooters = listOf(
                HeaderFooterStory(
                    kind = HeaderFooterKind.FOOTER,
                    variant = HeaderFooterVariant.DEFAULT,
                    sectionIndices = emptySet(),
                    blocks = listOf(para(text))
                )
            )
        )
        val (_, plan) = invalidator.invalidationPlan(storyDoc("f1"), storyDoc("f2"))
        assertTrue(plan.fullRelayout)
    }

    @Test
    fun `section style change invalidates its section`() {
        val before = ParsedDocument(
            blocks = listOf(
                BlockNode.SectionBreak(com.tosin.docprocessor.domain.document.model.style.SectionStyle(index = 0)),
                para("a"),
                BlockNode.SectionBreak(com.tosin.docprocessor.domain.document.model.style.SectionStyle(index = 1)),
                para("b")
            ),
            sections = listOf(
                com.tosin.docprocessor.domain.document.model.style.SectionStyle(index = 0),
                com.tosin.docprocessor.domain.document.model.style.SectionStyle(index = 1)
            )
        )
        val after = before.copy(
            sections = listOf(
                before.sections[0],
                before.sections[1].copy(pageNumberStart = 5)
            )
        )
        val (diff, plan) = invalidator.invalidationPlan(before, after)
        assertEquals(setOf(1), diff.changedSectionIndices)
        assertFalse(plan.fullRelayout)
        // Section counter: SB0->0, s0->1, SB1->1, s1->2; section 1 blocks
        // start at top-level index 1.
        assertEquals(1, plan.suffixStartIndex)
    }

    @Test
    fun `style catalogue change forces full relayout`() {
        val before = doc("a")
        val after = before.copy(
            styles = before.styles.copy(
                paragraphStyles = mapOf("p" to com.tosin.docprocessor.domain.document.model.style.ParagraphStyle())
            )
        )
        val (diff, plan) = invalidator.invalidationPlan(before, after)
        assertTrue(diff.stylesChanged)
        assertTrue(plan.fullRelayout)
    }

    @Test
    fun `identical documents produce empty plan`() {
        val doc = doc("a", "b")
        val (diff, plan) = invalidator.invalidationPlan(doc, doc)
        assertFalse(diff.hasChanges)
        assertTrue(plan.dirtyBlockIds.isEmpty())
        assertFalse(plan.fullRelayout)
    }

    @Test
    fun `story key round-trips through dependencies`() {
        val story = HeaderFooterStory(
            kind = HeaderFooterKind.HEADER,
            variant = HeaderFooterVariant.FIRST,
            sectionIndices = setOf(0),
            blocks = listOf(para("h"))
        )
        val doc = ParsedDocument(blocks = listOf(para("b")), headerFooters = listOf(story))
        val index = RichLayoutDependencies.build(doc)
        assertEquals(setOf(0), index.storySections[RichLayoutDependencies.storyKey(story)])
    }
}
