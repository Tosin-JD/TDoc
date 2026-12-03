package com.tosin.docprocessor.domain.layout

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentIdentity
import com.tosin.docprocessor.domain.document.model.DocumentPosition
import com.tosin.docprocessor.domain.document.model.DocumentRange
import com.tosin.docprocessor.domain.document.model.DocumentRevision
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.StableNodeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RichLayoutSelectionBridgeTest {

    private val bridge = RichLayoutSelectionBridge()

    private fun fragment(
        page: Int,
        block: String,
        start: Int,
        end: Int,
        bounds: SelectionRect
    ): DocumentLayoutFragment = DocumentLayoutFragment(
        pageIndex = page,
        blockId = block,
        modelStart = DocumentPosition(StableNodeId(block), utf16Offset = start),
        modelEnd = DocumentPosition(StableNodeId(block), utf16Offset = end),
        bounds = bounds
    )

    private fun document(vararg texts: String): Pair<ParsedDocument, List<String>> {
        val blocks = texts.map { BlockNode.Paragraph(listOf(InlineNode.Text(it))) }
        val ids = blocks.mapIndexed { index, block ->
            DocumentIdentity.blockId(block.anchor, "root:$index").value
        }
        return ParsedDocument(blocks = blocks) to ids
    }

    private fun snapshot(vararg fragments: DocumentLayoutFragment): DocumentLayoutSnapshot =
        DocumentLayoutSnapshot(
            revision = LayoutRevision(DocumentRevision(1), widthKey = 1080, fontScaleKey = 100),
            fragments = fragments.toList()
        )

    @Test
    fun `cross page range inside one block emits one rect per fragment`() {
        val (doc, ids) = document("abcdefghij")
        val id = ids.single()
        val snap = snapshot(
            fragment(0, id, 0, 5, SelectionRect(0f, 0f, 100f, 20f)),
            fragment(1, id, 5, 10, SelectionRect(0f, 400f, 100f, 420f))
        )

        val geometry = bridge.selectionFor(
            doc,
            snap,
            DocumentPosition(StableNodeId(id), utf16Offset = 2),
            DocumentPosition(StableNodeId(id), utf16Offset = 8)
        )

        assertNotNull(geometry)
        assertEquals(2, geometry!!.rects.size)
        assertEquals(40f, geometry.rects[0].left, 0.01f)
        assertEquals(100f, geometry.rects[0].right, 0.01f)
        assertEquals(0f, geometry.rects[1].left, 0.01f)
        assertEquals(60f, geometry.rects[1].right, 0.01f)
    }

    @Test
    fun `cross block selection spans every fragment between endpoints`() {
        val (doc, ids) = document("aa", "bb", "cc")
        val snap = snapshot(
            fragment(0, ids[0], 0, 2, SelectionRect(0f, 0f, 100f, 20f)),
            fragment(0, ids[1], 0, 2, SelectionRect(0f, 20f, 100f, 40f)),
            fragment(0, ids[2], 0, 2, SelectionRect(0f, 40f, 100f, 60f))
        )

        val geometry = bridge.selectionFor(
            doc,
            snap,
            DocumentPosition(StableNodeId(ids[0]), utf16Offset = 1),
            DocumentPosition(StableNodeId(ids[2]), utf16Offset = 1)
        )!!

        assertEquals(3, geometry.rects.size)
        assertEquals(50f, geometry.rects[0].left, 0.01f)
        assertEquals(100f, geometry.rects[0].right, 0.01f)
        assertEquals(0f, geometry.rects[1].left, 0.01f)
        assertEquals(100f, geometry.rects[1].right, 0.01f)
        assertEquals(0f, geometry.rects[2].left, 0.01f)
        assertEquals(50f, geometry.rects[2].right, 0.01f)
    }

    @Test
    fun `offscreen page is reconstructed purely from snapshot fragments`() {
        val (doc, ids) = document("offscreen")
        val snap = snapshot(
            fragment(5, ids.single(), 0, 9, SelectionRect(10f, 900f, 210f, 920f))
        )

        val hit = bridge.hitTest(snap, pageIndex = 5, x = 110f, y = 910f)
        assertNotNull(hit)
        assertEquals(ids.single(), hit!!.blockId.value)

        val geometry = bridge.selectionFor(
            doc,
            snap,
            DocumentPosition(StableNodeId(ids.single()), utf16Offset = 1),
            DocumentPosition(StableNodeId(ids.single()), utf16Offset = 4)
        )!!
        assertEquals(1, geometry.rects.size)
        assertEquals(900f, geometry.rects.single().top, 0.01f)
    }

    @Test
    fun `whole document selection covers first and last text blocks`() {
        val (doc, ids) = document("first", "middle", "last")

        val range = bridge.wholeDocumentSelection(doc)

        assertNotNull(range)
        assertEquals(ids.first(), range!!.anchor.blockId.value)
        assertEquals(0, range.anchor.utf16Offset)
        assertEquals(ids.last(), range.focus.blockId.value)
        assertEquals(4, range.focus.utf16Offset)
    }

    @Test
    fun `selection is rejected when a block no longer exists`() {
        val (doc, ids) = document("hello")
        val snap = snapshot(
            fragment(0, ids.single(), 0, 5, SelectionRect(0f, 0f, 100f, 20f))
        )

        val geometry = bridge.selectionFor(
            doc,
            snap,
            DocumentPosition(StableNodeId("missing"), utf16Offset = 0),
            DocumentPosition(StableNodeId(ids.single()), utf16Offset = 3)
        )

        assertNull(geometry)
    }

    @Test
    fun `remap keeps a valid range and drops an invalid one`() {
        val (doc, ids) = document("hello")
        val range = DocumentRange(
            DocumentPosition(StableNodeId(ids.single()), utf16Offset = 1),
            DocumentPosition(StableNodeId(ids.single()), utf16Offset = 4)
        )

        assertEquals(range, bridge.remap(doc, range, preferredRevision = 2))

        val invalid = DocumentRange(
            DocumentPosition(StableNodeId("gone"), utf16Offset = 0),
            DocumentPosition(StableNodeId(ids.single()), utf16Offset = 1)
        )
        assertNull(bridge.remap(doc, invalid, preferredRevision = 2))
    }

    @Test
    fun `selection geometry never references flat document elements`() {
        val source = java.io.File(
            "app/src/main/java/com/tosin/docprocessor/domain/layout/RichLayoutSelectionBridge.kt"
        ).let { file ->
            if (file.exists()) file else java.io.File("../" + file.path)
        }.readText()

        assertTrue(source.contains("DocumentPosition"))
        assertTrue(!source.contains("import com.tosin.docprocessor.domain.model.DocumentElement"))
        assertTrue(!source.contains("SelectionSurfaceRegistry"))
    }
}
