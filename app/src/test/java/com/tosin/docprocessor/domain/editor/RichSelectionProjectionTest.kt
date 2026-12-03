package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentPosition
import com.tosin.docprocessor.domain.document.model.DocumentRange
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.SourceAnchor
import com.tosin.docprocessor.domain.document.model.StableNodeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P4-T12: rich [DocumentRange] ↔ flat [DocumentSelection] projection used to
 * restore caret/selection through undo/redo and to record accurate
 * `selectionBefore` on transactions.
 */
class RichSelectionProjectionTest {

    private fun paragraph(id: String, text: String) = BlockNode.Paragraph(
        inlines = listOf(InlineNode.Text(text)),
        anchor = SourceAnchor(part = "word/document.xml", nativeId = id)
    )

    private fun heading(id: String, text: String, level: Int = 1) = BlockNode.Heading(
        inlines = listOf(InlineNode.Text(text)),
        level = level,
        anchor = SourceAnchor(part = "word/document.xml", nativeId = id)
    )

    private fun position(id: String, offset: Int) =
        DocumentPosition(StableNodeId(id), utf16Offset = offset)

    private fun range(anchorId: String, anchorOffset: Int, focusId: String, focusOffset: Int) =
        DocumentRange(position(anchorId, anchorOffset), position(focusId, focusOffset))

    private val document = ParsedDocument(
        blocks = listOf(
            paragraph("p1", "hello"),
            heading("h1", "title"),
            paragraph("p2", "world")
        )
    )

    @Test
    fun `same-block range projects to a flat Range`() {
        val selection = RichSelectionProjection.toFlatSelection(
            document, range("p1", 1, "p1", 4)
        )
        val range = selection as DocumentSelection.Range
        assertEquals("p1", range.elementId)
        assertEquals(1, range.start)
        assertEquals(4, range.end)
        assertEquals(DocumentSelection.Kind.PARAGRAPH_TEXT, range.kind)
    }

    @Test
    fun `cross-block range projects to ordered Parts with clamped edges`() {
        val selection = RichSelectionProjection.toFlatSelection(
            document, range("p1", 3, "p2", 2)
        ) as DocumentSelection.Parts
        assertEquals(3, selection.parts.size)
        assertEquals(DocumentSelection.Range("p1", 3, 5), selection.parts[0])
        assertEquals(DocumentSelection.Range("h1", 0, 5, DocumentSelection.Kind.HEADING_TEXT), selection.parts[1])
        assertEquals(DocumentSelection.Range("p2", 0, 2), selection.parts[2])
    }

    @Test
    fun `backward selection normalizes to document order`() {
        val selection = RichSelectionProjection.toFlatSelection(
            document, range("p2", 4, "p1", 1)
        ) as DocumentSelection.Parts
        assertEquals("p1", selection.elementId)
        assertEquals(1, selection.parts.first().start)
        assertEquals(4, selection.parts.last().end)
    }

    @Test
    fun `offsets clamp to block text length`() {
        val selection = RichSelectionProjection.toFlatSelection(
            document, range("p1", -3, "p1", 999)
        ) as DocumentSelection.Range
        assertEquals(0, selection.start)
        assertEquals(5, selection.end)
    }

    @Test
    fun `unresolvable endpoint returns null`() {
        assertNull(
            RichSelectionProjection.toFlatSelection(
                document, range("missing", 0, "p1", 2)
            )
        )
    }

    @Test
    fun `flat range round-trips through rich positions`() {
        val flat = DocumentSelection.Range("p1", 1, 4)
        val rich = RichSelectionProjection.fromFlatSelection(document, flat)!!
        assertEquals(StableNodeId("p1"), rich.anchor.blockId)
        assertEquals(1, rich.anchor.utf16Offset)
        assertEquals(4, rich.focus.utf16Offset)
        val back = RichSelectionProjection.toFlatSelection(document, rich)
        assertEquals(flat, back)
    }

    @Test
    fun `flat parts use first start and last end as rich endpoints`() {
        val flat = DocumentSelection.Parts(
            listOf(
                DocumentSelection.Range("p1", 2, 5),
                DocumentSelection.Range("p2", 0, 3)
            )
        )
        val rich = RichSelectionProjection.fromFlatSelection(document, flat)!!
        assertEquals(position("p1", 2), rich.anchor)
        assertEquals(position("p2", 3), rich.focus)
    }

    @Test
    fun `flat selection with unresolvable parts still maps endpoints`() {
        val flat = DocumentSelection.Parts(
            listOf(
                DocumentSelection.Range("p1", 0, 2),
                DocumentSelection.Range("gone", 0, 9),
                DocumentSelection.Range("p2", 1, 4)
            )
        )
        val rich = RichSelectionProjection.fromFlatSelection(document, flat)!!
        assertEquals(position("p1", 0), rich.anchor)
        assertEquals(position("p2", 4), rich.focus)
    }

    @Test
    fun `nested block selection does not resolve to flat offsets`() {
        val table = BlockNode.Table(
            rows = listOf(
                BlockNode.TableRow(
                    cells = listOf(
                        BlockNode.TableCell(
                            blocks = listOf(paragraph("cell-p", "inside"))
                        )
                    )
                )
            ),
            anchor = SourceAnchor(part = "word/document.xml", nativeId = "t1")
        )
        val doc = ParsedDocument(blocks = listOf(table))
        assertNull(
            RichSelectionProjection.fromFlatSelection(
                doc, DocumentSelection.Range("cell-p", 0, 3)
            )
        )
        assertTrue(
            RichSelectionProjection.toFlatSelection(
                doc, DocumentRange(position("cell-p", 0), position("cell-p", 3))
            ) == null
        )
    }
}
