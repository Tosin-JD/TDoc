package com.tosin.docprocessor.domain.style

import com.tosin.docprocessor.data.parser.internal.models.ParagraphAlignment
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.StyleCatalogue
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NextParagraphStylePolicyTest {

    @Test
    fun `heading split with explicit next resolves to normal body paragraph`() {
        val catalogue = StyleCatalogue(
            paragraphStyles = mapOf(
                "Heading1" to ParagraphStyle(
                    styleId = "Heading1",
                    styleName = "Heading 1",
                    outlineLevel = 0,
                    next = "Normal"
                ),
                "Normal" to ParagraphStyle(styleId = "Normal", styleName = "Normal")
            )
        )
        val header = DocumentElement.SectionHeader(
            id = "h1",
            text = "Title",
            level = 1,
            style = com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle(
                styleId = "Heading1",
                styleName = "Heading 1",
                isHeading = true,
                headingLevel = 1,
                outlineLevel = 0
            )
        )

        val resolved = NextParagraphStylePolicy.resolveAfterSectionHeader(header, catalogue)

        assertNotNull(resolved)
        assertTrue(resolved!!.producesBodyParagraph)
        assertEquals("Normal", resolved.style.styleId)
        assertFalse(resolved.style.isHeading)
    }

    @Test
    fun `heading split without explicit next defaults to normal body paragraph`() {
        val catalogue = StyleCatalogue(
            paragraphStyles = mapOf(
                "Heading2" to ParagraphStyle(
                    styleId = "Heading2",
                    styleName = "Heading 2",
                    outlineLevel = 1
                ),
                "Normal" to ParagraphStyle(styleId = "Normal", styleName = "Normal")
            )
        )
        val header = DocumentElement.SectionHeader(
            id = "h2",
            text = "Sub",
            level = 2,
            style = com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle(
                styleId = "Heading2",
                styleName = "Heading 2",
                isHeading = true,
                headingLevel = 2,
                outlineLevel = 1
            )
        )

        val resolved = NextParagraphStylePolicy.resolveAfterSectionHeader(header, catalogue)

        assertNotNull(resolved)
        assertTrue(resolved!!.producesBodyParagraph)
        assertEquals("Normal", resolved.style.styleId)
    }

    @Test
    fun `paragraph split uses named next style when defined`() {
        val catalogue = StyleCatalogue(
            paragraphStyles = mapOf(
                "Title" to ParagraphStyle(
                    styleId = "Title",
                    styleName = "Title",
                    next = "Subtitle"
                ),
                "Subtitle" to ParagraphStyle(
                    styleId = "Subtitle",
                    styleName = "Subtitle",
                    spaceBeforePoints = 6.0
                )
            )
        )
        val paragraph = DocumentElement.Paragraph(
            id = "p1",
            spans = listOf(TextSpan("Hello")),
            style = com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle(
                styleId = "Title",
                styleName = "Title",
                alignment = ParagraphAlignment.CENTER
            )
        )

        val resolved = NextParagraphStylePolicy.resolveAfterParagraph(paragraph, catalogue)

        assertNotNull(resolved)
        assertEquals("Subtitle", resolved!!.style.styleId)
        // Subtitle is a non-heading/body style, so a split target is a body paragraph.
        assertTrue(resolved.producesBodyParagraph)
    }
}
