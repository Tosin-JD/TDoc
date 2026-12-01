package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.OutlineEntry
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.editor.TextSpanPolicy

/**
 * Rebuilds the flat navigation outline from editable section headers and
 * paragraphs that carry an explicit outline level (WF-E8). [OutlineEntry.level]
 * is the 1-based display level used by the navigation pane.
 */
object DocumentOutlinePolicy {
    fun outline(elements: List<DocumentElement>): List<OutlineEntry> =
        elements.mapNotNull { element ->
            when (element) {
                is DocumentElement.SectionHeader ->
                    OutlineEntry(text = element.text, level = element.level.coerceAtLeast(1))

                is DocumentElement.Paragraph -> {
                    val level = element.style.outlineLevel?.plus(1)
                        ?: element.style.headingLevel?.takeIf { element.style.isHeading }
                    level?.let {
                        OutlineEntry(text = TextSpanPolicy.text(element.spans), level = it.coerceAtLeast(1))
                    }
                }

                else -> null
            }
        }
}
