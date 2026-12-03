package com.tosin.docprocessor.ui.editor.input

import com.tosin.docprocessor.domain.document.model.DocumentPosition
import com.tosin.docprocessor.domain.document.model.DocumentRange
import com.tosin.docprocessor.domain.document.model.StableNodeId
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.editor.DocumentEditResult
import com.tosin.docprocessor.domain.editor.DocumentOperation
import com.tosin.docprocessor.domain.editor.DocumentTransaction
import com.tosin.docprocessor.domain.editor.MergeRichBlocks
import com.tosin.docprocessor.domain.editor.SplitRichBlock
import com.tosin.docprocessor.domain.editor.TransactionId
import com.tosin.docprocessor.domain.editor.RichDocumentTraversal
import com.tosin.docprocessor.domain.editor.RichBlockLocation
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.ui.editor.EditorViewModel

internal fun EditorViewModel.splitNativeBlock(
    elementId: String,
    offset: Int,
    kind: DocumentSelection.Kind
): Boolean {
    val id = resolveNativeTextLocation(elementId)?.id ?: return false
    val result = commitNativeTransaction(
        operations = listOf(SplitRichBlock(DocumentPosition(id, utf16Offset = offset))),
        elementId = elementId,
        label = "split block",
        selectionBefore = session.richSelectionRange()
    )
    if (result !is DocumentEditResult.Success) return false
    result.caret?.let { focusCaretAt(it.blockId.value, it.utf16Offset, kind) }
    return true
}

internal fun EditorViewModel.mergeNativeBlock(
    elementId: String,
    backward: Boolean,
    kind: DocumentSelection.Kind
): Boolean {
    val store = session.richDocumentStore
    val blocks = RichDocumentTraversal.allBlocks(store.document, false)
        .filter { it.depth == 0 && isTextBlock(it.block) }
    val currentLocation = resolveNativeTextLocation(elementId) ?: return false
    val index = blocks.indexOfFirst { it.id == currentLocation.id }
    val adjacent = blocks.getOrNull(index + if (backward) -1 else 1) ?: return false
    if (index < 0 || !isTextBlock(adjacent.block)) return false
    val current = blocks[index]
    if (!isTextBlock(current.block)) return false
    val first = if (backward) adjacent.id.value else current.id.value
    val second = if (backward) current.id.value else adjacent.id.value
    val result = commitNativeTransaction(
        operations = listOf(MergeRichBlocks(first, second)),
        elementId = elementId,
        label = "merge blocks",
        selectionBefore = session.richSelectionRange()
    )
    if (result !is DocumentEditResult.Success) return false
    result.caret?.let { focusCaretAt(it.blockId.value, it.utf16Offset, kind) }
    return true
}

private fun EditorViewModel.commitNativeTransaction(
    operations: List<DocumentOperation>,
    elementId: String,
    label: String,
    selectionBefore: DocumentRange?,
    selectionAfter: DocumentRange? = null,
    coalesce: Boolean = false
): DocumentEditResult {
    if (!session.canEditBlocks()) return DocumentEditResult.Failure("Editing is unavailable")
    return commitRichTransaction(
        DocumentTransaction(
            id = TransactionId("native:${System.nanoTime()}"),
            revisionBefore = session.richDocumentStore.revision,
            operations = operations,
            selectionBefore = selectionBefore,
            selectionAfter = selectionAfter,
            coalesceKey = "native-text:$elementId".takeIf { coalesce },
            label = label
        )
    )
}

private fun isTextBlock(block: BlockNode): Boolean =
    block is BlockNode.Paragraph || block is BlockNode.Heading

private fun EditorViewModel.resolveNativeTextLocation(
    elementId: String
): RichBlockLocation? {
    val store = session.richDocumentStore
    fun lookup(id: String) = RichDocumentTraversal.find(store.document, StableNodeId(id), false)
        ?.takeIf { it.depth == 0 && isTextBlock(it.block) }
    lookup(elementId)?.let { return it }
    // Continuation fragments of a split paragraph carry "<blockId>::frag<N>"
    // flat ids (LegacyParagraphProjector); resolve them to their source block
    // instead of falling through to the ordinal guess below.
    elementId.substringBefore("::frag")
        .takeIf { it != elementId }
        ?.let { lookup(it) }
        ?.let { return it }

    val flatIndex = session.documentElements.indexOfFirst { it.id == elementId }
    if (flatIndex < 0) return null
    val textOrdinal = session.documentElements.take(flatIndex).count {
        it is com.tosin.docprocessor.domain.model.DocumentElement.Paragraph ||
                it is com.tosin.docprocessor.domain.model.DocumentElement.SectionHeader
    }
    return RichDocumentTraversal.allBlocks(store.document, false)
        .filter { it.depth == 0 && isTextBlock(it.block) }
        .getOrNull(textOrdinal)
}
