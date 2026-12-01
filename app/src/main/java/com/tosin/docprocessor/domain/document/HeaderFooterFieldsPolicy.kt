package com.tosin.docprocessor.domain.document

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.HeaderFooterFieldOccurrence
import com.tosin.docprocessor.domain.document.model.InlineNode

/**
 * Pure field plumbing for header/footer stories (WF-K3/K8/K11).
 *
 * Stories are flattened to plain text with cached field values inlined, so
 * legacy renderers show something sensible; [occurrencesOf] records where each
 * [InlineNode.Field] sits so live evaluation can substitute per-page values
 * without losing run styling.
 *
 * This object is the stable public entry point: text projection lives in
 * [HeaderFooterTextFieldIndex], cached fields in [HeaderFooterCachedFieldPolicy]
 * and live evaluation in [HeaderFooterFieldEvaluationPolicy].
 */
object HeaderFooterFieldsPolicy {

    /** Text of one flattened inline node list (cached field values inlined). */
    fun inlineText(nodes: List<InlineNode>): String =
        HeaderFooterTextFieldIndex.inlineText(nodes)

    /** Flattened plain text of a whole story (paragraphs joined by `\n`). */
    fun storyText(blocks: List<BlockNode>): String =
        HeaderFooterTextFieldIndex.storyText(blocks)

    /**
     * Field occurrences with UTF-16 offsets into [storyText] of [blocks].
     * Walks paragraphs/headings/lists/tables in document order; nested inline
     * containers are traversed depth-first.
     */
    fun occurrencesOf(blocks: List<BlockNode>): List<HeaderFooterFieldOccurrence> =
        HeaderFooterTextFieldIndex.occurrencesOf(blocks)

    /**
     * Flattens [blocks] to `(plainText, spans)` where every [InlineNode.Field]
     * contributes its cached value as a single [TextSpan]. Used by legacy
     * renderers until live evaluation lands (WF-K8).
     */
    fun flattenWithCachedValues(blocks: List<BlockNode>): Pair<String, List<TextSpan>> =
        HeaderFooterTextFieldIndex.flattenWithCachedValues(blocks)

    /**
     * Returns [blocks] with every [InlineNode.Field] replaced by a plain
     * [InlineNode.Text] carrying its cached display value (WF-K3). Used by the
     * legacy adapter so styled story spans keep field text inline; live
     * evaluation later substitutes real values via [evaluateBlocks].
     */
    fun withCachedFields(blocks: List<BlockNode>): List<BlockNode> =
        HeaderFooterCachedFieldPolicy.withCachedFields(blocks)

    /**
     * Returns [blocks] with every [InlineNode.Field] replaced by its evaluated
     * display text for [context] (WF-K8). Fields without a resolvable value
     * keep their cached result. Pure and recursive through nested blocks.
     */
    fun evaluateBlocks(
        blocks: List<BlockNode>,
        context: FieldEvaluator.FieldContext
    ): List<BlockNode> = HeaderFooterFieldEvaluationPolicy.evaluateBlocks(blocks, context)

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
    ): List<TextSpan> = HeaderFooterFieldEvaluationPolicy.applyEvaluatedValues(
        spans, occurrences, valuesById
    )
}
