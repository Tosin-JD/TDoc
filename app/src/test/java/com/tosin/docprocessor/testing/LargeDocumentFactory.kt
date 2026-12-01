package com.tosin.docprocessor.testing

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement

/**
 * Deterministic large-document generator for stress tests.
 *
 * Content is seeded by index rather than random so failures are reproducible
 * and snapshots can be compared across runs.
 */
object LargeDocumentFactory {

    fun paragraphs(
        count: Int,
        prefix: String = "stress",
        wordsPerParagraph: Int = 12
    ): DocumentData = DocumentData(
        id = "large-$prefix-$count",
        filename = "$prefix-$count.doc",
        content = (0 until count).map { index ->
            DocumentElement.Paragraph(
                id = "$prefix-$index",
                spans = listOf(TextSpan(line(index, wordsPerParagraph)))
            )
        }
    )

    fun withFaults(
        source: DocumentData,
        missingImageIndexes: Set<Int> = emptySet(),
        emptyParagraphIndexes: Set<Int> = emptySet()
    ): DocumentData = source.copy(
        content = source.content.mapIndexed { index, element ->
            when {
                index in emptyParagraphIndexes && element is DocumentElement.Paragraph ->
                    element.copy(spans = listOf(TextSpan("")))
                index in missingImageIndexes -> DocumentElement.Image(
                    id = "missing-image-$index",
                    sourceUri = "file:///missing/$index.png",
                    altText = null
                )
                else -> element
            }
        }
    )

    private fun line(index: Int, words: Int): String =
        (0 until words).joinToString(" ") { word -> "p${index}w${word}" }
}
