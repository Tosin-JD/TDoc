package com.tosin.docprocessor.domain.document

import com.tosin.docprocessor.data.parser.internal.models.HeaderFooterKind
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.HeaderFooterStory
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.style.HeaderFooterVariant
import com.tosin.docprocessor.domain.document.model.style.PageNumberFormat
import com.tosin.docprocessor.domain.editor.HeaderFooterEditPolicy
import com.tosin.docprocessor.domain.editor.HeaderFooterStoryResolver
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM tests for header/footer story editing, story resolution, linking and
 * page-number formatting.
 */
class HeaderFooterCachedFieldPolicyTest {

    private fun paragraph(text: String) = BlockNode.Paragraph(
        inlines = listOf(InlineNode.Text(text))
    )

    // --- PageNumberFormatter (WF-K10) ---

    @Test
    fun `page number formatter covers decimal letters and roman`() {
        assertEquals("42", PageNumberFormatter.format(42, PageNumberFormat.DECIMAL))
        assertEquals("z", PageNumberFormatter.format(26, PageNumberFormat.LOWER_LETTER))
        assertEquals("aa", PageNumberFormatter.format(27, PageNumberFormat.LOWER_LETTER))
        assertEquals("IV", PageNumberFormatter.format(4, PageNumberFormat.UPPER_ROMAN))
        assertEquals("ix", PageNumberFormatter.format(9, PageNumberFormat.LOWER_ROMAN))
        assertEquals("MMXXVI", PageNumberFormatter.format(2026, PageNumberFormat.UPPER_ROMAN))
    }

    // --- HeaderFooterEditPolicy (WF-K4–K7) ---

    private fun hfElement(
        kind: HeaderFooterKind,
        variant: String,
        text: String,
        section: Int? = null
    ) = DocumentElement.HeaderFooter(
        content = com.tosin.docprocessor.data.parser.internal.models
            .HeaderFooterContent(
                kind = kind,
                variant = variant,
                sectionIndices = section?.let { setOf(it) } ?: emptySet(),
                text = text,
                spans = listOf(TextSpan(text)),
                paragraphCount = 1,
                tableCount = 0
            )
    )

    @Test
    fun `addStory clones the default story for a new variant`() {
        val elements = listOf(hfElement(HeaderFooterKind.FOOTER, "default", "footer"))
        val updated = HeaderFooterEditPolicy.addStory(
            elements,
            HeaderFooterEditPolicy.StoryKey(
                HeaderFooterKind.FOOTER,
                "first",
                sectionIndex = 0
            )
        )
        assertEquals(2, updated.size)
        val added = HeaderFooterEditPolicy.storiesOf(updated)
            .first { it.key.variant == "first" }
        assertEquals("footer", added.text)
        assertEquals(setOf(0), added.key.sectionIndex?.let { setOf(it) })
    }

    @Test
    fun `link and unlink round-trip a section story`() {
        var elements: List<DocumentElement> = listOf(
            hfElement(HeaderFooterKind.HEADER, "default", "doc"),
            hfElement(HeaderFooterKind.HEADER, "default", "sec1", section = 1)
        )
        val key = HeaderFooterEditPolicy.StoryKey(
            HeaderFooterKind.HEADER, "default", sectionIndex = 1
        )
        // keepForUndo marks the story linked instead of removing it.
        elements = HeaderFooterEditPolicy.link(elements, key, keepForUndo = true)
        assertTrue(
            HeaderFooterEditPolicy.storiesOf(elements)
                .first { it.key.sectionIndex == 1 }.linkedToPrevious
        )
        // Default link removes the override entirely.
        elements = HeaderFooterEditPolicy.link(elements, key)
        assertTrue(
            HeaderFooterEditPolicy.storiesOf(elements)
                .none { it.key.sectionIndex == 1 }
        )
        // Unlink clones the inherited story back as an unlinked override.
        elements = HeaderFooterEditPolicy.unlink(elements, key)
        val story = HeaderFooterEditPolicy.storiesOf(elements)
            .first { it.key.sectionIndex == 1 }
        assertTrue(!story.linkedToPrevious)
        assertEquals("doc", story.text)
    }

    @Test
    fun `removeStory drops only the matching variant`() {
        val elements = listOf(
            hfElement(HeaderFooterKind.HEADER, "default", "a"),
            hfElement(HeaderFooterKind.HEADER, "first", "b")
        )
        val updated = HeaderFooterEditPolicy.removeStory(
            elements,
            HeaderFooterEditPolicy.StoryKey(HeaderFooterKind.HEADER, "first")
        )
        assertEquals(1, updated.size)
        assertEquals("a", (updated[0] as DocumentElement.HeaderFooter).content.text)
    }

    // --- HeaderFooterStoryResolver (WF-K7) ---

    @Test
    fun `resolver prefers exact section then walks previous then default`() {
        val kind = com.tosin.docprocessor.domain.document.model.HeaderFooterKind.HEADER
        val stories = listOf(
            HeaderFooterStory(
                kind, HeaderFooterVariant.DEFAULT,
                listOf(paragraph("default"))
            ),
            HeaderFooterStory(
                kind, HeaderFooterVariant.DEFAULT,
                listOf(paragraph("sec0")), sectionIndices = setOf(0)
            ),
            HeaderFooterStory(
                kind, HeaderFooterVariant.DEFAULT,
                listOf(paragraph("sec2")), sectionIndices = setOf(2)
            )
        )
        assertEquals(
            "sec2",
            HeaderFooterStoryResolver.select(
                stories, kind, HeaderFooterVariant.DEFAULT, 2
            )?.let { HeaderFooterFieldsPolicy.storyText(it.blocks) }
        )
        // Section 1 inherits the nearest previous scoped story (section 0).
        assertEquals(
            "sec0",
            HeaderFooterStoryResolver.select(
                stories, kind, HeaderFooterVariant.DEFAULT, 1
            )?.let { HeaderFooterFieldsPolicy.storyText(it.blocks) }
        )
        // Section 5 inherits the nearest previous scoped story (section 2).
        assertEquals(
            "sec2",
            HeaderFooterStoryResolver.select(
                stories, kind, HeaderFooterVariant.DEFAULT, 5
            )?.let { HeaderFooterFieldsPolicy.storyText(it.blocks) }
        )
        // With no earlier scoped story the unscoped default wins.
        val sparse = listOf(
            HeaderFooterStory(
                kind, HeaderFooterVariant.DEFAULT, listOf(paragraph("default"))
            ),
            HeaderFooterStory(
                kind, HeaderFooterVariant.DEFAULT, listOf(paragraph("sec2")),
                sectionIndices = setOf(2)
            )
        )
        assertEquals(
            "default",
            HeaderFooterStoryResolver.select(
                sparse, kind, HeaderFooterVariant.DEFAULT, 1
            )?.let { HeaderFooterFieldsPolicy.storyText(it.blocks) }
        )
    }
}
