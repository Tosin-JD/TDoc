package com.tosin.docprocessor.testing

import com.tosin.docprocessor.data.parser.internal.models.SectionProperties
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement

/** Deterministic, Android-free fixtures for pagination goldens and stress tests. */
object PaginationFixtures {

    fun paragraphs(count: Int, prefix: String = "p"): DocumentData = DocumentData(
        content = (0 until count).map { index ->
            DocumentElement.Paragraph(
                id = "$prefix-$index",
                spans = listOf(TextSpan("Paragraph $index"))
            )
        }
    )

    fun withSectionBreak(): DocumentData = DocumentData(
        content = listOf(
            DocumentElement.Section(properties = SectionProperties(sectionIndex = 0, source = "golden")),
            DocumentElement.Paragraph(id = "s0-a", spans = listOf(TextSpan("First section"))),
            DocumentElement.Section(
                properties = SectionProperties(sectionIndex = 1, source = "golden", type = "newPage")
            ),
            DocumentElement.Paragraph(id = "s1-a", spans = listOf(TextSpan("Second section")))
        )
    )

    fun editedTail(source: DocumentData, index: Int, replacement: String): DocumentData {
        val content = source.content.toMutableList()
        val target = content[index] as DocumentElement.Paragraph
        content[index] = target.copy(spans = listOf(TextSpan(replacement)))
        return source.copy(content = content)
    }
}
