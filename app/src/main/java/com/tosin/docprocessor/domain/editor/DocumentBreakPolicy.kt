package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.EdgeInsets
import com.tosin.docprocessor.data.parser.internal.models.SectionProperties
import com.tosin.docprocessor.domain.model.DocumentBreakType
import com.tosin.docprocessor.domain.model.DocumentElement

/** Insert explicit page/section/column breaks into the flat element list. */
object DocumentBreakPolicy {

    enum class BreakKind { PAGE, SECTION, COLUMN }

    fun insertBreak(
        elements: List<DocumentElement>,
        afterIndex: Int,
        kind: BreakKind,
        caretOffset: Int? = null,
        sectionType: com.tosin.docprocessor.domain.document.model.style.SectionBreakType =
            com.tosin.docprocessor.domain.document.model.style.SectionBreakType.NEXT_PAGE
    ): List<DocumentElement> {
        if (afterIndex !in elements.indices) return elements
        if (kind == BreakKind.COLUMN && !canInsertColumnBreak(elements, afterIndex)) return elements

        var base = elements
        var insertIndex = afterIndex + 1
        val element = elements[afterIndex]
        val contentLength = when (element) {
            is DocumentElement.Paragraph -> TextSpanPolicy.length(element.spans)
            is DocumentElement.SectionHeader -> element.text.length
            else -> 0
        }
        val caret = caretOffset?.coerceIn(0, contentLength)
        if (caret != null && caret > 0 && caret < contentLength) {
            val split = ParagraphSplitPolicy.splitBlockAtCaret(elements, afterIndex, caret)
                ?: return elements
            base = split.elements
            insertIndex = split.firstElementIndex + 1
        }

        val breakElement = when (kind) {
            BreakKind.PAGE -> DocumentElement.PageBreak()
            BreakKind.COLUMN -> DocumentElement.PageBreak(kind = DocumentBreakType.COLUMN)
            BreakKind.SECTION -> DocumentElement.Section(
                properties = sectionBreakProperties(base, afterIndex, sectionType)
            )
        }
        return base.toMutableList().also { it.add(insertIndex.coerceIn(0, it.size), breakElement) }
    }

    fun hasColumnLayout(elements: List<DocumentElement>): Boolean =
        elements.filterIsInstance<DocumentElement.Section>()
            .any { it.properties.columnCount?.let { count -> count > 1 } == true }

    fun canInsertColumnBreak(elements: List<DocumentElement>, index: Int): Boolean {
        if (index !in elements.indices) return false
        val current = elements.take(index + 1).lastOrNull { it is DocumentElement.Section }
                as? DocumentElement.Section
            ?: elements.filterIsInstance<DocumentElement.Section>().firstOrNull()
        return current?.properties?.columnCount?.let { it > 1 } == true
    }

    private fun sectionBreakProperties(
        elements: List<DocumentElement>,
        afterIndex: Int,
        sectionType: com.tosin.docprocessor.domain.document.model.style.SectionBreakType =
            com.tosin.docprocessor.domain.document.model.style.SectionBreakType.NEXT_PAGE
    ): SectionProperties {
        val current = elements.take(afterIndex + 1).lastOrNull { it is DocumentElement.Section }
                as? DocumentElement.Section
            ?: elements.filterIsInstance<DocumentElement.Section>().firstOrNull()
        val nextIndex = (elements.filterIsInstance<DocumentElement.Section>()
            .maxOfOrNull { it.properties.sectionIndex } ?: 0) + 1
        val base = current?.properties
        return SectionProperties(
            sectionIndex = nextIndex,
            source = base?.source ?: "editor",
            type = sectionType.docxValue,
            pageWidth = base?.pageWidth,
            pageHeight = base?.pageHeight,
            margins = base?.margins ?: EdgeInsets(),
            gutter = base?.gutter,
            headerEdge = base?.headerEdge,
            footerEdge = base?.footerEdge,
            orientation = base?.orientation,
            columnCount = base?.columnCount,
            columnSpacing = base?.columnSpacing,
            columnWidths = base?.columnWidths.orEmpty(),
            pageNumberStart = base?.pageNumberStart,
            verticalAlign = base?.verticalAlign,
            pageBackground = base?.pageBackground,
            pageBorders = base?.pageBorders,
            pageBorderOffset = base?.pageBorderOffset,
            lineNumberingCountBy = base?.lineNumberingCountBy,
            lineNumberingStart = base?.lineNumberingStart,
            lineNumberingDistance = base?.lineNumberingDistance,
            lineNumberingRestart = base?.lineNumberingRestart,
            docGridType = base?.docGridType,
            docGridLinePitch = base?.docGridLinePitch,
            docGridCharSpace = base?.docGridCharSpace,
            hasDifferentFirstPage = base?.hasDifferentFirstPage ?: false,
            hasDifferentEvenOdd = base?.hasDifferentEvenOdd ?: false,
            headerReferences = base?.headerReferences.orEmpty(),
            footerReferences = base?.footerReferences.orEmpty()
        )
    }
}
