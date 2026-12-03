package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentPosition
import com.tosin.docprocessor.domain.document.model.DocumentRange
import com.tosin.docprocessor.domain.document.model.DocumentRevision
import com.tosin.docprocessor.domain.document.model.DocumentIdentity
import com.tosin.docprocessor.domain.document.model.BookmarkDefinition
import com.tosin.docprocessor.domain.document.model.HeaderFooterKind
import com.tosin.docprocessor.domain.document.model.style.HeaderFooterVariant
import com.tosin.docprocessor.domain.document.model.style.CellStyle
import com.tosin.docprocessor.domain.document.model.style.VerticalMerge
import com.tosin.docprocessor.domain.document.model.StableNodeId
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.SectionStyle

@JvmInline
value class TransactionId(val value: String)

sealed interface DocumentOperation

data class InsertRichText(
    val position: DocumentPosition,
    val text: String
) : DocumentOperation

data class DeleteRichText(
    val range: DocumentRange
) : DocumentOperation

data class ReplaceRichText(
    val range: DocumentRange,
    val text: String
) : DocumentOperation

data class SplitRichBlock(
    val position: DocumentPosition
) : DocumentOperation

data class MergeRichBlocks(
    val firstBlockId: String,
    val secondBlockId: String
) : DocumentOperation

data class ApplyRichCharacterFormat(
    val range: DocumentRange,
    val patch: com.tosin.docprocessor.domain.document.model.style.TextStyle
) : DocumentOperation

data class InsertRichTableRow(
    val tableBlockId: StableNodeId,
    val rowIndex: Int
) : DocumentOperation

data class DeleteRichTableRow(
    val tableBlockId: StableNodeId,
    val rowIndex: Int
) : DocumentOperation

data class InsertRichTableColumn(
    val tableBlockId: StableNodeId,
    val columnIndex: Int
) : DocumentOperation

data class DeleteRichTableColumn(
    val tableBlockId: StableNodeId,
    val columnIndex: Int
) : DocumentOperation

/** Set or clear the repeat-as-header flag for a table row (WF-T6). */
data class SetRichTableRowHeader(
    val tableBlockId: StableNodeId,
    val rowIndex: Int,
    val isHeader: Boolean
) : DocumentOperation

/**
 * Merge the rectangular cell region into its top-left anchor.
 *
 * Horizontal spans use [CellStyle.gridSpan]; vertical spans follow the ODT
 * convention of `RESTART` on the anchor plus one `CONTINUE` covered cell per
 * covered grid column, so the grid stays aligned for layout and export.
 */
data class MergeRichTableCells(
    val tableBlockId: StableNodeId,
    val anchorRowIndex: Int,
    val anchorColumnIndex: Int,
    val focusRowIndex: Int,
    val focusColumnIndex: Int
) : DocumentOperation

/** Undo a [MergeRichTableCells], splitting the anchor back into normal cells. */
data class SplitRichTableCell(
    val tableBlockId: StableNodeId,
    val rowIndex: Int,
    val columnIndex: Int
) : DocumentOperation

data class InsertRichTableCellText(
    val cursor: TableCellCursor,
    val text: String
) : DocumentOperation

data class ClearRichTableRange(
    val range: TableCellRange
) : DocumentOperation

data class InsertRichBlock(
    val block: BlockNode,
    val afterBlockId: StableNodeId?
) : DocumentOperation

data class DeleteRichBlock(
    val blockId: StableNodeId
) : DocumentOperation

data class InsertRichObject(
    val block: BlockNode,
    val afterBlockId: StableNodeId? = null
) : DocumentOperation

data class DeleteRichObject(val blockId: StableNodeId) : DocumentOperation

data class UpdateRichObject(
    val blockId: StableNodeId,
    val replacement: BlockNode
) : DocumentOperation

data class InsertRichInlineObject(
    val blockId: StableNodeId,
    val inlineIndex: Int,
    val inlineObject: InlineNode
) : DocumentOperation

data class DeleteRichInlineObject(
    val blockId: StableNodeId,
    val inlineIndex: Int
) : DocumentOperation

data class UpdateRichInlineObject(
    val blockId: StableNodeId,
    val inlineIndex: Int,
    val replacement: InlineNode
) : DocumentOperation

data class SetHeaderFooterStoryText(
    val kind: HeaderFooterKind,
    val variant: HeaderFooterVariant,
    val text: String,
    val sectionIndices: Set<Int> = emptySet()
) : DocumentOperation

/**
 * Replaces the entire block list of one header/footer story, preserving its
 * kind/variant/section scope identity. Used by the rich story engine so a
 * story is edited as a complete rich block sequence rather than a flat
 * header/footer element.
 */
data class UpdateRichStoryBlocks(
    val kind: HeaderFooterKind,
    val variant: com.tosin.docprocessor.domain.document.model.style.HeaderFooterVariant,
    val sectionIndices: Set<Int>,
    val blocks: List<BlockNode>
) : DocumentOperation

data class UpdateRichField(
    val blockId: StableNodeId,
    val fieldIndex: Int,
    val instruction: String,
    val result: List<InlineNode>,
    val kind: String? = null
) : DocumentOperation

data class InsertRichField(
    val blockId: StableNodeId,
    val inlineIndex: Int,
    val field: InlineNode.Field
) : DocumentOperation

data class DeleteRichField(
    val blockId: StableNodeId,
    val fieldIndex: Int
) : DocumentOperation

data class AddRichBookmark(
    val bookmarkId: String,
    val name: String,
    val range: DocumentRange
) : DocumentOperation

data class RemoveRichBookmark(val bookmarkId: String) : DocumentOperation

/**
 * Marks [range] as belonging to comment [commentId]: inserts a
 * [InlineNode.CommentBoundary] start marker at the range anchor, and an end
 * marker plus [InlineNode.CommentReference] at the range focus. The comment
 * definition itself is managed separately ([UpsertRichComment]).
 */
data class AddRichCommentRange(
    val commentId: String,
    val range: DocumentRange
) : DocumentOperation

/** Removes every comment boundary/reference marker for [commentId]. */
data class RemoveRichCommentRange(
    val commentId: String
) : DocumentOperation

data class ApplyRichParagraphFormat(
    val blockId: StableNodeId,
    val patch: com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
) : DocumentOperation

/** Updates the [SectionStyle] of a `BlockNode.SectionBreak` (type, page numbering, variants). */
data class UpdateRichSectionBreak(
    val blockId: StableNodeId,
    val style: SectionStyle
) : DocumentOperation

/**
 * Replaces a `BlockNode.PageBreak`/`BlockNode.SectionBreak` with another break block.
 * The replacement inherits the target's source anchor so its stable block id is preserved.
 */
data class UpdateRichBreak(
    val blockId: StableNodeId,
    val replacement: BlockNode
) : DocumentOperation

/** Registers or replaces a binary resource in `ParsedDocument.resources`. */
data class UpsertRichResource(
    val resource: com.tosin.docprocessor.domain.document.model.Resource
) : DocumentOperation

/**
 * Removes a resource from `ParsedDocument.resources`.
 * Fails when any rich node still references the resource id.
 */
data class RemoveRichResource(
    val resourceId: String
) : DocumentOperation

/** Adds or replaces a comment definition in `ParsedDocument.comments`. */
data class UpsertRichComment(
    val comment: com.tosin.docprocessor.domain.document.model.CommentDefinition
) : DocumentOperation

/** Removes a comment definition; range markers in the body are left untouched. */
data class RemoveRichComment(
    val commentId: String
) : DocumentOperation

/** Replaces the body block of a footnote/endnote in `ParsedDocument.notes`. */
data class UpdateRichNote(
    val noteId: String,
    val block: BlockNode
) : DocumentOperation

data class DocumentTransaction(
    val id: TransactionId,
    val revisionBefore: DocumentRevision,
    val operations: List<DocumentOperation>,
    val selectionBefore: DocumentRange? = null,
    val selectionAfter: DocumentRange? = null,
    val coalesceKey: String? = null,
    val label: String
)

sealed interface DocumentEditResult {
    data class Success(
        val document: ParsedDocument,
        val revision: DocumentRevision,
        val transaction: DocumentTransaction,
        val caret: DocumentPosition?
    ) : DocumentEditResult

    data class Failure(val reason: String) : DocumentEditResult
}

/** Pure rich-model text transaction engine for paragraphs and headings. */
class RichDocumentEditingEngine(
    private val revisionGenerator: () -> Long = { System.nanoTime() }
) {
    fun apply(
        document: ParsedDocument,
        revisionBefore: DocumentRevision,
        transaction: DocumentTransaction
    ): DocumentEditResult {
        var current = document
        var caret: DocumentPosition? = null
        for (operation in transaction.operations) {
            when (operation) {
                is InsertRichText -> {
                    val result = insert(current, operation.position, operation.text)
                    current = result.document
                    caret = result.caret
                }

                is DeleteRichText -> {
                    val result = delete(current, operation.range.normalized())
                    current = result.document
                    caret = result.caret
                }

                is ReplaceRichText -> {
                    val deleted = delete(current, operation.range.normalized())
                    current = deleted.document
                    val start = deleted.caret ?: operation.range.normalized().anchor
                    val inserted = insert(current, start, operation.text)
                    current = inserted.document
                    caret = inserted.caret
                }

                is SplitRichBlock -> {
                    val split = splitBlock(current, operation.position)
                    if (split == null) {
                        return DocumentEditResult.Failure("Cannot split rich block")
                    }
                    current = split.document
                    caret = split.caret
                }

                is MergeRichBlocks -> {
                    val merged = mergeBlocks(current, operation.firstBlockId, operation.secondBlockId)
                    if (merged == null) {
                        return DocumentEditResult.Failure("Cannot merge rich blocks")
                    }
                    current = merged.document
                    caret = merged.caret
                }

                is ApplyRichCharacterFormat -> {
                    val formatted = applyCharacterFormat(current, operation.range.normalized(), operation.patch)
                    if (formatted == null) {
                        return DocumentEditResult.Failure("Cannot format rich range")
                    }
                    current = formatted
                    caret = operation.range.normalized().anchor
                }

                is InsertRichTableRow -> {
                    val updated = insertTableRow(current, operation.tableBlockId, operation.rowIndex)
                        ?: return DocumentEditResult.Failure("Cannot insert rich table row")
                    current = updated
                    caret = null
                }

                is DeleteRichTableRow -> {
                    val updated = deleteTableRow(current, operation.tableBlockId, operation.rowIndex)
                        ?: return DocumentEditResult.Failure("Cannot delete rich table row")
                    current = updated
                    caret = null
                }

                is InsertRichTableColumn -> {
                    val updated = insertTableColumn(current, operation.tableBlockId, operation.columnIndex)
                        ?: return DocumentEditResult.Failure("Cannot insert rich table column")
                    current = updated
                    caret = null
                }

                is DeleteRichTableColumn -> {
                    val updated = deleteTableColumn(current, operation.tableBlockId, operation.columnIndex)
                        ?: return DocumentEditResult.Failure("Cannot delete rich table column")
                    current = updated
                    caret = null
                }

                is SetRichTableRowHeader -> {
                    val updated = setTableRowHeader(
                        current,
                        operation.tableBlockId,
                        operation.rowIndex,
                        operation.isHeader
                    ) ?: return DocumentEditResult.Failure("Cannot update rich table header row")
                    current = updated
                    caret = null
                }

                is MergeRichTableCells -> {
                    val updated = mergeTableCells(
                        current,
                        operation.tableBlockId,
                        operation.anchorRowIndex,
                        operation.anchorColumnIndex,
                        operation.focusRowIndex,
                        operation.focusColumnIndex
                    ) ?: return DocumentEditResult.Failure("Cannot merge rich table cells")
                    current = updated
                    caret = null
                }

                is SplitRichTableCell -> {
                    val updated = splitTableCell(
                        current,
                        operation.tableBlockId,
                        operation.rowIndex,
                        operation.columnIndex
                    ) ?: return DocumentEditResult.Failure("Cannot split rich table cell")
                    current = updated
                    caret = null
                }

                is InsertRichTableCellText -> {
                    current = insertTableCellText(current, operation.cursor, operation.text)
                        ?: return DocumentEditResult.Failure("Cannot insert text at nested table cursor")
                    caret = operation.cursor.copy(
                        utf16Offset = operation.cursor.utf16Offset + operation.text.length
                    ).let { cursor ->
                        NestedTableSelection.resolve(current, cursor)?.contentBlockId?.let { blockId ->
                            DocumentPosition(blockId, utf16Offset = cursor.utf16Offset)
                        }
                    }
                }

                is ClearRichTableRange -> {
                    current = clearTableRange(current, operation.range)
                        ?: return DocumentEditResult.Failure("Cannot clear nested table range")
                    caret = null
                }

                is InsertRichBlock -> {
                    val updated = insertRichBlock(current, operation.block, operation.afterBlockId)
                    current = updated
                    caret = null
                }

                is DeleteRichBlock -> {
                    val updated = deleteRichBlock(current, operation.blockId)
                        ?: return DocumentEditResult.Failure("Cannot delete rich block")
                    current = updated
                    caret = null
                }

                is InsertRichObject -> {
                    if (!operation.block.isRichObject()) {
                        return DocumentEditResult.Failure("Unsupported rich object")
                    }
                    current = insertRichBlock(current, operation.block, operation.afterBlockId)
                    caret = null
                }

                is DeleteRichObject -> {
                    val target = RichDocumentTraversal.find(current, operation.blockId)
                        ?: return DocumentEditResult.Failure("Rich object not found")
                    if (!target.block.isRichObject()) {
                        return DocumentEditResult.Failure("Target is not a rich object")
                    }
                    current = RichDocumentTraversal.delete(current, operation.blockId)
                        ?: return DocumentEditResult.Failure("Cannot delete rich object")
                    caret = null
                }

                is UpdateRichObject -> {
                    if (!operation.replacement.isRichObject()) {
                        return DocumentEditResult.Failure("Unsupported rich object")
                    }
                    val target = RichDocumentTraversal.find(current, operation.blockId)
                        ?: return DocumentEditResult.Failure("Rich object not found")
                    if (!target.block.isRichObject()) {
                        return DocumentEditResult.Failure("Target is not a rich object")
                    }
                    current = RichDocumentTraversal.update(current, operation.blockId) {
                        operation.replacement
                    } ?: return DocumentEditResult.Failure("Cannot update rich object")
                    caret = null
                }

                is InsertRichInlineObject -> {
                    if (!operation.inlineObject.isRichInlineObject()) {
                        return DocumentEditResult.Failure("Unsupported rich inline object")
                    }
                    current = updateInlineSequence(current, operation.blockId) { inlines ->
                        if (operation.inlineIndex !in 0..inlines.size) return@updateInlineSequence null
                        inlines.toMutableList().also { it.add(operation.inlineIndex, operation.inlineObject) }
                    } ?: return DocumentEditResult.Failure("Cannot insert rich inline object")
                    caret = null
                }

                is DeleteRichInlineObject -> {
                    current = updateInlineSequence(current, operation.blockId) { inlines ->
                        val target = inlines.getOrNull(operation.inlineIndex)
                        if (target?.isRichInlineObject() != true) return@updateInlineSequence null
                        inlines.toMutableList().also { it.removeAt(operation.inlineIndex) }
                    } ?: return DocumentEditResult.Failure("Cannot delete rich inline object")
                    caret = null
                }

                is UpdateRichInlineObject -> {
                    if (!operation.replacement.isRichInlineObject()) {
                        return DocumentEditResult.Failure("Unsupported rich inline object")
                    }
                    current = updateInlineSequence(current, operation.blockId) { inlines ->
                        if (inlines.getOrNull(operation.inlineIndex)?.isRichInlineObject() != true) {
                            return@updateInlineSequence null
                        }
                        inlines.toMutableList().also {
                            it[operation.inlineIndex] = operation.replacement
                        }
                    } ?: return DocumentEditResult.Failure("Cannot update rich inline object")
                    caret = null
                }

                is SetHeaderFooterStoryText -> {
                    current = setStoryText(current, operation)
                    caret = null
                }

                is UpdateRichStoryBlocks -> {
                    current = updateStoryBlocks(current, operation)
                        ?: return DocumentEditResult.Failure("Cannot update rich story")
                    caret = null
                }

                is UpdateRichField -> {
                    current = updateField(current, operation)
                        ?: return DocumentEditResult.Failure("Cannot update rich field")
                    caret = null
                }

                is InsertRichField -> {
                    current = updateInlineSequence(current, operation.blockId) { inlines ->
                        if (operation.inlineIndex !in 0..inlines.size) return@updateInlineSequence null
                        inlines.toMutableList().also { it.add(operation.inlineIndex, operation.field) }
                    } ?: return DocumentEditResult.Failure("Cannot insert rich field")
                    caret = null
                }

                is DeleteRichField -> {
                    current = deleteField(current, operation)
                        ?: return DocumentEditResult.Failure("Cannot delete rich field")
                    caret = null
                }

                is AddRichBookmark -> {
                    current = addBookmark(current, operation)
                        ?: return DocumentEditResult.Failure("Cannot add rich bookmark")
                    caret = null
                }

                is RemoveRichBookmark -> {
                    current = removeBookmark(current, operation.bookmarkId)
                        ?: return DocumentEditResult.Failure("Cannot remove rich bookmark")
                    caret = null
                }

                is AddRichCommentRange -> {
                    val marked = addCommentRange(current, operation)
                        ?: return DocumentEditResult.Failure("Cannot mark rich comment range")
                    current = marked
                    caret = null
                }

                is RemoveRichCommentRange -> {
                    current = removeCommentRange(current, operation.commentId)
                        ?: return DocumentEditResult.Failure("Cannot remove rich comment range")
                    caret = null
                }

                is ApplyRichParagraphFormat -> {
                    val updated = applyParagraphFormat(current, operation.blockId, operation.patch)
                        ?: return DocumentEditResult.Failure("Cannot format rich paragraph")
                    current = updated
                    caret = null
                }

                is UpdateRichSectionBreak -> {
                    val updated = updateSectionBreak(current, operation.blockId, operation.style)
                        ?: return DocumentEditResult.Failure("Cannot update rich section break")
                    current = updated
                    caret = null
                }

                is UpdateRichBreak -> {
                    val updated = updateRichBreak(current, operation.blockId, operation.replacement)
                        ?: return DocumentEditResult.Failure("Cannot update rich break")
                    current = updated
                    caret = null
                }

                is UpsertRichResource -> {
                    current = current.copy(
                        resources = current.resources + (operation.resource.id to operation.resource)
                    )
                    caret = null
                }

                is RemoveRichResource -> {
                    if (resourceReferenced(current, operation.resourceId)) {
                        return DocumentEditResult.Failure("Resource is still referenced")
                    }
                    current = current.copy(resources = current.resources - operation.resourceId)
                    caret = null
                }

                is UpsertRichComment -> {
                    current = current.copy(
                        comments = current.comments + (operation.comment.id to operation.comment)
                    )
                    caret = null
                }

                is RemoveRichComment -> {
                    if (operation.commentId !in current.comments) {
                        return DocumentEditResult.Failure("Comment not found")
                    }
                    current = current.copy(comments = current.comments - operation.commentId)
                    caret = null
                }

                is UpdateRichNote -> {
                    if (operation.noteId !in current.notes) {
                        return DocumentEditResult.Failure("Note not found")
                    }
                    current = current.copy(notes = current.notes + (operation.noteId to operation.block))
                    caret = null
                }
            }
        }
        val revision = DocumentRevision(revisionGenerator())
        return DocumentEditResult.Success(
            document = current,
            revision = revision,
            transaction = transaction.copy(
                revisionBefore = revisionBefore
            ),
            caret = caret
        )
    }

    private fun setStoryText(
        document: ParsedDocument,
        operation: SetHeaderFooterStoryText
    ): ParsedDocument {
        val matchingIndex = document.headerFooters.indexOfFirst {
            it.kind == operation.kind &&
                    it.variant == operation.variant &&
                    it.sectionIndices == operation.sectionIndices
        }
        val stories = document.headerFooters.toMutableList()
        if (matchingIndex < 0) {
            stories += com.tosin.docprocessor.domain.document.model.HeaderFooterStory(
                kind = operation.kind,
                variant = operation.variant,
                sectionIndices = operation.sectionIndices,
                blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text(operation.text))))
            )
        } else {
            val story = stories[matchingIndex]
            val targetIndex = story.blocks.indexOfFirst {
                it is BlockNode.Paragraph || it is BlockNode.Heading
            }
            val blocks = story.blocks.toMutableList()
            if (targetIndex < 0) {
                blocks.add(0, BlockNode.Paragraph(listOf(InlineNode.Text(operation.text))))
            } else {
                val target = blocks[targetIndex]
                val inlines = when (target) {
                    is BlockNode.Paragraph -> target.inlines
                    is BlockNode.Heading -> target.inlines
                    else -> emptyList()
                }
                val style = inlines.filterIsInstance<InlineNode.Text>().firstOrNull()?.style
                    ?: com.tosin.docprocessor.domain.document.model.style.TextStyle()
                val replacement = listOf(InlineNode.Text(operation.text, style))
                blocks[targetIndex] = when (target) {
                    is BlockNode.Paragraph -> target.copy(inlines = replacement)
                    is BlockNode.Heading -> target.copy(inlines = replacement)
                    else -> target
                }
            }
            stories[matchingIndex] = story.copy(blocks = blocks)
        }
        return document.copy(headerFooters = stories)
    }

    private fun updateStoryBlocks(
        document: ParsedDocument,
        operation: UpdateRichStoryBlocks
    ): ParsedDocument? {
        val index = document.headerFooters.indexOfFirst {
            it.kind == operation.kind &&
                    it.variant == operation.variant &&
                    it.sectionIndices == operation.sectionIndices
        }
        if (index < 0) return null
        val stories = document.headerFooters.toMutableList()
        stories[index] = stories[index].copy(blocks = operation.blocks)
        return document.copy(headerFooters = stories)
    }

    private fun updateField(
        document: ParsedDocument,
        operation: UpdateRichField
    ): ParsedDocument? = RichDocumentTraversal.update(document, operation.blockId) { block ->
        var index = 0
        var found = false
        fun rewrite(nodes: List<InlineNode>): List<InlineNode> = nodes.map { node ->
            when (node) {
                is InlineNode.Field -> {
                    val current = index++
                    if (current == operation.fieldIndex) {
                        found = true
                        node.copy(
                            kind = operation.kind ?: node.kind,
                            instruction = operation.instruction,
                            result = operation.result
                        )
                    } else node.copy(result = rewrite(node.result))
                }

                is InlineNode.Span -> node.copy(children = rewrite(node.children))
                is InlineNode.Hyperlink -> node.copy(children = rewrite(node.children))
                is InlineNode.Revision -> node.copy(children = rewrite(node.children))
                is InlineNode.ContentControl -> node.copy(children = rewrite(node.children))
                is InlineNode.Ruby -> node.copy(
                    base = rewrite(node.base),
                    rubyText = rewrite(node.rubyText)
                )

                else -> node
            }
        }

        val updated = when (block) {
            is BlockNode.Paragraph -> block.copy(inlines = rewrite(block.inlines))
            is BlockNode.Heading -> block.copy(inlines = rewrite(block.inlines))
            else -> null
        }
        updated.takeIf { found }
    }

    private fun deleteField(
        document: ParsedDocument,
        operation: DeleteRichField
    ): ParsedDocument? = RichDocumentTraversal.update(document, operation.blockId) { block ->
        var index = 0
        var found = false
        fun rewrite(nodes: List<InlineNode>): List<InlineNode> = nodes.flatMap { node ->
            when (node) {
                is InlineNode.Field -> {
                    val remove = index++ == operation.fieldIndex
                    if (remove) {
                        found = true
                        emptyList()
                    } else listOf(node.copy(result = rewrite(node.result)))
                }

                is InlineNode.Span -> listOf(node.copy(children = rewrite(node.children)))
                is InlineNode.Hyperlink -> listOf(node.copy(children = rewrite(node.children)))
                is InlineNode.Revision -> listOf(node.copy(children = rewrite(node.children)))
                is InlineNode.ContentControl -> listOf(node.copy(children = rewrite(node.children)))
                is InlineNode.Ruby -> listOf(
                    node.copy(
                        base = rewrite(node.base),
                        rubyText = rewrite(node.rubyText)
                    )
                )

                else -> listOf(node)
            }
        }

        val updated = when (block) {
            is BlockNode.Paragraph -> block.copy(inlines = rewrite(block.inlines))
            is BlockNode.Heading -> block.copy(inlines = rewrite(block.inlines))
            else -> null
        }
        updated.takeIf { found }
    }

    private fun updateInlineSequence(
        document: ParsedDocument,
        blockId: StableNodeId,
        transform: (List<InlineNode>) -> List<InlineNode>?
    ): ParsedDocument? = RichDocumentTraversal.update(document, blockId) { block ->
        when (block) {
            is BlockNode.Paragraph -> transform(block.inlines)?.let { block.copy(inlines = it) }
            is BlockNode.Heading -> transform(block.inlines)?.let { block.copy(inlines = it) }
            else -> null
        }
    }

    private fun addBookmark(
        document: ParsedDocument,
        operation: AddRichBookmark
    ): ParsedDocument? {
        val locations = RichDocumentTraversal.allBlocks(document)
        val startLocation = locations.firstOrNull { it.id == operation.range.anchor.blockId } ?: return null
        val endLocation = locations.firstOrNull { it.id == operation.range.focus.blockId } ?: return null
        val anchorFirst = when {
            startLocation.path == endLocation.path ->
                operation.range.anchor.utf16Offset <= operation.range.focus.utf16Offset

            else -> locations.indexOf(startLocation) <= locations.indexOf(endLocation)
        }
        val range = if (anchorFirst) operation.range else operation.range.copy(
            anchor = operation.range.focus,
            focus = operation.range.anchor
        )
        val startUpdated = RichDocumentTraversal.update(document, range.anchor.blockId) { block ->
            insertBookmarkBoundary(block, range.anchor.utf16Offset, operation.bookmarkId, operation.name, true)
        } ?: return null
        val endUpdated = RichDocumentTraversal.update(
            startUpdated,
            range.focus.blockId
        ) { block ->
            insertBookmarkBoundary(
                block,
                range.focus.utf16Offset,
                operation.bookmarkId,
                operation.name,
                false
            )
        } ?: return null
        return endUpdated.copy(
            bookmarks = endUpdated.bookmarks + (
                    operation.bookmarkId to BookmarkDefinition(operation.bookmarkId, operation.name)
                    )
        )
    }

    private fun insertBookmarkBoundary(
        block: BlockNode,
        offset: Int,
        id: String,
        name: String,
        isStart: Boolean
    ): BlockNode? {
        fun add(inlines: List<InlineNode>): List<InlineNode> = insertInlineNode(
            inlines,
            offset,
            InlineNode.BookmarkBoundary(id, name, isStart)
        )
        return when (block) {
            is BlockNode.Paragraph -> block.copy(inlines = add(block.inlines))
            is BlockNode.Heading -> block.copy(inlines = add(block.inlines))
            else -> null
        }
    }

    private fun removeBookmark(document: ParsedDocument, bookmarkId: String): ParsedDocument? {
        if (bookmarkId !in document.bookmarks &&
            RichDocumentTraversal.allBlocks(document).none { location ->
                blockInlines(location.block).any { it is InlineNode.BookmarkBoundary && it.bookmarkId == bookmarkId }
            }
        ) return null
        var updated = document
        RichDocumentTraversal.allBlocks(document).forEach { location ->
            updated = RichDocumentTraversal.update(updated, location.id) { block ->
                mapBlockInlines(block) { nodes ->
                    nodes.filterNot { it is InlineNode.BookmarkBoundary && it.bookmarkId == bookmarkId }
                }
            } ?: updated
        }
        return updated.copy(bookmarks = updated.bookmarks - bookmarkId)
    }

    private fun addCommentRange(
        document: ParsedDocument,
        operation: AddRichCommentRange
    ): ParsedDocument? {
        val range = operation.range.normalized()
        val anchor = RichDocumentTraversal.find(document, range.anchor.blockId) ?: return null
        val focus = RichDocumentTraversal.find(document, range.focus.blockId) ?: return null
        if (range.anchor.utf16Offset !in 0..RichDocumentTraversal.textLength(anchor.block) ||
            range.focus.utf16Offset !in 0..RichDocumentTraversal.textLength(focus.block)
        ) return null

        var updated = RichDocumentTraversal.update(document, range.anchor.blockId) { block ->
            insertCommentBoundary(block, range.anchor.utf16Offset, operation.commentId, isStart = true)
        } ?: return null
        updated = RichDocumentTraversal.update(updated, range.focus.blockId) { block ->
            insertCommentEnd(block, range.focus.utf16Offset, operation.commentId)
        } ?: return null
        return updated
    }

    private fun insertCommentBoundary(
        block: BlockNode,
        offset: Int,
        commentId: String,
        isStart: Boolean
    ): BlockNode? {
        fun add(inlines: List<InlineNode>): List<InlineNode> = insertInlineNode(
            inlines,
            offset,
            InlineNode.CommentBoundary(commentId, isStart = isStart)
        )
        return when (block) {
            is BlockNode.Paragraph -> block.copy(inlines = add(block.inlines))
            is BlockNode.Heading -> block.copy(inlines = add(block.inlines))
            else -> null
        }
    }

    private fun insertCommentEnd(
        block: BlockNode,
        offset: Int,
        commentId: String
    ): BlockNode? {
        fun add(inlines: List<InlineNode>): List<InlineNode> = insertInlineNodes(
            inlines,
            offset,
            listOf(
                InlineNode.CommentBoundary(commentId, isStart = false),
                InlineNode.CommentReference(commentId)
            )
        )
        return when (block) {
            is BlockNode.Paragraph -> block.copy(inlines = add(block.inlines))
            is BlockNode.Heading -> block.copy(inlines = add(block.inlines))
            else -> null
        }
    }

    private fun removeCommentRange(document: ParsedDocument, commentId: String): ParsedDocument? {
        var found = false
        fun strip(nodes: List<InlineNode>): List<InlineNode> = nodes.flatMap { node ->
            when (node) {
                is InlineNode.CommentBoundary -> {
                    if (node.commentId == commentId) {
                        found = true
                        emptyList()
                    } else listOf(node)
                }

                is InlineNode.CommentReference -> {
                    if (node.commentId == commentId) {
                        found = true
                        emptyList()
                    } else listOf(node)
                }

                is InlineNode.Span -> listOf(node.copy(children = strip(node.children)))
                is InlineNode.Hyperlink -> listOf(node.copy(children = strip(node.children)))
                is InlineNode.Revision -> listOf(node.copy(children = strip(node.children)))
                is InlineNode.ContentControl -> listOf(node.copy(children = strip(node.children)))
                is InlineNode.Field -> listOf(node.copy(result = strip(node.result)))
                is InlineNode.Ruby -> listOf(
                    node.copy(base = strip(node.base), rubyText = strip(node.rubyText))
                )

                else -> listOf(node)
            }
        }

        var updated = document
        RichDocumentTraversal.allBlocks(document).forEach { location ->
            updated = RichDocumentTraversal.update(updated, location.id) { block ->
                mapBlockInlines(block) { nodes -> strip(nodes) }
            } ?: updated
        }
        return updated.takeIf { found }
    }

    private fun blockInlines(block: BlockNode): List<InlineNode> = when (block) {
        is BlockNode.Paragraph -> block.inlines
        is BlockNode.Heading -> block.inlines
        else -> emptyList()
    }

    private fun mapBlockInlines(
        block: BlockNode,
        transform: (List<InlineNode>) -> List<InlineNode>
    ): BlockNode = when (block) {
        is BlockNode.Paragraph -> block.copy(inlines = transform(block.inlines))
        is BlockNode.Heading -> block.copy(inlines = transform(block.inlines))
        else -> block
    }

    private fun insertInlineNode(
        nodes: List<InlineNode>,
        offset: Int,
        inserted: InlineNode
    ): List<InlineNode> = insertInlineNodes(nodes, offset, listOf(inserted))

    private fun insertInlineNodes(
        nodes: List<InlineNode>,
        offset: Int,
        inserted: List<InlineNode>
    ): List<InlineNode> {
        var remaining = offset.coerceAtLeast(0)
        fun length(node: InlineNode): Int = when (node) {
            is InlineNode.Text -> node.text.length
            is InlineNode.Span -> node.children.sumOf(::length)
            is InlineNode.Hyperlink -> node.children.sumOf(::length)
            is InlineNode.Revision -> node.children.sumOf(::length)
            is InlineNode.ContentControl -> node.children.sumOf(::length)
            is InlineNode.Field -> node.result.sumOf(::length)
            is InlineNode.Ruby -> node.base.sumOf(::length)
            is InlineNode.CrossReference -> node.text.orEmpty().length
            is InlineNode.Citation -> node.text.orEmpty().length
            is InlineNode.MailMergeField -> node.displayText.orEmpty().length
            else -> 0
        }

        fun insertInto(children: List<InlineNode>): List<InlineNode> {
            val output = mutableListOf<InlineNode>()
            for ((index, node) in children.withIndex()) {
                val nodeLength = length(node)
                if (remaining <= nodeLength) {
                    when (node) {
                        is InlineNode.Text -> {
                            val split = remaining.coerceIn(0, node.text.length)
                            if (split > 0) output += node.copy(text = node.text.substring(0, split))
                            output += inserted
                            if (split < node.text.length) output += node.copy(text = node.text.substring(split))
                        }

                        is InlineNode.Span -> output += node.copy(children = insertInto(node.children))
                        is InlineNode.Hyperlink -> output += node.copy(children = insertInto(node.children))
                        is InlineNode.Revision -> output += node.copy(children = insertInto(node.children))
                        is InlineNode.ContentControl -> output += node.copy(children = insertInto(node.children))
                        is InlineNode.Field -> output += node.copy(result = insertInto(node.result))
                        is InlineNode.Ruby -> output += node.copy(base = insertInto(node.base))
                        else -> {
                            output += inserted
                            output += node
                        }
                    }
                    output += children.drop(index + 1)
                    return output
                }
                output += node
                remaining -= nodeLength
            }
            output += inserted
            return output
        }
        return insertInto(nodes)
    }

    private fun BlockNode.isRichObject(): Boolean = when (this) {
        is BlockNode.Figure, is BlockNode.Shape, is BlockNode.TextBox, is BlockNode.WordArt,
        is BlockNode.Chart, is BlockNode.SmartArt, is BlockNode.Icon, is BlockNode.OleObject,
        is BlockNode.Equation, is BlockNode.Media -> true

        else -> false
    }

    private fun InlineNode.isRichInlineObject(): Boolean = when (this) {
        is InlineNode.TextBox, is InlineNode.Shape, is InlineNode.Chart, is InlineNode.SmartArt,
        is InlineNode.Drawing -> true

        else -> false
    }

    private data class TextEditResult(
        val document: ParsedDocument,
        val caret: DocumentPosition?
    )

    private data class BlockOperationResult(
        val document: ParsedDocument,
        val caret: DocumentPosition?
    )

    private fun splitBlock(
        document: ParsedDocument,
        position: DocumentPosition
    ): BlockOperationResult? {
        val location = RichDocumentTraversal.find(document, position.blockId) ?: return null
        val block = location.block
        val offset = position.utf16Offset.coerceAtLeast(0)
        val result = when (block) {
            is BlockNode.Paragraph -> {
                val text = flattenText(block.inlines)
                val left = text.take(offset.coerceAtMost(text.length))
                val right = text.drop(offset.coerceAtMost(text.length))
                val style = typingStyle(block.inlines, offset)
                val leftBlock = block.copy(inlines = listOf(InlineNode.Text(left, style)))
                val rightBlock = block.copy(
                    inlines = listOf(InlineNode.Text(right, style)),
                    anchor = null
                )
                Pair(leftBlock, rightBlock)
            }

            is BlockNode.Heading -> {
                val text = flattenText(block.inlines)
                val left = text.take(offset.coerceAtMost(text.length))
                val right = text.drop(offset.coerceAtMost(text.length))
                val style = typingStyle(block.inlines, offset)
                val leftBlock = block.copy(inlines = listOf(InlineNode.Text(left, style)))
                val rightBlock = block.copy(
                    inlines = listOf(InlineNode.Text(right, style)),
                    anchor = null
                )
                Pair(leftBlock, rightBlock)
            }

            else -> return null
        }
        val updatedLeft = RichDocumentTraversal.update(document, position.blockId) {
            result.first
        } ?: return null
        val inserted = RichDocumentTraversal.insertAfter(
            updatedLeft,
            result.second,
            position.blockId
        ) ?: return null
        val rightLocation = RichDocumentTraversal.allBlocks(inserted)
            .firstOrNull { it.block == result.second && it.id != position.blockId }
            ?: return null
        return BlockOperationResult(
            document = inserted,
            caret = DocumentPosition(rightLocation.id, utf16Offset = 0)
        )
    }

    private fun mergeBlocks(
        document: ParsedDocument,
        firstBlockId: String,
        secondBlockId: String
    ): BlockOperationResult? {
        val firstId = StableNodeId(firstBlockId)
        val secondId = StableNodeId(secondBlockId)
        val firstLocation = RichDocumentTraversal.find(document, firstId) ?: return null
        val secondLocation = RichDocumentTraversal.find(document, secondId) ?: return null
        if (firstLocation.parentId != secondLocation.parentId) return null
        val first = firstLocation.block
        val second = secondLocation.block
        val merged = when {
            first is BlockNode.Paragraph && second is BlockNode.Paragraph ->
                first.copy(inlines = mergeInlineNodes(first.inlines, second.inlines))

            first is BlockNode.Heading && second is BlockNode.Heading ->
                first.copy(inlines = mergeInlineNodes(first.inlines, second.inlines))

            else -> return null
        }
        val caretOffset = when (first) {
            is BlockNode.Paragraph -> flattenText(first.inlines).length
            is BlockNode.Heading -> flattenText(first.inlines).length
            else -> 0
        }
        val updated = RichDocumentTraversal.update(document, firstId) { merged } ?: return null
        val deleted = RichDocumentTraversal.delete(updated, secondId) ?: return null
        return BlockOperationResult(
            document = deleted,
            caret = DocumentPosition(firstId, utf16Offset = caretOffset)
        )
    }

    private fun applyCharacterFormat(
        document: ParsedDocument,
        range: DocumentRange,
        patch: com.tosin.docprocessor.domain.document.model.style.TextStyle
    ): ParsedDocument? {
        val normalized = range.normalized()
        val locations = RichDocumentTraversal.allBlocks(document)
        val startIndex = locations.indexOfFirst { it.id == normalized.anchor.blockId }
        val endIndex = locations.indexOfFirst { it.id == normalized.focus.blockId }
        if (startIndex < 0 || endIndex < 0) return null
        val first = minOf(startIndex, endIndex)
        val last = maxOf(startIndex, endIndex)
        var updated = document
        var changed = false
        for (index in first..last) {
            val location = locations[index]
            val length = RichDocumentTraversal.textLength(location.block)
            if (length == 0) continue
            val start = if (index == startIndex) normalized.anchor.utf16Offset else 0
            val end = if (index == endIndex) normalized.focus.utf16Offset else length
            val result = RichDocumentTraversal.update(updated, location.id) { block ->
                when (block) {
                    is BlockNode.Paragraph -> block.copy(
                        inlines = formatInlineNodes(block.inlines, start, end, patch)
                    )

                    is BlockNode.Heading -> block.copy(
                        inlines = formatInlineNodes(block.inlines, start, end, patch)
                    )

                    else -> null
                }
            }
            if (result != null) {
                updated = result
                changed = true
            }
        }
        return updated.takeIf { changed }
    }

    private fun insertRichBlock(
        document: ParsedDocument,
        block: BlockNode,
        afterBlockId: StableNodeId?
    ): ParsedDocument = RichDocumentTraversal.insertAfter(document, block, afterBlockId)
        ?: if (afterBlockId == null) document.copy(blocks = listOf(block) + document.blocks)
        else document.copy(blocks = document.blocks + block)

    private fun deleteRichBlock(
        document: ParsedDocument,
        blockId: StableNodeId
    ): ParsedDocument? = RichDocumentTraversal.delete(document, blockId)

    private fun updateSectionBreak(
        document: ParsedDocument,
        blockId: StableNodeId,
        style: SectionStyle
    ): ParsedDocument? = RichDocumentTraversal.update(document, blockId) { block ->
        if (block is BlockNode.SectionBreak) block.copy(style = style) else null
    }

    private fun resourceReferenced(document: ParsedDocument, resourceId: String): Boolean {
        val locations = RichDocumentTraversal.allBlocks(document)
        if (locations.any { blockReferencesResource(it.block, resourceId) }) return true
        // Comment bodies and standalone notes may live outside the block traversal.
        return document.comments.values.any { comment ->
            comment.blocks.any { blockReferencesResource(it, resourceId) }
        } || document.notes.values.any { blockReferencesResource(it, resourceId) }
    }

    private fun blockReferencesResource(block: BlockNode, resourceId: String): Boolean = when (block) {
        is BlockNode.Figure ->
            block.resourceId == resourceId || inlinesReferenceResource(block.caption, resourceId)

        is BlockNode.Paragraph -> inlinesReferenceResource(block.inlines, resourceId)
        is BlockNode.Heading -> inlinesReferenceResource(block.inlines, resourceId)
        is BlockNode.TextBox -> block.blocks.any { blockReferencesResource(it, resourceId) }
        is BlockNode.TableCell -> block.blocks.any { blockReferencesResource(it, resourceId) }
        is BlockNode.Table -> block.rows.any { row ->
            row.cells.any { cell -> cell.blocks.any { blockReferencesResource(it, resourceId) } }
        } || inlinesReferenceResource(block.caption, resourceId)

        is BlockNode.Equation -> inlinesReferenceResource(block.caption, resourceId)
        else -> false
    }

    private fun inlinesReferenceResource(inlines: List<InlineNode>, resourceId: String): Boolean =
        inlines.any { inline ->
            when (inline) {
                is InlineNode.Drawing -> inline.resourceId == resourceId
                is InlineNode.Span -> inlinesReferenceResource(inline.children, resourceId)
                is InlineNode.Hyperlink -> inlinesReferenceResource(inline.children, resourceId)
                is InlineNode.Revision -> inlinesReferenceResource(inline.children, resourceId)
                is InlineNode.ContentControl -> inlinesReferenceResource(inline.children, resourceId)
                is InlineNode.Field -> inlinesReferenceResource(inline.result, resourceId)
                is InlineNode.Ruby ->
                    inlinesReferenceResource(inline.base, resourceId) ||
                            inlinesReferenceResource(inline.rubyText, resourceId)

                is InlineNode.TextBox ->
                    inline.blocks.any { blockReferencesResource(it, resourceId) }

                else -> false
            }
        }

    private fun updateRichBreak(
        document: ParsedDocument,
        blockId: StableNodeId,
        replacement: BlockNode
    ): ParsedDocument? {
        if (replacement !is BlockNode.PageBreak && replacement !is BlockNode.SectionBreak) {
            return null
        }
        return RichDocumentTraversal.update(document, blockId) { block ->
            when {
                block is BlockNode.PageBreak || block is BlockNode.SectionBreak ->
                    when (replacement) {
                        is BlockNode.PageBreak -> replacement.copy(anchor = block.anchor)
                        is BlockNode.SectionBreak -> replacement.copy(anchor = block.anchor)
                        else -> null
                    }

                else -> null
            }
        }
    }

    private fun applyParagraphFormat(
        document: ParsedDocument,
        blockId: StableNodeId,
        patch: com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
    ): ParsedDocument? {
        val blockIndex = findBlockIndex(document.blocks, blockId.value) ?: return null
        val updated = when (val block = document.blocks[blockIndex]) {
            is BlockNode.Paragraph -> block.copy(
                style = mergeParagraphStyle(block.style, patch)
            )

            is BlockNode.Heading -> block.copy(
                style = mergeParagraphStyle(block.style, patch)
            )

            else -> return null
        }
        val blocks = document.blocks.toMutableList()
        blocks[blockIndex] = updated
        return document.copy(blocks = blocks)
    }

    private fun mergeParagraphStyle(
        current: com.tosin.docprocessor.domain.document.model.style.ParagraphStyle,
        patch: com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
    ): com.tosin.docprocessor.domain.document.model.style.ParagraphStyle =
        current.mergedWith(patch)

    private fun mergeInlineNodes(left: List<InlineNode>, right: List<InlineNode>): List<InlineNode> =
        mergeAdjacentText((left + right).filterIsInstance<InlineNode.Text>())

    private fun formatInlineNodes(
        inlines: List<InlineNode>,
        start: Int,
        end: Int,
        patch: com.tosin.docprocessor.domain.document.model.style.TextStyle
    ): List<InlineNode> {
        val text = flattenText(inlines)
        val before = text.take(start.coerceIn(0, text.length))
        val selected = text.substring(start.coerceIn(0, text.length), end.coerceIn(0, text.length))
        val after = text.drop(end.coerceIn(0, text.length))
        val base = typingStyle(inlines, start)
        val nodes = mutableListOf<InlineNode>()
        if (before.isNotEmpty()) nodes += InlineNode.Text(before, base)
        if (selected.isNotEmpty()) nodes += InlineNode.Text(selected, base.mergedWith(patch))
        if (after.isNotEmpty()) nodes += InlineNode.Text(after, base)
        return mergeAdjacentText(nodes)
    }

    private fun updateTableBlock(
        document: ParsedDocument,
        tableId: StableNodeId,
        transform: (BlockNode.Table) -> BlockNode.Table?
    ): ParsedDocument? = RichDocumentTraversal.update(document, tableId) { block ->
        (block as? BlockNode.Table)?.let(transform)
    }

    private fun insertTableCellText(
        document: ParsedDocument,
        cursor: TableCellCursor,
        text: String
    ): ParsedDocument? {
        val resolved = NestedTableSelection.resolve(document, cursor) ?: return null
        val blockId = resolved.contentBlockId ?: return null
        if (text.isEmpty()) return document
        return RichDocumentTraversal.update(document, blockId) { block ->
            when (block) {
                is BlockNode.Paragraph -> block.copy(
                    inlines = insertInlineText(
                        block.inlines, cursor.utf16Offset, text
                    )
                )

                is BlockNode.Heading -> block.copy(
                    inlines = insertInlineText(
                        block.inlines, cursor.utf16Offset, text
                    )
                )

                else -> null
            }
        }
    }

    private fun clearTableRange(
        document: ParsedDocument,
        range: TableCellRange
    ): ParsedDocument? {
        if (!NestedTableSelection.validate(document, range)) return null
        val normalized = range.normalized()
        return updateTableBlock(document, normalized.anchor.tableId) { table ->
            val rows = table.rows.mapIndexed { rowIndex, row ->
                if (rowIndex !in normalized.anchor.rowIndex..normalized.focus.rowIndex) {
                    row
                } else row.copy(cells = row.cells.mapIndexed { columnIndex, cell ->
                    if (columnIndex !in normalized.anchor.columnIndex..normalized.focus.columnIndex) {
                        cell
                    } else {
                        val target = cell.blocks.indexOfFirst {
                            it is BlockNode.Paragraph || it is BlockNode.Heading
                        }
                        if (target < 0) cell else {
                            val blocks = cell.blocks.toMutableList()
                            val block = blocks[target]
                            val inlines = when (block) {
                                is BlockNode.Paragraph -> block.inlines
                                is BlockNode.Heading -> block.inlines
                                else -> emptyList()
                            }
                            val style = typingStyle(inlines, 0)
                            blocks[target] = when (block) {
                                is BlockNode.Paragraph -> block.copy(
                                    inlines = listOf(InlineNode.Text("", style))
                                )

                                is BlockNode.Heading -> block.copy(
                                    inlines = listOf(InlineNode.Text("", style))
                                )

                                else -> block
                            }
                            cell.copy(blocks = blocks)
                        }
                    }
                })
            }
            table.copy(rows = rows)
        }
    }

    private fun insertTableRow(
        document: ParsedDocument,
        tableId: StableNodeId,
        rowIndex: Int
    ): ParsedDocument? = updateTableBlock(document, tableId) { table ->
        val columnCount = table.rows.firstOrNull()?.cells?.size ?: table.gridColumns.size
        if (columnCount <= 0) return@updateTableBlock null
        val cell = BlockNode.TableCell(
            blocks = listOf(BlockNode.Paragraph(inlines = listOf(InlineNode.Text(""))))
        )
        val row = BlockNode.TableRow(
            cells = List(columnCount) { cell },
            isHeader = false
        )
        val rows = table.rows.toMutableList()
        rows.add(rowIndex.coerceIn(0, rows.size), row)
        table.copy(rows = rows)
    }

    private fun deleteTableRow(
        document: ParsedDocument,
        tableId: StableNodeId,
        rowIndex: Int
    ): ParsedDocument? = updateTableBlock(document, tableId) { table ->
        if (table.rows.size <= 1 || rowIndex !in table.rows.indices) return@updateTableBlock null
        table.copy(rows = table.rows.toMutableList().also { it.removeAt(rowIndex) })
    }

    private fun insertTableColumn(
        document: ParsedDocument,
        tableId: StableNodeId,
        columnIndex: Int
    ): ParsedDocument? = updateTableBlock(document, tableId) { table ->
        val rows = table.rows.map { row ->
            val cells = row.cells.toMutableList()
            val at = columnIndex.coerceIn(0, cells.size)
            cells.add(
                at,
                BlockNode.TableCell(
                    blocks = listOf(BlockNode.Paragraph(inlines = listOf(InlineNode.Text(""))))
                )
            )
            row.copy(cells = cells)
        }
        val gridColumns = table.gridColumns.toMutableList()
        val at = columnIndex.coerceIn(0, gridColumns.size)
        gridColumns.add(at, null)
        table.copy(rows = rows, gridColumns = gridColumns)
    }

    private fun deleteTableColumn(
        document: ParsedDocument,
        tableId: StableNodeId,
        columnIndex: Int
    ): ParsedDocument? = updateTableBlock(document, tableId) { table ->
        if (table.rows.isEmpty()) return@updateTableBlock null
        val minColumns = table.rows.minOf { it.cells.size }
        if (minColumns <= 1 || columnIndex !in 0 until minColumns) return@updateTableBlock null
        val rows = table.rows.map { row ->
            row.copy(cells = row.cells.toMutableList().also {
                if (columnIndex in it.indices) it.removeAt(columnIndex)
            })
        }
        val gridColumns = table.gridColumns.toMutableList()
        if (columnIndex in gridColumns.indices) gridColumns.removeAt(columnIndex)
        table.copy(rows = rows, gridColumns = gridColumns)
    }

    private fun setTableRowHeader(
        document: ParsedDocument,
        tableId: StableNodeId,
        rowIndex: Int,
        isHeader: Boolean
    ): ParsedDocument? = updateTableBlock(document, tableId) { table ->
        if (rowIndex !in table.rows.indices) return@updateTableBlock null
        val rows = table.rows.toMutableList()
        rows[rowIndex] = rows[rowIndex].copy(isHeader = isHeader)
        table.copy(rows = rows)
    }

    private fun mergeTableCells(
        document: ParsedDocument,
        tableId: StableNodeId,
        anchorRow: Int,
        anchorColumn: Int,
        focusRow: Int,
        focusColumn: Int
    ): ParsedDocument? = updateTableBlock(document, tableId) { table ->
        val startRow = minOf(anchorRow, focusRow)
        val endRow = maxOf(anchorRow, focusRow)
        val startColumn = minOf(anchorColumn, focusColumn)
        val endColumn = maxOf(anchorColumn, focusColumn)
        if (startRow !in table.rows.indices || endRow !in table.rows.indices) {
            return@updateTableBlock null
        }
        if (startColumn < 0 || endColumn < startColumn) return@updateTableBlock null
        if (startRow == endRow && startColumn == endColumn) return@updateTableBlock null

        // Only plain, unmerged cells can be absorbed; re-merging a span would
        // silently discard its current identity.
        for (rowIndex in startRow..endRow) {
            val cells = table.rows[rowIndex].cells
            if (endColumn >= cells.size) return@updateTableBlock null
            for (columnIndex in startColumn..endColumn) {
                val cell = cells[columnIndex]
                if (cell.style.gridSpan != 1) return@updateTableBlock null
                if (cell.style.verticalMerge != VerticalMerge.NONE) return@updateTableBlock null
            }
        }

        val anchorCell = table.rows[startRow].cells[startColumn]
        val mergedBlocks = buildList {
            for (rowIndex in startRow..endRow) {
                for (columnIndex in startColumn..endColumn) {
                    addAll(table.rows[rowIndex].cells[columnIndex].blocks)
                }
            }
        }.ifEmpty {
            listOf(BlockNode.Paragraph(inlines = listOf(InlineNode.Text(""))))
        }
        val columnSpan = endColumn - startColumn + 1
        val rowSpan = endRow - startRow + 1
        val mergedAnchor = anchorCell.copy(
            blocks = mergedBlocks,
            style = anchorCell.style.copy(
                gridSpan = columnSpan,
                verticalMerge = if (rowSpan > 1) VerticalMerge.RESTART else VerticalMerge.NONE
            )
        )

        val rows = table.rows.mapIndexed { rowIndex, row ->
            if (rowIndex !in startRow..endRow) return@mapIndexed row
            val cells = row.cells.toMutableList()
            if (rowIndex == startRow) {
                cells[startColumn] = mergedAnchor
                repeat(columnSpan - 1) { cells.removeAt(startColumn + 1) }
            } else {
                repeat(columnSpan) {
                    if (startColumn < cells.size) cells.removeAt(startColumn)
                }
                // One covered placeholder per grid column keeps later rows
                // aligned for layout, cursor resolution and ODT export.
                repeat(columnSpan) { offset ->
                    cells.add(
                        startColumn + offset,
                        BlockNode.TableCell(
                            blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("")))),
                            style = CellStyle(verticalMerge = VerticalMerge.CONTINUE)
                        )
                    )
                }
            }
            row.copy(cells = cells)
        }
        table.copy(rows = rows)
    }

    private fun splitTableCell(
        document: ParsedDocument,
        tableId: StableNodeId,
        rowIndex: Int,
        columnIndex: Int
    ): ParsedDocument? = updateTableBlock(document, tableId) { table ->
        val row = table.rows.getOrNull(rowIndex) ?: return@updateTableBlock null
        val cell = row.cells.getOrNull(columnIndex) ?: return@updateTableBlock null
        val columnSpan = cell.style.gridSpan.coerceAtLeast(1)
        val verticalMerge = cell.style.verticalMerge
        if (verticalMerge == VerticalMerge.CONTINUE) return@updateTableBlock null
        if (columnSpan <= 1 && verticalMerge == VerticalMerge.NONE) return@updateTableBlock null

        var verticalSpan = 1
        if (verticalMerge == VerticalMerge.RESTART) {
            var below = rowIndex + 1
            while (below < table.rows.size &&
                table.rows[below].cells.getOrNull(columnIndex)?.style?.verticalMerge ==
                VerticalMerge.CONTINUE
            ) {
                verticalSpan++
                below++
            }
        }

        val rows = table.rows.toMutableList()
        val anchorCells = row.cells.toMutableList()
        if (columnSpan > 1) {
            anchorCells.removeAt(columnIndex)
            anchorCells.addAll(
                columnIndex,
                List(columnSpan) { offset ->
                    if (offset == 0) {
                        cell.copy(
                            style = cell.style.copy(
                                gridSpan = 1,
                                verticalMerge = VerticalMerge.NONE
                            )
                        )
                    } else {
                        BlockNode.TableCell(
                            blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("")))),
                            style = CellStyle(verticalMerge = VerticalMerge.NONE)
                        )
                    }
                }
            )
        } else {
            anchorCells[columnIndex] = cell.copy(
                style = cell.style.copy(verticalMerge = VerticalMerge.NONE)
            )
        }
        rows[rowIndex] = row.copy(cells = anchorCells)

        if (verticalMerge == VerticalMerge.RESTART) {
            for (offset in 1 until verticalSpan) {
                val coveredRow = rows[rowIndex + offset]
                val cells = coveredRow.cells.toMutableList()
                for (column in columnIndex until (columnIndex + columnSpan)
                    .coerceAtMost(cells.size)) {
                    val covered = cells[column]
                    if (covered.style.verticalMerge != VerticalMerge.CONTINUE) continue
                    cells[column] = covered.copy(
                        blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("")))),
                        style = covered.style.copy(verticalMerge = VerticalMerge.NONE)
                    )
                }
                rows[rowIndex + offset] = coveredRow.copy(cells = cells)
            }
        }
        table.copy(rows = rows)
    }

    private fun insert(
        document: ParsedDocument,
        position: DocumentPosition,
        text: String
    ): TextEditResult {
        if (text.isEmpty()) return TextEditResult(document, position)
        // Traversal-based so text edits reach paragraphs/headings nested inside
        // tables, text boxes, list items and story containers without flattening.
        val updated = RichDocumentTraversal.update(document, position.blockId) { block ->
            insertIntoBlock(block, position, text)?.block
        } ?: return TextEditResult(document, null)
        val offset = position.utf16Offset.coerceAtLeast(0)
        return TextEditResult(
            document = updated,
            caret = position.copy(utf16Offset = offset + text.length)
        )
    }

    private fun delete(
        document: ParsedDocument,
        range: DocumentRange
    ): TextEditResult {
        if (range.anchor.blockId != range.focus.blockId) {
            val normalized = range.normalized()
            val firstIndex = findBlockIndex(document.blocks, normalized.anchor.blockId.value)
            val lastIndex = findBlockIndex(document.blocks, normalized.focus.blockId.value)
            if (firstIndex == null || lastIndex == null || lastIndex <= firstIndex) {
                return TextEditResult(document, normalized.anchor)
            }
            val first = document.blocks[firstIndex]
            val last = document.blocks[lastIndex]
            val firstText = when (first) {
                is BlockNode.Paragraph -> flattenText(first.inlines)
                is BlockNode.Heading -> flattenText(first.inlines)
                else -> return TextEditResult(document, normalized.anchor)
            }
            val lastText = when (last) {
                is BlockNode.Paragraph -> flattenText(last.inlines)
                is BlockNode.Heading -> flattenText(last.inlines)
                else -> return TextEditResult(document, normalized.anchor)
            }
            val prefix = firstText.take(normalized.anchor.utf16Offset.coerceIn(0, firstText.length))
            val suffix = lastText.drop(normalized.focus.utf16Offset.coerceIn(0, lastText.length))
            val firstStyle = when (first) {
                is BlockNode.Paragraph -> typingStyle(first.inlines, normalized.anchor.utf16Offset)
                is BlockNode.Heading -> typingStyle(first.inlines, normalized.anchor.utf16Offset)
                else -> com.tosin.docprocessor.domain.document.model.style.TextStyle()
            }
            val blocks = document.blocks.toMutableList()
            val merged = when (first) {
                is BlockNode.Paragraph -> first.copy(
                    inlines = listOf(InlineNode.Text(prefix + suffix, firstStyle))
                )

                is BlockNode.Heading -> first.copy(
                    inlines = listOf(InlineNode.Text(prefix + suffix, firstStyle))
                )

                else -> return TextEditResult(document, normalized.anchor)
            }
            blocks[firstIndex] = merged
            for (index in lastIndex downTo firstIndex + 1) {
                blocks.removeAt(index)
            }
            val caret = DocumentPosition(
                blockId = normalized.anchor.blockId,
                utf16Offset = prefix.length
            )
            return TextEditResult(document.copy(blocks = blocks), caret)
        }
        val start = minOf(range.anchor.utf16Offset, range.focus.utf16Offset).coerceAtLeast(0)
        val end = maxOf(range.anchor.utf16Offset, range.focus.utf16Offset).coerceAtLeast(start)
        val updated = RichDocumentTraversal.update(document, range.anchor.blockId) { block ->
            deleteFromBlock(block, start, end)
        } ?: return TextEditResult(document, range.anchor)
        return TextEditResult(
            document = updated,
            caret = range.anchor.copy(utf16Offset = start)
        )
    }

    private data class BlockEdit(val block: BlockNode)

    private fun insertIntoBlock(
        block: BlockNode,
        position: DocumentPosition,
        text: String
    ): BlockEdit? = when (block) {
        is BlockNode.Paragraph -> BlockEdit(
            block.copy(inlines = insertInlineText(block.inlines, position.utf16Offset, text))
        )

        is BlockNode.Heading -> BlockEdit(
            block.copy(inlines = insertInlineText(block.inlines, position.utf16Offset, text))
        )

        is BlockNode.ListBlock -> {
            val index = position.inlineId?.value?.substringAfter("/item:", "")
                ?.toIntOrNull() ?: 0
            val item = block.items.getOrNull(index) ?: return null
            val updatedBlocks = item.blocks.toMutableList()
            val localIndex = findParagraphOrHeadingIndex(updatedBlocks)
                ?: return null
            val updated = insertIntoBlock(updatedBlocks[localIndex], position, text)
                ?: return null
            updatedBlocks[localIndex] = updated.block
            BlockEdit(block.copy(items = block.items.toMutableList().also {
                it[index] = item.copy(blocks = updatedBlocks)
            }))
        }

        is BlockNode.Table -> insertIntoTable(block, position, text)?.let(::BlockEdit)
        else -> null
    }

    private fun deleteFromBlock(block: BlockNode, start: Int, end: Int): BlockNode? =
        when (block) {
            is BlockNode.Paragraph -> block.copy(
                inlines = deleteInlineText(block.inlines, start, end)
            )

            is BlockNode.Heading -> block.copy(
                inlines = deleteInlineText(block.inlines, start, end)
            )

            is BlockNode.Table -> deleteFromTable(block, start, end)
            else -> null
        }

    private fun insertIntoTable(
        table: BlockNode.Table,
        position: DocumentPosition,
        text: String
    ): BlockNode.Table? {
        val cellIndex = position.inlineId?.value
            ?.substringAfter("/cell:", "")
            ?.substringBefore("/")
            ?.toIntOrNull() ?: return null
        val rows = table.rows.toMutableList()
        for (rowIndex in rows.indices) {
            val row = rows[rowIndex]
            val cells = row.cells.toMutableList()
            var remaining = cellIndex
            for (cellIndexInRow in cells.indices) {
                if (remaining == 0) {
                    val blocks = cells[cellIndexInRow].blocks.toMutableList()
                    val localIndex = findParagraphOrHeadingIndex(blocks) ?: return null
                    val updated = insertIntoBlock(blocks[localIndex], position, text)
                        ?: return null
                    blocks[localIndex] = updated.block
                    cells[cellIndexInRow] = cells[cellIndexInRow].copy(blocks = blocks)
                    rows[rowIndex] = row.copy(cells = cells)
                    return table.copy(rows = rows)
                }
                remaining--
            }
        }
        return null
    }

    private fun deleteFromTable(
        table: BlockNode.Table,
        start: Int,
        end: Int
    ): BlockNode.Table? {
        val rows = table.rows.toMutableList()
        var changed = false
        for (rowIndex in rows.indices) {
            val row = rows[rowIndex]
            val cells = row.cells.toMutableList()
            for (cellIndex in cells.indices) {
                val blocks = cells[cellIndex].blocks.toMutableList()
                val localIndex = findParagraphOrHeadingIndex(blocks)
                if (localIndex != null) {
                    val updated = deleteFromBlock(blocks[localIndex], start, end)
                    if (updated != null) {
                        blocks[localIndex] = updated
                        cells[cellIndex] = cells[cellIndex].copy(blocks = blocks)
                        changed = true
                    }
                }
            }
            if (changed) {
                rows[rowIndex] = row.copy(cells = cells)
            }
        }
        return if (changed) table.copy(rows = rows) else null
    }

    private fun insertInlineText(
        inlines: List<InlineNode>,
        offset: Int,
        text: String
    ): List<InlineNode> =
        InlineTreeEditing.insertText(inlines, offset, text, typingStyle(inlines, offset))

    private fun deleteInlineText(
        inlines: List<InlineNode>,
        start: Int,
        end: Int
    ): List<InlineNode> {
        val deleted = InlineTreeEditing.deleteRange(inlines, start, end)
        if (deleted.isEmpty()) {
            return listOf(InlineNode.Text("", typingStyle(inlines, start)))
        }
        return deleted
    }

    private fun flattenText(inlines: List<InlineNode>): String =
        inlines.joinToString("") { inline ->
            when (inline) {
                is InlineNode.Text -> inline.text
                is InlineNode.Span -> flattenText(inline.children)
                is InlineNode.Hyperlink -> flattenText(inline.children)
                is InlineNode.Revision -> flattenText(inline.children)
                is InlineNode.ContentControl -> flattenText(inline.children)
                is InlineNode.Field -> flattenText(inline.result)
                is InlineNode.CrossReference -> inline.text.orEmpty()
                is InlineNode.Citation -> inline.text.orEmpty()
                is InlineNode.MailMergeField -> inline.displayText.orEmpty()
                else -> ""
            }
        }

    private fun typingStyle(
        inlines: List<InlineNode>,
        offset: Int
    ): com.tosin.docprocessor.domain.document.model.style.TextStyle {
        var remaining = offset.coerceAtLeast(0)
        fun find(nodes: List<InlineNode>): com.tosin.docprocessor.domain.document.model.style.TextStyle? {
            for (node in nodes) {
                when (node) {
                    is InlineNode.Text -> {
                        if (remaining <= node.text.length) return node.style
                        remaining -= node.text.length
                    }

                    is InlineNode.Span -> find(node.children)?.let { return it }
                    is InlineNode.Hyperlink -> find(node.children)?.let { return it }
                    is InlineNode.Revision -> find(node.children)?.let { return it }
                    is InlineNode.ContentControl -> find(node.children)?.let { return it }
                    else -> Unit
                }
            }
            return nodes.lastOrNull { it is InlineNode.Text }
                ?.let { (it as InlineNode.Text).style }
        }
        return find(inlines) ?: com.tosin.docprocessor.domain.document.model.style.TextStyle()
    }

    private fun mergeAdjacentText(nodes: List<InlineNode>): List<InlineNode> {
        val merged = mutableListOf<InlineNode.Text>()
        nodes.filterIsInstance<InlineNode.Text>().forEach { node ->
            val last = merged.lastOrNull()
            if (last != null && last.style == node.style) {
                merged[merged.lastIndex] = last.copy(text = last.text + node.text)
            } else {
                merged += node
            }
        }
        return merged
    }

    private fun findBlockIndex(blocks: List<BlockNode>, blockId: String): Int? {
        blocks.forEachIndexed { index, block ->
            val id = blockIdentity(block, "root:$index")
            if (id == blockId) return index
        }
        return null
    }

    private fun blockIdentity(block: BlockNode, path: String): String =
        com.tosin.docprocessor.domain.document.model.DocumentIdentity
            .blockId(block.anchor, path).value

    private fun findParagraphOrHeadingIndex(blocks: List<BlockNode>): Int? =
        blocks.indexOfFirst {
            it is BlockNode.Paragraph || it is BlockNode.Heading
        }.takeIf { it >= 0 }
}
