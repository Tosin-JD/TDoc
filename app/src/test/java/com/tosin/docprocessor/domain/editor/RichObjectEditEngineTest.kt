package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.StableNodeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RichObjectEditEngineTest {

    @Test
    fun `insert and delete rich object updates store atomically`() {
        val store = RichDocumentStore(ParsedDocument(blocks = emptyList()))
        val objId = StableNodeId("obj-1")
        val block = BlockNode.Paragraph(inlines = emptyList())

        val insertResult = RichObjectEditEngine.insertObject(store, block)
        assertTrue(insertResult is DocumentEditResult.Success)
        val insertedId = store.traverseBlocks().single().id
        assertNotNull(RichObjectEditEngine.findObjectBlock(store.document, insertedId))

        val deleteResult = RichObjectEditEngine.deleteObject(store, insertedId)
        assertTrue(deleteResult is DocumentEditResult.Success)
        assertNull(RichObjectEditEngine.findObjectBlock(store.document, insertedId))
    }

    private fun figure(resourceId: String? = null) = BlockNode.Figure(
        resourceId = resourceId,
        altText = "old",
        title = "title"
    )

    @Test
    fun `move object preserves stable id and relocates block`() {
        val store = RichDocumentStore(
            ParsedDocument(
                blocks = listOf(
                    BlockNode.Paragraph(inlines = emptyList()),
                    figure(),
                    BlockNode.Paragraph(inlines = emptyList())
                )
            )
        )
        val figureId = store.traverseBlocks()
            .first { it.block is BlockNode.Figure }.id
        val lastParagraphId = store.traverseBlocks()
            .last { it.block is BlockNode.Paragraph }.id

        val result = RichObjectEditEngine.moveObject(store, figureId, afterBlockId = lastParagraphId)

        assertTrue(result is DocumentEditResult.Success)
        val blocks = store.document.blocks
        assertTrue(blocks.last() is BlockNode.Figure)
        // Anchored or not, the moved node is the same instance content-wise.
        val moved = RichObjectEditEngine.findObjectBlock(store.document, figureId)
        assertNotNull(moved)
    }

    @Test
    fun `resize and wrap update frame style on figure`() {
        val store = RichDocumentStore(ParsedDocument(blocks = listOf(figure())))
        val figureId = store.traverseBlocks().single().id
        val frame = com.tosin.docprocessor.domain.document.model.style.FrameStyle(
            anchor = com.tosin.docprocessor.domain.document.model.style.FrameAnchor.ANCHORED,
            widthPoints = 200.0,
            heightPoints = 100.0,
            wrapStyle = "square"
        )

        val result = RichObjectEditEngine.setFrameStyle(store, figureId, frame)

        assertTrue(result is DocumentEditResult.Success)
        val updated = RichObjectEditEngine.findObjectBlock(store.document, figureId)
                as BlockNode.Figure
        assertEquals(200.0, updated.frameStyle.widthPoints!!, 0.001)
        assertEquals("square", updated.frameStyle.wrapStyle)
    }

    @Test
    fun `alt text caption and anchor name update on figure`() {
        val store = RichDocumentStore(ParsedDocument(blocks = listOf(figure())))
        val figureId = store.traverseBlocks().single().id

        val result = RichObjectEditEngine.setFigureMetadata(
            store,
            figureId,
            altText = "A chart",
            anchorName = "fig:chart"
        )

        assertTrue(result is DocumentEditResult.Success)
        val updated = RichObjectEditEngine.findObjectBlock(store.document, figureId)
                as BlockNode.Figure
        assertEquals("A chart", updated.altText)
        assertEquals("fig:chart", updated.anchorName)
        assertEquals("title", updated.title)
    }

    @Test
    fun `resource upsert and guarded removal prevent dangling references`() {
        val resource = com.tosin.docprocessor.domain.document.model.Resource(
            id = "r1",
            logicalUri = "media/image1.png",
            mimeType = "image/png",
            contentHash = "abc"
        )
        val store = RichDocumentStore(
            ParsedDocument(blocks = listOf(figure(resourceId = "r1")))
        )

        val upsert = RichObjectEditEngine.upsertResource(store, resource)
        assertTrue(upsert is DocumentEditResult.Success)
        assertNotNull(store.document.resources["r1"])

        // Referenced resource cannot be removed.
        val blocked = RichObjectEditEngine.removeResource(store, "r1")
        assertTrue(blocked is DocumentEditResult.Failure)
        assertNotNull(store.document.resources["r1"])

        // Clearing the reference frees the resource for removal.
        val figureId = store.traverseBlocks().single().id
        assertTrue(
            RichObjectEditEngine.setFigureResource(store, figureId, null)
                    is DocumentEditResult.Success
        )
        val removed = RichObjectEditEngine.removeResource(store, "r1")
        assertTrue(removed is DocumentEditResult.Success)
        assertNull(store.document.resources["r1"])
    }

    @Test
    fun `malformed resource removal of unknown id succeeds as no-op`() {
        val store = RichDocumentStore(ParsedDocument(blocks = emptyList()))
        val result = RichObjectEditEngine.removeResource(store, "missing")
        assertTrue(result is DocumentEditResult.Success)
    }
}
