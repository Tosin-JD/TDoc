package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentIdentity
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.StableNodeId

data class RichBlockLocation(
    val id: StableNodeId,
    val path: String,
    val block: BlockNode,
    val parentId: StableNodeId?,
    val depth: Int
)

/** Stable, depth-first traversal over body, story, note and nested-container blocks. */
object RichDocumentTraversal {
    fun textLength(block: BlockNode): Int = when (block) {
        is BlockNode.Paragraph -> inlineTextLength(block.inlines)
        is BlockNode.Heading -> inlineTextLength(block.inlines)
        is BlockNode.Table -> block.rows.sumOf { row ->
            row.cells.sumOf { cell -> cell.blocks.sumOf(::textLength) }
        }
        is BlockNode.ListBlock -> block.items.sumOf { item -> item.blocks.sumOf(::textLength) }
        is BlockNode.ListItem -> block.blocks.sumOf(::textLength)
        is BlockNode.TextBox -> block.blocks.sumOf(::textLength)
        is BlockNode.NoteBody -> block.blocks.sumOf(::textLength)
        is BlockNode.RevisionBlock -> block.blocks.sumOf(::textLength)
        else -> 0
    }

    fun allBlocks(document: ParsedDocument, includeStories: Boolean = true): List<RichBlockLocation> =
        buildList {
            appendBlocks(document.blocks, "root", null, 0)
            if (includeStories) {
                document.headerFooters.forEachIndexed { index, story ->
                    appendBlocks(story.blocks, "story:${story.kind}:${story.variant}:$index", null, 0)
                }
                document.notes.forEach { (noteId, node) ->
                    appendBlocks(listOf(node), "note:$noteId", null, 0)
                }
                document.comments.forEach { (commentId, comment) ->
                    appendBlocks(comment.blocks, "comment:$commentId", null, 0)
                }
            }
        }

    fun find(
        document: ParsedDocument,
        id: StableNodeId,
        includeStories: Boolean = true
    ): RichBlockLocation? = allBlocks(document, includeStories).firstOrNull { it.id == id }

    fun update(
        document: ParsedDocument,
        id: StableNodeId,
        includeStories: Boolean = true,
        transform: (BlockNode) -> BlockNode?
    ): ParsedDocument? {
        var changed = false
        val blocks = rewriteList(document.blocks, "root", id, transform) { changed = true }
        val stories = if (includeStories) document.headerFooters.mapIndexed { index, story ->
            story.copy(blocks = rewriteList(
                story.blocks, "story:${story.kind}:${story.variant}:$index", id, transform
            ) { changed = true })
        } else document.headerFooters
        val notes = if (includeStories) document.notes.mapValues { (noteId, node) ->
            rewriteList(listOf(node), "note:$noteId", id, transform) { changed = true }.single()
        } else document.notes
        val comments = if (includeStories) document.comments.mapValues { (commentId, comment) ->
            comment.copy(blocks = rewriteList(
                comment.blocks, "comment:$commentId", id, transform
            ) { changed = true })
        } else document.comments
        return document.copy(
            blocks = blocks,
            headerFooters = stories,
            notes = notes,
            comments = comments
        ).takeIf { changed }
    }

    fun insertAfter(
        document: ParsedDocument,
        block: BlockNode,
        afterId: StableNodeId?
    ): ParsedDocument? {
        if (afterId == null) return document.copy(blocks = listOf(block) + document.blocks)
        var inserted = false
        fun rewrite(blocks: List<BlockNode>, parentPath: String): List<BlockNode> =
            blocks.flatMapIndexed { index, current ->
                val path = "$parentPath:$index"
                val currentId = DocumentIdentity.blockId(current.anchor, path)
                val nested = rewriteChildren(current, path, ::rewrite)
                if (!inserted && currentId == afterId) {
                    inserted = true
                    listOf(nested, block)
                } else listOf(nested)
            }
        val updated = rewriteDocument(document, ::rewrite)
        return updated.takeIf { inserted }
    }

    fun delete(document: ParsedDocument, id: StableNodeId): ParsedDocument? {
        var deleted = false
        fun rewrite(blocks: List<BlockNode>, parentPath: String): List<BlockNode> =
            blocks.flatMapIndexed { index, current ->
                val path = "$parentPath:$index"
                val currentId = DocumentIdentity.blockId(current.anchor, path)
                if (!deleted && currentId == id) {
                    deleted = true
                    emptyList()
                } else listOf(rewriteChildren(current, path, ::rewrite))
            }
        val updated = rewriteDocument(document, ::rewrite)
        return updated.takeIf { deleted }
    }

    private fun rewriteList(
        blocks: List<BlockNode>,
        parentPath: String,
        target: StableNodeId,
        transform: (BlockNode) -> BlockNode?,
        onChange: () -> Unit
    ): List<BlockNode> = blocks.mapIndexed { index, original ->
        val path = "$parentPath:$index"
        val id = DocumentIdentity.blockId(original.anchor, path)
        val current = if (id == target) {
            transform(original)?.also { onChange() } ?: original
        } else original
        rewriteChildren(current, path) { children, childPath ->
            rewriteList(children, childPath, target, transform, onChange)
        }
    }

    private fun rewriteDocument(
        document: ParsedDocument,
        rewrite: (List<BlockNode>, String) -> List<BlockNode>
    ): ParsedDocument = document.copy(
        blocks = rewrite(document.blocks, "root"),
        headerFooters = document.headerFooters.mapIndexed { index, story ->
            story.copy(blocks = rewrite(
                story.blocks, "story:${story.kind}:${story.variant}:$index"
            ))
        },
        notes = document.notes.mapValues { (noteId, node) ->
            rewrite(listOf(node), "note:$noteId").single()
        },
        comments = document.comments.mapValues { (commentId, comment) ->
            comment.copy(blocks = rewrite(comment.blocks, "comment:$commentId"))
        }
    )

    private fun MutableList<RichBlockLocation>.appendBlocks(
        blocks: List<BlockNode>,
        parentPath: String,
        parentId: StableNodeId?,
        depth: Int
    ) {
        blocks.forEachIndexed { index, block ->
            val path = "$parentPath:$index"
            val id = DocumentIdentity.blockId(block.anchor, path)
            add(RichBlockLocation(id, path, block, parentId, depth))
            when (block) {
                is BlockNode.Table -> block.rows.forEachIndexed { rowIndex, row ->
                    row.cells.forEachIndexed { cellIndex, cell ->
                        appendBlocks(
                            cell.blocks,
                            "$path:row:$rowIndex:cell:$cellIndex",
                            id,
                            depth + 1
                        )
                    }
                }
                is BlockNode.ListBlock -> block.items.forEachIndexed { childIndex, item ->
                    appendBlocks(item.blocks, "$path:child:$childIndex", id, depth + 1)
                }
                is BlockNode.ListItem -> appendBlocks(block.blocks, "$path:child:0", id, depth + 1)
                is BlockNode.TextBox -> appendBlocks(block.blocks, "$path:child:0", id, depth + 1)
                is BlockNode.NoteBody -> appendBlocks(block.blocks, "$path:child:0", id, depth + 1)
                is BlockNode.RevisionBlock -> appendBlocks(block.blocks, "$path:child:0", id, depth + 1)
                else -> Unit
            }
            inlineRoots(block).forEach { (name, inlines) ->
                appendInlineBlocks(inlines, "$path:$name", id, depth + 1)
            }
        }
    }

    private fun MutableList<RichBlockLocation>.appendInlineBlocks(
        inlines: List<InlineNode>,
        parentPath: String,
        parentId: StableNodeId,
        depth: Int
    ) {
        inlines.forEachIndexed { index, inline ->
            val path = "$parentPath:inline:$index"
            when (inline) {
                is InlineNode.TextBox -> this.appendBlocks(inline.blocks, "$path:blocks", parentId, depth)
                is InlineNode.Span -> this.appendInlineBlocks(inline.children, path, parentId, depth)
                is InlineNode.Hyperlink -> this.appendInlineBlocks(inline.children, path, parentId, depth)
                is InlineNode.Revision -> this.appendInlineBlocks(inline.children, path, parentId, depth)
                is InlineNode.ContentControl -> this.appendInlineBlocks(inline.children, path, parentId, depth)
                is InlineNode.Field -> this.appendInlineBlocks(inline.result, path, parentId, depth)
                is InlineNode.Ruby -> {
                    this.appendInlineBlocks(inline.base, "$path:base", parentId, depth)
                    this.appendInlineBlocks(inline.rubyText, "$path:ruby", parentId, depth)
                }
                else -> Unit
            }
        }
    }

    private fun rewriteChildren(
        block: BlockNode,
        path: String,
        rewrite: (List<BlockNode>, String) -> List<BlockNode>
    ): BlockNode {
        val withBlockChildren = when (block) {
        is BlockNode.Table -> {
            block.copy(rows = block.rows.mapIndexed { rowIndex, row ->
                row.copy(cells = row.cells.mapIndexed { cellIndex, cell ->
                    cell.copy(blocks = rewrite(
                        cell.blocks,
                        "$path:row:$rowIndex:cell:$cellIndex"
                    ))
                })
            })
        }
        is BlockNode.ListBlock -> block.copy(items = block.items.mapIndexed { index, item ->
            item.copy(blocks = rewrite(item.blocks, "$path:child:$index"))
        })
        is BlockNode.ListItem -> block.copy(blocks = rewrite(block.blocks, "$path:child:0"))
        is BlockNode.TextBox -> block.copy(blocks = rewrite(block.blocks, "$path:child:0"))
        is BlockNode.NoteBody -> block.copy(blocks = rewrite(block.blocks, "$path:child:0"))
        is BlockNode.RevisionBlock -> block.copy(blocks = rewrite(block.blocks, "$path:child:0"))
        else -> block
        }
        return mapBlockInlines(withBlockChildren, path, rewrite)
    }

    private fun mapBlockInlines(
        block: BlockNode,
        path: String,
        rewrite: (List<BlockNode>, String) -> List<BlockNode>
    ): BlockNode = when (block) {
        is BlockNode.Paragraph -> block.copy(inlines = mapInlineBlocks(block.inlines, "$path:inlines", rewrite))
        is BlockNode.Heading -> block.copy(inlines = mapInlineBlocks(block.inlines, "$path:inlines", rewrite))
        is BlockNode.Table -> block.copy(caption = mapInlineBlocks(block.caption, "$path:caption", rewrite))
        is BlockNode.Figure -> block.copy(caption = mapInlineBlocks(block.caption, "$path:caption", rewrite))
        is BlockNode.Equation -> block.copy(caption = mapInlineBlocks(block.caption, "$path:caption", rewrite))
        else -> block
    }

    private fun mapInlineBlocks(
        inlines: List<InlineNode>,
        path: String,
        rewrite: (List<BlockNode>, String) -> List<BlockNode>
    ): List<InlineNode> = inlines.mapIndexed { index, inline ->
        val inlinePath = "$path:inline:$index"
        when (inline) {
            is InlineNode.TextBox -> inline.copy(blocks = rewrite(inline.blocks, "$inlinePath:blocks"))
            is InlineNode.Span -> inline.copy(children = mapInlineBlocks(inline.children, inlinePath, rewrite))
            is InlineNode.Hyperlink -> inline.copy(children = mapInlineBlocks(inline.children, inlinePath, rewrite))
            is InlineNode.Revision -> inline.copy(children = mapInlineBlocks(inline.children, inlinePath, rewrite))
            is InlineNode.ContentControl -> inline.copy(children = mapInlineBlocks(inline.children, inlinePath, rewrite))
            is InlineNode.Field -> inline.copy(result = mapInlineBlocks(inline.result, inlinePath, rewrite))
            is InlineNode.Ruby -> inline.copy(
                base = mapInlineBlocks(inline.base, "$inlinePath:base", rewrite),
                rubyText = mapInlineBlocks(inline.rubyText, "$inlinePath:ruby", rewrite)
            )
            else -> inline
        }
    }

    private fun inlineRoots(block: BlockNode): List<Pair<String, List<InlineNode>>> = when (block) {
        is BlockNode.Paragraph -> listOf("inlines" to block.inlines)
        is BlockNode.Heading -> listOf("inlines" to block.inlines)
        is BlockNode.Table -> listOf("caption" to block.caption)
        is BlockNode.Figure -> listOf("caption" to block.caption)
        is BlockNode.Equation -> listOf("caption" to block.caption)
        else -> emptyList()
    }

    private fun inlineTextLength(inlines: List<InlineNode>): Int = inlines.sumOf { inline ->
        when (inline) {
            is InlineNode.Text -> inline.text.length
            is InlineNode.Span -> inlineTextLength(inline.children)
            is InlineNode.Hyperlink -> inlineTextLength(inline.children)
            is InlineNode.Revision -> inlineTextLength(inline.children)
            is InlineNode.ContentControl -> inlineTextLength(inline.children)
            is InlineNode.Field -> inlineTextLength(inline.result)
            is InlineNode.Ruby -> inlineTextLength(inline.base)
            is InlineNode.CrossReference -> inline.text.orEmpty().length
            is InlineNode.Citation -> inline.text.orEmpty().length
            is InlineNode.MailMergeField -> inline.displayText.orEmpty().length
            is InlineNode.TextBox -> inline.blocks.sumOf(::textLength)
            else -> 0
        }
    }
}
