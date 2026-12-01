package com.tosin.docprocessor.domain.document

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Test

class DocumentMvpToolsTest {

    @Test
    fun `wordCount counts words characters and paragraphs`() {
        val elements = listOf(
            DocumentElement.Paragraph(id = "p1", spans = listOf(TextSpan("Hello world"))),
            DocumentElement.Paragraph(id = "p2", spans = listOf(TextSpan("Second  paragraph!")))
        )
        val stats = DocumentMvpTools.wordCount(elements)
        assertEquals(4, stats.words)
        assertEquals(2, stats.paragraphs)
        assertEquals(29, stats.characters)
        assertEquals(26, stats.charactersNoSpaces)
    }

    @Test
    fun `find and replaceAll locate and update matching spans`() {
        val elements = listOf(
            DocumentElement.Paragraph(id = "p1", spans = listOf(TextSpan("Foo bar foo")))
        )
        val matches = DocumentMvpTools.find(elements, "foo", ignoreCase = true)
        assertEquals(2, matches.size)

        val replaced = DocumentMvpTools.replaceAll(elements, "foo", "baz", ignoreCase = true)
        val text = (replaced[0] as DocumentElement.Paragraph).spans.joinToString("") { it.text }
        assertEquals("baz bar baz", text)
    }

    @Test
    fun `acceptAllChanges and rejectAllChanges resolve revisions`() {
        val elements = listOf(
            DocumentElement.Paragraph(
                id = "p1",
                spans = listOf(
                    TextSpan("keep ")
                )
            )
        )
        val accepted = (DocumentMvpTools.acceptAllChanges(elements)[0] as DocumentElement.Paragraph)
            .spans.joinToString("") { it.text }
        assertEquals("keep ", accepted)

        val rejected = (DocumentMvpTools.rejectAllChanges(elements)[0] as DocumentElement.Paragraph)
            .spans.joinToString("") { it.text }
        assertEquals("keep ", rejected)
    }
}
