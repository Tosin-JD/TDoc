package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.style.HorizontalRuleStyle
import com.tosin.docprocessor.domain.model.DocumentElement

/** Inserts a semantic horizontal rule into the flat element list (WF-O4). */
object HorizontalRulePolicy {

    /**
     * Inserts a rule after the block containing [caretOffset] of the element
     * at [index], splitting the paragraph first when the caret is mid-text.
     * Returns the input list unchanged when [index] is out of range.
     */
    fun insert(
        elements: List<DocumentElement>,
        index: Int,
        caretOffset: Int? = null,
        style: HorizontalRuleStyle = HorizontalRuleStyle()
    ): List<DocumentElement> {
        if (index !in elements.indices) return elements
        var base = elements
        var insertIndex = index + 1
        val element = elements[index]
        val contentLength = when (element) {
            is DocumentElement.Paragraph -> TextSpanPolicy.length(element.spans)
            is DocumentElement.SectionHeader -> element.text.length
            else -> 0
        }
        val caret = caretOffset?.coerceIn(0, contentLength)
        if (caret != null && caret > 0 && caret < contentLength) {
            val split = ParagraphSplitPolicy.splitBlockAtCaret(elements, index, caret)
                ?: return elements
            base = split.elements
            insertIndex = split.firstElementIndex + 1
        }
        return base.toMutableList().also {
            it.add(insertIndex.coerceIn(0, it.size), DocumentElement.HorizontalRule(style = style))
        }
    }
}
