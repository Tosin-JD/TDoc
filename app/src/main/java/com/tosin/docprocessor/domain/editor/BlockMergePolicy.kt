package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentElement

/** Pure merge rules for Backspace/Delete at logical block boundaries. */
object BlockMergePolicy {

    sealed interface MergeResult {
        data class Merged(
            val elements: List<DocumentElement>,
            val caretElementId: String,
            val caretOffset: Int
        ) : MergeResult

        data object Blocked : MergeResult
        data object NotAtBoundary : MergeResult
    }

    fun mergeBackward(elements: List<DocumentElement>, index: Int): MergeResult {
        if (index !in elements.indices || index == 0) return MergeResult.NotAtBoundary
        val target = elements[index]
        val previous = elements[index - 1]
        if (!isTextElement(target) || !isTextElement(previous)) return MergeResult.Blocked
        return when {
            target is DocumentElement.Paragraph && previous is DocumentElement.Paragraph -> {
                val caretOffset = TextSpanPolicy.length(previous.spans)
                val merged = previous.copy(
                    spans = TextSpanPolicy.concat(previous.spans, target.spans)
                )
                replacePair(elements, index - 1, index, merged, caretOffset)
            }

            target is DocumentElement.SectionHeader && previous is DocumentElement.SectionHeader -> {
                val caretOffset = TextSpanPolicy.length(previous.contentSpans())
                val mergedSpans = TextSpanPolicy.concat(
                    previous.contentSpans(), target.contentSpans()
                )
                val merged = previous.copy(
                    text = previous.text + target.text,
                    spans = mergedSpans
                )
                replacePair(elements, index - 1, index, merged, caretOffset)
            }

            target is DocumentElement.SectionHeader && previous is DocumentElement.Paragraph -> {
                val caretOffset = TextSpanPolicy.length(previous.spans)
                val merged = previous.copy(
                    spans = TextSpanPolicy.concat(previous.spans, target.contentSpans())
                )
                replacePair(elements, index - 1, index, merged, caretOffset)
            }

            target is DocumentElement.Paragraph && previous is DocumentElement.SectionHeader -> {
                val caretOffset = TextSpanPolicy.length(previous.contentSpans())
                val mergedSpans = TextSpanPolicy.concat(previous.contentSpans(), target.spans)
                val merged = previous.copy(
                    text = TextSpanPolicy.text(mergedSpans),
                    spans = mergedSpans
                )
                replacePair(elements, index - 1, index, merged, caretOffset)
            }

            else -> MergeResult.NotAtBoundary
        }
    }

    fun mergeForward(elements: List<DocumentElement>, index: Int): MergeResult {
        if (index !in elements.indices || index >= elements.lastIndex) return MergeResult.NotAtBoundary
        val target = elements[index]
        val next = elements[index + 1]
        if (!isTextElement(target) || !isTextElement(next)) return MergeResult.Blocked
        return when {
            target is DocumentElement.Paragraph && next is DocumentElement.Paragraph -> {
                val caretOffset = TextSpanPolicy.length(target.spans)
                val merged = target.copy(
                    spans = TextSpanPolicy.concat(target.spans, next.spans)
                )
                replacePair(elements, index, index + 1, merged, caretOffset)
            }

            target is DocumentElement.SectionHeader && next is DocumentElement.SectionHeader -> {
                val caretOffset = TextSpanPolicy.length(target.contentSpans())
                val mergedSpans = TextSpanPolicy.concat(
                    target.contentSpans(), next.contentSpans()
                )
                val merged = target.copy(
                    text = target.text + next.text,
                    spans = mergedSpans
                )
                replacePair(elements, index, index + 1, merged, caretOffset)
            }

            target is DocumentElement.SectionHeader && next is DocumentElement.Paragraph -> {
                val caretOffset = TextSpanPolicy.length(target.contentSpans())
                val mergedSpans = TextSpanPolicy.concat(target.contentSpans(), next.spans)
                val merged = target.copy(
                    text = TextSpanPolicy.text(mergedSpans),
                    spans = mergedSpans
                )
                replacePair(elements, index, index + 1, merged, caretOffset)
            }

            target is DocumentElement.Paragraph && next is DocumentElement.SectionHeader -> {
                val caretOffset = TextSpanPolicy.length(target.spans)
                val merged = target.copy(
                    spans = TextSpanPolicy.concat(target.spans, next.contentSpans())
                )
                replacePair(elements, index, index + 1, merged, caretOffset)
            }

            else -> MergeResult.NotAtBoundary
        }
    }

    private fun replacePair(
        elements: List<DocumentElement>,
        keepIndex: Int,
        removeIndex: Int,
        merged: DocumentElement,
        caretOffset: Int
    ): MergeResult.Merged {
        val mutable = elements.toMutableList()
        mutable[keepIndex] = merged
        mutable.removeAt(removeIndex)
        return MergeResult.Merged(
            elements = mutable,
            caretElementId = merged.id,
            caretOffset = caretOffset
        )
    }

    private fun isTextElement(element: DocumentElement): Boolean =
        element is DocumentElement.Paragraph || element is DocumentElement.SectionHeader
}
