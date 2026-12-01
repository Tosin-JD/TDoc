package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle
import com.tosin.docprocessor.domain.model.DocumentElement

/** Paragraph-like blocks that accept paragraph formatting (WF-E14). */
object ParagraphSelectionPolicy {

    fun isFormattable(element: DocumentElement): Boolean =
        element is DocumentElement.Paragraph || element is DocumentElement.SectionHeader

    fun styleOf(element: DocumentElement): ParagraphStyle? = when (element) {
        is DocumentElement.Paragraph -> element.style
        is DocumentElement.SectionHeader -> element.style
        else -> null
    }

    fun withStyle(element: DocumentElement, style: ParagraphStyle): DocumentElement = when (element) {
        is DocumentElement.Paragraph -> element.copy(style = style)
        is DocumentElement.SectionHeader -> element.copy(style = style)
        else -> element
    }

    /** Indices of paragraphs/headings touched by [selection]; collapsed caret targets one block. */
    fun affectedIndices(
        elements: List<DocumentElement>,
        selection: DocumentSelection?,
        fallbackElementId: String? = null
    ): Set<Int> {
        val ids = when (selection) {
            is DocumentSelection.Range -> listOf(selection.elementId)
            is DocumentSelection.Parts -> selection.parts.map { it.elementId }
            null -> listOfNotNull(fallbackElementId)
        }.toSet()
        return elements.indices.filter { elements[it].id in ids && isFormattable(elements[it]) }.toSet()
    }
}
