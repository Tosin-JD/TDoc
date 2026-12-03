package com.tosin.docprocessor.ui.editor.input

import com.tosin.docprocessor.domain.document.BlockTreeMapper
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentPosition
import com.tosin.docprocessor.domain.document.model.DocumentRange
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.editor.RichDocumentTraversal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class DocumentKeyboardControllerTest {

    private val controller = DocumentKeyboardController(blocksPerPage = 2)

    private fun paragraph(text: String) =
        BlockNode.Paragraph(inlines = listOf(InlineNode.Text(text)))

    private fun document(vararg texts: String): Pair<ParsedDocument, List<String>> {
        val blocks = texts.map(::paragraph)
        val doc = ParsedDocument(blocks = blocks)
        val ids = RichDocumentTraversal.allBlocks(doc).map { it.id.value }
        return doc to ids
    }

    private fun position(id: String, offset: Int) =
        DocumentPosition(com.tosin.docprocessor.domain.document.model.StableNodeId(id), utf16Offset = offset)

    private fun move(
        doc: ParsedDocument,
        range: DocumentRange,
        direction: CaretMoveDirection,
        extend: Boolean = false,
        byWord: Boolean = false
    ) = controller.move(
        doc,
        range,
        DocumentKeyAction.MoveCaret(direction, extendSelection = extend, byWord = byWord)
    )

    @Test
    fun `right and left cross block boundaries`() {
        val (doc, ids) = document("ab", "cd")
        val caret = DocumentRange(position(ids[0], 2), position(ids[0], 2))

        val right = move(doc, caret, CaretMoveDirection.RIGHT)!!
        assertEquals(ids[1], right.selection.focus.blockId.value)
        assertEquals(0, right.selection.focus.utf16Offset)

        val left = move(
            doc,
            right.selection,
            CaretMoveDirection.LEFT
        )!!
        assertEquals(ids[0], left.selection.focus.blockId.value)
        assertEquals(2, left.selection.focus.utf16Offset)
    }

    @Test
    fun `shift extends selection while plain movement collapses`() {
        val (doc, ids) = document("abc")
        val caret = DocumentRange(position(ids[0], 1), position(ids[0], 1))

        val extended = move(doc, caret, CaretMoveDirection.RIGHT, extend = true)!!
        assertEquals(1, extended.selection.anchor.utf16Offset)
        assertEquals(2, extended.selection.focus.utf16Offset)

        val collapsed = move(doc, extended.selection, CaretMoveDirection.RIGHT)!!
        assertEquals(collapsed.selection.anchor, collapsed.selection.focus)
        assertEquals(3, collapsed.selection.focus.utf16Offset)
    }

    @Test
    fun `word movement uses unicode word boundaries`() {
        val (doc, ids) = document("hello world")
        val caret = DocumentRange(position(ids[0], 0), position(ids[0], 0))

        val next = move(doc, caret, CaretMoveDirection.RIGHT, byWord = true)!!
        assertEquals(5, next.selection.focus.utf16Offset)

        val previous = move(doc, next.selection, CaretMoveDirection.LEFT, byWord = true)!!
        assertEquals(0, previous.selection.focus.utf16Offset)
    }

    @Test
    fun `line and document boundaries resolve`() {
        val (doc, ids) = document("abc", "def")
        val caret = DocumentRange(position(ids[0], 1), position(ids[0], 1))

        val lineStart = move(doc, caret, CaretMoveDirection.LINE_START)!!
        assertEquals(0, lineStart.selection.focus.utf16Offset)

        val lineEnd = move(doc, caret, CaretMoveDirection.LINE_END)!!
        assertEquals(3, lineEnd.selection.focus.utf16Offset)

        val docEnd = move(doc, caret, CaretMoveDirection.DOC_END)!!
        assertEquals(ids[1], docEnd.selection.focus.blockId.value)
        assertEquals(3, docEnd.selection.focus.utf16Offset)

        val docStart = move(doc, docEnd.selection, CaretMoveDirection.DOC_START)!!
        assertEquals(ids[0], docStart.selection.focus.blockId.value)
        assertEquals(0, docStart.selection.focus.utf16Offset)
    }

    @Test
    fun `page movement steps by the configured block count`() {
        val (doc, ids) = document("a", "b", "c", "d", "e")
        val caret = DocumentRange(position(ids[0], 0), position(ids[0], 0))

        val down = move(doc, caret, CaretMoveDirection.PAGE_DOWN)!!
        assertEquals(ids[2], down.selection.focus.blockId.value)

        val up = move(doc, down.selection, CaretMoveDirection.PAGE_UP)!!
        assertEquals(ids[0], up.selection.focus.blockId.value)
    }

    @Test
    fun `right at end of a table cell moves into the next cell`() {
        val table = BlockNode.Table(
            rows = listOf(
                BlockNode.TableRow(
                    cells = listOf(
                        BlockNode.TableCell(blocks = listOf(paragraph("a"))),
                        BlockNode.TableCell(blocks = listOf(paragraph("b")))
                    )
                )
            )
        )
        val doc = ParsedDocument(blocks = listOf(table))
        val cellBlocks = RichDocumentTraversal.allBlocks(doc)
            .filter { it.block is BlockNode.Paragraph }
        val first = cellBlocks[0]
        val second = cellBlocks[1]

        val caret = DocumentRange(
            DocumentPosition(first.id, utf16Offset = 1),
            DocumentPosition(first.id, utf16Offset = 1)
        )
        val result = move(doc, caret, CaretMoveDirection.RIGHT)!!

        assertEquals(second.id.value, result.selection.focus.blockId.value)
        assertEquals(0, result.selection.focus.utf16Offset)
    }

    @Test
    fun `down moves to the next table row in the same column`() {
        val table = BlockNode.Table(
            rows = listOf(
                BlockNode.TableRow(
                    cells = listOf(
                        BlockNode.TableCell(blocks = listOf(paragraph("a"))),
                        BlockNode.TableCell(blocks = listOf(paragraph("b")))
                    )
                ),
                BlockNode.TableRow(
                    cells = listOf(
                        BlockNode.TableCell(blocks = listOf(paragraph("c"))),
                        BlockNode.TableCell(blocks = listOf(paragraph("d")))
                    )
                )
            )
        )
        val doc = ParsedDocument(blocks = listOf(table))
        val cells = RichDocumentTraversal.allBlocks(doc).filter { it.block is BlockNode.Paragraph }
        val topRight = cells[1]
        val bottomRight = cells[3]

        val caret = DocumentRange(
            DocumentPosition(topRight.id, utf16Offset = 0),
            DocumentPosition(topRight.id, utf16Offset = 0)
        )
        val result = move(doc, caret, CaretMoveDirection.DOWN)!!

        assertEquals(bottomRight.id.value, result.selection.focus.blockId.value)
        assertEquals(true, result.movedAcrossTable)
    }

    @Test
    fun `select all spans the whole rich document`() {
        val (doc, ids) = document("aa", "bb")
        val range = controller.selectAll(doc)

        assertNotNull(range)
        assertEquals(ids.first(), range!!.anchor.blockId.value)
        assertEquals(0, range.anchor.utf16Offset)
        assertEquals(ids.last(), range.focus.blockId.value)
        assertEquals(2, range.focus.utf16Offset)
    }
}
