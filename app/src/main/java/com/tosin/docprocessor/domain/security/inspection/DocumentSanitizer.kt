package com.tosin.docprocessor.domain.security.inspection

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentMetadata
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument

/**
 * Document Sanitizer (WF-R8): produces a cleaned [ParsedDocument] with the
 * selected categories removed. Never mutates the input; never touches
 * visible body content except categories explicitly selected (e.g. hidden
 * text). Active content remains governed by [com.tosin.docprocessor.domain.packaging.OpaquePartPolicy].
 */
object DocumentSanitizer {

    data class Result(
        val document: ParsedDocument,
        val removed: Map<InspectionCategory, Int>,
        val warnings: List<String> = emptyList()
    )

    fun sanitize(document: ParsedDocument, categories: Set<InspectionCategory>): Result {
        val removed = mutableMapOf<InspectionCategory, Int>()
        val warnings = mutableListOf<String>()
        var blocks = document.blocks
        var metadata = document.metadata
        var comments = document.comments
        var notes = document.notes
        var noteMetadata = document.noteMetadata
        var opaque = document.opaqueParts

        if (InspectionCategory.COMMENTS in categories) {
            val before = comments.size
            comments = emptyMap()
            blocks = blocks.map { stripCommentMarkers(it) }
            removed[InspectionCategory.COMMENTS] = before
        }
        if (InspectionCategory.REVISIONS in categories) {
            val count = blocks.sumOf { countRevisionsDeep(it) }
            // Accept insertions / drop deletions: unwrap revision blocks and
            // strip revision inline wrappers, keeping their children.
            blocks = blocks.map { acceptRevisions(it) }
            removed[InspectionCategory.REVISIONS] = count
        }
        if (InspectionCategory.HIDDEN_TEXT in categories) {
            val count = blocks.sumOf { countHidden(it) }
            blocks = blocks.map { stripHidden(it) }
            removed[InspectionCategory.HIDDEN_TEXT] = count
        }
        if (InspectionCategory.PERSONAL_METADATA in categories) {
            metadata = DocumentMetadata() // scrub author/company/revision fields
            removed[InspectionCategory.PERSONAL_METADATA] = 1
        }
        if (InspectionCategory.NOTES in categories) {
            val count = notes.size + noteMetadata.size
            notes = emptyMap()
            noteMetadata = emptyMap()
            blocks =
                blocks.filter { it !is BlockNode.NoteBody && it !is BlockNode.NoteSeparator && it !is BlockNode.NoteContinuationHeader }
            removed[InspectionCategory.NOTES] = count
        }
        if (InspectionCategory.CUSTOM_PROPERTIES in categories) {
            val before = opaque.count { it.path.contains("custom", true) }
            opaque = opaque.filterNot { it.path.contains("custom", true) }
            removed[InspectionCategory.CUSTOM_PROPERTIES] = before
        }

        return Result(
            document = document.copy(
                blocks = blocks,
                metadata = metadata,
                comments = comments,
                notes = notes,
                noteMetadata = noteMetadata,
                opaqueParts = opaque
            ),
            removed = removed,
            warnings = warnings
        )
    }

    // --- transforms ---------------------------------------------------------

    private fun stripCommentMarkers(block: BlockNode): BlockNode = when (block) {
        is BlockNode.Paragraph -> block.copy(inlines = stripCommentInlines(block.inlines))
        is BlockNode.Heading -> block.copy(inlines = stripCommentInlines(block.inlines))
        is BlockNode.RevisionBlock -> block.copy(blocks = block.blocks.map { stripCommentMarkers(it) })
        is BlockNode.NoteBody -> block.copy(blocks = block.blocks.map { stripCommentMarkers(it) })
        else -> block
    }

    private fun stripCommentInlines(inlines: List<InlineNode>): List<InlineNode> =
        inlines.filterNot {
            it is InlineNode.CommentReference || it is InlineNode.CommentBoundary
        }.map {
            when (it) {
                is InlineNode.Span -> it.copy(children = stripCommentInlines(it.children))
                is InlineNode.Revision -> it.copy(children = stripCommentInlines(it.children))
                is InlineNode.Hyperlink -> it.copy(children = stripCommentInlines(it.children))
                else -> it
            }
        }

    private fun countRevisionsDeep(block: BlockNode): Int = when (block) {
        is BlockNode.RevisionBlock -> 1 + block.blocks.sumOf { countRevisionsDeep(it) }
        is BlockNode.Paragraph -> block.inlines.count { it is InlineNode.Revision } + block.inlines.sumOf {
            inlineRevisions(
                it
            )
        }

        is BlockNode.Heading -> block.inlines.count { it is InlineNode.Revision } + block.inlines.sumOf {
            inlineRevisions(
                it
            )
        }

        is BlockNode.NoteBody -> block.blocks.sumOf { countRevisionsDeep(it) }
        else -> 0
    }

    private fun inlineRevisions(node: InlineNode): Int = when (node) {
        is InlineNode.Span -> node.children.sumOf { inlineRevisions(it) }
        is InlineNode.Revision -> 1 + node.children.sumOf { inlineRevisions(it) }
        is InlineNode.Hyperlink -> node.children.sumOf { inlineRevisions(it) }
        else -> 0
    }

    /** Accept-all: unwrap revision wrappers keeping children; drop deletions. */
    private fun acceptRevisions(block: BlockNode): BlockNode = when (block) {
        is BlockNode.RevisionBlock -> when (block.kind) {
            // Deletion: remove content entirely; others: keep children.
            com.tosin.docprocessor.domain.document.model.RevisionKind.DELETION,
            com.tosin.docprocessor.domain.document.model.RevisionKind.MOVE_FROM -> block.blocks.firstOrNull { false }
                ?: BlockNode.Paragraph(inlines = emptyList())

            else -> mergeBlocks(block.blocks.map { acceptRevisions(it) })
        }

        is BlockNode.Paragraph -> block.copy(inlines = acceptInlineRevisions(block.inlines))
        is BlockNode.Heading -> block.copy(inlines = acceptInlineRevisions(block.inlines))
        is BlockNode.NoteBody -> block.copy(blocks = block.blocks.map { acceptRevisions(it) })
        else -> block
    }

    private fun mergeBlocks(blocks: List<BlockNode>): BlockNode {
        // Flatten accepted revision children back into paragraphs where possible.
        val paragraphs = blocks.filterIsInstance<BlockNode.Paragraph>()
        return if (paragraphs.size == 1) paragraphs.single()
        else BlockNode.Paragraph(inlines = paragraphs.flatMap { it.inlines })
    }

    private fun acceptInlineRevisions(inlines: List<InlineNode>): List<InlineNode> =
        inlines.flatMap { node ->
            when (node) {
                is InlineNode.Revision -> when (node.kind) {
                    com.tosin.docprocessor.domain.document.model.RevisionKind.DELETION,
                    com.tosin.docprocessor.domain.document.model.RevisionKind.MOVE_FROM -> emptyList()

                    else -> acceptInlineRevisions(node.children)
                }

                is InlineNode.Span -> listOf(node.copy(children = acceptInlineRevisions(node.children)))
                is InlineNode.Hyperlink -> listOf(node.copy(children = acceptInlineRevisions(node.children)))
                else -> listOf(node)
            }
        }

    private fun countHidden(block: BlockNode): Int {
        fun hidden(inline: InlineNode): Boolean = when (inline) {
            is InlineNode.Text -> inline.style.hidden == true
            is InlineNode.Span -> inline.style.hidden == true || inline.children.any { hidden(it) }
            is InlineNode.Revision -> inline.children.any { hidden(it) }
            is InlineNode.Hyperlink -> inline.children.any { hidden(it) }
            else -> false
        }
        return when (block) {
            is BlockNode.Paragraph -> block.inlines.count { hidden(it) }
            is BlockNode.Heading -> block.inlines.count { hidden(it) }
            is BlockNode.RevisionBlock -> block.blocks.sumOf { countHidden(it) }
            is BlockNode.NoteBody -> block.blocks.sumOf { countHidden(it) }
            else -> 0
        }
    }

    private fun stripHidden(block: BlockNode): BlockNode = when (block) {
        is BlockNode.Paragraph -> block.copy(inlines = stripHiddenInlines(block.inlines))
        is BlockNode.Heading -> block.copy(inlines = stripHiddenInlines(block.inlines))
        is BlockNode.RevisionBlock -> block.copy(blocks = block.blocks.map { stripHidden(it) })
        is BlockNode.NoteBody -> block.copy(blocks = block.blocks.map { stripHidden(it) })
        else -> block
    }

    private fun stripHiddenInlines(inlines: List<InlineNode>): List<InlineNode> =
        inlines.flatMap { node ->
            when (node) {
                is InlineNode.Text -> if (node.style.hidden == true) emptyList() else listOf(node)
                is InlineNode.Span -> {
                    val children = stripHiddenInlines(node.children)
                    if (node.style.hidden == true) children else listOf(node.copy(children = children))
                }

                is InlineNode.Revision -> listOf(node.copy(children = stripHiddenInlines(node.children)))
                is InlineNode.Hyperlink -> listOf(node.copy(children = stripHiddenInlines(node.children)))
                else -> listOf(node)
            }
        }
}
