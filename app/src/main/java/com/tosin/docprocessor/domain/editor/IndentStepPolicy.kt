package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.ParagraphIndentation
import com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle
import com.tosin.docprocessor.domain.formatting.BidiPolicy
import com.tosin.docprocessor.domain.formatting.ParagraphFormatUnits
import com.tosin.docprocessor.domain.model.DocumentElement

/** Increase/decrease indent step policy (WF-E17). */
object IndentStepPolicy {

    /** Applies [deltaTwips] to the paragraph start edge; positive indents, negative outdents. */
    fun step(style: ParagraphStyle, deltaTwips: Int, rtl: Boolean): ParagraphStyle {
        val current = if (rtl) style.indentation.right else style.indentation.left
        val next = ((current ?: 0) + deltaTwips).coerceAtLeast(0)
        val indent = if (rtl) {
            style.indentation.copy(right = next)
        } else {
            style.indentation.copy(left = next)
        }
        return style.copy(indentation = indent)
    }

    fun canDecrease(elements: List<DocumentElement>, indices: Set<Int>): Boolean =
        indices.any { index ->
            val element = elements.getOrNull(index) ?: return@any false
            val style = ParagraphSelectionPolicy.styleOf(element) ?: return@any false
            val text = when (element) {
                is DocumentElement.Paragraph -> TextSpanPolicy.text(element.spans)
                is DocumentElement.SectionHeader -> element.text
                else -> ""
            }
            val rtl = BidiPolicy.resolve(style.direction, text) == BidiPolicy.TextDirection.RTL
            val startIndent = if (rtl) style.indentation.right else style.indentation.left
            (startIndent ?: 0) > 0
        }

    fun stepAll(
        elements: List<DocumentElement>,
        indices: Set<Int>,
        deltaTwips: Int
    ): List<DocumentElement> {
        if (indices.isEmpty()) return elements
        return elements.mapIndexed { index, element ->
            if (index !in indices || !ParagraphSelectionPolicy.isFormattable(element)) return@mapIndexed element
            val style = ParagraphSelectionPolicy.styleOf(element) ?: return@mapIndexed element
            val text = when (element) {
                is DocumentElement.Paragraph -> TextSpanPolicy.text(element.spans)
                is DocumentElement.SectionHeader -> element.text
                else -> ""
            }
            val rtl = BidiPolicy.resolve(style.direction, text) == BidiPolicy.TextDirection.RTL
            ParagraphSelectionPolicy.withStyle(element, step(style, deltaTwips, rtl))
        }
    }
}
