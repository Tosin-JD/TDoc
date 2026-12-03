package com.tosin.docprocessor.ui.editor.input

import com.tosin.docprocessor.domain.document.BlockTreeMapper
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentPosition
import com.tosin.docprocessor.domain.document.model.DocumentRange
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.StableNodeId
import com.tosin.docprocessor.domain.editor.NestedTableSelection
import com.tosin.docprocessor.domain.editor.RichBlockLocation
import com.tosin.docprocessor.domain.editor.RichDocumentTraversal
import com.tosin.docprocessor.domain.editor.TableCellCursor
import com.tosin.docprocessor.domain.editor.WordBoundaryPolicy

/**
 * Resolves hardware-keyboard caret/selection commands against the rich model.
 *
 * This is intentionally independent of Compose fields: every movement is a
 * [DocumentPosition]/[DocumentRange] update, including movement into and out of
 * nested table cells and across block boundaries.
 */
class DocumentKeyboardController(
    private val blocksPerPage: Int = 10
) {

    data class MoveResult(
        val selection: DocumentRange,
        val movedAcrossBlock: Boolean,
        val movedAcrossTable: Boolean
    )

    fun move(
        document: ParsedDocument,
        selection: DocumentRange?,
        action: DocumentKeyAction.MoveCaret
    ): MoveResult? {
        val current = selection ?: collapsedAtDocumentStart(document) ?: return null
        val focus = current.focus
        val target = targetFor(document, focus, action) ?: return null
        val movedTable = tableCellAt(document, focus.blockId) != null ||
            tableCellAt(document, target.blockId) != null
        val movedBlock = focus.blockId != target.blockId
        val anchor = if (action.extendSelection) current.anchor else target
        return MoveResult(
            selection = DocumentRange(anchor, target),
            movedAcrossBlock = movedBlock,
            movedAcrossTable = movedTable
        )
    }

    fun selectAll(document: ParsedDocument): DocumentRange? {
        val blocks = textBlocks(document)
        val first = blocks.firstOrNull() ?: return null
        val last = blocks.lastOrNull() ?: return null
        return DocumentRange(
            DocumentPosition(first.id, utf16Offset = 0),
            DocumentPosition(last.id, utf16Offset = textLength(last.block))
        )
    }

    /** Collapsed caret at the start/end of the whole document. */
    fun documentBoundary(document: ParsedDocument, end: Boolean): DocumentPosition? {
        val blocks = textBlocks(document)
        val block = if (end) blocks.lastOrNull() else blocks.firstOrNull()
        return block?.let {
            DocumentPosition(it.id, utf16Offset = if (end) textLength(it.block) else 0)
        }
    }

    private fun targetFor(
        document: ParsedDocument,
        position: DocumentPosition,
        action: DocumentKeyAction.MoveCaret
    ): DocumentPosition? = when (action.direction) {
        CaretMoveDirection.LEFT -> moveHorizontal(document, position, forward = false, byWord = action.byWord)
        CaretMoveDirection.RIGHT -> moveHorizontal(document, position, forward = true, byWord = action.byWord)
        CaretMoveDirection.UP -> moveVertical(document, position, forward = false)
        CaretMoveDirection.DOWN -> moveVertical(document, position, forward = true)
        CaretMoveDirection.LINE_START -> position.copy(utf16Offset = 0)
        CaretMoveDirection.LINE_END -> position.copy(utf16Offset = textLengthAt(document, position.blockId))
        CaretMoveDirection.PAGE_UP -> moveByPage(document, position, forward = false)
        CaretMoveDirection.PAGE_DOWN -> moveByPage(document, position, forward = true)
        CaretMoveDirection.DOC_START -> documentBoundary(document, end = false)
        CaretMoveDirection.DOC_END -> documentBoundary(document, end = true)
    }

    private fun moveHorizontal(
        document: ParsedDocument,
        position: DocumentPosition,
        forward: Boolean,
        byWord: Boolean
    ): DocumentPosition? {
        val text = textAt(document, position.blockId)
        val offset = position.utf16Offset.coerceIn(0, text.length)
        if (byWord) {
            val word = WordBoundaryPolicy.wordRangeAt(text, offset)
            if (word != null) {
                return if (forward) {
                    if (word.last + 1 < text.length) {
                        position.copy(utf16Offset = word.last + 1)
                    } else {
                        adjacentBlock(document, position.blockId, forward = true)
                            ?.let { DocumentPosition(it.id, utf16Offset = 0) }
                    }
                } else {
                    if (word.first > 0) {
                        position.copy(utf16Offset = word.first)
                    } else if (offset > 0) {
                        position.copy(utf16Offset = 0)
                    } else {
                        adjacentBlock(document, position.blockId, forward = false)
                            ?.let { DocumentPosition(it.id, utf16Offset = textLength(it.block)) }
                    }
                }
            }
        }
        if (forward) {
            return if (offset < text.length) {
                position.copy(utf16Offset = offset + 1)
            } else {
                adjacentTableCell(document, position.blockId, forward = true)
                    ?: adjacentBlock(document, position.blockId, forward = true)
                        ?.let { DocumentPosition(it.id, utf16Offset = 0) }
            }
        }
        return if (offset > 0) {
            position.copy(utf16Offset = offset - 1)
        } else {
            adjacentTableCell(document, position.blockId, forward = false)
                ?: adjacentBlock(document, position.blockId, forward = false)
                    ?.let { DocumentPosition(it.id, utf16Offset = textLength(it.block)) }
        }
    }

    private fun moveVertical(
        document: ParsedDocument,
        position: DocumentPosition,
        forward: Boolean
    ): DocumentPosition? {
        val cell = tableCellAt(document, position.blockId)
        if (cell != null) {
            val rowDelta = if (forward) 1 else -1
            val target = NestedTableSelection.resolve(
                document,
                cell.copy(
                    rowIndex = cell.rowIndex + rowDelta,
                    blockId = null,
                    utf16Offset = 0
                )
            )
            if (target != null) {
                val contentId = target.contentBlockId
                if (contentId != null) {
                    val length = textLengthAt(document, contentId)
                    return DocumentPosition(
                        contentId,
                        utf16Offset = position.utf16Offset.coerceIn(0, length)
                    )
                }
            }
        }
        return adjacentBlock(document, position.blockId, forward = forward)?.let {
            val length = textLength(it.block)
            DocumentPosition(it.id, utf16Offset = position.utf16Offset.coerceIn(0, length))
        }
    }

    private fun moveByPage(
        document: ParsedDocument,
        position: DocumentPosition,
        forward: Boolean
    ): DocumentPosition? {
        val blocks = textBlocks(document)
        val index = blocks.indexOfFirst { it.id == position.blockId }
        if (index < 0) return null
        val step = if (forward) blocksPerPage else -blocksPerPage
        val targetIndex = (index + step).coerceIn(0, blocks.lastIndex)
        val target = blocks[targetIndex]
        val length = textLength(target.block)
        return DocumentPosition(target.id, utf16Offset = position.utf16Offset.coerceIn(0, length))
    }

    /** Next/previous cell in row-major order when the caret is inside a table. */
    private fun adjacentTableCell(
        document: ParsedDocument,
        blockId: StableNodeId,
        forward: Boolean
    ): DocumentPosition? {
        val cell = tableCellAt(document, blockId) ?: return null
        val table = RichDocumentTraversal.find(document, cell.tableId)?.block as? BlockNode.Table
            ?: return null
        val columns = table.rows.getOrNull(cell.rowIndex)?.cells?.size ?: return null
        val next = if (forward) {
            if (cell.columnIndex + 1 < columns) {
                cell.copy(columnIndex = cell.columnIndex + 1)
            } else {
                cell.copy(rowIndex = cell.rowIndex + 1, columnIndex = 0)
            }
        } else {
            if (cell.columnIndex > 0) {
                cell.copy(columnIndex = cell.columnIndex - 1)
            } else {
                val previousRow = table.rows.getOrNull(cell.rowIndex - 1) ?: return null
                cell.copy(
                    rowIndex = cell.rowIndex - 1,
                    columnIndex = previousRow.cells.lastIndex
                )
            }
        }
        val resolved = NestedTableSelection.resolve(
            document,
            next.copy(blockId = null, utf16Offset = 0)
        ) ?: return null
        val contentId = resolved.contentBlockId ?: return null
        return DocumentPosition(
            contentId,
            utf16Offset = if (forward) 0 else textLengthAt(document, contentId)
        )
    }

    /**
     * Resolves the enclosing table cell of a nested text block. Returns null when
     * [blockId] is body-level content or lives in a non-table container.
     */
    fun tableCellAt(document: ParsedDocument, blockId: StableNodeId): TableCellCursor? {
        val location = RichDocumentTraversal.find(document, blockId) ?: return null
        val table = RichDocumentTraversal.allBlocks(document)
            .filter { it.block is BlockNode.Table }
            .filter { location.path.startsWith("${it.path}:row:") }
            .maxByOrNull { it.path.length }
            ?: return null
        val remainder = location.path.removePrefix("${table.path}:row:")
        val row = remainder.substringBefore(":cell:").toIntOrNull() ?: return null
        val afterCell = remainder.substringAfter(":cell:", "")
        val column = afterCell.substringBefore(":").toIntOrNull() ?: return null
        return TableCellCursor(
            tableId = table.id,
            rowIndex = row,
            columnIndex = column,
            blockId = blockId,
            utf16Offset = 0
        )
    }

    private fun adjacentBlock(
        document: ParsedDocument,
        blockId: StableNodeId,
        forward: Boolean
    ): RichBlockLocation? {
        val blocks = textBlocks(document)
        val index = blocks.indexOfFirst { it.id == blockId }
        if (index < 0) return null
        return blocks.getOrNull(if (forward) index + 1 else index - 1)
    }

    private fun textBlocks(document: ParsedDocument): List<RichBlockLocation> =
        RichDocumentTraversal.allBlocks(document).filter { textLength(it.block) > 0 || it.block.isTextParagraph() }

    private fun textAt(document: ParsedDocument, blockId: StableNodeId): String {
        val block = RichDocumentTraversal.find(document, blockId)?.block ?: return ""
        return when (block) {
            is BlockNode.Paragraph -> BlockTreeMapper.inlineText(block.inlines)
            is BlockNode.Heading -> BlockTreeMapper.inlineText(block.inlines)
            else -> ""
        }
    }

    private fun textLengthAt(document: ParsedDocument, blockId: StableNodeId): Int =
        RichDocumentTraversal.find(document, blockId)?.let { textLength(it.block) } ?: 0

    private fun textLength(block: BlockNode): Int = when (block) {
        is BlockNode.Paragraph -> BlockTreeMapper.inlineText(block.inlines).length
        is BlockNode.Heading -> BlockTreeMapper.inlineText(block.inlines).length
        else -> 0
    }

    private fun BlockNode.isTextParagraph(): Boolean =
        this is BlockNode.Paragraph || this is BlockNode.Heading

    private fun collapsedAtDocumentStart(document: ParsedDocument): DocumentRange? =
        documentBoundary(document, end = false)?.let { DocumentRange(it, it) }
}
