package com.tosin.docprocessor.domain.style

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.StyleCatalogue
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StyleAliasMutationTest {

    private fun paragraph(id: String, text: String = "body") = DocumentElement.Paragraph(
        id = id,
        spans = listOf(TextSpan(text = text))
    )

    /** Mirrors the RTF catalogue shape: each style is keyed by id and by name. */
    private fun rtfLikeCatalogue(): StyleCatalogue {
        val style = ParagraphStyle(styleId = "3", styleName = "Body Text", basedOn = "Normal")
        val character = TextStyle(
            characterStyleId = "5",
            characterStyleName = "Emphasis",
            italic = true
        )
        return StyleCatalogue(
            paragraphStyles = mapOf(
                "Normal" to ParagraphStyle(styleId = "Normal", styleName = "Normal"),
                "3" to style,
                "Body Text" to style
            ),
            textStyles = mapOf("5" to character, "Emphasis" to character)
        )
    }

    @Test
    fun `deleting a paragraph style removes every aliased key`() {
        val (catalogue, elements) = StyleDeletionPolicy.deleteParagraphStyle(
            rtfLikeCatalogue(),
            listOf(paragraph("p1").copy(style = paragraph("p1").style.copy(styleId = "3"))),
            "3"
        )

        assertEquals(setOf("Normal"), catalogue.paragraphStyles.keys)
        assertEquals("Normal", (elements.single() as DocumentElement.Paragraph).style.styleId)
    }

    @Test
    fun `deleting a character style removes every aliased key and clears spans`() {
        val styled = paragraph("p1").copy(
            spans = listOf(
                TextSpan(text = "hi", characterStyleId = "5", characterStyleName = "Emphasis")
            )
        )

        val (catalogue, elements) = StyleDeletionPolicy.deleteCharacterStyle(
            rtfLikeCatalogue(), listOf(styled), "5"
        )

        assertTrue(catalogue.textStyles.isEmpty())
        val spans = (elements.single() as DocumentElement.Paragraph).spans
        assertEquals(1, spans.size)
    }

    @Test
    fun `renaming a paragraph style replaces aliases instead of duplicating`() {
        val (catalogue, elements) = StyleRenamePolicy.renameParagraphStyle(
            rtfLikeCatalogue(),
            listOf(paragraph("p1").copy(style = paragraph("p1").style.copy(styleId = "3"))),
            "3",
            "Body Copy"
        )

        val matching = catalogue.paragraphStyles.values.filter { it.styleName == "Body Copy" }
        assertEquals(1, matching.size)
        assertTrue(catalogue.paragraphStyles.keys.none { it == "Body Text" })
        assertEquals(
            "Body Copy",
            (elements.single() as DocumentElement.Paragraph).style.styleName
        )
    }

    @Test
    fun `renaming a character style leaves a single entry`() {
        val styled = paragraph("p1").copy(
            spans = listOf(TextSpan(text = "hi", characterStyleId = "5"))
        )

        val (catalogue, elements) = StyleRenamePolicy.renameCharacterStyle(
            rtfLikeCatalogue(), listOf(styled), "5", "Accent"
        )

        assertEquals(1, catalogue.textStyles.size)
        assertEquals("Accent", catalogue.textStyles.values.single().characterStyleName)
        assertEquals(
            "Accent",
            (elements.single() as DocumentElement.Paragraph).spans.single().characterStyleName
        )
    }

    @Test
    fun `built in styles are never deleted`() {
        val catalogue = StyleCatalogue(
            paragraphStyles = mapOf(
                "Normal" to ParagraphStyle(styleId = "Normal", styleName = "Normal")
            )
        )

        val (updated, elements) = StyleDeletionPolicy.deleteParagraphStyle(
            catalogue, listOf(paragraph("p1")), "Normal"
        )

        assertFalse(updated.paragraphStyles.isEmpty())
        assertEquals(1, elements.size)
    }
}
