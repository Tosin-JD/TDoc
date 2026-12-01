package com.tosin.docprocessor.domain.document

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.CrossReferenceKind
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.IndexKind

/**
 * Field-node location and update helpers for the WF-L field commands
 * (TODOL3–L5). Fields are addressed by their ordinal position in document
 * order because [InlineNode.Field] carries no stable id.
 */
object FieldNodePolicy {

    /** Descriptor for one field in document order (UI pickers, tests). */
    data class FieldDescriptor(
        val ordinal: Int,
        val kind: String?,
        val instruction: String,
        val resultText: String,
        val locked: Boolean,
        val shading: String?
    )

    /** All [InlineNode.Field]s in document order with their ordinals. */
    fun fieldsOf(blocks: List<BlockNode>): List<Pair<Int, InlineNode.Field>> {
        val collector = FieldCollector()
        blocks.forEach(collector::visitBlock)
        return collector.out
    }

    private class FieldCollector {
        val out = mutableListOf<Pair<Int, InlineNode.Field>>()
        private var ordinal = 0

        fun visitInline(node: InlineNode) {
            when (node) {
                is InlineNode.Field -> {
                    out += ordinal++ to node
                    node.result.forEach(::visitInline)
                }

                is InlineNode.Span -> node.children.forEach(::visitInline)
                is InlineNode.Hyperlink -> node.children.forEach(::visitInline)
                is InlineNode.Revision -> node.children.forEach(::visitInline)
                is InlineNode.ContentControl -> node.children.forEach(::visitInline)
                is InlineNode.Ruby -> {
                    node.base.forEach(::visitInline)
                    node.rubyText.forEach(::visitInline)
                }

                is InlineNode.TextBox -> node.blocks.forEach(::visitBlock)
                else -> Unit
            }
        }

        fun visitBlock(block: BlockNode) {
            when (block) {
                is BlockNode.Paragraph -> block.inlines.forEach(::visitInline)
                is BlockNode.Heading -> block.inlines.forEach(::visitInline)
                is BlockNode.ListBlock -> block.items.forEach { it.blocks.forEach(::visitBlock) }
                is BlockNode.ListItem -> block.blocks.forEach(::visitBlock)
                is BlockNode.Table -> {
                    block.caption.forEach(::visitInline)
                    block.rows.forEach { row ->
                        row.cells.forEach { cell -> cell.blocks.forEach(::visitBlock) }
                    }
                }

                is BlockNode.Figure -> block.caption.forEach(::visitInline)
                is BlockNode.Equation -> block.caption.forEach(::visitInline)
                is BlockNode.TextBox -> block.blocks.forEach(::visitBlock)
                is BlockNode.NoteBody -> block.blocks.forEach(::visitBlock)
                is BlockNode.RevisionBlock -> block.blocks.forEach(::visitBlock)
                else -> Unit
            }
        }
    }

    fun descriptors(blocks: List<BlockNode>): List<FieldDescriptor> =
        fieldsOf(blocks).map { (ordinal, field) ->
            FieldDescriptor(
                ordinal = ordinal,
                kind = field.kind,
                instruction = field.instruction,
                resultText = BlockTreeMapper.inlineText(field.result).trim(),
                locked = field.locked,
                shading = field.shading
            )
        }

    /** Replaces the field at [ordinal] via [transform]; no-op when absent. */
    fun updateField(
        blocks: List<BlockNode>,
        ordinal: Int,
        transform: (InlineNode.Field) -> InlineNode.Field
    ): List<BlockNode> {
        var seen = -1
        return BlockTreeMapper.mapInlines(blocks) { node ->
            if (node is InlineNode.Field) {
                seen++
                if (seen == ordinal) transform(node) else node
            } else node
        }
    }

    /**
     * Re-evaluates every unlocked [InlineNode.Field] against [context]
     * (WF-L3). Locked fields keep their cached result; unknown kinds fall back
     * to the cached result inside [FieldEvaluator].
     */
    fun updateAllFields(
        blocks: List<BlockNode>,
        context: FieldEvaluator.FieldContext
    ): List<BlockNode> = BlockTreeMapper.mapInlines(blocks) { node ->
        if (node is InlineNode.Field && !node.locked) {
            node.copy(result = FieldEvaluator.evaluate(node, context))
        } else node
    }

    /** True when [blocks] contains at least one [InlineNode.Field]. */
    fun hasFields(blocks: List<BlockNode>): Boolean =
        fieldsOf(blocks).isNotEmpty()

    /** Kinds the evaluator can compute deterministically (WF-L3). */
    val EVALUATED_KINDS = setOf("PAGE", "NUMPAGES", "SECTIONPAGES", "SECTION", "STYLEREF", "DATE", "TIME")

    /** Index blocks of a given [kind] in document order. */
    fun indexBlocks(blocks: List<BlockNode>, kind: IndexKind): List<BlockNode.IndexBlock> =
        blocks.filterIsInstance<BlockNode.IndexBlock>().filter { it.kind == kind }

    /**
     * Rewrites generic [InlineNode.Field]s whose instruction names a supported
     * dynamic field into their specialised node (WF-L12/L16/L17):
     * `MERGEFIELD` → [InlineNode.MailMergeField], `REF`/`PAGEREF` →
     * [InlineNode.CrossReference], `CITATION` → [InlineNode.Citation]. Cached
     * result text is preserved as the display text so rendering is unchanged.
     * All other fields (TOC, INDEX, PAGE, …) stay generic.
     */
    fun normalizeDynamicFields(blocks: List<BlockNode>): List<BlockNode> =
        BlockTreeMapper.mapInlines(blocks) { node ->
            if (node is InlineNode.Field) normalizeField(node) else node
        }

    private fun normalizeField(field: InlineNode.Field): InlineNode {
        val kind = field.kind?.uppercase() ?: return field
        val resultText = BlockTreeMapper.inlineText(field.result).trim()
        val firstArg = field.instruction
            .substringAfter(kind, "")
            .trim()
            .substringBefore(' ')
            .trim('"')
            .ifBlank { resultText }
        return when (kind) {
            "MERGEFIELD" -> {
                val name = firstArg.ifBlank { resultText }
                InlineNode.MailMergeField(
                    fieldName = name,
                    displayText = resultText.ifBlank { "«$name»" },
                    anchor = field.anchor
                )
            }

            "REF", "PAGEREF" -> InlineNode.CrossReference(
                referenceKind = CrossReferenceKind.BOOKMARK,
                targetAnchor = firstArg,
                text = resultText.ifBlank { null },
                includesPageNumber = kind == "PAGEREF",
                includeHyperlink = true,
                instruction = field.instruction,
                anchor = field.anchor
            )

            "CITATION" -> InlineNode.Citation(
                sourceId = firstArg,
                sourceKey = firstArg,
                text = resultText.ifBlank { null },
                anchor = field.anchor
            )

            else -> field
        }
    }
}
