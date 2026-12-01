package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentElement
import java.util.UUID

/** Splits one editable block into two sibling blocks at a content offset. */
object ParagraphSplitPolicy {

    data class BlockSplitResult(
        val elements: List<DocumentElement>,
        val firstElementId: String,
        val secondElementId: String,
        val firstElementIndex: Int
    )

    /** [caretOffset] excludes any rendered list label and counts span text only. */
    fun splitBlockAtCaret(
        elements: List<DocumentElement>,
        index: Int,
        caretOffset: Int,
        nextParagraphStyle: com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle? = null
    ): BlockSplitResult? {
        if (index !in elements.indices) return null
        val element = elements[index]
        val mutable = elements.toMutableList()
        return when (element) {
            is DocumentElement.Paragraph -> {
                val offset = caretOffset.coerceIn(0, TextSpanPolicy.length(element.spans))
                val (before, after) = TextSpanPolicy.splitSpans(element.spans, offset)
                val first = element.copy(spans = before)
                val resolvedNextStyle = if (nextParagraphStyle != null && element.listInfo == null) {
                    nextParagraphStyle
                } else {
                    element.style
                }
                val second = element.copy(
                    id = UUID.randomUUID().toString(),
                    spans = after,
                    listLabel = element.listLabel,
                    listInfo = element.listInfo,
                    style = resolvedNextStyle
                )
                mutable[index] = first
                mutable.add(index + 1, second)
                BlockSplitResult(mutable, first.id, second.id, index)
            }

            is DocumentElement.SectionHeader -> {
                val contentSpans = element.contentSpans()
                val offset = caretOffset.coerceIn(0, TextSpanPolicy.length(contentSpans))
                val (before, after) = TextSpanPolicy.splitSpans(contentSpans, offset)
                val first = element.copy(
                    text = TextSpanPolicy.text(before),
                    spans = before
                )
                val second: DocumentElement = nextSectionHeaderSplitElement(
                    source = element,
                    spans = after,
                    nextStyle = nextParagraphStyle
                )
                mutable[index] = first
                mutable.add(index + 1, second)
                BlockSplitResult(mutable, first.id, second.id, index)
            }

            else -> null
        }
    }

    /** Converts a field offset (which may include the rendered label) to content offset. */
    fun contentOffsetForFieldOffset(
        element: DocumentElement,
        fieldOffset: Int
    ): Int {
        val prefix = when (element) {
            is DocumentElement.Paragraph -> element.listLabel?.let { "$it ".length } ?: 0
            else -> 0
        }
        return (fieldOffset - prefix).coerceAtLeast(0)
    }

    fun fieldOffsetForContentOffset(
        element: DocumentElement,
        contentOffset: Int
    ): Int {
        val prefix = when (element) {
            is DocumentElement.Paragraph -> element.listLabel?.let { "$it ".length } ?: 0
            else -> 0
        }
        return contentOffset + prefix
    }

    private fun nextSectionHeaderSplitElement(
        source: DocumentElement.SectionHeader,
        spans: List<TextSpan>,
        nextStyle: com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle?
    ): DocumentElement {
        val text = TextSpanPolicy.text(spans)
        val style = nextStyle ?: return source.copy(
            id = UUID.randomUUID().toString(),
            text = text,
            spans = spans
        )
        val outlineLevel = style.outlineLevel ?: style.headingLevel?.minus(1)
        val isHeading = style.isHeading || (outlineLevel != null && outlineLevel >= 0)
        return if (isHeading) {
            val level = (style.headingLevel ?: ((outlineLevel ?: (source.level - 1)) + 1)).coerceIn(1, 9)
            DocumentElement.SectionHeader(
                id = UUID.randomUUID().toString(),
                text = text,
                level = level,
                spans = spans,
                style = style.copy(
                    isHeading = true,
                    headingLevel = level,
                    outlineLevel = outlineLevel ?: (level - 1)
                )
            )
        } else {
            DocumentElement.Paragraph(
                id = UUID.randomUUID().toString(),
                spans = spans.ifEmpty { listOf(TextSpan("")) },
                style = style.copy(
                    isHeading = false,
                    headingLevel = null,
                    outlineLevel = null
                )
            )
        }
    }

}
