package com.tosin.docprocessor.domain.document

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.HeaderFooterFieldOccurrence
import com.tosin.docprocessor.domain.document.model.InlineNode

/**
 * Live field evaluation and span substitution for header/footer stories (WF-K8).
 *
 * Evaluation is pure and recursive through nested blocks; fields without a
 * resolvable value keep their cached result. Evaluation results can then be
 * substituted into rendered spans at recorded occurrence offsets, preserving
 * the run styles of the replaced region.
 */
internal object HeaderFooterFieldEvaluationPolicy {

    /**
     * Returns [blocks] with every [InlineNode.Field] replaced by its evaluated
     * display text for [context] (WF-K8). Fields without a resolvable value
     * keep their cached result. Pure and recursive through nested blocks.
     */
    fun evaluateBlocks(
        blocks: List<BlockNode>,
        context: FieldEvaluator.FieldContext
    ): List<BlockNode> = blocks.map { evaluateBlock(it, context) }

    private fun evaluateBlock(
        block: BlockNode,
        context: FieldEvaluator.FieldContext
    ): BlockNode = when (block) {
        is BlockNode.Paragraph -> block.copy(inlines = evaluateInlines(block.inlines, context))
        is BlockNode.Heading -> block.copy(inlines = evaluateInlines(block.inlines, context))
        is BlockNode.ListItem -> block.copy(
            blocks = block.blocks.map { evaluateBlock(it, context) }
        )

        is BlockNode.ListBlock -> block.copy(
            items = block.items.map { evaluateBlock(it, context) as BlockNode.ListItem }
        )

        is BlockNode.Table -> block.copy(
            rows = block.rows.map { row ->
                row.copy(
                    cells = row.cells.map { cell ->
                        cell.copy(
                            blocks = cell.blocks.map { evaluateBlock(it, context) }
                        )
                    }
                )
            }
        )

        is BlockNode.TextBox -> block.copy(
            blocks = block.blocks.map { evaluateBlock(it, context) }
        )

        is BlockNode.NoteBody -> block.copy(
            blocks = block.blocks.map { evaluateBlock(it, context) }
        )

        is BlockNode.RevisionBlock -> block.copy(
            blocks = block.blocks.map { evaluateBlock(it, context) }
        )

        is BlockNode.Figure -> block.copy(
            caption = evaluateInlines(block.caption, context)
        )

        is BlockNode.Equation -> block.copy(
            caption = evaluateInlines(block.caption, context)
        )

        else -> block
    }

    private fun evaluateInlines(
        nodes: List<InlineNode>,
        context: FieldEvaluator.FieldContext
    ): List<InlineNode> = nodes.flatMap { node ->
        when (node) {
            is InlineNode.Field -> FieldEvaluator.evaluate(node, context)

            is InlineNode.Span -> listOf(node.copy(children = evaluateInlines(node.children, context)))
            is InlineNode.Hyperlink -> listOf(node.copy(children = evaluateInlines(node.children, context)))
            is InlineNode.Revision -> listOf(node.copy(children = evaluateInlines(node.children, context)))
            is InlineNode.ContentControl -> listOf(node.copy(children = evaluateInlines(node.children, context)))
            is InlineNode.Ruby -> listOf(node.copy(base = evaluateInlines(node.base, context)))
            else -> listOf(node)
        }
    }

    /**
     * Substitutes evaluated values into [spans] at each occurrence's range.
     * [valuesById] maps `"startOffset:endOffset"` (or occurrence index as
     * string) to the evaluated display text. Occurrences without a value keep
     * their cached text. Run styles of the replaced region are preserved by
     * splitting the covering span.
     */
    fun applyEvaluatedValues(
        spans: List<TextSpan>,
        occurrences: List<HeaderFooterFieldOccurrence>,
        valuesById: Map<String, String>
    ): List<TextSpan> {
        if (occurrences.isEmpty() || spans.isEmpty()) return spans
        val replacements = occurrences.mapIndexedNotNull { index, occurrence ->
            val key = "${occurrence.startOffset}:${occurrence.endOffset}"
            val value = valuesById[key] ?: valuesById[index.toString()] ?: return@mapIndexedNotNull null
            if (value == occurrence.cachedText) null else Triple(occurrence.startOffset, occurrence.endOffset, value)
        }.sortedBy { it.first }
        if (replacements.isEmpty()) return spans

        // Rebuild spans by walking the flat text once, substituting ranges.
        val result = mutableListOf<TextSpan>()
        var cursor = 0
        var spanIndex = 0
        var spanOffset = 0

        fun styleAt(position: Int): TextSpan {
            var pos = 0
            spans.forEach { span ->
                if (position < pos + span.text.length) return span
                pos += span.text.length
            }
            return spans.last()
        }

        replacements.forEach { (start, end, value) ->
            // Emit plain text up to the replacement start.
            while (cursor < start) {
                val span = spans.getOrNull(spanIndex) ?: break
                val available = span.text.length - spanOffset
                val take = minOf(available, start - cursor)
                result += span.copy(text = span.text.substring(spanOffset, spanOffset + take))
                cursor += take
                spanOffset += take
                if (spanOffset >= span.text.length) {
                    spanIndex++
                    spanOffset = 0
                }
            }
            result += styleAt(start).copy(text = value)
            cursor = end
            // Resync spanIndex/spanOffset to cursor.
            var pos = 0
            spanIndex = 0
            spanOffset = 0
            spans.forEachIndexed { i, span ->
                if (cursor < pos + span.text.length) {
                    spanIndex = i
                    spanOffset = cursor - pos
                    return@forEachIndexed
                }
                pos += span.text.length
            }
            if (cursor >= spans.sumOf { it.text.length }) {
                spanIndex = spans.size
                spanOffset = 0
            }
        }
        // Tail.
        while (spanIndex < spans.size) {
            val span = spans[spanIndex]
            if (spanOffset < span.text.length) {
                result += span.copy(text = span.text.substring(spanOffset))
            }
            spanIndex++
            spanOffset = 0
        }
        return result.filter { it.text.isNotEmpty() }.ifEmpty { listOf(TextSpan("")) }
    }
}
