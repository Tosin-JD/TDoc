package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.Resource
import com.tosin.docprocessor.domain.document.model.StableNodeId
import com.tosin.docprocessor.domain.document.model.style.FrameStyle

/**
 * Pure-Kotlin transaction engine for rich image, drawing, and OLE object operations.
 * Keeps object IDs stable across move/resize/metadata updates.
 */
object RichObjectEditEngine {

    fun insertObject(
        store: RichDocumentStore,
        block: BlockNode,
        afterBlockId: StableNodeId? = null
    ): DocumentEditResult = store.commit(
        DocumentTransaction(
            id = TransactionId("obj-insert-${System.nanoTime()}"),
            revisionBefore = store.revision,
            label = "Insert object",
            operations = listOf(InsertRichBlock(block = block, afterBlockId = afterBlockId))
        )
    )

    fun deleteObject(
        store: RichDocumentStore,
        objectBlockId: StableNodeId
    ): DocumentEditResult = store.commit(
        DocumentTransaction(
            id = TransactionId("obj-delete-${objectBlockId.value}"),
            revisionBefore = store.revision,
            label = "Delete object",
            operations = listOf(DeleteRichBlock(blockId = objectBlockId))
        )
    )

    /** Moves an object block; the node (and its anchor) is preserved so stable ids survive. */
    fun moveObject(
        store: RichDocumentStore,
        objectBlockId: StableNodeId,
        afterBlockId: StableNodeId?
    ): DocumentEditResult {
        val block = findObjectBlock(store.document, objectBlockId) ?: return failure("Object not found")
        if (objectBlockId == afterBlockId) return failure("Cannot move object after itself")
        return store.commit(
            DocumentTransaction(
                id = TransactionId("obj-move-${objectBlockId.value}-${System.nanoTime()}"),
                revisionBefore = store.revision,
                label = "Move object",
                operations = listOf(
                    DeleteRichBlock(blockId = objectBlockId),
                    InsertRichBlock(block = block, afterBlockId = afterBlockId)
                )
            )
        )
    }

    /** Generic block-level object update (resize, wrap, anchor, alt text, caption, resource). */
    fun updateObject(
        store: RichDocumentStore,
        objectBlockId: StableNodeId,
        transform: (BlockNode) -> BlockNode?
    ): DocumentEditResult {
        val target = findObjectBlock(store.document, objectBlockId)
            ?: return failure("Object not found")
        val replacement = transform(target) ?: return failure("Unsupported object update")
        return store.commit(
            DocumentTransaction(
                id = TransactionId("obj-update-${objectBlockId.value}-${System.nanoTime()}"),
                revisionBefore = store.revision,
                label = "Update object",
                operations = listOf(UpdateRichObject(objectBlockId, replacement))
            )
        )
    }

    fun setFrameStyle(
        store: RichDocumentStore,
        objectBlockId: StableNodeId,
        frameStyle: FrameStyle
    ): DocumentEditResult = updateObject(store, objectBlockId) { block ->
        withFrameStyle(block, frameStyle)
    }

    fun setFigureMetadata(
        store: RichDocumentStore,
        figureBlockId: StableNodeId,
        altText: String? = null,
        title: String? = null,
        caption: List<InlineNode>? = null,
        anchorName: String? = null
    ): DocumentEditResult = updateObject(store, figureBlockId) { block ->
        (block as? BlockNode.Figure)?.copy(
            altText = altText ?: block.altText,
            title = title ?: block.title,
            caption = caption ?: block.caption,
            anchorName = anchorName ?: block.anchorName
        )
    }

    fun setFigureResource(
        store: RichDocumentStore,
        figureBlockId: StableNodeId,
        resourceId: String?
    ): DocumentEditResult = updateObject(store, figureBlockId) { block ->
        (block as? BlockNode.Figure)?.copy(resourceId = resourceId)
    }

    /** Registers or replaces a resource payload without touching referencing nodes. */
    fun upsertResource(store: RichDocumentStore, resource: Resource): DocumentEditResult =
        store.commit(
            DocumentTransaction(
                id = TransactionId("obj-resource-upsert-${resource.id}-${System.nanoTime()}"),
                revisionBefore = store.revision,
                label = "Upsert resource",
                operations = listOf(UpsertRichResource(resource))
            )
        )

    /**
     * Removes a resource. Fails while any figure/drawing (including nested
     * tables, text boxes, stories, comments, notes) still references it.
     */
    fun removeResource(store: RichDocumentStore, resourceId: String): DocumentEditResult =
        store.commit(
            DocumentTransaction(
                id = TransactionId("obj-resource-remove-$resourceId-${System.nanoTime()}"),
                revisionBefore = store.revision,
                label = "Remove resource",
                operations = listOf(RemoveRichResource(resourceId))
            )
        )

    fun findObjectBlock(document: ParsedDocument, objectBlockId: StableNodeId): BlockNode? =
        RichDocumentTraversal.find(document, objectBlockId)?.block

    private fun failure(reason: String) =
        DocumentEditResult.Failure(reason)

    private fun withFrameStyle(block: BlockNode, frameStyle: FrameStyle): BlockNode? = when (block) {
        is BlockNode.Figure -> block.copy(frameStyle = frameStyle)
        is BlockNode.Shape -> block.copy(frameStyle = frameStyle)
        is BlockNode.TextBox -> block.copy(frameStyle = frameStyle)
        is BlockNode.WordArt -> block.copy(frameStyle = frameStyle)
        is BlockNode.Chart -> block.copy(frameStyle = frameStyle)
        is BlockNode.SmartArt -> block.copy(frameStyle = frameStyle)
        is BlockNode.Icon -> block.copy(frameStyle = frameStyle)
        is BlockNode.OleObject -> block.copy(frameStyle = frameStyle)
        is BlockNode.Equation -> block.copy(frameStyle = frameStyle)
        is BlockNode.Media -> block.copy(frameStyle = frameStyle)
        else -> null
    }
}
