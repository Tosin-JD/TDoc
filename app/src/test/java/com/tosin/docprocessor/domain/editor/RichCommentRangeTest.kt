package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.CommentDefinition
import com.tosin.docprocessor.domain.document.model.DocumentIdentity
import com.tosin.docprocessor.domain.document.model.DocumentPosition
import com.tosin.docprocessor.domain.document.model.DocumentRange
import com.tosin.docprocessor.domain.document.model.DocumentRevision
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.StableNodeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P4-T07: comment ranges are authored through rich transactions — boundary
 * markers plus a comment reference at the range end, with the definition
 * registered in the same commit.
 */
class RichCommentRangeTest {

    private fun paragraph(text: String) =
        BlockNode.Paragraph(inlines = listOf(InlineNode.Text(text)))

    private fun pos(blockId: String, offset: Int) =
        DocumentPosition(StableNodeId(blockId), utf16Offset = offset)

    private fun range(startBlock: String, startOffset: Int, endBlock: String, endOffset: Int) =
        DocumentRange(pos(startBlock, startOffset), pos(endBlock, endOffset))

    private fun inlinesOf(document: ParsedDocument, blockId: String): List<InlineNode> {
        val block = document.blocks.first {
            DocumentIdentity.blockId(it.anchor, "root:${document.blocks.indexOf(it)}").value == blockId
        } as BlockNode.Paragraph
        return block.inlines
    }

    @Test
    fun `comment range marks start and end with reference`() {
        val p = paragraph("hello world")
        val blockId = DocumentIdentity.blockId(p.anchor, "root:0").value
        val store = RichDocumentStore(ParsedDocument(blocks = listOf(p)))

        val result = RichAnnotationPolicy.addCommentRange(
            store,
            CommentDefinition(id = "c1", author = "Ada", text = "look"),
            range(blockId, 0, blockId, 5)
        )

        assertTrue(result is DocumentEditResult.Success)
        assertEquals("look", store.document.comments["c1"]?.text)
        val inlines = inlinesOf(store.document, blockId)
        val start = inlines.indexOfFirst {
            it is InlineNode.CommentBoundary && it.commentId == "c1" && it.isStart
        }
        val end = inlines.indexOfFirst {
            it is InlineNode.CommentBoundary && it.commentId == "c1" && !it.isStart
        }
        val ref = inlines.indexOfFirst { it is InlineNode.CommentReference && it.commentId == "c1" }
        assertTrue(start >= 0)
        assertTrue(end > start)
        assertEquals(end + 1, ref)
        // Text content is preserved around the markers.
        val text = inlines.filterIsInstance<InlineNode.Text>().joinToString("") { it.text }
        assertEquals("hello world", text)
    }

    @Test
    fun `comment range spans two paragraphs`() {
        val p1 = paragraph("first")
        val p2 = paragraph("second")
        val id1 = DocumentIdentity.blockId(p1.anchor, "root:0").value
        val id2 = DocumentIdentity.blockId(p2.anchor, "root:1").value
        val store = RichDocumentStore(ParsedDocument(blocks = listOf(p1, p2)))

        val result = RichAnnotationPolicy.addCommentRange(
            store,
            CommentDefinition(id = "c2", text = "span"),
            range(id1, 2, id2, 3)
        )

        assertTrue(result is DocumentEditResult.Success)
        val first = inlinesOf(store.document, id1)
        val second = inlinesOf(store.document, id2)
        assertTrue(first.any { it is InlineNode.CommentBoundary && it.isStart && it.commentId == "c2" })
        assertTrue(second.any { it is InlineNode.CommentBoundary && !it.isStart && it.commentId == "c2" })
        assertTrue(second.any { it is InlineNode.CommentReference && it.commentId == "c2" })
        assertTrue(first.none { it is InlineNode.CommentReference })
    }

    @Test
    fun `removeCommentRange strips markers but keeps definition`() {
        val p = paragraph("abcdef")
        val blockId = DocumentIdentity.blockId(p.anchor, "root:0").value
        val store = RichDocumentStore(
            ParsedDocument(
                blocks = listOf(p),
                comments = mapOf("c3" to CommentDefinition(id = "c3", text = "keep me"))
            )
        )
        RichAnnotationPolicy.addCommentRange(
            store,
            store.document.comments.getValue("c3"),
            range(blockId, 1, blockId, 4)
        )
        assertTrue(
            RichAnnotationPolicy.removeCommentRange(store, "c3") is DocumentEditResult.Success
        )
        val inlines = inlinesOf(store.document, blockId)
        assertTrue(inlines.none { it is InlineNode.CommentBoundary || it is InlineNode.CommentReference })
        assertEquals("keep me", store.document.comments["c3"]?.text)
        val text = inlines.filterIsInstance<InlineNode.Text>().joinToString("") { it.text }
        assertEquals("abcdef", text)
    }

    @Test
    fun `comment range inside formatted span keeps container`() {
        val styled = InlineNode.Span(
            children = listOf(InlineNode.Text("inner")),
            style = com.tosin.docprocessor.domain.document.model.style.TextStyle(bold = true)
        )
        val p = BlockNode.Paragraph(inlines = listOf(InlineNode.Text("pre"), styled, InlineNode.Text("post")))
        val blockId = DocumentIdentity.blockId(p.anchor, "root:0").value
        val store = RichDocumentStore(ParsedDocument(blocks = listOf(p)))

        // "inner" spans offsets 3..8; mark 4..6 inside the span.
        val result = RichAnnotationPolicy.addCommentRange(
            store,
            CommentDefinition(id = "c4", text = "nested"),
            range(blockId, 4, blockId, 6)
        )
        assertTrue(result is DocumentEditResult.Success)
        val inlines = inlinesOf(store.document, blockId)
        val span = inlines.filterIsInstance<InlineNode.Span>().single()
        assertTrue(span.children.any { it is InlineNode.CommentBoundary })
        assertTrue(span.children.any { it is InlineNode.CommentReference })
    }

    @Test
    fun `comment range with out-of-bounds offset fails`() {
        val p = paragraph("short")
        val blockId = DocumentIdentity.blockId(p.anchor, "root:0").value
        val store = RichDocumentStore(ParsedDocument(blocks = listOf(p)))
        val result = RichAnnotationPolicy.addCommentRange(
            store,
            CommentDefinition(id = "c5", text = "bad"),
            range(blockId, 0, blockId, 999)
        )
        assertTrue(result is DocumentEditResult.Failure)
    }
}
