package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentRange
import com.tosin.docprocessor.domain.document.model.DocumentRevision
import com.tosin.docprocessor.domain.document.model.HeaderFooterKind
import com.tosin.docprocessor.domain.document.model.HeaderFooterStory
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.HeaderFooterVariant

/**
 * P4-T09: stable identity of a header/footer story.
 *
 * A story is addressed by kind + variant + section scope. Stories with an
 * empty [sectionIndices] set are the unscoped document default, which is also
 * the "linked to previous" inheritance target resolved by
 * [HeaderFooterStoryResolver].
 */
data class RichStoryId(
    val kind: HeaderFooterKind,
    val variant: HeaderFooterVariant,
    val sectionIndices: Set<Int>
) {
    /** True when this story inherits from the previous section's story. */
    val linkedToPrevious: Boolean get() = sectionIndices.isEmpty()
}

/**
 * Rich header/footer and field story engine (P4-T09).
 *
 * Stories are edited as complete rich block sequences through
 * [UpdateRichStoryBlocks] transactions — never through flat header/footer
 * elements. Story-local positions already resolve through
 * [RichDocumentTraversal] (`story:<kind>:<variant>:<index>` paths), so
 * [DocumentPosition]/[DocumentRange] endpoints inside a story work with the
 * shared editing engine.
 */
object RichStoryEditEngine {

    fun storyId(story: HeaderFooterStory): RichStoryId = RichStoryId(
        kind = story.kind,
        variant = story.variant,
        sectionIndices = story.sectionIndices
    )

    fun storyId(
        kind: HeaderFooterKind,
        variant: HeaderFooterVariant,
        sectionIndices: Set<Int> = emptySet()
    ): RichStoryId = RichStoryId(kind, variant, sectionIndices)

    /** Finds the story with exactly this scope, or null. */
    fun resolve(document: ParsedDocument, id: RichStoryId): HeaderFooterStory? =
        document.headerFooters.firstOrNull {
            it.kind == id.kind && it.variant == id.variant &&
                    it.sectionIndices == id.sectionIndices
        }

    /**
     * Resolves the story visible from [sectionIndex] using the
     * link-to-previous fallback chain. The returned story's own
     * [RichStoryId] identifies which scope actually owns the content.
     */
    fun resolveForSection(
        document: ParsedDocument,
        kind: HeaderFooterKind,
        variant: HeaderFooterVariant,
        sectionIndex: Int? = null
    ): HeaderFooterStory? = HeaderFooterStoryResolver.select(
        document.headerFooters, kind, variant, sectionIndex
    )

    /** All stories in stable traversal order. */
    fun stories(document: ParsedDocument): List<Pair<RichStoryId, HeaderFooterStory>> =
        document.headerFooters.map { storyId(it) to it }

    /**
     * Commits [transform] over the story's block list as one transaction.
     * Returns [DocumentEditResult.Failure] when the story does not exist or
     * the transform produces no change.
     */
    fun editStory(
        store: RichDocumentStore,
        id: RichStoryId,
        label: String,
        transform: (List<BlockNode>) -> List<BlockNode>
    ): DocumentEditResult {
        val story = resolve(store.document, id)
            ?: return DocumentEditResult.Failure("Story not found")
        val updated = transform(story.blocks)
        if (updated == story.blocks) {
            return DocumentEditResult.Failure("Story did not change")
        }
        return store.commit(
            DocumentTransaction(
                id = TransactionId("rich-story-${id.kind}-${id.variant}-${System.nanoTime()}"),
                revisionBefore = DocumentRevision(store.revision.value),
                operations = listOf(
                    UpdateRichStoryBlocks(id.kind, id.variant, id.sectionIndices, updated)
                ),
                label = label
            )
        )
    }

    /**
     * Creates [id] when absent, then applies [transform]; used to author a
     * story that has no imported counterpart yet.
     */
    fun editOrCreateStory(
        store: RichDocumentStore,
        id: RichStoryId,
        label: String,
        initialBlocks: List<BlockNode> = emptyList(),
        transform: (List<BlockNode>) -> List<BlockNode>
    ): DocumentEditResult {
        if (resolve(store.document, id) == null) {
            val created = store.commit(
                DocumentTransaction(
                    id = TransactionId("rich-story-create-${System.nanoTime()}"),
                    revisionBefore = DocumentRevision(store.revision.value),
                    operations = listOf(
                        SetHeaderFooterStoryText(
                            kind = id.kind,
                            variant = id.variant,
                            text = "",
                            sectionIndices = id.sectionIndices
                        )
                    ),
                    label = "Create story"
                )
            )
            if (created !is DocumentEditResult.Success) return created
        }
        val story = resolve(store.document, id) ?: return DocumentEditResult.Failure("Story not found")
        val base = if (story.blocks.isEmpty() && initialBlocks.isNotEmpty()) {
            initialBlocks
        } else {
            story.blocks
        }
        return editStory(store, id, label) { transform(base) }
    }

    // ------------------------------------------------------------------
    // Field code/result editing
    // ------------------------------------------------------------------

    /** Locates a field inside a story by its traversal block id. */
    fun fieldInStory(
        document: ParsedDocument,
        storyId: RichStoryId,
        blockId: com.tosin.docprocessor.domain.document.model.StableNodeId,
        fieldIndex: Int
    ): Pair<InlineNode.Field, Int>? {
        val location = RichDocumentTraversal.find(document, blockId) ?: return null
        val storyIndex = document.headerFooters.indexOfFirst {
            it.kind == storyId.kind && it.variant == storyId.variant &&
                    it.sectionIndices == storyId.sectionIndices
        }
        val expectedPrefix = "story:${storyId.kind}:${storyId.variant}:$storyIndex"
        if (storyIndex < 0 || !location.path.startsWith("$expectedPrefix:")) {
            return null
        }
        var index = 0
        var found: Pair<InlineNode.Field, Int>? = null
        fun visit(nodes: List<InlineNode>) {
            nodes.forEach { node ->
                when (node) {
                    is InlineNode.Field -> {
                        if (index == fieldIndex && found == null) found = node to index
                        index++
                        visit(node.result)
                    }

                    is InlineNode.Span -> visit(node.children)
                    is InlineNode.Hyperlink -> visit(node.children)
                    is InlineNode.Revision -> visit(node.children)
                    is InlineNode.ContentControl -> visit(node.children)
                    is InlineNode.Ruby -> {
                        visit(node.base)
                        visit(node.rubyText)
                    }

                    else -> Unit
                }
            }
        }
        when (val block = location.block) {
            is BlockNode.Paragraph -> visit(block.inlines)
            is BlockNode.Heading -> visit(block.inlines)
            else -> return null
        }
        return found
    }

    /**
     * Updates only the field *code* (kind/instruction/arguments) while
     * preserving the cached result untouched — field code and result never
     * become independent editing content.
     */
    fun updateFieldCode(
        store: RichDocumentStore,
        blockId: com.tosin.docprocessor.domain.document.model.StableNodeId,
        fieldIndex: Int,
        instruction: String,
        kind: String? = null
    ): DocumentEditResult {
        val existing = fieldInBlock(store.document, blockId, fieldIndex)
            ?: return DocumentEditResult.Failure("Field not found")
        return store.commit(
            DocumentTransaction(
                id = TransactionId("rich-field-code-${System.nanoTime()}"),
                revisionBefore = DocumentRevision(store.revision.value),
                operations = listOf(
                    UpdateRichField(
                        blockId = blockId,
                        fieldIndex = fieldIndex,
                        instruction = instruction,
                        result = existing.result,
                        kind = kind ?: existing.kind
                    )
                ),
                label = "Update field code"
            )
        )
    }

    /**
     * Refreshes only the cached field *result* (e.g. after page numbers are
     * recomputed) while preserving the instruction.
     */
    fun refreshFieldResult(
        store: RichDocumentStore,
        blockId: com.tosin.docprocessor.domain.document.model.StableNodeId,
        fieldIndex: Int,
        result: List<InlineNode>
    ): DocumentEditResult {
        val existing = fieldInBlock(store.document, blockId, fieldIndex)
            ?: return DocumentEditResult.Failure("Field not found")
        return store.commit(
            DocumentTransaction(
                id = TransactionId("rich-field-result-${System.nanoTime()}"),
                revisionBefore = DocumentRevision(store.revision.value),
                operations = listOf(
                    UpdateRichField(
                        blockId = blockId,
                        fieldIndex = fieldIndex,
                        instruction = existing.instruction,
                        result = result,
                        kind = existing.kind
                    )
                ),
                label = "Refresh field result"
            )
        )
    }

    private fun fieldInBlock(
        document: ParsedDocument,
        blockId: com.tosin.docprocessor.domain.document.model.StableNodeId,
        fieldIndex: Int
    ): InlineNode.Field? {
        val location = RichDocumentTraversal.find(document, blockId) ?: return null
        var index = 0
        var found: InlineNode.Field? = null
        fun visit(nodes: List<InlineNode>) {
            nodes.forEach { node ->
                when (node) {
                    is InlineNode.Field -> {
                        if (index == fieldIndex && found == null) found = node
                        index++
                        visit(node.result)
                    }

                    is InlineNode.Span -> visit(node.children)
                    is InlineNode.Hyperlink -> visit(node.children)
                    is InlineNode.Revision -> visit(node.children)
                    is InlineNode.ContentControl -> visit(node.children)
                    is InlineNode.Ruby -> {
                        visit(node.base)
                        visit(node.rubyText)
                    }

                    else -> Unit
                }
            }
        }
        when (val block = location.block) {
            is BlockNode.Paragraph -> visit(block.inlines)
            is BlockNode.Heading -> visit(block.inlines)
            else -> return null
        }
        return found
    }
}
